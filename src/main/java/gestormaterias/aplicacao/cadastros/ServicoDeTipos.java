package gestormaterias.aplicacao.cadastros;

import static gestormaterias.aplicacao.auditoria.Auditor.campos;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.RepositorioDeTipos;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Cadastro permanente de tipos de matéria (§3, RF058–061).
 *
 * <p>Não há exclusão: tipos vinculados a protocolos são preservados, e tipos sem uso podem ser
 * desativados. Alterações exigem a permissão de gerir cadastros e ficam na auditoria.
 */
public final class ServicoDeTipos {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;

    public ServicoDeTipos(UnidadeDeTrabalho uow, Relogio relogio, ControleDeAcesso acesso) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
    }

    public TipoDeMateria cadastrar(Sessao sessao, String nome, String sigla, String descricao) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            TipoDeMateria t = TipoDeMateria.novo(nome, sigla, descricao, relogio.agora());
            verificarDuplicidade(r.tipos(), t);
            r.tipos().salvar(t);
            Map<String, String> depois = descrever(t);
            if (sugereComparacaoComLeis(t.nome())) {
                r.tipos().definirComparaComLeis(t.id(), true, relogio.agora());
                depois.put("compara com as leis do acervo", "sim");
            }
            auditor.registrar(r, ator, AcaoAuditada.TIPO_CADASTRADO, ObjetoAuditado.TIPO_DE_MATERIA, t.id(),
                    null, depois, null);
            return t;
        });
    }

    public TipoDeMateria alterar(Sessao sessao, String id, String nome, String sigla, String descricao) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            TipoDeMateria t = obter(r.tipos(), id);
            Map<String, String> antes = descrever(t);
            t.alterar(nome, sigla, descricao, relogio.agora());
            verificarDuplicidade(r.tipos(), t);
            r.tipos().salvar(t);
            auditor.registrar(r, ator, AcaoAuditada.TIPO_ALTERADO, ObjetoAuditado.TIPO_DE_MATERIA, t.id(),
                    antes, descrever(t), null);
            return t;
        });
    }

    public TipoDeMateria ativar(Sessao sessao, String id, boolean ativo) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            TipoDeMateria t = obter(r.tipos(), id);
            if (t.ativo() == ativo) {
                return t;
            }
            if (ativo) {
                t.ativar(relogio.agora());
            } else {
                t.desativar(relogio.agora());
            }
            r.tipos().salvar(t);
            auditor.registrar(r, ator, ativo ? AcaoAuditada.TIPO_ATIVADO : AcaoAuditada.TIPO_DESATIVADO,
                    ObjetoAuditado.TIPO_DE_MATERIA, t.id(), null, campos("nome", t.nome()), null);
            return t;
        });
    }

    /**
     * REFERÊNCIA (§8, exceção dos Projetos de Lei): tipo novo cujo nome começa por "Projeto de Lei"
     * já nasce comparando a ementa com as leis do acervo; o gestor muda depois.
     */
    static boolean sugereComparacaoComLeis(String nome) {
        String k = gestormaterias.dominio.Textos.chave(nome);
        return k != null && k.startsWith("projeto de lei");
    }

    /** Se a ementa das matérias do tipo é comparada com as leis do acervo (§8). */
    public boolean comparaComLeis(Sessao sessao, String id) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            obter(r.tipos(), id);
            return r.tipos().comparaComLeis(id);
        });
    }

    /** Liga ou desliga a comparação do tipo com as leis do acervo; fica na auditoria. */
    public void definirComparaComLeis(Sessao sessao, String id, boolean compara) {
        uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            TipoDeMateria t = obter(r.tipos(), id);
            boolean antes = r.tipos().comparaComLeis(id);
            if (antes == compara) {
                return null;
            }
            r.tipos().definirComparaComLeis(id, compara, relogio.agora());
            auditor.registrar(r, ator, AcaoAuditada.TIPO_COMPARA_COM_LEIS, ObjetoAuditado.TIPO_DE_MATERIA, t.id(),
                    campos("compara com as leis do acervo", antes ? "sim" : "não"),
                    campos("compara com as leis do acervo", compara ? "sim" : "não"), null);
            return null;
        });
    }

    /**
     * Selo com que os rascunhos do tipo começam (§4, APROVADO em 2026-12-21): o do tipo, se
     * definido; senão, o padrão geral.
     */
    public ConfiguracaoDoSelo seloPadrao(Sessao sessao, String id) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            obter(r.tipos(), id);
            return seloPadrao(r, id);
        });
    }

    /** Selo padrão do tipo, ou o geral; {@code tipoId} nulo: o geral. */
    public static ConfiguracaoDoSelo seloPadrao(UnidadeDeTrabalho.Repositorios r, String tipoId) {
        return tipoId == null ? ConfiguracaoDoSelo.PADRAO : r.tipos().seloPadrao(tipoId).orElse(ConfiguracaoDoSelo.PADRAO);
    }

    /**
     * Define o modelo, a posição e a escala com que os rascunhos do tipo começam. Sem ajustes por
     * página: o número de páginas varia de um PDF para outro. {@code null} volta ao padrão geral.
     * Não altera rascunhos já ajustados nem matérias protocoladas.
     */
    public void definirSeloPadrao(Sessao sessao, String id, ConfiguracaoDoSelo selo) {
        if (selo != null && !selo.ajustes().isEmpty()) {
            throw new ErroDeDominio("o selo padrão do tipo não pode ter ajustes por página");
        }
        uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            TipoDeMateria t = obter(r.tipos(), id);
            ConfiguracaoDoSelo antes = seloPadrao(r, id);
            ConfiguracaoDoSelo depois = selo == null ? ConfiguracaoDoSelo.PADRAO : selo;
            if (antes.equals(depois) && r.tipos().seloPadrao(id).isPresent() == (selo != null)) {
                return null;
            }
            r.tipos().definirSeloPadrao(id, selo, relogio.agora());
            auditor.registrar(r, ator, AcaoAuditada.TIPO_ALTERADO, ObjetoAuditado.TIPO_DE_MATERIA, t.id(),
                    campos("selo padrão", antes.descricao()),
                    campos("selo padrão", selo == null ? "padrão geral: " + depois.descricao() : depois.descricao()),
                    null);
            return null;
        });
    }

    /**
     * Exclui um tipo cadastrado por engano e nunca usado (APROVADO em 2026-12-21): só administrador
     * ou suporte; usado uma vez (rascunho, mesmo descartado, matéria ou numeração), só desativa. Os
     * dados apagados ficam na auditoria.
     */
    public void excluir(Sessao sessao, String id) {
        uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            TipoDeMateria t = obter(r.tipos(), id);
            if (r.tipos().usado(id)) {
                throw new ErroDeDominio("o tipo \"" + t.nome() + "\" já foi usado e não pode ser excluído; desative-o");
            }
            Map<String, String> antes = descrever(t);
            r.tipos().seloPadrao(id).ifPresent(s -> antes.put("selo padrão", s.descricao()));
            r.tipos().excluir(id);
            auditor.registrar(r, ator, AcaoAuditada.TIPO_EXCLUIDO, ObjetoAuditado.TIPO_DE_MATERIA, id, antes, null,
                    null);
            return null;
        });
    }

    /** Qualquer usuário ativo consulta os tipos (são necessários para protocolar e pesquisar). */
    public List<TipoDeMateria> listar(Sessao sessao, boolean incluirInativos) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return r.tipos().listar(incluirInativos);
        });
    }

    private static Map<String, String> descrever(TipoDeMateria t) {
        return campos("nome", t.nome(), "sigla", t.sigla().orElse(null), "descrição", t.descricao().orElse(null));
    }

    static TipoDeMateria obter(RepositorioDeTipos repo, String id) {
        return repo.buscar(id).orElseThrow(() -> new RegistroInexistente("tipo de matéria não encontrado"));
    }

    private static void verificarDuplicidade(RepositorioDeTipos repo, TipoDeMateria t) {
        repo.conflitante(t.nome(), t.sigla().orElse(null), t.id()).ifPresent(outro -> {
            throw new RegistroDuplicado("já existe o tipo \"" + outro.nome() + "\""
                    + outro.sigla().map(s -> " com sigla " + s).orElse("")
                    + "; nome e sigla não podem se repetir");
        });
    }
}

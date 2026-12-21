package gestormaterias.aplicacao.cadastros;

import static gestormaterias.aplicacao.auditoria.Auditor.campos;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.RepositorioDeAutores;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Cadastro anual de autores (§3, RF036–040).
 *
 * <p>A cópia de um exercício para outro é sempre de uma lista escolhida pelo usuário: a tela
 * mostra os autores do exercício anterior e ele confirma quais copiar.
 */
public final class ServicoDeAutores {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;

    public ServicoDeAutores(UnidadeDeTrabalho uow, Relogio relogio, ControleDeAcesso acesso) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
    }

    public Autor cadastrar(Sessao sessao, int exercicio, String nome, NaturezaAutor natureza) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            Autor a = Autor.novo(exercicio, nome, natureza, relogio.agora());
            verificarHomonimo(r.autores(), a);
            r.autores().salvar(a);
            auditor.registrar(r, ator, AcaoAuditada.AUTOR_CADASTRADO, ObjetoAuditado.AUTOR, a.id(), null,
                    descrever(a), null);
            return a;
        });
    }

    public Autor alterar(Sessao sessao, String id, String nome, NaturezaAutor natureza) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            Autor a = obter(r.autores(), id);
            Map<String, String> antes = descrever(a);
            a.alterar(nome, natureza, relogio.agora());
            verificarHomonimo(r.autores(), a);
            r.autores().salvar(a);
            auditor.registrar(r, ator, AcaoAuditada.AUTOR_ALTERADO, ObjetoAuditado.AUTOR, a.id(), antes,
                    descrever(a), null);
            return a;
        });
    }

    public Autor ativar(Sessao sessao, String id, boolean ativo) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            Autor a = obter(r.autores(), id);
            if (a.ativo() == ativo) {
                return a;
            }
            if (ativo) {
                a.ativar(relogio.agora());
            } else {
                a.desativar(relogio.agora());
            }
            r.autores().salvar(a);
            auditor.registrar(r, ator, ativo ? AcaoAuditada.AUTOR_ATIVADO : AcaoAuditada.AUTOR_DESATIVADO,
                    ObjetoAuditado.AUTOR, a.id(), null, campos("nome", a.nome(),
                            "exercício", String.valueOf(a.exercicio())), null);
            return a;
        });
    }

    /** Qualquer usuário ativo consulta os autores (são necessários para protocolar e pesquisar). */
    public List<Autor> listar(Sessao sessao, int exercicio, boolean incluirInativos) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return r.autores().listar(exercicio, incluirInativos);
        });
    }

    /**
     * Copia os autores escolhidos para o exercício de destino, numa única transação.
     * Se algum já existir no destino (mesmo nome), nada é copiado e o conflito é informado.
     */
    public List<Autor> copiar(Sessao sessao, List<String> idsEscolhidos, int exercicioDestino) {
        if (idsEscolhidos == null || idsEscolhidos.isEmpty()) {
            throw new ErroDeDominio("escolha ao menos um autor para copiar");
        }
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_CADASTROS);
            Instant agora = relogio.agora();
            List<Autor> copiados = new ArrayList<>();
            for (String id : idsEscolhidos.stream().distinct().toList()) {
                Autor origem = obter(r.autores(), id);
                Autor copia = origem.copiarPara(exercicioDestino, agora);
                verificarHomonimo(r.autores(), copia);
                r.autores().salvar(copia);
                Map<String, String> depois = descrever(copia);
                depois.put("copiado do exercício", String.valueOf(origem.exercicio()));
                auditor.registrar(r, ator, AcaoAuditada.AUTOR_COPIADO, ObjetoAuditado.AUTOR, copia.id(), null,
                        depois, null);
                copiados.add(copia);
            }
            return copiados;
        });
    }

    /**
     * Exclui um autor cadastrado por engano e nunca usado (APROVADO em 2026-12-21): só
     * administrador ou suporte; usado uma vez (rascunho, mesmo descartado, matéria, ou copiado
     * para outro exercício), só desativa. Os dados apagados ficam na auditoria.
     */
    public void excluir(Sessao sessao, String id) {
        uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            Autor a = obter(r.autores(), id);
            if (r.autores().usado(id)) {
                throw new ErroDeDominio("o autor \"" + a.nome() + "\" já foi usado e não pode ser excluído; desative-o");
            }
            Map<String, String> antes = descrever(a);
            r.autores().excluir(id);
            auditor.registrar(r, ator, AcaoAuditada.AUTOR_EXCLUIDO, ObjetoAuditado.AUTOR, id, antes, null, null);
            return null;
        });
    }

    private static Map<String, String> descrever(Autor a) {
        return campos("nome", a.nome(), "natureza", a.natureza() == NaturezaAutor.PESSOA ? "pessoa" : "órgão",
                "exercício", String.valueOf(a.exercicio()));
    }

    static Autor obter(RepositorioDeAutores repo, String id) {
        return repo.buscar(id).orElseThrow(() -> new RegistroInexistente("autor não encontrado"));
    }

    private static void verificarHomonimo(RepositorioDeAutores repo, Autor a) {
        repo.homonimo(a.exercicio(), a.nome(), a.id()).ifPresent(outro -> {
            throw new RegistroDuplicado("já existe o autor \"" + outro.nome() + "\" em " + a.exercicio());
        });
    }
}

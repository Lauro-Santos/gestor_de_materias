package gestormaterias.aplicacao.instituicao;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Dados da Câmara (§12): nome, departamento, município/UF, CNPJ e o que aparece no selo. Qualquer
 * usuário consulta; só administrador ou suporte altera ("gestão institucional", §7). A alteração
 * vale para os próximos protocolos; matérias já protocoladas, inclusive quando corrigidas,
 * continuam com os dados da época do protocolo.
 */
public final class ServicoDeInstituicao {
    /** Identificador do objeto na auditoria. */
    public static final String OBJETO = "dados_institucionais";

    /** Configuração: fuso horário da Câmara (identificador IANA), aplicado na abertura do aplicativo. */
    public static final String CHAVE_FUSO = "fuso_institucional";

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;
    private final CalendarioInstitucional calendario;

    public ServicoDeInstituicao(UnidadeDeTrabalho uow, Relogio relogio, ControleDeAcesso acesso,
            CalendarioInstitucional calendario) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
        this.calendario = Objects.requireNonNull(calendario);
    }

    /** Fuso em uso nesta abertura do aplicativo. */
    public ZoneId fusoEmUso() {
        return calendario.fuso();
    }

    /** Fuso guardado no banco (o padrão, se nunca configurado); vale a partir da próxima abertura. */
    public ZoneId fusoConfigurado(Sessao sessao) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return fusoGuardado(r);
        });
    }

    /** Lê o fuso guardado; usado na montagem do aplicativo, antes de haver sessão. */
    public static ZoneId fusoGuardado(UnidadeDeTrabalho.Repositorios r) {
        return r.configuracoes().ler(CHAVE_FUSO).map(ZoneId::of).orElse(CalendarioInstitucional.FUSO_PADRAO);
    }

    /**
     * Troca o fuso horário da Câmara (APROVADO pelo usuário em 2026-12-20): só o suporte, só fusos
     * do Brasil, com auditoria. Vale a partir da próxima abertura do aplicativo, para que o
     * exercício e as horas não mudem no meio do expediente. Protocolos já feitos guardam o instante
     * exato e não mudam; só a hora mostrada passa a seguir o novo fuso.
     */
    public void configurarFuso(Sessao sessao, String fuso) {
        Objects.requireNonNull(fuso);
        if (!CalendarioInstitucional.FUSOS_DO_BRASIL.containsKey(fuso)) {
            throw new ErroDeDominio("fuso não reconhecido: " + fuso + " (escolha um dos fusos do Brasil)");
        }
        uow.executar(r -> {
            Usuario ator = acesso.operante(r, sessao);
            if (ator.papel() != Papel.SUPORTE) {
                throw new AcessoNegado("somente o suporte pode trocar o fuso horário da Câmara");
            }
            ZoneId atual = fusoGuardado(r);
            if (atual.getId().equals(fuso)) {
                throw new ErroDeDominio("o fuso já é " + fuso);
            }
            r.configuracoes().gravar(CHAVE_FUSO, fuso, relogio.agora());
            auditor.registrar(r, ator, AcaoAuditada.FUSO_INSTITUCIONAL_CONFIGURADO, ObjetoAuditado.SISTEMA, CHAVE_FUSO,
                    Map.of("fuso", atual.getId()), Map.of("fuso", fuso), null);
            return null;
        });
    }

    /**
     * Só o nome da instituição, para a tela de entrada (antes do login). Os demais dados
     * institucionais continuam exigindo sessão.
     */
    public Optional<String> nomeParaEntrada() {
        return uow.ler(r -> r.instituicao().vigente().map(v -> v.dados().nome()));
    }

    public Optional<RegistroInstitucional> vigente(Sessao sessao) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return r.instituicao().vigente();
        });
    }

    public List<RegistroInstitucional> historico(Sessao sessao) {
        return uow.ler(r -> {
            acesso.exigirGestor(r, sessao);
            return r.instituicao().historico();
        });
    }

    public RegistroInstitucional alterar(Sessao sessao, DadosInstitucionais novos) {
        Objects.requireNonNull(novos);
        return uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            Optional<RegistroInstitucional> anterior = r.instituicao().vigente();
            if (anterior.isPresent() && anterior.get().dados().equals(novos)) {
                throw new ErroDeDominio("os dados informados são iguais aos atuais");
            }
            RegistroInstitucional reg = r.instituicao().registrar(novos, relogio.agora(), ator.id());
            Map<String, String> antes = anterior.map(a -> a.dados().descrever()).orElse(null);
            auditor.registrar(r, ator, AcaoAuditada.DADOS_INSTITUCIONAIS_ALTERADOS, ObjetoAuditado.SISTEMA, OBJETO,
                    antes, novos.descrever(), null);
            return reg;
        });
    }
}

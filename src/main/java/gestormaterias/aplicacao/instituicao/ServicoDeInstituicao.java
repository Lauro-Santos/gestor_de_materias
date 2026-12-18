package gestormaterias.aplicacao.instituicao;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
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

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;

    public ServicoDeInstituicao(UnidadeDeTrabalho uow, Relogio relogio, ControleDeAcesso acesso) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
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

package gestormaterias.aplicacao.auditoria;

import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.identidade.AcessoNegado;
import java.util.List;
import java.util.Objects;

/** Consulta à auditoria, reservada a administrador e suporte (REFERÊNCIA, §7). */
public final class ServicoDeAuditoria {
    private final UnidadeDeTrabalho uow;
    private final ControleDeAcesso acesso;

    public ServicoDeAuditoria(UnidadeDeTrabalho uow, ControleDeAcesso acesso) {
        this.uow = Objects.requireNonNull(uow);
        this.acesso = Objects.requireNonNull(acesso);
    }

    public List<EventoDeAuditoria> listar(Sessao sessao, FiltroDeAuditoria filtro) {
        return uow.ler(r -> {
            if (!acesso.operante(r, sessao).papel().gestor()) {
                throw new AcessoNegado("somente administrador ou suporte pode consultar a auditoria");
            }
            return r.auditoria().listar(filtro);
        });
    }
}

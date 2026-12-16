package gestormaterias.aplicacao.auditoria;

import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.identidade.Usuario;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Grava eventos de auditoria na mesma transação da operação: ou ficam os dois, ou nenhum.
 */
public final class Auditor {
    private final Relogio relogio;

    public Auditor(Relogio relogio) {
        this.relogio = Objects.requireNonNull(relogio);
    }

    /** @param ator quem fez; {@code null} para ações do próprio sistema */
    public void registrar(Repositorios r, Usuario ator, AcaoAuditada acao, ObjetoAuditado objeto, String objetoId,
            Map<String, String> antes, Map<String, String> depois, String motivo) {
        r.auditoria().registrar(new EventoDeAuditoria(UUID.randomUUID().toString(), relogio.agora(),
                ator == null ? null : ator.id(), ator == null ? null : ator.login(),
                acao, objeto, objetoId, antes, depois, motivo));
    }

    /** Mapa ordenado a partir de pares chave, valor. */
    public static Map<String, String> campos(String... chavesEValores) {
        if (chavesEValores.length % 2 != 0) {
            throw new IllegalArgumentException("pares incompletos");
        }
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < chavesEValores.length; i += 2) {
            m.put(chavesEValores[i], chavesEValores[i + 1]);
        }
        return m;
    }
}

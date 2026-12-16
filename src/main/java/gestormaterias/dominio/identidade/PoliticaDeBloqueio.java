package gestormaterias.dominio.identidade;

import java.time.Duration;

/**
 * Bloqueio temporário após senhas erradas seguidas (REFERÊNCIA): 5 tentativas, 15 minutos.
 *
 * <p>Temporário de propósito: um bloqueio definitivo deixaria qualquer pessoa trancar a conta do
 * único administrador só errando a senha. Contam as senhas erradas ao entrar e ao confirmar
 * operações sensíveis; acertar a senha zera a contagem.
 *
 * <p>A conta de suporte é isenta (APROVADO pelo usuário em 2026-12-16): as senhas erradas são
 * contadas e auditadas, mas nunca a bloqueiam.
 */
public final class PoliticaDeBloqueio {
    public static final int TENTATIVAS = 5;
    public static final Duration DURACAO = Duration.ofMinutes(15);

    private PoliticaDeBloqueio() {}
}

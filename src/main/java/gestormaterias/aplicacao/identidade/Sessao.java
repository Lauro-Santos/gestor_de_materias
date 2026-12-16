package gestormaterias.aplicacao.identidade;

import gestormaterias.dominio.identidade.Papel;
import java.util.Objects;

/**
 * Quem está usando o aplicativo. Carrega só a identidade: permissões e situação da conta são
 * conferidas no banco a cada operação, para que uma desativação ou mudança de permissão valha
 * imediatamente, mesmo com a sessão aberta.
 *
 * @param trocarSenha a senha é temporária e precisa ser trocada antes de qualquer operação
 */
public record Sessao(String usuarioId, String login, String nome, Papel papel, boolean trocarSenha) {
    public Sessao {
        Objects.requireNonNull(usuarioId, "usuarioId");
        Objects.requireNonNull(login, "login");
        Objects.requireNonNull(papel, "papel");
    }
}

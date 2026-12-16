package gestormaterias.dominio.identidade;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;

/**
 * Regras mínimas de senha (REFERÊNCIA; §7 diz que segurança local sofisticada não é prioridade
 * inicial): de 8 a 128 caracteres, sem ser só espaços e diferente do login.
 */
public final class PoliticaDeSenha {
    public static final int MINIMO = 8;
    public static final int MAXIMO = 128;

    private PoliticaDeSenha() {}

    public static void validar(String senha, String login) {
        if (senha == null || senha.isBlank()) {
            throw new ErroDeDominio("informe a senha");
        }
        int tamanho = senha.codePointCount(0, senha.length());
        if (tamanho < MINIMO) {
            throw new ErroDeDominio("a senha deve ter ao menos " + MINIMO + " caracteres");
        }
        if (tamanho > MAXIMO) {
            throw new ErroDeDominio("a senha deve ter no máximo " + MAXIMO + " caracteres");
        }
        if (login != null && Textos.chave(senha).equals(Textos.chave(login))) {
            throw new ErroDeDominio("a senha não pode ser igual ao login");
        }
    }
}

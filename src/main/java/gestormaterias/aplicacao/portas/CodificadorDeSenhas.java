package gestormaterias.aplicacao.portas;

/** Codificação de senhas com função lenta e sal aleatório (Argon2id, §7). */
public interface CodificadorDeSenhas {

    /** Texto autodescritivo (algoritmo, parâmetros, sal e resultado) para guardar no banco. */
    String codificar(String senha);

    /** Confere a senha com o valor guardado; {@code false} também se o valor estiver malformado. */
    boolean confere(String senha, String codificada);
}

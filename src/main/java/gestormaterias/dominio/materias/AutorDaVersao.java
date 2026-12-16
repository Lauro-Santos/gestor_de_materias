package gestormaterias.dominio.materias;

import java.util.Objects;

/** Autor vinculado a uma versão, com o nome da época (snapshot) para preservar o histórico. */
public record AutorDaVersao(String autorId, String nome) {
    public AutorDaVersao {
        Objects.requireNonNull(autorId, "autorId");
        Objects.requireNonNull(nome, "nome");
    }
}

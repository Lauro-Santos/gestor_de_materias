package gestormaterias.infraestrutura.seguranca;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class Argon2idSenhasTest {
    final Argon2idSenhas senhas = new Argon2idSenhas(new Argon2idSenhas.Parametros(64, 1, 1));

    @Test
    void codificaEConfere() {
        String h = senhas.codificar("minha senha 123");
        assertTrue(h.startsWith("$argon2id$v=19$m=64,t=1,p=1$"));
        assertTrue(senhas.confere("minha senha 123", h));
        assertFalse(senhas.confere("minha senha 124", h));
        assertFalse(senhas.confere("Minha senha 123", h));
        assertNotEquals(h, senhas.codificar("minha senha 123"), "sal aleatório: mesma senha, códigos diferentes");
    }

    @Test
    void valorMalformadoNaoConfere() {
        assertFalse(senhas.confere("x", null));
        assertFalse(senhas.confere("x", ""));
        assertFalse(senhas.confere("x", "$argon2i$v=19$m=64,t=1,p=1$AAAAAAAAAAAAAAAAAAAAAA$AAAAAAAAAAAAAAAAAAAAAA"));
        assertFalse(senhas.confere("x", "$argon2id$v=19$m=99999999,t=1,p=1$AAAAAAAAAAAAAAAAAAAAAA$AAAAAAAAAAAAAAAAAAAAAA"));
        assertFalse(senhas.confere(null, senhas.codificar("x")));
    }

    @Test
    void acentosComOuSemCaractereCombinante() {
        String h = senhas.codificar("Conceição 2026");
        assertTrue(senhas.confere("Conceic\u0327a\u0303o 2026", h), "ç e ã decompostos dão a mesma senha");
    }

    @Test
    void parametrosVemDoValorGuardado() {
        String antigo = senhas.codificar("senha antiga 1");
        Argon2idSenhas maisForte = new Argon2idSenhas(new Argon2idSenhas.Parametros(128, 2, 1));
        assertTrue(maisForte.confere("senha antiga 1", antigo));
    }

    /** Valores gerados pela biblioteca argon2-cffi (implementação de referência em C). */
    @Test
    void compativelComAImplementacaoDeReferencia() {
        assertTrue(senhas.confere("Senha Ção 123",
                "$argon2id$v=19$m=64,t=1,p=1$DoqpmXvaDOV99iTvzuTx3g$XESHM+4AMjW6MQRQh+DWQoraWZ7NBmW5nPGa5X8JS4w"));
        assertTrue(senhas.confere("Senha Ção 123",
                "$argon2id$v=19$m=65536,t=3,p=1$JQ2EhH8ltgiycHqw2MJnJQ$AUDu7nE0WTuRvKcpCG4r3bkDBWtx41T+wLhpIuX9o9A"));
        assertFalse(senhas.confere("Senha Cao 123",
                "$argon2id$v=19$m=64,t=1,p=1$DoqpmXvaDOV99iTvzuTx3g$XESHM+4AMjW6MQRQh+DWQoraWZ7NBmW5nPGa5X8JS4w"));
    }
}

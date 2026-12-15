package gestormaterias.dominio.cadastros;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CadastrosDominioTest {
    static final Instant AGORA = Instant.parse("2026-12-15T13:00:00Z");

    @Test
    void chaveIgnoraAcentosCaixaEEspacos() {
        assertEquals(Textos.chave("José da Silva"), Textos.chave("  JOSE   DA silva "));
        assertEquals("camara municipal", Textos.chave("Câmara Municipal"));
        assertNull(Textos.chave(null));
    }

    @Test
    void tipoLimpaCamposEAceitaSiglaOpcional() {
        TipoDeMateria t = TipoDeMateria.novo("  Projeto   de Lei ", " PL ", "  ", AGORA);
        assertEquals("Projeto de Lei", t.nome());
        assertEquals("PL", t.sigla().orElseThrow());
        assertTrue(t.descricao().isEmpty());
        assertTrue(t.ativo());
        assertTrue(TipoDeMateria.novo("Indicação", null, null, AGORA).sigla().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"P L", "PL/1", "SIGLA-MUITO-LONGA"})
    void siglaInvalida(String sigla) {
        assertThrows(ErroDeDominio.class, () -> TipoDeMateria.novo("Projeto", sigla, null, AGORA));
    }

    @Test
    void siglasValidas() {
        TipoDeMateria.novo("Projeto de Lei Complementar", "PLC", null, AGORA);
        TipoDeMateria.novo("Projeto de Resolução", "PR-MD", null, AGORA);
        TipoDeMateria.novo("Moção", "Moç.", null, AGORA);
    }

    @Test
    void nomeObrigatorio() {
        assertThrows(ErroDeDominio.class, () -> TipoDeMateria.novo("  ", "PL", null, AGORA));
        assertThrows(ErroDeDominio.class, () -> Autor.novo(2026, "", NaturezaAutor.PESSOA, AGORA));
    }

    @Test
    void alteracaoInvalidaNaoMudaNada() {
        TipoDeMateria t = TipoDeMateria.novo("Projeto de Lei", "PL", null, AGORA);
        assertThrows(ErroDeDominio.class, () -> t.alterar("Novo nome", "P L", null, AGORA));
        assertEquals("Projeto de Lei", t.nome());
        Autor a = Autor.novo(2026, "Fulano", NaturezaAutor.PESSOA, AGORA);
        assertThrows(NullPointerException.class, () -> a.alterar("Beltrano", null, AGORA));
        assertEquals("Fulano", a.nome());
    }

    @Test
    void copiaDeAutorCriaNovoRegistroVinculadoAOrigem() {
        Autor a = Autor.novo(2026, "Mesa Diretora", NaturezaAutor.ORGAO, AGORA);
        a.desativar(AGORA);
        Autor c = a.copiarPara(2027, AGORA);
        assertEquals(2027, c.exercicio());
        assertEquals("Mesa Diretora", c.nome());
        assertEquals(NaturezaAutor.ORGAO, c.natureza());
        assertEquals(a.id(), c.copiadoDeId().orElseThrow());
        assertTrue(c.ativo(), "a cópia começa ativa");
        assertFalse(a.ativo());
        assertThrows(IllegalArgumentException.class, () -> a.copiarPara(2026, AGORA));
    }
}

package gestormaterias.dominio.documentos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.documentos.TextoDoPdf.Situacao;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextoDoPdfTest {
    static final Instant AGORA = Instant.parse("2026-12-21T12:00:00Z");
    static final String PAGINA = "Dispõe sobre a denominação da praça central do município.";

    @Test
    void normaliza() {
        assertEquals("oficial", TextoDoPdf.normalizar("o\uFB01cial"), "ligadura");
        assertEquals("ofício", TextoDoPdf.normalizar("ofí\u00ADcio"), "hífen opcional");
        assertEquals("a legislação municipal", TextoDoPdf.normalizar("a legis-\n  lação municipal"),
                "palavra partida no fim da linha é emendada");
        assertEquals("Lei Ordinária-\nNº 12", TextoDoPdf.normalizar("Lei Ordinária-\nNº 12"),
                "hífen antes de maiúscula fica (não é palavra partida)");
        assertEquals("art. 1º\nparágrafo único", TextoDoPdf.normalizar("  art.\t 1º  \n\n \r\n parágrafo   único \n"));
        assertEquals("", TextoDoPdf.normalizar(null));
    }

    @Test
    void situacoes() {
        TextoDoPdf todas = TextoDoPdf.lido("h", List.of(PAGINA, PAGINA), AGORA);
        assertEquals(Situacao.COM_TEXTO, todas.situacao());
        assertEquals(PAGINA + "\n\n" + PAGINA, todas.texto());
        assertEquals(2, todas.paginasComTexto());
        assertTrue(todas.atual());

        TextoDoPdf parcial = TextoDoPdf.lido("h", List.of(PAGINA, "", "  3  "), AGORA);
        assertEquals(Situacao.PARCIAL, parcial.situacao());
        assertEquals(1, parcial.paginasComTexto());
        assertEquals(PAGINA + "\n\n3", parcial.texto(), "o pouco texto da página digitalizada também entra");
        assertEquals("1 de 3 páginas com texto", parcial.descricao());

        TextoDoPdf digitalizado = TextoDoPdf.lido("h", List.of("", "Página 2"), AGORA);
        assertEquals(Situacao.SEM_TEXTO, digitalizado.situacao(), "só o número da página não conta como texto");
        assertTrue(digitalizado.descricao().contains("OCR"));

        TextoDoPdf falha = TextoDoPdf.falhou("h", 4, "arquivo danificado", AGORA);
        assertEquals(Situacao.FALHOU, falha.situacao());
        assertEquals("", falha.texto());
        assertEquals("leitura do texto falhou: arquivo danificado", falha.descricao());
    }

    @Test
    void cortaNoLimite() {
        String grande = "palavra ".repeat(TextoDoPdf.MAXIMO_DE_CARACTERES / 8 + 10);
        TextoDoPdf t = TextoDoPdf.lido("h", List.of(grande, PAGINA), AGORA);
        assertTrue(t.truncado());
        assertEquals(TextoDoPdf.MAXIMO_DE_CARACTERES, t.texto().length());
        assertEquals(Situacao.COM_TEXTO, t.situacao(), "a contagem de páginas com texto continua");
        assertFalse(TextoDoPdf.lido("h", List.of(PAGINA), AGORA).truncado());
    }
}

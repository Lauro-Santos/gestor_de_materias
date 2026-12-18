package gestormaterias.dominio.selo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.LogoDoSelo.Cor;
import gestormaterias.dominio.selo.LogoDoSelo.Lado;
import org.junit.jupiter.api.Test;

class LogoDoSeloTest {
    static final String SVG = LeitorDeSvgTest.svg("<circle cx=\"50\" cy=\"25\" r=\"20\"/>");

    @Test
    void tamanhoEntreCinquentaECemPorCento() {
        assertThrows(ErroDeDominio.class, () -> new LogoDoSelo(SVG, Cor.CINZA_CLARO, Lado.ESQUERDA, 49));
        assertThrows(ErroDeDominio.class, () -> new LogoDoSelo(SVG, Cor.CINZA_CLARO, Lado.ESQUERDA, 101));
        assertEquals(50, new LogoDoSelo(SVG, Cor.CINZA_CLARO, Lado.ESQUERDA, 50).tamanho());
    }

    @Test
    void recusaArquivoGrandeDemaisAntesDeLer() {
        String grande = SVG.replace("</svg>", "<!--" + "x".repeat(LogoDoSelo.MAX_BYTES) + "--></svg>");
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> new LogoDoSelo(grande, Cor.CINZA_CLARO, Lado.ESQUERDA, 80));
        assertTrue(e.getMessage().contains("512 KB"), e.getMessage());
    }

    @Test
    void igualdadePeloArquivoEPelasEscolhas() {
        LogoDoSelo a = new LogoDoSelo(SVG, Cor.CINZA_CLARO, Lado.ESQUERDA, 80);
        assertEquals(a, new LogoDoSelo(SVG, Cor.CINZA_CLARO, Lado.ESQUERDA, 80));
        assertEquals(a.hashCode(), new LogoDoSelo(SVG, Cor.CINZA_CLARO, Lado.ESQUERDA, 80).hashCode());
        assertNotEquals(a, a.com(Cor.COR_DO_SELO, Lado.ESQUERDA, 80));
        assertNotEquals(a, new LogoDoSelo(SVG.replace("r=\"20\"", "r=\"21\""), Cor.CINZA_CLARO, Lado.ESQUERDA, 80));
        assertEquals(64, a.sha256().length());
        assertTrue(a.descricao().contains("cinza claro") && a.descricao().contains("80%"), a.descricao());
    }

    @Test
    void soNosModelosInstitucionalEMinimalista() {
        assertTrue(LogoDoSelo.cabeNo(ModeloDeSelo.INSTITUCIONAL));
        assertTrue(LogoDoSelo.cabeNo(ModeloDeSelo.MINIMALISTA));
        assertFalse(LogoDoSelo.cabeNo(ModeloDeSelo.COMPACTO_EM_LINHA));
        ConteudoDoSelo c = new ConteudoDoSelo(java.util.List.of(), "1/2026", "PL 1/2026", "15/12/2026 10:15",
                new LogoDoSelo(SVG, Cor.CINZA_CLARO, Lado.ESQUERDA, 80));
        assertTrue(c.logo(ModeloDeSelo.INSTITUCIONAL).isPresent());
        assertTrue(c.logo(ModeloDeSelo.COMPACTO_EM_LINHA).isEmpty());
    }
}

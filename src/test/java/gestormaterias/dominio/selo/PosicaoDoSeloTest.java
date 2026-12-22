package gestormaterias.dominio.selo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.ErroDeDominio;
import org.junit.jupiter.api.Test;

class PosicaoDoSeloTest {

    @Test
    void codigosAntigosDeCelulaContinuamValendo() {
        PosicaoDoSelo p = PosicaoDoSelo.ler("4:90");
        assertFalse(p.livre());
        assertEquals("4:90:100", p.codigo());
        assertEquals(PosicaoDoSelo.PADRAO, PosicaoDoSelo.ler("3:0:100"));
    }

    @Test
    void posicaoLivreIdaEVolta() {
        PosicaoDoSelo p = PosicaoDoSelo.livre(25, 18.46, 90, 80);
        assertTrue(p.livre());
        assertEquals(185, p.topoDecimos(), "arredonda para décimos de milímetro");
        assertEquals("L25/18.5:90:80", p.codigo());
        assertEquals(p, PosicaoDoSelo.ler(p.codigo()));
        assertEquals(p, PosicaoDoSelo.ler("l 25 / 18,5 : 90 : 80%"));
        assertEquals("livre, 25 mm da esquerda e 18,5 mm do topo, 90°, 80%", p.descricao());
        assertEquals(PosicaoDoSelo.livre(0, 0, 0, 100), PosicaoDoSelo.ler("L0/0"));
    }

    @Test
    void configuracaoGuardaPosicaoLivreEmAjustes() {
        ConfiguracaoDoSelo cfg = ConfiguracaoDoSelo.PADRAO.comPadrao(PosicaoDoSelo.livre(120, 12.5, 0, 100))
                .comAjuste(2, PosicaoDoSelo.livre(5, 250, 0, 60)).comAjuste(3, PosicaoDoSelo.ler("7"));
        assertEquals("INSTITUCIONAL|L120/12.5:0:100|2=L5/250:0:60,3=7:0:100", cfg.codigo());
        assertEquals(cfg, ConfiguracaoDoSelo.ler(cfg.codigo()));
    }

    @Test
    void recusaValoresInvalidos() {
        assertThrows(ErroDeDominio.class, () -> PosicaoDoSelo.livre(-1, 10, 0, 100));
        assertThrows(ErroDeDominio.class, () -> PosicaoDoSelo.livre(10, Double.NaN, 0, 100));
        assertThrows(ErroDeDominio.class, () -> PosicaoDoSelo.livre(10, 2001, 0, 100));
        assertThrows(ErroDeDominio.class, () -> PosicaoDoSelo.ler("L10"));
        assertThrows(ErroDeDominio.class, () -> PosicaoDoSelo.ler("Lx/2"));
        assertThrows(ErroDeDominio.class, () -> PosicaoDoSelo.ler("0"));
        assertThrows(ErroDeDominio.class, () -> new PosicaoDoSelo(0, 0, 100));
        assertThrows(IllegalStateException.class, () -> PosicaoDoSelo.livre(1, 1, 0, 100).coluna());
    }
}

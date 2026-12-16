package gestormaterias.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TextosECalendarioTest {

    @Test
    @DisplayName("espaço não separável e caracteres invisíveis não criam nomes diferentes")
    void espacosEspeciais() {
        String digitado = "José da Silva";
        String colado = " José da​ Silva ﻿";
        assertEquals("José da Silva", Textos.limpar(colado));
        assertEquals(Textos.chave(digitado), Textos.chave(colado));
    }

    @Test
    @DisplayName("variantes de compatibilidade têm a mesma chave")
    void compatibilidade() {
        assertEquals(Textos.chave("1o Secretário"), Textos.chave("1º SECRETÁRIO"));
        assertEquals(Textos.chave("Comissão"), Textos.chave("COMISSAO"));
    }

    @Test
    @DisplayName("exercício segue o fuso institucional, não o UTC")
    void exercicioPeloFuso() {
        CalendarioInstitucional cal = CalendarioInstitucional.padrao();
        // 02:59 UTC de 1º de janeiro ainda é 23:59 de 31 de dezembro em Brasília
        assertEquals(2026, cal.exercicioDe(Instant.parse("2027-01-01T02:59:59Z")));
        assertEquals(2027, cal.exercicioDe(Instant.parse("2027-01-01T03:00:00Z")));
    }
}

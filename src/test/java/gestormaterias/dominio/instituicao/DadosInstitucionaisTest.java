package gestormaterias.dominio.instituicao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.ConteudoDoSelo;
import gestormaterias.dominio.selo.ModeloDeSelo;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DadosInstitucionaisTest {
    static final String NOME = "Câmara Municipal de Exemplo";

    static DadosInstitucionais dados(Set<CampoDoSelo> noSelo) {
        return new DadosInstitucionais(NOME, "Secretaria Legislativa", "Exemplo", "pi", "11222333000181",
                "Documento recebido", noSelo);
    }

    @Test
    void cnpjNumericoEAlfanumerico() {
        assertEquals("11.222.333/0001-81", Cnpj.validar("11.222.333/0001-81"));
        assertEquals("11.222.333/0001-81", Cnpj.validar(" 11222333000181 "));
        // exemplo do formato alfanumérico (IN RFB 2.229/2024): letras valem o código ASCII menos 48
        assertEquals("12.ABC.345/01DE-35", Cnpj.validar("12.abc.345/01de-35"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"11.222.333/0001-82", "11222333000180", "1122233300018", "00000000000000",
            "12.ABC.345/01DE-36", "12.ABC.345/01DE-3A", "abc"})
    void cnpjInvalido(String cnpj) {
        assertThrows(ErroDeDominio.class, () -> Cnpj.validar(cnpj));
    }

    @Test
    void normalizaEValida() {
        DadosInstitucionais d = new DadosInstitucionais("  Câmara   Municipal de Exemplo ", " ", null, null, "",
                null, null);
        assertEquals(NOME, d.nome());
        assertNull(d.departamento());
        assertNull(d.cnpj());
        assertEquals(Set.of(), d.noSelo());
        assertEquals("PI", dados(Set.of()).uf());
        assertEquals("11.222.333/0001-81", dados(Set.of()).cnpj());

        assertThrows(ErroDeDominio.class, () -> new DadosInstitucionais(" ", null, null, null, null, null, null));
        assertThrows(ErroDeDominio.class, () -> new DadosInstitucionais(NOME, null, "Exemplo", null, null, null, null),
                "município sem UF");
        assertThrows(ErroDeDominio.class, () -> new DadosInstitucionais(NOME, null, null, "PI", null, null, null),
                "UF sem município");
        assertThrows(ErroDeDominio.class, () -> new DadosInstitucionais(NOME, null, "Exemplo", "XX", null, null, null));
        assertThrows(ErroDeDominio.class, () -> new DadosInstitucionais(NOME, null, null, null, null, null,
                Set.of(CampoDoSelo.CNPJ)), "campo vazio não pode ir para o selo");
        assertThrows(ErroDeDominio.class, () -> new DadosInstitucionais(NOME, null, null, null, null,
                "x".repeat(DadosInstitucionais.MAX_TEXTO_LIVRE + 1), null));
    }

    @Test
    void linhasDoSeloSoComOsCamposEscolhidos() {
        assertEquals(List.of(), dados(Set.of()).linhasDoSelo());
        assertEquals(List.of(NOME), dados(Set.of(CampoDoSelo.INSTITUICAO)).linhasDoSelo());
        assertEquals(List.of(NOME, "Secretaria Legislativa", "Exemplo/PI · CNPJ 11.222.333/0001-81 · Documento recebido"),
                dados(EnumSet.allOf(CampoDoSelo.class)).linhasDoSelo());
        assertEquals(List.of("Exemplo/PI"), dados(Set.of(CampoDoSelo.MUNICIPIO)).linhasDoSelo());
    }

    @Test
    void comprovanteTemTodosOsDadosMenosOTextoLivre() {
        assertEquals(List.of(NOME, "Secretaria Legislativa", "Exemplo/PI - CNPJ 11.222.333/0001-81"),
                dados(Set.of()).linhasDoComprovante());
        assertEquals(List.of(NOME), new DadosInstitucionais(NOME, null, null, null, null, "livre", null)
                .linhasDoComprovante());
    }

    @Test
    void cabecalhoSoNoModeloInstitucionalQueCresce() {
        ConteudoDoSelo c = new ConteudoDoSelo(dados(EnumSet.allOf(CampoDoSelo.class)).linhasDoSelo(),
                "045/2026", "PL 012/2026", "15/12/2026 10:15");
        assertEquals(6, c.linhas(ModeloDeSelo.INSTITUCIONAL).size());
        assertEquals(NOME, c.linhas(ModeloDeSelo.INSTITUCIONAL).getFirst());
        assertEquals(24, c.alturaMm(ModeloDeSelo.INSTITUCIONAL), 1e-9);
        assertEquals(2, c.linhas(ModeloDeSelo.MINIMALISTA).size());
        assertEquals(15, c.alturaMm(ModeloDeSelo.MINIMALISTA), 1e-9);
        assertEquals(1, c.linhas(ModeloDeSelo.COMPACTO_EM_LINHA).size());
        assertEquals(7, c.alturaMm(ModeloDeSelo.COMPACTO_EM_LINHA), 1e-9);
    }

    @Test
    void descricaoParaAuditoria() {
        var m = dados(Set.of(CampoDoSelo.INSTITUICAO, CampoDoSelo.CNPJ)).descrever();
        assertEquals(NOME, m.get("instituição"));
        assertEquals("Exemplo/PI", m.get("município/UF"));
        assertEquals("nome da instituição, CNPJ", m.get("campos no selo"));
        assertEquals("nenhum (só os essenciais)", dados(Set.of()).descrever().get("campos no selo"));
    }
}

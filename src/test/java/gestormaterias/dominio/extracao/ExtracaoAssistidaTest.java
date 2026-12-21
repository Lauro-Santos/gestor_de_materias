package gestormaterias.dominio.extracao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.extracao.ExtracaoAssistida.AutorConhecido;
import gestormaterias.dominio.extracao.ExtracaoAssistida.Campo;
import gestormaterias.dominio.extracao.ExtracaoAssistida.Sugestao;
import gestormaterias.dominio.extracao.ExtracaoAssistida.TipoConhecido;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Extração assistida com documentos fictícios. */
class ExtracaoAssistidaTest {
    static final List<TipoConhecido> TIPOS = List.of(
            new TipoConhecido("pl", "Projeto de Lei", "PL"),
            new TipoConhecido("plc", "Projeto de Lei Complementar", "PLC"),
            new TipoConhecido("req", "Requerimento", "REQ"),
            new TipoConhecido("moc", "Moção", null));
    static final List<AutorConhecido> AUTORES = List.of(
            new AutorConhecido("ana", "Vereadora Ana Lima"),
            new AutorConhecido("bruno", "Bruno Costa"),
            new AutorConhecido("daniel", "Vereador Daniel Rocha"),
            new AutorConhecido("ze", "Vereador Zé"),
            new AutorConhecido("mesa", "Mesa Diretora"));

    static final String PROJETO = """
            CÂMARA MUNICIPAL DE TESTE
            PROJETO DE LEI COMPLEMENTAR Nº 12/2026
            Dispõe sobre a denominação da Praça das Flores,
            no bairro Jardim Esperança, e dá outras providências.
            A CÂMARA MUNICIPAL DE TESTE aprova:
            Art. 1º Fica denominada Praça das Flores a área pública situada no bairro Jardim Esperança.
            Art. 2º Esta lei entra em vigor na data de sua publicação.
            Sala das Sessões, 10 de dezembro de 2026.
            VEREADORA ANA LIMA
            Vereador Bruno Costa
            Vereador Carlos Mendes Souza""";

    @Test
    void projetoDeLei() {
        Sugestao s = ExtracaoAssistida.extrair(PROJETO, TIPOS, AUTORES);
        assertEquals("plc", s.tipo().orElseThrow().id(), "o nome mais longo no mesmo lugar");
        assertTrue(s.tipo().get().trecho().contains("PROJETO DE LEI COMPLEMENTAR"), s.tipo().get().trecho());
        assertEquals(Optional.of("Dispõe sobre a denominação da Praça das Flores, no bairro Jardim Esperança, e dá outras"
                + " providências."), s.ementa());
        assertEquals(List.of("ana", "bruno"), s.autores().stream().map(ExtracaoAssistida.Achado::id).toList(),
                "só cadastrados, na ordem do texto; Daniel não aparece");
        assertEquals(List.of("Carlos Mendes Souza"), s.nomesNaoCadastrados());
        assertEquals(Optional.of("nº 12/2026"), s.numeroNoPdf());
        assertEquals(Set.of(), s.ausentes());
    }

    @Test
    void rotuloDeEmentaESiglaComNumero() {
        String req = """
                REQ. nº 7/2026
                EMENTA: Requer informações sobre a coleta de lixo
                no bairro Vila Nova.
                Senhor Presidente,
                O vereador que este subscreve requer, na forma regimental...
                MESA DIRETORA""";
        Sugestao s = ExtracaoAssistida.extrair(req, TIPOS, AUTORES);
        assertEquals("req", s.tipo().orElseThrow().id(), "sigla seguida de número");
        assertEquals(Optional.of("Requer informações sobre a coleta de lixo no bairro Vila Nova."), s.ementa());
        assertEquals(List.of("mesa"), s.autores().stream().map(ExtracaoAssistida.Achado::id).toList());
    }

    @Test
    void naoInventa() {
        Sugestao vazio = ExtracaoAssistida.extrair("", TIPOS, AUTORES);
        assertEquals(Set.of(Campo.TIPO, Campo.EMENTA, Campo.AUTORES), vazio.ausentes());

        String texto = "Ofício nº 3 da Secretaria\nEncaminho a Vossa Senhoria a relação de documentos.\n"
                + "Assinado: Ana Limaverde; Zé Carlos; o requerimento foi lido em plenário."
                + " ".repeat(10);
        Sugestao s = ExtracaoAssistida.extrair(texto, TIPOS, AUTORES);
        assertEquals(List.of(), s.autores(), "\"Ana Limaverde\" não é \"Ana Lima\"; \"Zé\" sozinho não identifica ninguém");
        assertEquals("req", s.tipo().map(ExtracaoAssistida.Achado::id).orElse(null),
                "palavra do tipo no começo do texto é sugerida (a pessoa confere)");
        assertTrue(s.ementa().isEmpty(), "sem rótulo nem verbo de ementa, nada é sugerido");

        String longe = "x ".repeat(ExtracaoAssistida.INICIO) + "Projeto de Lei";
        assertTrue(ExtracaoAssistida.extrair(longe, TIPOS, AUTORES).tipo().isEmpty(), "tipo só no começo do documento");
        assertTrue(ExtracaoAssistida.extrair("Sala PL das sessões", TIPOS, AUTORES).tipo().isEmpty(),
                "sigla sem número não basta");
    }

    @Test
    void semDiferenciarAcentosNemMaiusculas() {
        String ocr = "PROJETO DE LEI N° 4/2026\nDISPOE SOBRE A SEMANA MUNICIPAL DA LEITURA.\nana lima";
        Sugestao s = ExtracaoAssistida.extrair(ocr, TIPOS, AUTORES);
        assertEquals("pl", s.tipo().orElseThrow().id());
        assertEquals(Optional.of("DISPOE SOBRE A SEMANA MUNICIPAL DA LEITURA."), s.ementa());
        assertEquals(List.of("ana"), s.autores().stream().map(ExtracaoAssistida.Achado::id).toList());
        assertEquals(Optional.of("nº 4/2026"), s.numeroNoPdf());
    }
}

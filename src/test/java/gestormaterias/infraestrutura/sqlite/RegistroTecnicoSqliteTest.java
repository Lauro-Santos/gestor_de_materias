package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico.Diagnostico;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico.Gravidade;
import gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico.Item;
import gestormaterias.aplicacao.portas.ReconhecedorDeTexto;
import gestormaterias.aplicacao.portas.RegistroTecnico;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.documentos.PaginaReconhecida;
import gestormaterias.dominio.documentos.PdfInvalido;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.logs.RegistroTecnicoEmArquivo;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Logs técnicos ligados aos serviços (§13 RNF029), sem dados pessoais (RNF030). */
class RegistroTecnicoSqliteTest {
    static final Instant AGORA = Instant.parse("2026-12-15T13:15:00Z");
    static final String EMENTA = "Denomina Rua das Orquídeas Azuis a via projetada do loteamento Bela Vista.";

    @TempDir
    Path pasta;

    String log() throws IOException {
        try (Stream<Path> s = Files.list(pasta.resolve("logs"))) {
            return s.sorted().map(p -> {
                try {
                    return Files.readString(p, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }).collect(Collectors.joining());
        }
    }

    static final ReconhecedorDeTexto OCR_QUE_FALHA = new ReconhecedorDeTexto() {
        @Override
        public Optional<String> indisponivel() {
            return Optional.empty();
        }

        @Override
        public List<PaginaReconhecida> reconhecer(Path pdf, List<Integer> paginas) {
            throw new PdfInvalido("não foi possível ler " + pdf);
        }
    };

    @Test
    @DisplayName("protocolo e OCR deixam o rastro técnico, sem ementa, nome, login nem nome do arquivo")
    void protocoloEOcr() throws IOException {
        Ambiente amb = Ambiente.abrirComOcr(pasta.resolve("protocolo.db"), () -> AGORA, OCR_QUE_FALHA);
        String pl = amb.s.tipos().cadastrar(amb.adm, "Projeto de Lei", "PL", null).id();
        String ana = amb.s.autores().cadastrar(amb.adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        Rascunho r = amb.s.rascunhos().importar(amb.adm, Pdfs.criar(pasta.resolve("Oficio do Fulano.pdf"), 2, "x"))
                .rascunho();
        amb.s.rascunhos().salvar(amb.adm, r.id(), pl, EMENTA, List.of(ana));
        Materia m = amb.s.materias().protocolar(amb.adm, r.id());
        amb.s.rascunhos().importar(amb.adm, Pdfs.digitalizado(pasta.resolve("Digitalizado do Fulano.pdf"), "x"));
        assertTrue(amb.s.pesquisa().fazerOcr(amb.adm, 10, null) >= 1);

        String log = log();
        assertTrue(log.contains("INFO  [") && log.contains("] protocolo.concluido materia=" + m.id() + " pdf="
                + RegistroTecnico.pdf(m.vigente().documentoOriginal()) + " ms="), log);
        assertTrue(log.contains("] ocr.falhou pdf="), log);
        assertTrue(log.contains("erro=\"não foi possível ler <caminho>\""), log);
        for (String pessoal : List.of("Orquídeas", "Ana Lima", "Fulano", "admin", "Administradora", "Câmara Municipal")) {
            assertFalse(log.contains(pessoal), "o log não traz: " + pessoal);
        }
    }

    @Test
    @DisplayName("o diagnóstico mostra os erros recentes dos logs")
    void noDiagnostico() {
        Ambiente amb = Ambiente.abrir(pasta.resolve("protocolo.db"), () -> AGORA);
        Diagnostico limpo = amb.s.diagnostico().executar(amb.suporte, false, null);
        Item ok = limpo.itens().stream().filter(i -> i.area().equals("Logs técnicos") && i.titulo().equals("erros"))
                .findFirst().orElseThrow();
        assertEquals(Gravidade.OK, ok.gravidade());

        new RegistroTecnicoEmArquivo(pasta, () -> AGORA.minusSeconds(3600))
                .erro("copia_externa.falhou", RegistroTecnico.dados("materia", "m1"), new RuntimeException("x"));
        Diagnostico d = amb.s.diagnostico().executar(amb.suporte, false, null);
        Item erros = d.itens().stream().filter(i -> i.area().equals("Logs técnicos") && i.titulo().equals("erros"))
                .findFirst().orElseThrow();
        assertEquals(Gravidade.AVISO, erros.gravidade());
        assertTrue(erros.detalhe().startsWith("1 erro(s) e 0 aviso(s) nos últimos 7 dias; o último: "), erros.detalhe());
        assertTrue(erros.detalhe().endsWith("copia_externa.falhou materia=m1"), erros.detalhe());
    }
}

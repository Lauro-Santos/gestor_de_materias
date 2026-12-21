package gestormaterias.infraestrutura.logs;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.portas.RegistroTecnico;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Logs técnicos em arquivo (§13 RNF029, RNF030). */
class RegistroTecnicoEmArquivoTest {
    @TempDir
    Path pasta;

    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-21T20:34:58.123456Z"));

    List<String> linhas(String arquivo) throws IOException {
        return Files.readAllLines(pasta.resolve("logs").resolve(arquivo), StandardCharsets.UTF_8);
    }

    List<String> arquivos() throws IOException {
        try (Stream<Path> s = Files.list(pasta.resolve("logs"))) {
            return s.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    @DisplayName("uma linha por evento, com hora UTC, nível, linha de execução, evento e dados na ordem")
    void formato() throws IOException {
        RegistroTecnicoEmArquivo r = new RegistroTecnicoEmArquivo(pasta, agora::get);
        r.info("backup.concluido", RegistroTecnico.dados("tipo", "completo", "ms", 1520, "base", null,
                "erro", "falta espaço em disco"));
        r.aviso("ocr.falhou", RegistroTecnico.dados("pdf", RegistroTecnico.pdf("ab".repeat(32))));
        String t = Thread.currentThread().getName();
        assertEquals(List.of(
                "2026-12-21T20:34:58.123Z INFO  [" + t + "] backup.concluido tipo=completo ms=1520 base=- "
                        + "erro=\"falta espaço em disco\"",
                "2026-12-21T20:34:58.123Z AVISO [" + t + "] ocr.falhou pdf=abababababab"),
                linhas("tecnico-2026-12-21.log"));
        r.info("Evento Com Espaço", null);
        assertTrue(linhas("tecnico-2026-12-21.log").getLast().endsWith("] evento_invalido"));
    }

    @Test
    @DisplayName("tira das mensagens o que pareça dado pessoal")
    void higienizacao() {
        assertEquals("o autor \"…\" já está cadastrado", Higienizacao.limpar("o autor \"Vereadora Ana Lima\" já está cadastrado"));
        assertEquals("não foi possível ler <caminho>: acesso negado",
                Higienizacao.limpar("não foi possível ler C:\\Users\\fulano\\Documentos\\Declaração.pdf: acesso negado"));
        assertEquals("sem espaço em <caminho>", Higienizacao.limpar("sem espaço em /home/fulano/dados/x.pdf"));
        assertEquals("rede <caminho>", Higienizacao.limpar("rede \\\\servidor\\publico\\pdfs"));
        assertEquals("contato <e-mail>", Higienizacao.limpar("contato fulano.tal@exemplo.com.br"));
        assertEquals("cpf <cpf> e <cpf>; cnpj <cnpj> e <cnpj>",
                Higienizacao.limpar("cpf 123.456.789-09 e 12345678909; cnpj 12.345.678/0001-95 e 12345678000195"));
        assertEquals("protocolo 45/2026 e PL 12/2026 em 21/12/2026",
                Higienizacao.limpar("protocolo 45/2026 e PL 12/2026 em 21/12/2026"), "números e datas ficam");
        assertEquals("duas linhas", Higienizacao.limpar("duas\nlinhas"));
        String longo = Higienizacao.limpar("x".repeat(1000));
        assertEquals(Higienizacao.TAMANHO_MAXIMO + 1, longo.length());
        assertTrue(longo.endsWith("…"));
    }

    @Test
    @DisplayName("erro com a pilha e as causas, mensagens higienizadas")
    void pilha() throws IOException {
        RegistroTecnicoEmArquivo r = new RegistroTecnicoEmArquivo(pasta, agora::get);
        IllegalStateException e = new IllegalStateException("falhou ao gravar /home/fulano/a.pdf",
                new IOException("disco cheio"));
        e.addSuppressed(new RuntimeException("ementa \"Denomina Rua X\""));
        r.erro("backup.falhou", RegistroTecnico.dados("tipo", "completo"), e);
        List<String> l = linhas("tecnico-2026-12-21.log");
        assertTrue(l.get(0).endsWith("backup.falhou tipo=completo"));
        assertEquals("    java.lang.IllegalStateException: falhou ao gravar <caminho>", l.get(1));
        assertTrue(l.get(2).startsWith("        at gestormaterias.infraestrutura.logs.RegistroTecnicoEmArquivoTest.pilha("));
        assertTrue(l.contains("    suprimida: java.lang.RuntimeException: ementa \"…\""));
        assertTrue(l.contains("    causa: java.io.IOException: disco cheio"));
        String tudo = String.join("\n", l);
        assertFalse(tudo.contains("fulano") || tudo.contains("Denomina"));
        assertTrue(l.stream().filter(x -> x.startsWith("        at ")).count() <= 2 * RegistroTecnicoEmArquivo.QUADROS_DA_PILHA);
    }

    @Test
    @DisplayName("um arquivo por dia; passando do tamanho, continua em outra parte")
    void rotacao() throws IOException {
        RegistroTecnicoEmArquivo r = new RegistroTecnicoEmArquivo(pasta, agora::get, 300, Long.MAX_VALUE);
        for (int i = 0; i < 6; i++) {
            r.info("evento.teste", RegistroTecnico.dados("i", i, "texto", "x".repeat(60)));
        }
        agora.set(Instant.parse("2026-12-22T00:00:01Z"));
        r.info("evento.teste", null);
        List<String> a = arquivos();
        assertTrue(a.containsAll(List.of("tecnico-2026-12-21.log", "tecnico-2026-12-21.2.log",
                "tecnico-2026-12-22.log")), a.toString());
        for (String nome : a) {
            assertTrue(Files.size(pasta.resolve("logs").resolve(nome)) <= 300, nome);
        }
        // reabrir continua na última parte do dia
        agora.set(Instant.parse("2026-12-21T23:00:00Z"));
        long primeira = Files.size(pasta.resolve("logs").resolve("tecnico-2026-12-21.log"));
        new RegistroTecnicoEmArquivo(pasta, agora::get, 300, Long.MAX_VALUE).info("evento.teste", null);
        assertEquals(primeira, Files.size(pasta.resolve("logs").resolve("tecnico-2026-12-21.log")),
                "continua da última parte, sem voltar à primeira");
    }

    @Test
    @DisplayName("retenção de 90 dias e limite do total; só apaga arquivos de log")
    void retencao() throws IOException {
        Path logs = Files.createDirectories(pasta.resolve("logs"));
        Files.writeString(logs.resolve("tecnico-2026-09-21.log"), "antigo demais\n");
        Files.writeString(logs.resolve("tecnico-2026-09-22.log"), "x".repeat(400));
        Files.writeString(logs.resolve("tecnico-2026-12-01.log"), "x".repeat(400));
        Files.writeString(logs.resolve("tecnico-2026-01-01.txt"), "outro arquivo\n");
        Files.writeString(logs.resolve("anotacoes.log"), "do suporte\n");
        new RegistroTecnicoEmArquivo(pasta, agora::get, 10_000, 500).info("aplicativo.aberto", null);
        assertEquals(List.of("anotacoes.log", "tecnico-2026-01-01.txt", "tecnico-2026-12-01.log",
                "tecnico-2026-12-21.log"), arquivos());
    }

    @Test
    @DisplayName("falha ao gravar não lança exceção; o evento se perde e é contado")
    void semExcecao() throws IOException {
        Files.writeString(pasta.resolve("logs"), "um arquivo no lugar da pasta");
        RegistroTecnicoEmArquivo r = new RegistroTecnicoEmArquivo(pasta, agora::get);
        assertDoesNotThrow(() -> r.erro("erro.inesperado", null, new RuntimeException("x")));
        assertEquals(1, r.falhas());
        RegistroTecnicoEmArquivo semRelogio = new RegistroTecnicoEmArquivo(pasta, () -> {
            throw new IllegalStateException("relógio");
        });
        assertDoesNotThrow(() -> semRelogio.info("x", null));
    }

    @Test
    @DisplayName("resumo: erros e avisos desde a data pedida, com a linha do último erro")
    void resumo() {
        RegistroTecnicoEmArquivo r = new RegistroTecnicoEmArquivo(pasta, agora::get);
        agora.set(Instant.parse("2026-12-10T10:00:00Z"));
        r.erro("antigo", null, new RuntimeException("x"));
        agora.set(Instant.parse("2026-12-20T10:00:00Z"));
        r.erro("copia_externa.falhou", RegistroTecnico.dados("materia", "m1"), new RuntimeException("x"));
        r.aviso("ocr.falhou", null);
        r.info("protocolo.concluido", null);
        RegistroTecnico.Resumo s = r.resumo(Instant.parse("2026-12-14T00:00:00Z")).orElseThrow();
        assertEquals(1, s.erros());
        assertEquals(1, s.avisos());
        assertTrue(s.ultimoErro().orElseThrow().endsWith("copia_externa.falhou materia=m1"));
        assertEquals(pasta.resolve("logs"), s.pasta());
        assertEquals(2, r.resumo(Instant.parse("2026-12-01T00:00:00Z")).orElseThrow().erros());
    }
}

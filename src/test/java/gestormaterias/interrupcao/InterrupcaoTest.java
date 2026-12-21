package gestormaterias.interrupcao;

import static gestormaterias.interrupcao.ProcessoInterrompido.ADMIN;
import static gestormaterias.interrupcao.ProcessoInterrompido.SENHA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import gestormaterias.Sistema;
import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.identidade.NovaConta;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import gestormaterias.interrupcao.ProcessoInterrompido.Operacao;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Interrupção em cada etapa (AC13, §5 "Protocolo transacional recuperável"; AC12 para a correção).
 *
 * <p>Para cada operação, o teste roda a operação num processo à parte e o derruba no 1º ponto,
 * depois no 2º, e assim por diante, até a operação terminar sem queda. Cada rodada começa de uma
 * pasta de dados nova. Depois de cada queda, abre o {@link Sistema} (que faz a recuperação de
 * abertura) e confere:
 * <ul>
 *   <li>o banco íntegro, nenhuma reserva de número pendente, todo PDF registrado no banco
 *       presente no disco com o mesmo SHA-256 e nenhuma cópia temporária sobrando;
 *   <li>a operação ou valeu por inteiro ou não aconteceu, sem meio-termo;
 *   <li>a cópia externa sem pendência nem conflito, com os arquivos da situação do banco;
 *   <li>repetindo a operação que não aconteceu, o resultado é igual ao de uma operação sem
 *       queda: mesmos números, sem número pulado nem repetido, um só registro na auditoria.
 * </ul>
 */
class InterrupcaoTest {
    @TempDir
    Path tmp;

    @ParameterizedTest(name = "{0}")
    @EnumSource(Operacao.class)
    @DisplayName("queda em cada etapa: recupera sem perda, duplicidade nem número pulado")
    void quedaEmCadaEtapa(Operacao op) throws Exception {
        List<String> falhas = new ArrayList<>();
        List<String> pontos = new ArrayList<>();
        for (int n = 1; n <= 200; n++) {
            Path raiz = Files.createDirectory(tmp.resolve(op + "-" + n));
            Preparo p = preparar(raiz, op);
            Saida saida = rodar(p, op, n);
            String onde = "ponto " + n + " (" + saida.ponto() + ")";
            try {
                conferir(p, op, saida.concluida());
            } catch (AssertionError | RuntimeException e) {
                falhas.add(onde + ": " + e);
            }
            if (saida.concluida()) {
                assertTrue(n > 1, "a operação deveria passar por algum ponto");
                System.out.println(op + ": " + (n - 1) + " pontos de queda conferidos: " + String.join(" | ", pontos));
                if (!falhas.isEmpty()) {
                    fail(String.join("\n", falhas));
                }
                return;
            }
            pontos.add(saida.ponto());
        }
        fail("a operação não terminou em 200 pontos");
    }

    @Test
    @DisplayName("queda no meio da cópia externa: a sobra oculta é apagada na reabertura, arquivos da pessoa não")
    void quedaNoMeioDaCopiaExterna() throws Exception {
        Preparo p = preparar(Files.createDirectory(tmp.resolve("meio-da-copia")), Operacao.PROTOCOLO);
        Saida saida = rodar(p, Operacao.PROTOCOLO, "antes de ArquivosExternos.gravar");
        assertFalse(saida.concluida());
        // O que a queda deixaria dentro de gravar: a pasta criada e o temporário pela metade.
        Path pasta = Files.createDirectories(p.externa().resolve(p.exercicio() + "/Projeto de Lei"));
        Path sobra = pasta.resolve(".~" + java.util.UUID.randomUUID() + ".tmp");
        Files.write(sobra, java.util.Arrays.copyOf(Files.readAllBytes(p.pdf()), 100));
        Path daPessoa = Files.writeString(pasta.resolve(".~anotacoes.tmp"), "arquivo de outra pessoa");
        try (Sistema sis = Sistema.abrir(p.dados())) {
            assertEquals(List.of(), sis.copiasNaAbertura().comProblema());
            assertEquals(1, sis.copiasNaAbertura().emDia());
        }
        assertFalse(Files.exists(sobra), "a sobra da gravação interrompida devia ser apagada");
        assertEquals("arquivo de outra pessoa", Files.readString(daPessoa));
        Files.delete(daPessoa);
        try (Sistema sis = Sistema.abrir(p.dados())) {
            Servicos s = sis.servicos();
            assertEquals(esperado(Operacao.PROTOCOLO, p), situacao(s, s.identidade().entrar(ADMIN, SENHA), p));
        }
    }

    // ------------------------------------------------------------------ preparação

    record Preparo(Path dados, Path externa, Path pdf, int exercicio) {}

    /** Pasta de dados nova, com a situação de antes da operação (sem pontos de interrupção). */
    private static Preparo preparar(Path raiz, Operacao op) {
        Path dados = raiz.resolve("dados");
        Path externa = raiz.resolve("Protocolos");
        Path pdf = Pdfs.criar(raiz.resolve("Praca Central.pdf"), 2, "Iluminacao da Praca Central");
        try {
            Files.createDirectories(externa);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        Servicos s = ProcessoInterrompido.servicos(dados, null);
        s.identidade().configurarPrimeiroAcesso(new NovaConta("suporte", "Suporte Técnico", SENHA),
                new NovaConta(ADMIN, "Administradora", SENHA));
        Sessao adm = s.identidade().entrar(ADMIN, SENHA);
        int exercicio = s.materias().exercicioAtual();
        s.materias().confirmarExercicio(adm, exercicio);
        s.instituicao().alterar(adm, new gestormaterias.dominio.instituicao.DadosInstitucionais(
                "Câmara Municipal de Teste", null, null, null, null, null, java.util.Set.of()));
        String pl = s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        s.tipos().cadastrar(adm, "Requerimento", "REQ", null);
        String ana = s.autores().cadastrar(adm, exercicio, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        s.copiaExterna().configurarPasta(adm, externa);
        if (op != Operacao.IMPORTACAO) {
            Rascunho r = s.rascunhos().importar(adm, pdf).rascunho();
            s.rascunhos().salvar(adm, r.id(), pl, "Dispõe sobre a iluminação da Praça Central", List.of(ana));
            if (op != Operacao.PROTOCOLO) {
                s.materias().protocolar(adm, r.id());
            }
        }
        return new Preparo(dados, externa, pdf, exercicio);
    }

    // ------------------------------------------------------------------ processo à parte

    record Saida(boolean concluida, String ponto) {}

    private static Saida rodar(Preparo p, Operacao op, int n) throws Exception {
        return rodar(p, op, String.valueOf(n));
    }

    private static Saida rodar(Preparo p, Operacao op, String alvo) throws Exception {
        List<String> cmd = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--enable-native-access=ALL-UNNAMED",
                "-cp", System.getProperty("java.class.path"),
                ProcessoInterrompido.class.getName(),
                p.dados().toString(), op.name(), alvo, p.pdf().toString()));
        Process proc = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String saida = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!proc.waitFor(120, TimeUnit.SECONDS)) {
            proc.destroyForcibly();
            fail("o processo não terminou: " + saida);
        }
        String ultima = saida.lines().filter(l -> l.startsWith("PARADA\t") || l.startsWith("CONCLUIDA\t"))
                .reduce((a, b) -> b).orElse("");
        String[] partes = ultima.split("\t", 3);
        if (proc.exitValue() == PontosDeInterrupcao.SAIDA_INTERROMPIDA && partes[0].equals("PARADA")) {
            return new Saida(false, partes[2]);
        }
        if (proc.exitValue() == 0 && partes[0].equals("CONCLUIDA")) {
            return new Saida(true, "sem queda");
        }
        fail("o processo falhou (saída " + proc.exitValue() + "):\n" + saida);
        return null;
    }

    // ------------------------------------------------------------------ conferência

    private static void conferir(Preparo p, Operacao op, boolean concluidaPeloProcesso) throws Exception {
        try (Sistema sis = Sistema.abrir(p.dados())) { // recuperação de abertura
            assertEquals(List.of(), sis.copiasNaAbertura().comProblema(), "cópias externas com problema");
            Servicos s = sis.servicos();
            Sessao adm = s.identidade().entrar(ADMIN, SENHA);
            boolean feita = feita(s, adm, op, p);
            if (concluidaPeloProcesso) {
                assertTrue(feita, "o processo terminou, mas a operação não ficou gravada");
            }
            conferirArquivos(p);
            if (!feita) { // não aconteceu: repete, como a pessoa faria depois de reabrir
                ProcessoInterrompido.executar(s, adm, op, p.pdf(), new PontosDeInterrupcao(0));
                assertTrue(feita(s, adm, op, p), "a operação repetida não ficou gravada");
            }
            assertEquals(esperado(op, p), situacao(s, adm, p));
        }
        conferirArquivos(p);
        conferirBanco(p, op);
    }

    /** Se a operação já está gravada, confere que está inteira; se não, que nada dela ficou. */
    private static boolean feita(Servicos s, Sessao adm, Operacao op, Preparo p) {
        List<Materia> materias = s.materias().listar(adm, p.exercicio());
        List<Rascunho> abertos = s.rascunhos().abertos(adm);
        return switch (op) {
            case IMPORTACAO -> {
                assertTrue(abertos.size() <= 1, "mais de um rascunho");
                yield abertos.size() == 1;
            }
            case PROTOCOLO -> {
                assertTrue(materias.size() <= 1, "mais de uma matéria");
                assertEquals(materias.isEmpty() ? 1 : 0, abertos.size(), "rascunho em situação errada");
                yield materias.size() == 1;
            }
            case CORRECAO -> {
                Materia m = materias.getFirst();
                yield m.versoes().size() == 2;
            }
            case CANCELAMENTO -> materias.getFirst().estado() == EstadoMateria.CANCELADA;
        };
    }

    /** Situação do banco e da pasta externa, igual para toda rodada da mesma operação. */
    private static List<String> situacao(Servicos s, Sessao adm, Preparo p) throws Exception {
        List<String> r = new ArrayList<>();
        for (Rascunho ra : s.rascunhos().abertos(adm)) {
            r.add("rascunho aberto: " + ra.nomeArquivo());
        }
        for (Materia m : s.materias().listar(adm, p.exercicio())) {
            VersaoDaMateria v = m.vigente();
            r.add(v.identificacao() + ", protocolo geral " + v.protocoloGeral() + ", versão " + v.versao() + ", "
                    + m.estado());
            if (m.estado() == EstadoMateria.PROTOCOLADA) {
                String esperado = v.documentoProtocolado();
                for (Path arq : arquivosExternos(p)) {
                    assertEquals(esperado, sha256(p.externa().resolve(arq)), "cópia externa diferente do PDF interno");
                }
            }
        }
        for (Path arq : arquivosExternos(p)) {
            r.add("cópia externa: " + arq.toString().replace('\\', '/'));
        }
        return r;
    }

    private static List<String> esperado(Operacao op, Preparo p) {
        int ex = p.exercicio();
        String pl = "PL 001/" + ex + ", protocolo geral 001/" + ex;
        String copiaPl = "cópia externa: " + ex + "/Projeto de Lei/PL 001-" + ex + ".pdf";
        return switch (op) {
            case IMPORTACAO -> List.of("rascunho aberto: Praca Central.pdf");
            case PROTOCOLO -> List.of(pl + ", versão 1, PROTOCOLADA", copiaPl);
            case CORRECAO -> List.of("REQ 001/" + ex + ", protocolo geral 001/" + ex + ", versão 2, PROTOCOLADA",
                    "cópia externa: " + ex + "/Requerimento/REQ 001-" + ex + ".pdf");
            case CANCELAMENTO -> List.of(pl + ", versão 1, CANCELADA");
        };
    }

    /** Arquivos da pasta externa; cópia temporária sobrando é erro. */
    private static List<Path> arquivosExternos(Preparo p) throws IOException {
        try (Stream<Path> st = Files.walk(p.externa())) {
            List<Path> todos = st.filter(Files::isRegularFile).map(p.externa()::relativize).sorted().toList();
            for (Path a : todos) {
                assertTrue(a.getFileName().toString().endsWith(".pdf"), "sobrou na pasta externa: " + a);
            }
            return todos;
        }
    }

    /** Nenhuma cópia temporária de PDF sobrando; todo PDF registrado no banco está no disco, intacto. */
    private static void conferirArquivos(Preparo p) throws Exception {
        Path docs = p.dados().resolve(Sistema.PASTA_DE_DOCUMENTOS);
        try (Stream<Path> st = Files.list(docs.resolve("tmp"))) {
            assertEquals(List.of(), st.toList(), "cópias temporárias sobrando");
        }
        BancoSqlite.Inspecao insp = BancoSqlite.inspecionar(p.dados().resolve(Sistema.ARQUIVO_DO_BANCO));
        for (String hash : insp.documentos().keySet()) {
            Path arq = docs.resolve(hash.substring(0, 2)).resolve(hash + ".pdf");
            assertTrue(Files.exists(arq), "PDF registrado sem arquivo: " + hash);
            assertEquals(hash, sha256(arq), "PDF registrado com conteúdo diferente");
        }
    }

    /** Banco íntegro (inspecionado acima), sem reserva pendente e com um só registro da operação na auditoria. */
    private static void conferirBanco(Preparo p, Operacao op) throws Exception {
        String acao = switch (op) {
            case IMPORTACAO -> "RASCUNHO_CRIADO";
            case PROTOCOLO -> "MATERIA_PROTOCOLADA";
            case CORRECAO -> "MATERIA_CORRIGIDA";
            case CANCELAMENTO -> "MATERIA_CANCELADA";
        };
        Map<String, Long> contagem = new TreeMap<>();
        try (Connection c = DriverManager.getConnection(
                "jdbc:sqlite:" + p.dados().resolve(Sistema.ARQUIVO_DO_BANCO).toAbsolutePath());
                Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT count(*) FROM numeracoes WHERE estado = 'RESERVADA'")) {
                rs.next();
                assertEquals(0, rs.getInt(1), "reserva de número pendente");
            }
            try (ResultSet rs = st.executeQuery("SELECT acao, count(*) FROM auditoria GROUP BY acao")) {
                while (rs.next()) {
                    contagem.put(rs.getString(1), rs.getLong(2));
                }
            }
        }
        assertEquals(1L, contagem.getOrDefault(acao, 0L), "registros de " + acao + " na auditoria: " + contagem);
    }

    private static String sha256(Path arq) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(arq)));
    }
}

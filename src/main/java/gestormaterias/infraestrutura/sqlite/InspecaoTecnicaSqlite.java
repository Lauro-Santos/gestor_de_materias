package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.InspecaoTecnica;
import gestormaterias.dominio.ErroDeDominio;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/** Inspeção do banco SQLite, da guarda de PDFs e do computador para o diagnóstico do suporte. */
public final class InspecaoTecnicaSqlite implements InspecaoTecnica {
    /** Índices de pesquisa conferidos (FTS5). */
    static final List<String> INDICES = List.of("pesquisa_materias", "pesquisa_textos", "pesquisa_leis");
    private static final int MAXIMO_DE_MENSAGENS = 50;
    private static final Pattern NOME_DE_PDF = Pattern.compile("[0-9a-f]{64}\\.pdf");
    private static final Pattern PASTA_DE_PDF = Pattern.compile("[0-9a-f]{2}");
    public static final String PASTA_DE_DIAGNOSTICOS = "diagnosticos";

    private final BancoSqlite banco;
    private final Path arquivoDoBanco;
    private final Path pastaDeDados;
    private final Path pastaDeDocumentos;
    private final ArmazemDeDocumentos armazem;

    public InspecaoTecnicaSqlite(BancoSqlite banco, Path arquivoDoBanco, Path pastaDeDocumentos,
            ArmazemDeDocumentos armazem) {
        this.banco = banco;
        this.arquivoDoBanco = arquivoDoBanco.toAbsolutePath().normalize();
        this.pastaDeDados = this.arquivoDoBanco.getParent();
        this.pastaDeDocumentos = pastaDeDocumentos.toAbsolutePath().normalize();
        this.armazem = armazem;
    }

    @Override
    public Ambiente ambiente() {
        long livre = -1;
        long total = -1;
        try {
            FileStore fs = Files.getFileStore(pastaDeDados);
            livre = fs.getUsableSpace();
            total = fs.getTotalSpace();
        } catch (IOException e) {
            // fica -1: o diagnóstico informa que não foi possível saber
        }
        String versao = InspecaoTecnicaSqlite.class.getPackage().getImplementationVersion();
        String sqlite;
        try (Connection c = banco.conectarLeitura(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT sqlite_version()")) {
            sqlite = rs.next() ? rs.getString(1) : "?";
        } catch (SQLException e) {
            sqlite = "não foi possível ler: " + e.getMessage();
        }
        return new Ambiente(versao == null ? "em desenvolvimento" : versao,
                System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")",
                System.getProperty("os.name") + " " + System.getProperty("os.version") + " "
                        + System.getProperty("os.arch"),
                pastaDeDados, livre, total, tamanho(arquivoDoBanco),
                tamanho(arquivoDoBanco.resolveSibling(arquivoDoBanco.getFileName() + "-wal")), banco.versaoDoEsquema(),
                sqlite);
    }

    private static long tamanho(Path p) {
        try {
            return Files.exists(p) ? Files.size(p) : 0;
        } catch (IOException e) {
            return -1;
        }
    }

    @Override
    public List<String> integridadeDoBanco(boolean completa) {
        List<String> problemas = new ArrayList<>();
        try (Connection c = banco.conectarLeitura(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery(completa ? "PRAGMA integrity_check" : "PRAGMA quick_check")) {
            while (rs.next() && problemas.size() < MAXIMO_DE_MENSAGENS) {
                String r = rs.getString(1);
                if (!"ok".equals(r)) {
                    problemas.add(r);
                }
            }
        } catch (SQLException e) {
            problemas.add("não foi possível conferir: " + e.getMessage());
        }
        return problemas;
    }

    @Override
    public List<String> chavesEstrangeiras() {
        List<String> problemas = new ArrayList<>();
        try (Connection c = banco.conectarLeitura(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("PRAGMA foreign_key_check")) {
            while (rs.next() && problemas.size() < MAXIMO_DE_MENSAGENS) {
                problemas.add("tabela " + rs.getString(1) + ", registro " + rs.getLong(2) + " aponta para "
                        + rs.getString(3) + " inexistente");
            }
        } catch (SQLException e) {
            problemas.add("não foi possível conferir: " + e.getMessage());
        }
        return problemas;
    }

    @Override
    public List<String> indicesDePesquisa() {
        List<String> problemas = new ArrayList<>();
        // O comando 'integrity-check' do FTS5 só lê, mas tem a forma de um INSERT: precisa da
        // conexão de escrita. Corre numa transação desfeita no fim, por garantia.
        try (Connection c = banco.conectar()) {
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                for (String indice : INDICES) {
                    try {
                        st.execute("INSERT INTO " + indice + "(" + indice + ") VALUES ('integrity-check')");
                    } catch (SQLException e) {
                        problemas.add(indice + ": " + e.getMessage());
                    }
                }
            } finally {
                c.rollback();
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            problemas.add("não foi possível conferir os índices: " + e.getMessage());
        }
        return problemas;
    }

    @Override
    public Contagens contagens() {
        try (Connection c = banco.conectarLeitura(); Statement st = c.createStatement()) {
            return new Contagens(
                    contar(st, "SELECT count(*) FROM materias WHERE estado = 'PROTOCOLADA'"),
                    contar(st, "SELECT count(*) FROM materias WHERE estado = 'CANCELADA'"),
                    contar(st, "SELECT count(*) FROM rascunhos WHERE estado = 'ABERTO'"),
                    contar(st, "SELECT count(*) FROM leis"),
                    contar(st, "SELECT count(*) FROM documentos"),
                    contar(st, "SELECT count(*) FROM numeracoes WHERE estado = 'RESERVADA'"),
                    contar(st, "SELECT count(*) FROM usuarios WHERE ativo = 1"),
                    contar(st, "SELECT count(*) FROM auditoria"));
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao contar os registros", e);
        }
    }

    private static long contar(Statement st, String sql) throws SQLException {
        try (ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    @Override
    public Guarda conferirGuarda(boolean completa, IntConsumer progresso) {
        Map<String, Long> registrados = new HashMap<>();
        try (Connection c = banco.conectarLeitura(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT hash, tamanho FROM documentos")) {
            while (rs.next()) {
                registrados.put(rs.getString(1), rs.getLong(2));
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha ao ler os documentos registrados", e);
        }
        List<String> ausentes = new ArrayList<>();
        List<String> alterados = new ArrayList<>();
        long bytes = 0;
        int feitos = 0;
        for (Map.Entry<String, Long> e : registrados.entrySet()) {
            Path arquivo = armazem.caminho(e.getKey());
            long t = tamanho(arquivo);
            if (!Files.isRegularFile(arquivo)) {
                ausentes.add(e.getKey());
            } else if (t != e.getValue()) {
                alterados.add(e.getKey());
                bytes += Math.max(0, t);
            } else {
                bytes += t;
                if (completa) {
                    try {
                        armazem.conferir(e.getKey());
                    } catch (IllegalStateException ex) {
                        alterados.add(e.getKey());
                    }
                }
            }
            feitos++;
            if (progresso != null && (feitos % 50 == 0 || feitos == registrados.size())) {
                progresso.accept(feitos);
            }
        }
        int semRegistro = 0;
        int temporarios = 0;
        try (DirectoryStream<Path> pastas = Files.newDirectoryStream(pastaDeDocumentos)) {
            for (Path pasta : pastas) {
                String nome = pasta.getFileName().toString();
                if (nome.equals("tmp") && Files.isDirectory(pasta)) {
                    temporarios = contarArquivos(pasta, "*.parcial");
                } else if (PASTA_DE_PDF.matcher(nome).matches() && Files.isDirectory(pasta)) {
                    try (DirectoryStream<Path> pdfs = Files.newDirectoryStream(pasta)) {
                        for (Path p : pdfs) {
                            String n = p.getFileName().toString();
                            if (NOME_DE_PDF.matcher(n).matches() && !registrados.containsKey(n.substring(0, 64))) {
                                semRegistro++;
                            }
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível ler a pasta de documentos: " + e.getMessage());
        }
        java.util.Collections.sort(ausentes);
        java.util.Collections.sort(alterados);
        return new Guarda(registrados.size(), ausentes, alterados, semRegistro, temporarios, bytes);
    }

    private static int contarArquivos(Path pasta, String glob) throws IOException {
        int n = 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(pasta, glob)) {
            for (Path ignorado : ds) {
                n++;
            }
        }
        return n;
    }

    @Override
    public Path gravarRelatorio(String nome, String conteudo) {
        Path pasta = pastaDeDados.resolve(PASTA_DE_DIAGNOSTICOS);
        try {
            Files.createDirectories(pasta);
            Path destino = pasta.resolve(nome + ".txt");
            for (int n = 2; Files.exists(destino); n++) {
                destino = pasta.resolve(nome + " (" + n + ").txt");
            }
            Files.writeString(destino, conteudo, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            return destino;
        } catch (IOException e) {
            throw new ErroDeDominio("não foi possível gravar o relatório do diagnóstico: " + e.getMessage());
        }
    }
}

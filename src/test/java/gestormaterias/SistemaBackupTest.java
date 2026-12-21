package gestormaterias;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.NovaConta;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import gestormaterias.dominio.backup.TipoDeBackup;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/**
 * Restauração de verdade (§10, AC16): o aplicativo é fechado e reaberto, o banco é trocado na
 * abertura e banco e PDFs voltam ao mesmo ponto, com os hashes conferidos.
 */
class SistemaBackupTest {
    static final String SENHA = "senha-do-teste-9";
    static final String SENHA_DO_BACKUP = "frase longa do backup fictício";

    @TempDir
    Path pasta;

    Sessao primeiroAcesso(Servicos s) {
        s.identidade().configurarPrimeiroAcesso(new NovaConta("suporte", "Suporte", SENHA),
                new NovaConta("admin", "Administradora", SENHA));
        Sessao adm = s.identidade().entrar("admin", SENHA);
        s.materias().confirmarExercicio(adm, s.materias().exercicioAtual()); // primeiro protocolo do ano (§2)
        s.instituicao().alterar(adm, new gestormaterias.dominio.instituicao.DadosInstitucionais(
                "Câmara Municipal de Teste", null, null, null, null, null, java.util.Set.of()));
        return adm;
    }

    Materia protocolar(Servicos s, Sessao adm, String tipo, String autor, String nome, String ementa) {
        Rascunho r = s.rascunhos().importar(adm, Pdfs.criar(pasta.resolve(nome), 1, ementa)).rascunho();
        s.rascunhos().salvar(adm, r.id(), tipo, ementa, List.of(autor));
        return s.materias().protocolar(adm, r.id());
    }

    @Test
    void restauraBancoEPdfsNoMesmoPontoEGuardaCopiaPreventiva() throws IOException {
        Path dados = pasta.resolve("dados");
        Path destino = Files.createDirectories(pasta.resolve("pendrive"));
        ManifestoDeBackup m;
        Materia antes;
        String hashPerdido;
        try (Sistema sis = Sistema.abrir(dados)) {
            Servicos s = sis.servicos();
            Sessao adm = primeiroAcesso(s);
            String pl = s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
            int ano = s.materias().exercicioAtual();
            String autor = s.autores().cadastrar(adm, ano, "Vereadora Fictícia", NaturezaAutor.PESSOA).id();
            antes = protocolar(s, adm, pl, autor, "Antes.pdf", "Projeto anterior ao backup");
            hashPerdido = antes.vigente().documentoProtocolado();
            s.backup().configurarPasta(adm, destino);
            s.backup().definirSenhaDoBackup(adm, SENHA, SENHA_DO_BACKUP, SENHA_DO_BACKUP);
            m = s.backup().executarAgora(adm, TipoDeBackup.COMPLETO).manifesto();

            Materia depois = protocolar(s, adm, pl, autor, "Depois.pdf", "Projeto posterior ao backup");
            assertEquals(2, s.materias().listar(adm, ano).size());
            assertFalse(depois.id().equals(antes.id()));

            // Um PDF da guarda some (disco com defeito, exclusão acidental).
            Path perdido = dados.resolve("documentos").resolve(hashPerdido.substring(0, 2)).resolve(hashPerdido + ".pdf");
            perdido.toFile().setWritable(true); // a guarda é somente leitura; no Windows isso impede apagar
            Files.delete(perdido);

            var p = s.backup().prepararRestauracao(adm, SENHA, null, m.id());
            assertEquals(1, p.pdfsRecuperados());
            assertTrue(Files.exists(perdido), "o PDF volta à guarda já na preparação");
            assertTrue(s.backup().restauracaoAgendada());
            assertEquals(2, s.materias().listar(adm, ano).size(), "nada muda até reabrir");
        }

        try (Sistema sis = Sistema.abrir(dados)) {
            Map<String, String> info = sis.restauracaoNaAbertura().orElseThrow();
            assertEquals(m.id(), info.get("backup_id"));
            assertEquals("admin", info.get("solicitado_por"));
            Path preventiva = Path.of(info.get("copia_preventiva"));
            assertTrue(Files.exists(preventiva.resolve(Sistema.ARQUIVO_DO_BANCO)), "cópia preventiva do banco anterior");
            assertTrue(BancoSqlite.inspecionar(preventiva.resolve(Sistema.ARQUIVO_DO_BANCO)).documentos().size()
                    > m.documentos().size(), "o banco anterior, com os PDFs da matéria posterior, ficou guardado");

            Servicos s = sis.servicos();
            Sessao adm = s.identidade().entrar("admin", SENHA);
            List<Materia> lista = s.materias().listar(adm, s.materias().exercicioAtual());
            assertEquals(List.of(antes.id()), lista.stream().map(Materia::id).toList(), "o banco voltou ao ponto do backup");
            assertEquals(m.documentos().size(), BancoSqlite.inspecionar(dados.resolve(Sistema.ARQUIVO_DO_BANCO)).documentos().size());
            for (ManifestoDeBackup.DocumentoNoBackup d : m.documentos()) {
                s.rascunhos().caminhoDoPdf(adm, d.hash()); // existe e confere
            }
            assertTrue(s.auditoria().listar(adm, FiltroDeAuditoria.recentes(20)).stream()
                    .anyMatch(e -> e.acao() == AcaoAuditada.BACKUP_RESTAURADO));
            assertFalse(s.backup().restauracaoAgendada());
        }
        try (Sistema sis = Sistema.abrir(dados)) {
            assertTrue(sis.restauracaoNaAbertura().isEmpty(), "aplicada uma vez só");
        }
    }

    @Test
    void restauraNumaInstalacaoNovaSemUsuarios() throws IOException {
        Path destino = Files.createDirectories(pasta.resolve("hd-externo"));
        String id;
        try (Sistema sis = Sistema.abrir(pasta.resolve("computador-antigo"))) {
            Servicos s = sis.servicos();
            Sessao adm = primeiroAcesso(s);
            s.tipos().cadastrar(adm, "Requerimento", "REQ", null);
            s.backup().configurarPasta(adm, destino);
            s.backup().definirSenhaDoBackup(adm, SENHA, SENHA_DO_BACKUP, SENHA_DO_BACKUP);
            id = s.backup().executarAgora(adm, TipoDeBackup.COMPLETO).manifesto().id();
        }
        Path novo = pasta.resolve("computador-novo");
        try (Sistema sis = Sistema.abrir(novo)) {
            Servicos s = sis.servicos();
            assertTrue(s.identidade().precisaConfiguracaoInicial());
            var trancada = s.backup().listarParaInstalacaoNova(destino);
            assertTrue(trancada.backups().isEmpty(), "sem a senha, o computador novo não lê o backup");
            assertEquals(1, trancada.trancados().size());
            assertThrows(ErroDeDominio.class, () -> s.backup().desbloquearEmInstalacaoNova(destino, "senha errada qualquer"));
            assertEquals(1, s.backup().desbloquearEmInstalacaoNova(destino, SENHA_DO_BACKUP));
            var lista = s.backup().listarParaInstalacaoNova(destino);
            assertEquals(List.of(id), lista.manifestos().stream().map(ManifestoDeBackup::id).toList());
            assertTrue(lista.backups().getFirst().cifrado());
            s.backup().prepararRestauracaoEmInstalacaoNova(destino, id);
        }
        try (Sistema sis = Sistema.abrir(novo)) {
            Servicos s = sis.servicos();
            assertFalse(s.identidade().precisaConfiguracaoInicial());
            Sessao adm = s.identidade().entrar("admin", SENHA);
            assertEquals(java.util.Optional.of("REQ"), s.tipos().listar(adm, false).getFirst().sigla());
            assertTrue(sis.restauracaoNaAbertura().isPresent());
            assertTrue(s.backup().situacao(adm).alertas().stream().anyMatch(a -> a.startsWith("a senha do backup não foi definida")),
                    "a chave fica no computador antigo: o novo pede a senha de novo");
            assertTrue(s.backup().situacao(adm).alertas().stream().noneMatch(a -> a.contains("outra senha")),
                    "a chave aberta com a senha ficou guardada: o backup continua legível depois de reabrir");
            assertEquals(1, s.backup().listar(adm, destino).backups().size());
            assertTrue(s.backup().executarSeDevido().falha().isPresent());
        }
    }

    @Test
    void copiaPreventivaAntesDeAtualizarOBanco() throws IOException {
        Path dados = Files.createDirectories(pasta.resolve("dados"));
        Path arquivo = dados.resolve(Sistema.ARQUIVO_DO_BANCO);
        SQLiteDataSource fonte = new SQLiteDataSource();
        fonte.setUrl("jdbc:sqlite:" + arquivo);
        Flyway.configure().dataSource(fonte).locations("classpath:db/migracao").target("11").load().migrate();

        try (Sistema sis = Sistema.abrir(dados)) {
            assertTrue(sis.servicos().identidade().precisaConfiguracaoInicial());
        }
        try (Stream<Path> copias = Files.list(dados.resolve(BancoSqlite.PASTA_ANTES_DA_ATUALIZACAO))) {
            List<Path> l = copias.toList();
            assertEquals(1, l.size());
            assertTrue(l.getFirst().getFileName().toString().startsWith("gestor-materias v11 "));
            assertEquals(11, BancoSqlite.inspecionar(l.getFirst()).versao());
        }
        try (Sistema sis = Sistema.abrir(dados)) {
            assertTrue(sis.restauracaoNaAbertura().isEmpty()); // sem migração pendente, nenhuma cópia nova
        }
        try (Stream<Path> copias = Files.list(dados.resolve(BancoSqlite.PASTA_ANTES_DA_ATUALIZACAO))) {
            assertEquals(1, copias.count());
        }
    }
}

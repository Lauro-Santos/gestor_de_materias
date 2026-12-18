package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.backup.ServicoDeBackup;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.backup.ManifestoDeBackup;
import gestormaterias.dominio.backup.PoliticaDeBackup;
import gestormaterias.dominio.backup.RegistroDeBackup;
import gestormaterias.dominio.backup.TipoDeBackup;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.SenhaIncorreta;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Backup com banco e arquivos reais (§10, AC16). A restauração completa está em {@code SistemaBackupTest}. */
class BackupSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-14T12:00:00Z"));

    @TempDir
    Path pasta;

    Path dados;
    Path destino;
    Ambiente amb;
    Sessao adm;
    ServicoDeBackup backup;

    @BeforeEach
    void preparar() throws IOException {
        dados = pasta.resolve("dados");
        destino = Files.createDirectories(pasta.resolve("pendrive"));
        amb = Ambiente.abrir(dados.resolve("protocolo.db"), agora::get);
        adm = amb.adm;
        backup = amb.s.backup();
        importar("Primeiro.pdf", "primeiro ficticio");
        importar("Segundo.pdf", "segundo ficticio");
    }

    void importar(String nome, String texto) {
        amb.s.rascunhos().importar(adm, Pdfs.criar(pasta.resolve(nome), 1, texto));
    }

    List<CopiasDeSeguranca.BackupEncontrado> naPasta() {
        return backup.listar(adm, null).backups();
    }

    void avancarDias(int dias) {
        agora.set(agora.get().plus(Duration.ofDays(dias)));
    }

    @Test
    void semPastaNadaAconteceEASituacaoAvisa() {
        assertTrue(backup.executarSeDevido().feito().isEmpty());
        assertEquals(List.of("nenhuma pasta de backup configurada: os dados não estão protegidos"),
                backup.situacao(adm).alertas());
        assertThrows(ErroDeDominio.class, () -> backup.executarAgora(adm, TipoDeBackup.COMPLETO));
    }

    @Test
    void pastaPrecisaExistirEFicarForaDosDados() {
        assertThrows(ErroDeDominio.class, () -> backup.configurarPasta(adm, pasta.resolve("nao-existe")));
        assertThrows(ErroDeDominio.class, () -> backup.configurarPasta(adm, dados));
        assertThrows(ErroDeDominio.class, () -> backup.configurarPasta(adm, dados.resolve("documentos")));
        assertTrue(backup.configurarPasta(adm, destino), "no teste, o destino está no mesmo disco: aceito, com aviso");
        assertThrows(ErroDeDominio.class, () -> backup.configurarPasta(adm, destino), "já é a configurada");
        assertTrue(backup.situacao(adm).alertas().stream().anyMatch(a -> a.contains("mesma unidade de disco")));
    }

    @Test
    void somenteGestor() {
        Sessao op = amb.operador("operador1", Permissao.values());
        assertThrows(AcessoNegado.class, () -> backup.configurarPasta(op, destino));
        assertThrows(AcessoNegado.class, () -> backup.executarAgora(op, TipoDeBackup.COMPLETO));
        assertThrows(AcessoNegado.class, () -> backup.situacao(op));
        assertThrows(AcessoNegado.class, () -> backup.prepararRestauracao(op, Ambiente.SENHA, destino, "x"));
        assertThrows(AcessoNegado.class, () -> backup.listarParaInstalacaoNova(destino),
                "restaurar sem conta só numa instalação nova");
    }

    @Test
    void completoDepoisIncrementalSoComOsPdfsNovos() throws IOException {
        backup.configurarPasta(adm, destino);
        ServicoDeBackup.Resultado completo = backup.executarSeDevido().feito().orElseThrow();
        ManifestoDeBackup c = completo.manifesto();
        assertEquals(TipoDeBackup.COMPLETO, c.tipo());
        assertEquals(2, c.contidosAqui().size());
        assertTrue(completo.arquivo().startsWith(destino.resolve(CopiasDeSeguranca.SUBPASTA)));
        assertEquals("2026-12-14 090000 completo.zip", completo.arquivo().getFileName().toString(),
                "nome no horário de Brasília (fuso institucional)");
        assertTrue(backup.executarSeDevido().feito().isEmpty(), "um por dia");

        avancarDias(1);
        importar("Terceiro.pdf", "terceiro ficticio");
        ManifestoDeBackup inc = backup.executarSeDevido().feito().orElseThrow().manifesto();
        assertEquals(TipoDeBackup.INCREMENTAL, inc.tipo());
        assertEquals(c.id(), inc.baseId());
        assertEquals(3, inc.documentos().size());
        assertEquals(1, inc.contidosAqui().size(), "só o PDF novo");

        try (ZipFile zf = new ZipFile(completo.arquivo().toFile())) {
            assertTrue(zf.getEntry("manifesto.txt") != null && zf.getEntry("banco.db") != null);
            assertEquals(4, zf.size());
        }
        assertTrue(backup.verificar(adm).stream().allMatch(ServicoDeBackup.Verificacao::integro));

        List<RegistroDeBackup> h = backup.historico(adm, 10);
        assertEquals(2, h.size());
        assertTrue(h.stream().allMatch(RegistroDeBackup::concluido));
        assertNull(h.getFirst().solicitadoPor(), "automático");
        assertEquals(1, amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(50)).stream()
                .filter(e -> e.acao() == AcaoAuditada.PASTA_DE_BACKUP_CONFIGURADA).count());
        assertEquals(2, amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(50)).stream()
                .filter(e -> e.acao() == AcaoAuditada.BACKUP_REALIZADO).count());

        ServicoDeBackup.Resultado manual = backup.executarAgora(adm, TipoDeBackup.COMPLETO);
        assertEquals("admin", backup.historico(adm, 1).getFirst().solicitadoPor());
        assertTrue(manual.arquivo().getFileName().toString().endsWith("completo.zip"));
    }

    @Test
    void incrementalSemCompletoViraCompleto() {
        backup.configurarPasta(adm, destino);
        assertEquals(TipoDeBackup.COMPLETO, backup.executarAgora(adm, TipoDeBackup.INCREMENTAL).manifesto().tipo());
    }

    @Test
    void verificacaoDetectaArquivoAlteradoEIncompleto() throws IOException {
        backup.configurarPasta(adm, destino);
        Path arquivo = backup.executarAgora(adm, TipoDeBackup.COMPLETO).arquivo();
        avancarDias(1);
        Path segundo = backup.executarAgora(adm, TipoDeBackup.COMPLETO).arquivo();

        // Troca o conteúdo de um PDF dentro do ZIP, mantendo o manifesto.
        Path alterado = pasta.resolve("alterado.zip");
        try (ZipFile zf = new ZipFile(arquivo.toFile()); OutputStream out = Files.newOutputStream(alterado);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            var entradas = zf.entries();
            boolean trocou = false;
            while (entradas.hasMoreElements()) {
                ZipEntry e = entradas.nextElement();
                zip.putNextEntry(new ZipEntry(e.getName()));
                try (InputStream in = zf.getInputStream(e)) {
                    byte[] b = in.readAllBytes();
                    if (!trocou && e.getName().startsWith("documentos/")) {
                        b[b.length / 2] ^= 1;
                        trocou = true;
                    }
                    zip.write(b);
                }
                zip.closeEntry();
            }
        }
        Files.move(alterado, arquivo, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.write(segundo, new byte[] {1, 2, 3}); // arquivo danificado

        List<ServicoDeBackup.Verificacao> v = backup.verificar(adm);
        assertEquals(2, v.size());
        assertTrue(v.stream().noneMatch(ServicoDeBackup.Verificacao::integro));
        assertTrue(v.stream().anyMatch(x -> x.problema().contains("não confere com o manifesto")), v.toString());
        assertTrue(backup.situacao(adm).alertas().stream().anyMatch(a -> a.contains("ilegível")));
    }

    @Test
    void falhaFicaNoHistoricoEAparecenaSituacao() throws IOException {
        backup.configurarPasta(adm, destino);
        Files.delete(destino); // o pendrive foi retirado
        ServicoDeBackup.Automatico a = backup.executarSeDevido();
        assertTrue(a.falha().isPresent());
        RegistroDeBackup r = backup.historico(adm, 1).getFirst();
        assertFalse(r.concluido());
        assertTrue(r.mensagem().contains("não existe"), r.mensagem());
        List<String> alertas = backup.situacao(adm).alertas();
        assertTrue(alertas.stream().anyMatch(x -> x.startsWith("o último backup falhou em 14/12/2026 09:00")), alertas.toString());
        assertTrue(alertas.stream().anyMatch(x -> x.startsWith("pasta de backup inacessível")));
        assertTrue(alertas.stream().anyMatch(x -> x.equals("nenhum backup concluído até agora")));
    }

    @Test
    void retencaoApagaOsAntigosDepoisDeUmBackupBemSucedido() {
        backup.configurarPasta(adm, destino);
        for (int dia = 0; dia < 45; dia++) {
            assertTrue(backup.executarSeDevido().feito().isPresent(), "dia " + dia);
            avancarDias(1);
        }
        List<CopiasDeSeguranca.BackupEncontrado> ficaram = naPasta();
        LocalDate hoje = LocalDate.of(2026, 12, 14).plusDays(44);
        var fuso = amb.s.calendario().fuso();
        for (var b : ficaram) {
            LocalDate d = PoliticaDeBackup.dia(b.manifesto(), fuso);
            boolean recente = !d.isBefore(hoje.minusDays(30));
            boolean baseDeRecente = ficaram.stream().anyMatch(x -> b.manifesto().id().equals(x.manifesto().baseId()));
            boolean mensal = b.manifesto().tipo() == TipoDeBackup.COMPLETO;
            assertTrue(recente || baseDeRecente || mensal, "sobrou " + b.arquivo());
        }
        assertTrue(ficaram.size() < 45 && ficaram.size() >= 31, "ficaram " + ficaram.size());
        assertTrue(amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(500)).stream()
                .anyMatch(e -> e.acao() == AcaoAuditada.BACKUPS_REMOVIDOS));
    }

    @Test
    void restauracaoExigeSenhaEPodeSerCancelada() {
        backup.configurarPasta(adm, destino);
        String id = backup.executarAgora(adm, TipoDeBackup.COMPLETO).manifesto().id();
        assertThrows(SenhaIncorreta.class, () -> backup.prepararRestauracao(adm, "errada", null, id));
        assertFalse(backup.restauracaoAgendada());
        ServicoDeBackup.Preparacao p = backup.prepararRestauracao(adm, Ambiente.SENHA, null, id);
        assertEquals(0, p.pdfsRecuperados(), "os PDFs já estão na guarda");
        assertTrue(backup.restauracaoAgendada());
        assertTrue(Files.exists(dados.resolve("restauracao").resolve("banco.db")));
        backup.cancelarRestauracao(adm);
        assertFalse(backup.restauracaoAgendada());
        assertThrows(ErroDeDominio.class, () -> backup.cancelarRestauracao(adm));
    }
}

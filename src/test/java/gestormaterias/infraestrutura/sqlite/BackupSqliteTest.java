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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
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

    static final String SENHA_DO_BACKUP = "frase longa do backup fictício";

    /** Pasta e senha do backup configuradas. */
    void configurar() {
        backup.configurarPasta(adm, destino);
        backup.definirSenhaDoBackup(adm, Ambiente.SENHA, SENHA_DO_BACKUP, SENHA_DO_BACKUP);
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
        backup.definirSenhaDoBackup(adm, Ambiente.SENHA, SENHA_DO_BACKUP, SENHA_DO_BACKUP);
        assertTrue(backup.executarSeDevido().feito().isEmpty());
        assertEquals(List.of("nenhuma pasta de backup configurada: os dados não estão protegidos"),
                backup.situacao(adm).alertas());
        assertThrows(ErroDeDominio.class, () -> backup.executarAgora(adm, TipoDeBackup.COMPLETO));
    }

    @Test
    void semSenhaDoBackupNenhumBackupEFeito() throws IOException {
        backup.configurarPasta(adm, destino);
        ServicoDeBackup.Automatico a = backup.executarSeDevido();
        assertTrue(a.feito().isEmpty());
        assertTrue(a.falha().orElseThrow().contains("senha do backup não foi definida"));
        assertThrows(ErroDeDominio.class, () -> backup.executarAgora(adm, TipoDeBackup.COMPLETO));
        assertTrue(backup.historico(adm, 5).isEmpty(), "a falta de senha não enche o histórico de falhas");
        assertTrue(backup.situacao(adm).alertas().getFirst().startsWith("a senha do backup não foi definida"));
        assertTrue(backup.situacao(adm).senhaDefinidaEm().isEmpty());
        assertFalse(Files.exists(destino.resolve(CopiasDeSeguranca.SUBPASTA)), "nada gravado sem criptografia");
    }

    @Test
    void senhaDoBackupTemRegras() {
        String curta = "curta-11chr";
        assertThrows(ErroDeDominio.class, () -> backup.definirSenhaDoBackup(adm, Ambiente.SENHA, curta, curta));
        assertThrows(ErroDeDominio.class,
                () -> backup.definirSenhaDoBackup(adm, Ambiente.SENHA, SENHA_DO_BACKUP, SENHA_DO_BACKUP + "x"));
        assertThrows(SenhaIncorreta.class,
                () -> backup.definirSenhaDoBackup(adm, "errada", SENHA_DO_BACKUP, SENHA_DO_BACKUP));
        assertThrows(ErroDeDominio.class,
                () -> backup.definirSenhaDoBackup(adm, Ambiente.SENHA, Ambiente.SENHA, Ambiente.SENHA),
                "não pode ser a senha de entrada");
        Sessao op = amb.operador("operador1", Permissao.values());
        assertThrows(AcessoNegado.class,
                () -> backup.definirSenhaDoBackup(op, Ambiente.SENHA, SENHA_DO_BACKUP, SENHA_DO_BACKUP));
        backup.definirSenhaDoBackup(adm, Ambiente.SENHA, "doze-caract.", "doze-caract.");
        assertEquals(agora.get(), backup.senhaDefinidaEm(adm).orElseThrow());
        var auditoria = amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(20)).stream()
                .filter(e -> e.acao() == AcaoAuditada.SENHA_DO_BACKUP_DEFINIDA).toList();
        assertEquals(1, auditoria.size());
        assertFalse(auditoria.toString().contains("doze-caract."), "a senha nunca vai para a auditoria");
    }

    @Test
    void trocaDeSenhaForcaCompletoEMantemOsAntigosLegiveis() throws IOException {
        configurar();
        ManifestoDeBackup c = backup.executarSeDevido().feito().orElseThrow().manifesto();
        avancarDias(1);
        String nova = "outra frase longa do backup";
        backup.definirSenhaDoBackup(adm, Ambiente.SENHA, nova, nova);
        ManifestoDeBackup depois = backup.executarSeDevido().feito().orElseThrow().manifesto();
        assertEquals(TipoDeBackup.COMPLETO, depois.tipo(), "nenhum incremental depende de backup de outra senha");
        assertEquals(2, naPasta().size(), "o backup da senha anterior continua legível neste computador");
        assertTrue(backup.verificar(adm).stream().allMatch(ServicoDeBackup.Verificacao::integro));
        backup.prepararRestauracao(adm, Ambiente.SENHA, null, c.id());
        backup.cancelarRestauracao(adm);

        // Outro computador: sem as chaves, só com as senhas.
        Ambiente outro = Ambiente.abrir(pasta.resolve("outro").resolve("protocolo.db"), agora::get);
        ServicoDeBackup b2 = outro.s.backup();
        CopiasDeSeguranca.Listagem l = b2.listar(outro.adm, destino);
        assertTrue(l.backups().isEmpty());
        assertEquals(2, l.trancados().size());
        assertThrows(ErroDeDominio.class, () -> b2.desbloquear(outro.adm, destino, "nenhuma das duas senhas"));
        assertEquals(1, b2.desbloquear(outro.adm, destino, nova));
        assertEquals(List.of(depois.id()), b2.listar(outro.adm, destino).manifestos().stream()
                .map(ManifestoDeBackup::id).toList());
        assertEquals(1, b2.desbloquear(outro.adm, destino, SENHA_DO_BACKUP));
        assertEquals(2, b2.listar(outro.adm, destino).backups().size());
    }

    @Test
    void backupAntigoSemCriptografiaContinuaRestauravel() throws Exception {
        configurar();
        // Monta um backup no formato anterior (.zip sem criptografia) a partir do banco atual.
        Path retrato = pasta.resolve("retrato.db");
        amb.banco.retratarPara(retrato);
        BancoSqlite.Inspecao i = BancoSqlite.inspecionar(retrato);
        byte[] db = Files.readAllBytes(retrato);
        String id = java.util.UUID.randomUUID().toString();
        List<ManifestoDeBackup.DocumentoNoBackup> docs = i.documentos().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .map(e -> new ManifestoDeBackup.DocumentoNoBackup(e.getKey(), e.getValue(), id)).toList();
        ManifestoDeBackup m = new ManifestoDeBackup(id, TipoDeBackup.COMPLETO, agora.get().minus(Duration.ofDays(3)), null,
                i.versao(), java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(db))
, db.length, docs);
        Path antigo = Files.createDirectories(destino.resolve(CopiasDeSeguranca.SUBPASTA)).resolve("2026-12-11 090000 completo.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(antigo))) {
            zip.putNextEntry(new ZipEntry("manifesto.txt"));
            zip.write(m.texto().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("banco.db"));
            zip.write(db);
            for (var d : docs) {
                zip.putNextEntry(new ZipEntry("documentos/" + d.hash().substring(0, 2) + "/" + d.hash() + ".pdf"));
                zip.write(Files.readAllBytes(amb.armazem.caminho(d.hash())));
            }
        }
        CopiasDeSeguranca.BackupEncontrado b = naPasta().getFirst();
        assertFalse(b.cifrado());
        assertTrue(backup.verificar(adm).getFirst().integro());
        // O próximo incremental não usa o completo sem criptografia como base.
        assertEquals(TipoDeBackup.COMPLETO, backup.executarAgora(adm, TipoDeBackup.INCREMENTAL).manifesto().tipo());
        // Um PDF some da guarda e volta pela restauração do backup antigo.
        Path perdido = amb.armazem.caminho(docs.getFirst().hash());
        perdido.toFile().setWritable(true); // a guarda é somente leitura; no Windows isso impede apagar
        Files.delete(perdido);
        assertEquals(1, backup.prepararRestauracao(adm, Ambiente.SENHA, null, id).pdfsRecuperados());
        assertTrue(Files.exists(perdido));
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
        configurar();
        ServicoDeBackup.Resultado completo = backup.executarSeDevido().feito().orElseThrow();
        ManifestoDeBackup c = completo.manifesto();
        assertEquals(TipoDeBackup.COMPLETO, c.tipo());
        assertEquals(2, c.contidosAqui().size());
        assertTrue(completo.arquivo().startsWith(destino.resolve(CopiasDeSeguranca.SUBPASTA)));
        assertEquals("2026-12-14 090000 completo.gmbk", completo.arquivo().getFileName().toString(),
                "nome no horário de Brasília (fuso institucional)");
        assertTrue(backup.executarSeDevido().feito().isEmpty(), "um por dia");

        avancarDias(1);
        importar("Terceiro.pdf", "terceiro ficticio");
        ManifestoDeBackup inc = backup.executarSeDevido().feito().orElseThrow().manifesto();
        assertEquals(TipoDeBackup.INCREMENTAL, inc.tipo());
        assertEquals(c.id(), inc.baseId());
        assertEquals(3, inc.documentos().size());
        assertEquals(1, inc.contidosAqui().size(), "só o PDF novo");

        byte[] bruto = Files.readAllBytes(completo.arquivo());
        assertEquals("GMBACKUP", new String(bruto, 0, 8, java.nio.charset.StandardCharsets.US_ASCII));
        String latin = new String(bruto, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertFalse(latin.contains("manifesto.txt") || latin.contains("banco.db") || latin.contains("SQLite format"),
                "nada do conteúdo aparece em claro");
        assertTrue(naPasta().stream().allMatch(CopiasDeSeguranca.BackupEncontrado::cifrado));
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
        assertTrue(manual.arquivo().getFileName().toString().endsWith("completo.gmbk"));
    }

    @Test
    void incrementalSemCompletoViraCompleto() {
        configurar();
        assertEquals(TipoDeBackup.COMPLETO, backup.executarAgora(adm, TipoDeBackup.INCREMENTAL).manifesto().tipo());
    }

    @Test
    void verificacaoDetectaArquivoAlteradoEIncompleto() throws IOException {
        configurar();
        Path arquivo = backup.executarAgora(adm, TipoDeBackup.COMPLETO).arquivo();
        avancarDias(1);
        Path segundo = backup.executarAgora(adm, TipoDeBackup.COMPLETO).arquivo();

        // Um bit trocado no meio do arquivo cifrado.
        byte[] b = Files.readAllBytes(arquivo);
        b[b.length / 2] ^= 1;
        Files.write(arquivo, b);
        Files.write(segundo, new byte[] {1, 2, 3}); // arquivo danificado

        List<ServicoDeBackup.Verificacao> v = backup.verificar(adm);
        assertEquals(2, v.size());
        assertTrue(v.stream().noneMatch(ServicoDeBackup.Verificacao::integro));
        assertTrue(v.stream().anyMatch(x -> x.problema().contains("danificado")), v.toString());
        assertTrue(backup.situacao(adm).alertas().stream().anyMatch(a -> a.contains("ilegível")));
    }

    @Test
    void falhaFicaNoHistoricoEAparecenaSituacao() throws IOException {
        configurar();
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
        configurar();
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
        configurar();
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

    @Test
    void regraDeBackupConfiguravel() {
        configurar();
        assertEquals(PoliticaDeBackup.PADRAO, backup.politica(adm));
        for (int dia = 0; dia < 10; dia++) {
            assertTrue(backup.executarSeDevido().feito().isPresent());
            avancarDias(1);
        }
        assertEquals(10, naPasta().size());
        PoliticaDeBackup nova = new PoliticaDeBackup(1, 7, 0);
        List<Path> previa = backup.previaDaRetencao(adm, nova);
        assertEquals(2, previa.size(), "os dois mais antigos saem com 7 dias de guarda");
        assertEquals(10, naPasta().size(), "a prévia não apaga nada");

        Sessao op = amb.operador("operador1", Permissao.values());
        assertThrows(AcessoNegado.class, () -> backup.configurarPolitica(op, nova));
        backup.configurarPolitica(adm, nova);
        assertThrows(ErroDeDominio.class, () -> backup.configurarPolitica(adm, nova), "já é a regra");
        assertEquals(nova, backup.politica(adm));
        assertEquals(nova, backup.situacao(adm).politica());
        assertTrue(amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(50)).stream()
                .anyMatch(e -> e.acao() == AcaoAuditada.POLITICA_DE_BACKUP_CONFIGURADA));

        ServicoDeBackup.Resultado r = backup.executarSeDevido().feito().orElseThrow();
        assertEquals(TipoDeBackup.COMPLETO, r.manifesto().tipo(), "completo todo dia");
        assertTrue(r.removidos().containsAll(previa), "a limpeza vem depois do backup bem-sucedido");
        avancarDias(1);
        assertEquals(TipoDeBackup.COMPLETO, backup.executarSeDevido().feito().orElseThrow().manifesto().tipo());
    }

    @Test
    void regraGravadaIlegivelVoltaAoPadrao() {
        configurar();
        amb.uow.executar(r -> {
            r.configuracoes().gravar(ServicoDeBackup.CHAVE_POLITICA, "lixo", agora.get());
            return null;
        });
        assertEquals(PoliticaDeBackup.PADRAO, backup.politica(adm));
        assertTrue(backup.executarSeDevido().feito().isPresent(), "nunca deixa de fazer backup");
    }

    @Test
    void verificacaoPeriodicaReleOsBackupsAntigos() throws IOException {
        configurar();
        ManifestoDeBackup completo = backup.executarSeDevido().feito().orElseThrow().manifesto();
        avancarDias(1);
        Path incremental = backup.executarSeDevido().feito().orElseThrow().arquivo();
        assertTrue(backup.verificarSeDevido().isEmpty(), "recém-gravados já foram conferidos na gravação");

        avancarDias(29);
        ServicoDeBackup.VerificacaoPeriodica v = backup.verificarSeDevido().orElseThrow();
        assertEquals(1, v.verificados(), "só o completo tem 30 dias sem conferência");
        assertTrue(v.comProblema().isEmpty());
        assertEquals(0, v.pendentes());
        avancarDias(1);
        assertEquals(1, backup.verificarSeDevido().orElseThrow().verificados(), "agora o incremental");
        assertTrue(backup.verificarSeDevido().isEmpty(), "nada mais a verificar");

        // O completo de base some da pasta: o incremental deixa de ser restaurável.
        Files.delete(naPasta().stream().filter(b -> b.manifesto().id().equals(completo.id())).findFirst()
                .orElseThrow().arquivo());
        avancarDias(30);
        v = backup.verificarSeDevido().orElseThrow();
        assertEquals(1, v.comProblema().size());
        assertEquals(incremental, v.comProblema().getFirst().arquivo());
        assertTrue(v.comProblema().getFirst().problema().contains("não foi encontrado"));
        assertTrue(backup.situacao(adm).alertas().stream().anyMatch(a -> a.startsWith("o backup " + incremental.getFileName()
                + " falhou na verificação de")), backup.situacao(adm).alertas().toString());
        assertTrue(amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(50)).stream()
                .anyMatch(e -> e.acao() == AcaoAuditada.BACKUP_COM_PROBLEMA));
    }

    @Test
    void verificacaoManualFicaNoHistoricoEDesfazOAviso() {
        configurar();
        ManifestoDeBackup c = backup.executarAgora(adm, TipoDeBackup.COMPLETO).manifesto();
        // Simula uma verificação anterior com falha (pendrive com mau contato, por exemplo).
        amb.uow.executar(r -> {
            r.backups().registrarVerificacao(new gestormaterias.dominio.backup.VerificacaoDeBackup(c.id(), "x.gmbk",
                    agora.get(), false, "leitura interrompida", null), null);
            return null;
        });
        assertTrue(backup.situacao(adm).alertas().stream().anyMatch(a -> a.contains("leitura interrompida")));
        avancarDias(1);
        assertEquals(TipoDeBackup.COMPLETO, backup.executarAgora(adm, TipoDeBackup.INCREMENTAL).manifesto().tipo(),
                "não se faz incremental sobre um completo que falhou na verificação");

        assertTrue(backup.verificar(adm).stream().allMatch(ServicoDeBackup.Verificacao::integro));
        assertTrue(backup.situacao(adm).alertas().stream().noneMatch(a -> a.contains("falhou na verificação")),
                "a nova verificação, íntegra, substitui a anterior");
        var ultimas = amb.uow.ler(r -> r.backups().ultimasVerificacoes());
        assertEquals("admin", ultimas.get(c.id()).solicitadoPor());
        assertTrue(ultimas.get(c.id()).integro());
    }

    Path copia(String pasta, String nome) throws IOException {
        Path p = Files.createDirectories(dados.resolve(pasta)).resolve(nome);
        if (pasta.equals("antes-da-restauracao")) {
            Files.createDirectories(p);
            Files.write(p.resolve("protocolo.db"), new byte[100]);
        } else {
            Files.write(p, new byte[100]);
        }
        return p;
    }

    @Test
    void copiasPreventivasAntigasSaoApagadasComSeguranca() throws IOException {
        Path v10 = copia("antes-da-atualizacao", "gestor-materias v10 2026-06-01 120000 UTC.db");
        Path v11 = copia("antes-da-atualizacao", "gestor-materias v11 2026-08-01 120000 UTC.db");
        Path v12 = copia("antes-da-atualizacao", "gestor-materias v12 2026-08-02 120000 UTC.db");
        Path r1 = copia("antes-da-restauracao", "2026-07-01 120000 UTC");
        Path r2 = copia("antes-da-restauracao", "2026-11-30 120000 UTC");
        Path estranho = copia("antes-da-atualizacao", "anotacoes.txt");
        assertEquals(5, backup.copiasPreventivas(adm).size(), "só o que o aplicativo grava");
        assertEquals(400, backup.copiasPreventivas(adm).stream().filter(c -> !c.antesDaRestauracao())
                .mapToLong(CopiasDeSeguranca.CopiaPreventiva::tamanho).sum() + 100);
        Sessao op = amb.operador("operador1", Permissao.values());
        assertThrows(AcessoNegado.class, () -> backup.copiasPreventivas(op));

        assertTrue(backup.limparCopiasPreventivas().isEmpty(), "sem backup concluído, nada sai");

        configurar();
        backup.executarAgora(adm, TipoDeBackup.COMPLETO);
        String id = naPasta().getFirst().manifesto().id();
        backup.prepararRestauracao(adm, Ambiente.SENHA, null, id);
        assertTrue(backup.limparCopiasPreventivas().isEmpty(), "com restauração agendada, nada sai");
        backup.cancelarRestauracao(adm);

        var apagadas = backup.limparCopiasPreventivas();
        assertEquals(List.of(v10, v11, r1), apagadas.stream().map(CopiasDeSeguranca.CopiaPreventiva::caminho).toList());
        assertFalse(Files.exists(v10) || Files.exists(v11) || Files.exists(r1));
        assertTrue(Files.exists(v12), "a mais recente de cada tipo fica, mesmo com mais de 90 dias");
        assertTrue(Files.exists(r2), "menos de 90 dias");
        assertTrue(Files.exists(estranho), "arquivo que não é cópia do aplicativo não é tocado");
        assertTrue(amb.s.auditoria().listar(adm, FiltroDeAuditoria.recentes(50)).stream()
                .anyMatch(e -> e.acao() == AcaoAuditada.COPIAS_PREVENTIVAS_REMOVIDAS));
        assertTrue(backup.limparCopiasPreventivas().isEmpty());

        // Cópia feita depois do último backup não sai, mesmo velha: o que ela guarda não está em backup nenhum.
        avancarDias(200);
        Path r3 = copia("antes-da-restauracao", "2026-12-20 120000 UTC");
        Path r4 = copia("antes-da-restauracao", "2027-06-30 120000 UTC");
        assertEquals(List.of(r2), backup.limparCopiasPreventivas().stream()
                .map(CopiasDeSeguranca.CopiaPreventiva::caminho).toList(),
                "r2 é anterior ao backup; r3 tem mais de 90 dias e não é a mais recente, mas é posterior ao backup");
        assertTrue(Files.exists(r3) && Files.exists(r4));
    }
}

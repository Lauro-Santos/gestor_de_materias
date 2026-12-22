package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.instituicao.ServicoDeInstituicao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.instituicao.CampoDoSelo;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.dominio.selo.FormaDeEntrega;
import gestormaterias.dominio.selo.LogoDoSelo;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Dados da Câmara: permissão, histórico, auditoria e uso no selo e no comprovante (§4, §12). */
class InstituicaoSqliteTest {
    static final String CAMARA = "Câmara Municipal de Exemplo";

    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    ServicoDeInstituicao inst;
    ServicoDeRascunhos rascunhos;
    String pl;
    String ana;
    Path banco;

    @BeforeEach
    void preparar() {
        banco = pasta.resolve("dados").resolve("protocolo.db");
        amb = Ambiente.abrirSemDadosDaCamara(banco, agora::get);
        adm = amb.adm;
        inst = amb.s.instituicao();
        rascunhos = amb.s.rascunhos();
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    static DadosInstitucionais dados(String nome, Set<CampoDoSelo> noSelo) {
        return new DadosInstitucionais(nome, "Secretaria Legislativa", "Exemplo", "PI", "11.222.333/0001-81", null,
                noSelo);
    }

    Materia protocolar(Path pdf) {
        Rascunho r = rascunhos.importar(adm, pdf).rascunho();
        r = rascunhos.salvar(adm, r.id(), pl, "Dispõe sobre " + pdf.getFileName(), List.of(ana));
        return amb.s.materias().protocolar(adm, r.id());
    }

    String textoProtocolado(VersaoDaMateria v) throws Exception {
        return SeloSqliteTest.texto(rascunhos.caminhoDoPdf(adm, v.documentoProtocolado()));
    }

    @Test
    void somenteGestorAlteraEQualquerUmConsulta() {
        Sessao op = amb.operador("leitor", Permissao.CONSULTAR);
        assertTrue(inst.vigente(op).isEmpty());
        assertThrows(AcessoNegado.class, () -> inst.alterar(op, dados(CAMARA, Set.of())));
        assertThrows(AcessoNegado.class, () -> inst.historico(op));

        inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)));
        assertEquals(CAMARA, inst.vigente(op).orElseThrow().dados().nome());
        inst.alterar(amb.suporte, dados(CAMARA, Set.of()));
        assertEquals(Set.of(), inst.vigente(op).orElseThrow().dados().noSelo());
    }

    @Test
    void telaDeEntradaVeSoONomeSemSessao() {
        assertTrue(inst.nomeParaEntrada().isEmpty());
        inst.alterar(adm, dados(CAMARA, Set.of()));
        assertEquals(Optional.of(CAMARA), inst.nomeParaEntrada());
    }

    @Test
    void cadaAlteracaoFicaNoHistoricoENaAuditoria() {
        RegistroInstitucional r1 = inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)));
        assertThrows(ErroDeDominio.class, () -> inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO))),
                "nada mudou");
        agora.set(agora.get().plusSeconds(60));
        RegistroInstitucional r2 = inst.alterar(adm, dados("Câmara Municipal de Outro Exemplo", Set.of()));

        assertEquals(List.of(r2, r1), inst.historico(adm));
        assertEquals(r2, inst.vigente(adm).orElseThrow());

        List<EventoDeAuditoria> ev = amb.s.auditoria().listar(adm,
                FiltroDeAuditoria.doRegistro(ObjetoAuditado.SISTEMA, ServicoDeInstituicao.OBJETO));
        assertEquals(2, ev.size());
        assertTrue(ev.stream().allMatch(e -> e.acao() == AcaoAuditada.DADOS_INSTITUCIONAIS_ALTERADOS));
        EventoDeAuditoria ultimo = ev.stream().filter(e -> e.antes() != null).findFirst().orElseThrow();
        assertEquals(CAMARA, ultimo.antes().get("instituição"));
        assertEquals("Câmara Municipal de Outro Exemplo", ultimo.depois().get("instituição"));
    }

    @Test
    void registrosGravadosNaoMudamNoBanco() throws SQLException {
        inst.alterar(adm, dados(CAMARA, Set.of()));
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + banco);
                Statement st = c.createStatement()) {
            assertThrows(SQLException.class, () -> st.executeUpdate("UPDATE dados_institucionais SET nome = 'x'"));
            assertThrows(SQLException.class, () -> st.executeUpdate("DELETE FROM dados_institucionais"));
        }
    }

    @Test
    void seloMostraOsCamposEscolhidos() throws Exception {
        // Sem os Dados da Câmara o protocolo é recusado (§12, APROVADO em 2026-12-21), sem consumir número.
        ErroDeDominio semDados = assertThrows(ErroDeDominio.class,
                () -> protocolar(Pdfs.criar(pasta.resolve("Antes.pdf"), 1, "antes")));
        assertTrue(semDados.getMessage().contains("Dados da Câmara"), semDados.getMessage());

        RegistroInstitucional reg = inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO, CampoDoSelo.CNPJ)));
        VersaoDaMateria v = protocolar(Pdfs.criar(pasta.resolve("Depois.pdf"), 2, "depois")).vigente();
        assertEquals(reg.id(), v.dadosInstitucionaisId());
        String t = textoProtocolado(v);
        assertTrue(t.contains(CAMARA + " | CNPJ 11.222.333/0001-81 | PROTOCOLO GERAL Nº 001/2026 | PL 001/2026"), t);
        assertFalse(t.contains("Secretaria Legislativa"), "departamento não escolhido para o selo");
    }

    @Test
    void comprovanteTrazOsDadosDaCamara() throws Exception {
        inst.alterar(adm, dados(CAMARA, Set.of()));
        VersaoDaMateria v = protocolar(Pdfs.assinado(pasta.resolve("Assinado.pdf"), "assinado", 2)).vigente();
        assertEquals(FormaDeEntrega.COMPROVANTE, v.formaDeEntrega());
        String t = textoProtocolado(v);
        assertTrue(t.contains(CAMARA), t);
        assertTrue(t.contains("Secretaria Legislativa"), "o comprovante mostra todos os dados, não só os do selo");
        assertTrue(t.contains("Exemplo/PI - CNPJ 11.222.333/0001-81"), t);
    }

    @Test
    void correcaoMantemOsDadosDaEpocaDoProtocolo() throws Exception {
        RegistroInstitucional antigo = inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)));
        Materia m = protocolar(Pdfs.criar(pasta.resolve("Projeto.pdf"), 1, "projeto"));
        inst.alterar(adm, dados("Câmara Municipal de Outro Exemplo", Set.of(CampoDoSelo.INSTITUICAO)));

        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                Correcao.motivo("ementa digitada errada").ementa("Dispõe sobre outra coisa").montar()).vigente();
        assertEquals(antigo.id(), v2.dadosInstitucionaisId());
        String t = textoProtocolado(v2);
        assertTrue(t.contains(CAMARA + " | PROTOCOLO GERAL"), t);
        assertFalse(t.contains("Outro Exemplo"), t);

        // o próximo protocolo já usa os dados novos
        assertTrue(textoProtocolado(protocolar(Pdfs.criar(pasta.resolve("Novo.pdf"), 1, "novo")).vigente())
                .contains("Câmara Municipal de Outro Exemplo | PROTOCOLO GERAL"));
    }

    @Test
    void previaUsaOsDadosAtuais() throws Exception {
        inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO, CampoDoSelo.MUNICIPIO)));
        Rascunho r = rascunhos.importar(adm, Pdfs.criar(pasta.resolve("Previa.pdf"), 1, "previa")).rascunho();
        String t = SeloSqliteTest.texto(rascunhos.previa(adm, r.id()).arquivo());
        assertTrue(t.contains(CAMARA + " | Exemplo/PI | PROTOCOLO GERAL"), t);
    }

    @Test
    void logoGravadaVoltaIgualEFicaNaAuditoria() {
        LogoDoSelo logo = new LogoDoSelo(Pdfs.LOGO_FICTICIA, LogoDoSelo.Cor.COR_DO_SELO, LogoDoSelo.Lado.DIREITA, 80);
        inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)));
        agora.set(agora.get().plusSeconds(60));
        inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)).comLogo(logo));
        LogoDoSelo lida = inst.vigente(adm).orElseThrow().dados().logo();
        assertEquals(logo, lida);
        assertEquals(logo.sha256(), lida.sha256());
        assertThrows(ErroDeDominio.class, () -> inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)).comLogo(logo)),
                "nada mudou");
        // mudar só a cor já é alteração
        agora.set(agora.get().plusSeconds(60));
        inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)).comLogo(logo.com(LogoDoSelo.Cor.CINZA_CLARO, LogoDoSelo.Lado.DIREITA, 80)));

        // reaberto do disco, sem o cache do serviço
        amb = Ambiente.abrirSemDadosDaCamara(banco, agora::get);
        assertEquals(LogoDoSelo.Cor.CINZA_CLARO, amb.s.instituicao().vigente(amb.adm).orElseThrow().dados().logo().cor());

        List<EventoDeAuditoria> ev = amb.s.auditoria().listar(amb.adm,
                FiltroDeAuditoria.doRegistro(ObjetoAuditado.SISTEMA, ServicoDeInstituicao.OBJETO));
        EventoDeAuditoria comLogo = ev.stream().filter(e -> e.antes() != null && e.antes().get("logo no selo") == null)
                .findFirst().orElseThrow();
        assertTrue(comLogo.depois().get("logo no selo").startsWith("SVG " + logo.sha256().substring(0, 12)),
                comLogo.depois().toString());
    }

    @Test
    void bancoRecusaLogoForaDasRegras() throws SQLException {
        inst.alterar(adm, dados(CAMARA, Set.of()));
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + banco);
                Statement st = c.createStatement()) {
            String base = "INSERT INTO dados_institucionais (nome, campos_selo, vigente_desde, logo_svg, logo_cor, logo_lado, "
                    + "logo_tamanho) VALUES ('x', '', '2026-12-15T13:15:00Z', ";
            assertThrows(SQLException.class, () -> st.executeUpdate(base + "'<svg/>', 'CINZA_CLARO', 'ESQUERDA', 10)"));
            assertThrows(SQLException.class, () -> st.executeUpdate(base + "'<svg/>', 'VERDE', 'ESQUERDA', 80)"));
            assertThrows(SQLException.class, () -> st.executeUpdate(base + "'<svg/>', 'CINZA_CLARO', 'ACIMA', 80)"));
            assertThrows(SQLException.class, () -> st.executeUpdate(base + "'<svg/>', NULL, NULL, NULL)"), "incompleta");
            assertThrows(SQLException.class, () -> st.executeUpdate(base + "NULL, 'CINZA_CLARO', 'ESQUERDA', 80)"), "incompleta");
            assertEquals(1, st.executeUpdate(base + "NULL, NULL, NULL, NULL)"), "sem logo continua valendo");
        }
    }

    @Test
    void protocoloGuardaALogoDaEpoca() throws Exception {
        LogoDoSelo logo = new LogoDoSelo(Pdfs.LOGO_FICTICIA, LogoDoSelo.Cor.CINZA_CLARO, LogoDoSelo.Lado.ESQUERDA, 100);
        inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)).comLogo(logo));
        Materia m = protocolar(Pdfs.criar(pasta.resolve("ComLogo.pdf"), 1, "com logo"));
        assertTrue(Pdfs.cinzaNasMetades(rascunhos.caminhoDoPdf(adm, m.vigente().documentoProtocolado()))[0] > 50);

        // a logo sai dos dados da Câmara; a correção da matéria antiga continua com ela
        agora.set(agora.get().plusSeconds(60));
        inst.alterar(adm, dados(CAMARA, Set.of(CampoDoSelo.INSTITUICAO)));
        VersaoDaMateria v2 = amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                Correcao.motivo("ementa digitada errada").ementa("Dispõe sobre outra coisa").montar()).vigente();
        assertTrue(Pdfs.cinzaNasMetades(rascunhos.caminhoDoPdf(adm, v2.documentoProtocolado()))[0] > 50);
        // e o próximo protocolo sai sem logo
        VersaoDaMateria nova = protocolar(Pdfs.criar(pasta.resolve("SemLogo.pdf"), 1, "sem logo")).vigente();
        int[] semLogo = Pdfs.cinzaNasMetades(rascunhos.caminhoDoPdf(adm, nova.documentoProtocolado()));
        assertEquals(0, semLogo[0] + semLogo[1]);
    }
}

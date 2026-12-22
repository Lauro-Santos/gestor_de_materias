package gestormaterias.infraestrutura.sqlite;

import static gestormaterias.infraestrutura.sqlite.Ambiente.SENHA;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.NovaConta;
import gestormaterias.aplicacao.identidade.ServicoDeIdentidade;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.ContaBloqueada;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.SenhaIncorreta;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.materias.Materia;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IdentidadeSqliteTest {
    @TempDir
    Path pasta;

    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:00:00Z"));
    Ambiente amb;
    ServicoDeIdentidade id;
    Sessao adm;
    Sessao suporte;
    String pl;
    String ana;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), agora::get);
        id = amb.s.identidade();
        adm = amb.adm;
        suporte = amb.suporte;
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana", NaturezaAutor.PESSOA).id();
    }

    Usuario usuario(String login) {
        return id.listar(suporte).stream().filter(u -> u.login().equals(login)).findFirst().orElseThrow();
    }

    List<EventoDeAuditoria> auditoria(FiltroDeAuditoria f) {
        return amb.s.auditoria().listar(adm, f);
    }

    @Nested
    @DisplayName("Configuração inicial e entrada")
    class Entrada {

        @Test
        void configuracaoInicialSoUmaVez() {
            assertFalse(id.precisaConfiguracaoInicial());
            assertThrows(ErroDeDominio.class, () -> id.configurarPrimeiroAcesso(
                    new NovaConta("outro", "Outro", SENHA), new NovaConta("outro2", "Outro 2", SENHA)));
            assertEquals(Papel.SUPORTE, suporte.papel());
            assertEquals(Papel.ADMINISTRADOR, adm.papel());
        }

        @Test
        void loginsIguaisNaConfiguracaoInicial() {
            Ambiente novo = Ambiente.abrir(pasta.resolve("outro.db"), Instant::now);
            assertFalse(novo.s.identidade().precisaConfiguracaoInicial());
            BancoSqlite b = BancoSqlite.abrir(pasta.resolve("vazio.db"));
            var s = Ambiente.servicos(new UnidadeDeTrabalhoSqlite(b), Instant::now).identidade();
            assertThrows(RegistroDuplicado.class, () -> s.configurarPrimeiroAcesso(
                    new NovaConta("joao", "João", SENHA), new NovaConta("JOÃO", "João 2", SENHA)));
            assertTrue(s.precisaConfiguracaoInicial(), "nada foi gravado");
        }

        @Test
        void loginSemDiferenciarMaiusculasEAcentos() {
            assertEquals("admin", id.entrar("ADMIN", SENHA).login());
            assertEquals("admin", id.entrar(" Ádmin ", SENHA).login());
        }

        @Test
        void senhaErradaELoginInexistenteDaoAMesmaMensagemEFicamNaAuditoria() {
            SenhaIncorreta a = assertThrows(SenhaIncorreta.class, () -> id.entrar("admin", "errada-123"));
            SenhaIncorreta b = assertThrows(SenhaIncorreta.class, () -> id.entrar("ninguem", "errada-123"));
            assertEquals(a.getMessage(), b.getMessage());
            List<EventoDeAuditoria> recusas = auditoria(FiltroDeAuditoria.recentes(50)).stream()
                    .filter(e -> e.acao() == AcaoAuditada.ENTRADA_RECUSADA).toList();
            assertEquals(2, recusas.size());
            assertEquals("ninguem", recusas.get(0).depois().get("login informado"));
            assertTrue(recusas.get(0).usuario().isEmpty(), "login inexistente: sem usuário");
            assertEquals("admin", recusas.get(1).usuario().orElseThrow());
        }

        @Test
        void politicaDeSenha() {
            assertThrows(ErroDeDominio.class, () -> id.criar(adm, "maria", "Maria", Papel.OPERADOR, Set.of(), "curta"));
            assertThrows(ErroDeDominio.class, () -> id.criar(adm, "mariasilva", "Maria", Papel.OPERADOR, Set.of(),
                    "MariaSilva"));
            assertThrows(ErroDeDominio.class, () -> id.criar(adm, "m", "Maria", Papel.OPERADOR, Set.of(), SENHA));
            assertThrows(ErroDeDominio.class, () -> id.criar(adm, "maria silva", "Maria", Papel.OPERADOR, Set.of(),
                    SENHA));
        }

        @Test
        void senhaTemporariaPrecisaSerTrocadaAntesDeOperar() {
            id.criar(adm, "maria", "Maria", Papel.OPERADOR, Set.of(Permissao.CONSULTAR), "temporaria-1");
            Sessao s = id.entrar("maria", "temporaria-1");
            assertTrue(s.trocarSenha());
            assertTrue(assertThrows(AcessoNegado.class, () -> amb.s.materias().listar(s, 2026))
                    .getMessage().contains("troque"));
            assertThrows(SenhaIncorreta.class, () -> id.trocarMinhaSenha(s, "errada-000", "nova-senha-1"));
            assertThrows(ErroDeDominio.class, () -> id.trocarMinhaSenha(s, "temporaria-1", "temporaria-1"));
            Sessao ok = id.trocarMinhaSenha(s, "temporaria-1", "nova-senha-1");
            assertFalse(ok.trocarSenha());
            assertDoesNotThrow(() -> amb.s.materias().listar(ok, 2026));
            assertThrows(SenhaIncorreta.class, () -> id.entrar("maria", "temporaria-1"));
        }

        @Test
        void loginRepetidoEBloqueado() {
            id.criar(adm, "maria", "Maria", Papel.OPERADOR, Set.of(), "temporaria-1");
            assertThrows(RegistroDuplicado.class,
                    () -> id.criar(adm, "MARIA", "Outra Maria", Papel.OPERADOR, Set.of(), "temporaria-1"));
        }
    }

    @Nested
    @DisplayName("Permissões (AC15)")
    class Permissoes {

        @Test
        @DisplayName("AC15: operador sem permissão é barrado no próprio caso de uso")
        void operadorSemPermissao() {
            Sessao op = amb.operador("oper", Permissao.CONSULTAR);
            String rascunho = amb.prepararRascunho(pasta, adm, pl, "Ementa", List.of(ana));
            assertTrue(assertThrows(AcessoNegado.class, () -> amb.s.materias().protocolar(op, rascunho))
                    .getMessage().contains("protocolar"));
            assertThrows(AcessoNegado.class, () -> amb.s.tipos().cadastrar(op, "Moção", "MOC", null));
            assertThrows(AcessoNegado.class, () -> id.listar(op));
            assertThrows(AcessoNegado.class, () -> amb.s.auditoria().listar(op, FiltroDeAuditoria.recentes(5)));
            assertDoesNotThrow(() -> amb.s.materias().listar(op, 2026));
            assertDoesNotThrow(() -> amb.s.tipos().listar(op, false), "cadastros são visíveis a todos");
            assertEquals(0, amb.s.numeracao().consultar(op, gestormaterias.dominio.numeracao.Escopo.geral(2026))
                    .maiorAtribuido(), "nada foi reservado pelas tentativas negadas");
        }

        @Test
        void semConsultarNaoLista() {
            Sessao op = amb.operador("oper", Permissao.PROTOCOLAR);
            assertDoesNotThrow(() -> amb.protocolar(pasta, op, pl, "Ementa", List.of(ana)));
            assertThrows(AcessoNegado.class, () -> amb.s.materias().listar(op, 2026));
        }

        @Test
        void mudancaDePermissaoValeNaHora() {
            Sessao op = amb.operador("oper", Permissao.PROTOCOLAR, Permissao.CONSULTAR);
            Materia m = amb.protocolar(pasta, op, pl, "Primeira", List.of(ana));
            String rascunho = amb.prepararRascunho(pasta, op, pl, "Segunda", List.of(ana));
            id.alterar(adm, op.usuarioId(), "Operador", Papel.OPERADOR, Set.of(Permissao.CONSULTAR));
            assertThrows(AcessoNegado.class, () -> amb.s.materias().protocolar(op, rascunho));
            id.ativar(adm, op.usuarioId(), false);
            assertTrue(assertThrows(AcessoNegado.class, () -> amb.s.materias().buscar(op, m.id()))
                    .getMessage().contains("desativada"));
            assertThrows(AcessoNegado.class, () -> id.entrar("oper", SENHA));
        }

        @Test
        void correcaoECancelamentoExigemPermissaoESenha() {
            Sessao op = amb.operador("oper", Permissao.PROTOCOLAR, Permissao.CORRIGIR, Permissao.CONSULTAR);
            Materia m = amb.protocolar(pasta, op, pl, "Ementa", List.of(ana));

            assertThrows(SenhaIncorreta.class, () -> amb.s.materias().corrigir(op, "errada-000", m.id(),
                    Correcao.motivo("erro").ementa("Ementa nova").montar()));
            assertEquals(1, amb.s.materias().buscar(op, m.id()).orElseThrow().versoes().size(), "nada mudou");
            assertTrue(auditoria(FiltroDeAuditoria.doUsuario(op.usuarioId())).stream()
                    .anyMatch(e -> e.acao() == AcaoAuditada.REAUTENTICACAO_RECUSADA));

            assertThrows(AcessoNegado.class, () -> amb.s.materias().corrigir(op, SENHA, m.id(),
                    Correcao.motivo("número").numeroGeral(5).montar()), "número manual exige reutilizar números");
            assertDoesNotThrow(() -> amb.s.materias().corrigir(op, SENHA, m.id(),
                    Correcao.motivo("erro").ementa("Ementa nova").montar()));
            assertThrows(AcessoNegado.class, () -> amb.s.materias().cancelar(op, SENHA, m.id(), "engano"));
        }
    }

    @Nested
    @DisplayName("Gestão de contas")
    class Contas {

        @Test
        void contaDeSuporteProtegida() {
            assertThrows(AcessoNegado.class,
                    () -> id.alterar(adm, suporte.usuarioId(), "Outro nome", Papel.SUPORTE, Set.of()));
            assertThrows(AcessoNegado.class, () -> id.ativar(adm, suporte.usuarioId(), false));
            assertThrows(AcessoNegado.class, () -> id.redefinirSenha(adm, SENHA, suporte.usuarioId(), "nova-senha-9"));
            assertThrows(AcessoNegado.class,
                    () -> id.criar(adm, "suporte2", "Suporte 2", Papel.SUPORTE, Set.of(), "temporaria-1"));
            Usuario u = id.criar(adm, "oper", "Operador", Papel.OPERADOR, Set.of(), "temporaria-1");
            assertThrows(AcessoNegado.class, () -> id.alterar(adm, u.id(), "Operador", Papel.SUPORTE, Set.of()));

            assertDoesNotThrow(() -> id.criar(suporte, "suporte2", "Suporte 2", Papel.SUPORTE, Set.of(), "temporaria-1"));
            assertDoesNotThrow(() -> id.alterar(suporte, suporte.usuarioId(), "Suporte (Lauro)", Papel.SUPORTE, Set.of()));
        }

        @Test
        void sempreRestaUmAdministradorAtivo() {
            assertThrows(AcessoNegado.class, () -> id.ativar(adm, adm.usuarioId(), false), "não desativa a si mesmo");
            assertThrows(AcessoNegado.class, () -> id.alterar(adm, adm.usuarioId(), "Adm", Papel.OPERADOR, Set.of()));
            assertTrue(assertThrows(AcessoNegado.class, () -> id.ativar(suporte, adm.usuarioId(), false))
                    .getMessage().contains("ao menos um administrador"));
            assertThrows(AcessoNegado.class,
                    () -> id.alterar(suporte, adm.usuarioId(), "Adm", Papel.OPERADOR, Set.of()));

            id.criar(adm, "adm2", "Segundo administrador", Papel.ADMINISTRADOR, Set.of(), "temporaria-1");
            assertDoesNotThrow(() -> id.ativar(suporte, adm.usuarioId(), false));
            assertFalse(usuario("admin").ativo());
        }

        @Test
        void redefinirSenhaExigeASenhaDoResponsavel() {
            Sessao op = amb.operador("oper", Permissao.CONSULTAR);
            assertThrows(SenhaIncorreta.class, () -> id.redefinirSenha(adm, "errada-000", op.usuarioId(), "nova-temp-1"));
            id.redefinirSenha(adm, SENHA, op.usuarioId(), "nova-temp-1");
            assertThrows(SenhaIncorreta.class, () -> id.entrar("oper", SENHA));
            Sessao s = id.entrar("oper", "nova-temp-1");
            assertTrue(s.trocarSenha());
            assertThrows(AcessoNegado.class, () -> amb.s.materias().listar(op, 2026),
                    "a sessão antiga também passa a exigir a troca");
            assertThrows(ErroDeDominio.class, () -> id.redefinirSenha(adm, SENHA, adm.usuarioId(), "nova-temp-1"));
        }

        @Test
        void permissoesSoValemParaOperador() {
            Usuario u = id.criar(adm, "chefe", "Chefe", Papel.ADMINISTRADOR, Set.of(Permissao.CONSULTAR), "temporaria-1");
            assertTrue(u.permissoes().isEmpty());
            assertTrue(u.pode(Permissao.CANCELAR), "administrador tem todas");
        }
    }

    @Nested
    @DisplayName("Bloqueio por senhas erradas")
    class Bloqueio {

        void errar(String login, int vezes) {
            for (int i = 0; i < vezes; i++) {
                assertThrows(SenhaIncorreta.class, () -> id.entrar(login, "errada-000"));
            }
        }

        /** Quatro senhas erradas e a quinta bloqueia. */
        void bloquear(String login) {
            errar(login, 4);
            assertThrows(ContaBloqueada.class, () -> id.entrar(login, "errada-000"));
        }

        void avancar(int minutos) {
            agora.set(agora.get().plusSeconds(60L * minutos));
        }

        @Test
        void quintaSenhaErradaBloqueiaPorQuinzeMinutos() {
            amb.operador("oper", Permissao.CONSULTAR);
            errar("oper", 4);
            ContaBloqueada b = assertThrows(ContaBloqueada.class, () -> id.entrar("oper", "errada-000"));
            assertEquals(Instant.parse("2026-12-15T13:15:00Z"), b.ate());
            assertThrows(ContaBloqueada.class, () -> id.entrar("oper", SENHA), "nem a senha certa entra");
            avancar(14);
            assertThrows(ContaBloqueada.class, () -> id.entrar("oper", SENHA));
            avancar(1);
            assertDoesNotThrow(() -> id.entrar("oper", SENHA), "o bloqueio termina sozinho");
            assertEquals(0, usuario("oper").tentativasErradas());
        }

        @Test
        void senhaCertaZeraAContagem() {
            amb.operador("oper", Permissao.CONSULTAR);
            errar("oper", 4);
            id.entrar("oper", SENHA);
            errar("oper", 4);
            assertFalse(usuario("oper").bloqueado(agora.get()));
        }

        @Test
        void depoisDoBloqueioAContagemRecomeca() {
            amb.operador("oper", Permissao.CONSULTAR);
            errar("oper", 4);
            assertThrows(ContaBloqueada.class, () -> id.entrar("oper", "errada-000"));
            avancar(16);
            errar("oper", 1);
            assertEquals(1, usuario("oper").tentativasErradas());
            assertFalse(usuario("oper").bloqueado(agora.get()));
        }

        @Test
        void tentativasBloqueadasNaoConferemASenhaNemProlongamOBloqueio() {
            amb.operador("oper", Permissao.CONSULTAR);
            errar("oper", 4);
            assertThrows(ContaBloqueada.class, () -> id.entrar("oper", "errada-000"));
            avancar(10);
            for (int i = 0; i < 5; i++) {
                assertThrows(ContaBloqueada.class, () -> id.entrar("oper", "errada-000"));
            }
            assertEquals(Instant.parse("2026-12-15T13:15:00Z"), usuario("oper").bloqueadoAte().orElseThrow());
        }

        @Test
        void senhaErradaAoConfirmarOperacaoTambemConta() {
            Sessao op = amb.operador("oper", Permissao.values());
            Materia m = amb.protocolar(pasta, op, pl, "Ementa", List.of(ana));
            for (int i = 0; i < 4; i++) {
                assertThrows(SenhaIncorreta.class, () -> amb.s.materias().cancelar(op, "errada-000", m.id(), "x"));
            }
            assertThrows(ContaBloqueada.class, () -> amb.s.materias().cancelar(op, "errada-000", m.id(), "x"));
            assertThrows(ContaBloqueada.class, () -> amb.s.materias().cancelar(op, SENHA, m.id(), "x"));
            assertThrows(ContaBloqueada.class, () -> id.entrar("oper", SENHA));
            assertEquals(gestormaterias.dominio.materias.EstadoMateria.PROTOCOLADA, amb.s.materias().buscar(adm, m.id()).orElseThrow().estado());
        }

        @Test
        void administradorDesbloqueiaENovaSenhaTambemDesbloqueia() {
            amb.operador("oper", Permissao.CONSULTAR);
            bloquear("oper");
            id.desbloquear(adm, usuario("oper").id());
            assertDoesNotThrow(() -> id.entrar("oper", SENHA));

            bloquear("oper");
            id.redefinirSenha(adm, SENHA, usuario("oper").id(), "nova-temp-1");
            assertDoesNotThrow(() -> id.entrar("oper", "nova-temp-1"));

            List<AcaoAuditada> acoes = auditoria(FiltroDeAuditoria.doRegistro(ObjetoAuditado.USUARIO,
                    usuario("oper").id())).stream().map(EventoDeAuditoria::acao).toList();
            assertEquals(2, acoes.stream().filter(a -> a == AcaoAuditada.CONTA_BLOQUEADA).count());
            assertTrue(acoes.contains(AcaoAuditada.CONTA_DESBLOQUEADA));
            EventoDeAuditoria bloqueio = auditoria(FiltroDeAuditoria.doRegistro(ObjetoAuditado.USUARIO,
                    usuario("oper").id())).stream().filter(e -> e.acao() == AcaoAuditada.CONTA_BLOQUEADA)
                    .findFirst().orElseThrow();
            assertEquals("2026-12-15T10:15-03:00", bloqueio.depois().get("bloqueada até"), "horário de Fortaleza");
        }

        @Test
        void contaDeSuporteNuncaEhBloqueada() {
            errar("suporte", 12);
            assertEquals(12, usuario("suporte").tentativasErradas(), "as tentativas são contadas");
            for (int i = 0; i < 6; i++) {
                assertThrows(SenhaIncorreta.class,
                        () -> amb.s.identidade().trocarMinhaSenha(suporte, "errada-000", "nova-senha-9"));
            }
            assertDoesNotThrow(() -> id.entrar("suporte", SENHA));
            assertEquals(0, usuario("suporte").tentativasErradas());

            List<AcaoAuditada> acoes = auditoria(FiltroDeAuditoria.doRegistro(ObjetoAuditado.USUARIO,
                    suporte.usuarioId())).stream().map(EventoDeAuditoria::acao).toList();
            assertEquals(12, acoes.stream().filter(x -> x == AcaoAuditada.ENTRADA_RECUSADA).count());
            assertEquals(6, acoes.stream().filter(x -> x == AcaoAuditada.REAUTENTICACAO_RECUSADA).count());
            assertFalse(acoes.contains(AcaoAuditada.CONTA_BLOQUEADA));
        }

        @Test
        void quemViraSuporteDeixaDeEstarBloqueado() {
            amb.operador("oper", Permissao.CONSULTAR);
            bloquear("oper");
            id.alterar(suporte, usuario("oper").id(), "Novo suporte", Papel.SUPORTE, Set.of());
            assertDoesNotThrow(() -> id.entrar("oper", SENHA));
        }

        @Test
        void loginInexistenteNaoQuebraNada() {
            for (int i = 0; i < 10; i++) {
                assertThrows(SenhaIncorreta.class, () -> id.entrar("ninguem", "errada-000"));
            }
            assertDoesNotThrow(() -> id.entrar("admin", SENHA));
        }
    }

    @Nested
    @DisplayName("Auditoria")
    class Auditoria {

        @Test
        void historicoCompletoDeUmaMateria() {
            Sessao op = amb.operador("oper", Permissao.values());
            Materia m = amb.protocolar(pasta, op, pl, "Ementa original", List.of(ana));
            Materia corrigida = amb.s.materias().corrigir(adm, SENHA, m.id(),
                    Correcao.motivo("erro de digitação").ementa("Ementa certa").montar());
            amb.s.materias().cancelar(op, SENHA, m.id(), "protocolada em duplicidade");

            List<EventoDeAuditoria> ev = auditoria(FiltroDeAuditoria.doRegistro(ObjetoAuditado.MATERIA, m.id()));
            assertEquals(List.of(AcaoAuditada.MATERIA_CANCELADA, AcaoAuditada.MATERIA_CORRIGIDA,
                    AcaoAuditada.MATERIA_PROTOCOLADA), ev.stream().map(EventoDeAuditoria::acao).toList(),
                    "mais recentes primeiro");
            assertEquals(List.of("oper", "admin", "oper"), ev.stream().map(e -> e.usuario().orElseThrow()).toList());

            EventoDeAuditoria protocolo = ev.get(2);
            assertEquals("PL 001/2026", protocolo.depois().get("número da matéria"));
            assertEquals("2026-12-15T10:00-03:00", protocolo.depois().get("data e hora oficial"));

            EventoDeAuditoria correcao = ev.get(1);
            assertEquals("Ementa original", correcao.antes().get("ementa"));
            assertEquals("Ementa certa", correcao.depois().get("ementa"));
            if (!m.vigente().documentoProtocolado().equals(corrigida.vigente().documentoProtocolado())) {
                assertEquals(Set.of("ementa", "PDF protocolado"), correcao.depois().keySet());
                assertTrue(correcao.antes().get("PDF protocolado").contains(m.vigente().documentoProtocolado()));
                assertTrue(correcao.depois().get("PDF protocolado").contains(corrigida.vigente().documentoProtocolado()));
            } else {
                assertEquals(Set.of("ementa"), correcao.depois().keySet(), "só os campos alterados");
            }
            assertEquals("erro de digitação", correcao.motivoInformado().orElseThrow());

            assertEquals("protocolada em duplicidade", ev.get(0).motivoInformado().orElseThrow());
        }

        @Test
        void cadastrosEUsuariosFicamRegistrados() {
            amb.s.tipos().alterar(adm, pl, "Projeto de Lei Ordinária", "PLO", null);
            Usuario u = id.criar(adm, "oper", "Operador", Papel.OPERADOR, Set.of(Permissao.CONSULTAR), "temporaria-1");
            id.alterar(adm, u.id(), "Operador Novo", Papel.OPERADOR, Set.of(Permissao.CONSULTAR));

            EventoDeAuditoria tipo = auditoria(FiltroDeAuditoria.doRegistro(ObjetoAuditado.TIPO_DE_MATERIA, pl)).get(0);
            assertEquals(AcaoAuditada.TIPO_ALTERADO, tipo.acao());
            assertEquals("PL", tipo.antes().get("sigla"));
            assertEquals("PLO", tipo.depois().get("sigla"));

            EventoDeAuditoria alt = auditoria(FiltroDeAuditoria.doRegistro(ObjetoAuditado.USUARIO, u.id())).get(0);
            assertEquals(AcaoAuditada.USUARIO_ALTERADO, alt.acao());
            assertEquals(java.util.Map.of("nome", "Operador"), alt.antes());
            assertEquals(java.util.Map.of("nome", "Operador Novo"), alt.depois());
        }

        @Test
        void configuracaoInicialEhRegistradaComoAcaoDoSistema() {
            // (o ambiente de teste também confirma o exercício e preenche os Dados da Câmara)
            List<EventoDeAuditoria> todos = auditoria(new FiltroDeAuditoria(ObjetoAuditado.SISTEMA, null, null, 10))
                    .stream().filter(e -> e.acao() == AcaoAuditada.CONFIGURACAO_INICIAL).toList();
            assertEquals(1, todos.size());
            assertEquals(AcaoAuditada.CONFIGURACAO_INICIAL, todos.get(0).acao());
            assertTrue(todos.get(0).usuario().isEmpty());
        }
    }

    @Nested
    @DisplayName("Proteções no banco")
    class Protecoes {

        void sql(String comando) throws SQLException {
            try (Connection c = amb.banco.conectar(); Statement st = c.createStatement()) {
                st.executeUpdate(comando);
            }
        }

        @Test
        void auditoriaImutavelEUsuariosNaoExcluidos() {
            assertTrue(assertThrows(SQLException.class, () -> sql("UPDATE auditoria SET motivo = 'x'"))
                    .getMessage().contains("não pode ser alterada"));
            assertTrue(assertThrows(SQLException.class, () -> sql("DELETE FROM auditoria"))
                    .getMessage().contains("não pode ser excluída"));
            assertTrue(assertThrows(SQLException.class, () -> sql("DELETE FROM usuarios"))
                    .getMessage().contains("desative"));
            assertTrue(assertThrows(SQLException.class, () -> sql("UPDATE usuarios SET login = 'x', login_chave = 'x'"))
                    .getMessage().contains("não mudam"));
        }

        @Test
        void bancoTambemExigeUmAdministradorAtivo() {
            assertTrue(assertThrows(SQLException.class,
                    () -> sql("UPDATE usuarios SET ativo = 0 WHERE papel = 'ADMINISTRADOR'"))
                    .getMessage().contains("administrador ativo"));
        }

        @Test
        void senhaSoCodificada() {
            assertTrue(assertThrows(SQLException.class,
                    () -> sql("UPDATE usuarios SET senha = 'texto-puro' WHERE login = 'admin'"))
                    .getMessage().contains("CHECK"));
        }
    }
}

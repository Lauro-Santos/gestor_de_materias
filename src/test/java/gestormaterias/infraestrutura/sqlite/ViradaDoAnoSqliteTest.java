package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.AutoresDeOutroExercicio;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.numeracao.ConferenciaDoRelogio;
import gestormaterias.aplicacao.numeracao.ExercicioAConfirmar;
import gestormaterias.aplicacao.numeracao.RelogioAtrasado;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Virada do ano, relógio do computador e autores do ano novo (§2, APROVADO em 2026-12-20). */
class ViradaDoAnoSqliteTest {
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:15:00Z"));

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    String pl;
    String ana;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), agora::get); // confirma 2026
        adm = amb.adm;
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    Materia protocolar(String autor) {
        return amb.s.materias().protocolar(adm, pl, "Dispõe sobre a praça", List.of(autor));
    }

    void avancar(Duration d) {
        agora.set(agora.get().plus(d));
    }

    int reservasPendentes() throws Exception {
        try (Connection c = amb.banco.conectar(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT count(*) FROM numeracoes WHERE estado = 'RESERVADA'")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    List<EventoDeAuditoria> eventos(AcaoAuditada acao) {
        return amb.s.auditoria().listar(amb.suporte, FiltroDeAuditoria.recentes(500)).stream()
                .filter(e -> e.acao() == acao).toList();
    }

    @Test
    @DisplayName("primeiro protocolo do ano novo pede a confirmação da data, auditada; os seguintes não")
    void primeiroProtocoloDoAno() throws Exception {
        protocolar(ana);
        agora.set(Instant.parse("2027-01-04T11:00:00Z")); // 04/01/2027 08:00 no fuso institucional
        String ana27 = amb.s.autores().cadastrar(adm, 2027, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        assertTrue(amb.s.materias().precisaConfirmarExercicio(adm));
        ExercicioAConfirmar e = assertThrows(ExercicioAConfirmar.class, () -> protocolar(ana27));
        assertEquals(2027, e.exercicio());
        assertTrue(e.getMessage().contains("2027-01-04T08:00-03:00"), e.getMessage());
        assertEquals(0, reservasPendentes(), "nada reservado");

        ErroDeDominio errado = assertThrows(ErroDeDominio.class, () -> amb.s.materias().confirmarExercicio(adm, 2026));
        assertTrue(errado.getMessage().contains("2027"), errado.getMessage());

        amb.s.materias().confirmarExercicio(adm, 2027);
        EventoDeAuditoria ev = eventos(AcaoAuditada.EXERCICIO_CONFIRMADO).getFirst();
        assertEquals("2027", ev.depois().get("exercício"));
        assertEquals("2027-01-04T08:00-03:00", ev.depois().get("data e hora do computador"));
        assertEquals("admin", ev.usuarioLogin());

        Materia m = protocolar(ana27);
        assertEquals("PL 001/2027", m.vigente().identificacao());
        assertEquals("001/2027", m.vigente().protocoloGeral());
        avancar(Duration.ofDays(1));
        assertFalse(amb.s.materias().precisaConfirmarExercicio(adm));
        assertEquals("PL 002/2027", protocolar(ana27).vigente().identificacao());
        amb.s.materias().confirmarExercicio(adm, 2027); // já tem protocolo: nada a fazer, sem auditoria
        assertEquals(1, eventos(AcaoAuditada.EXERCICIO_CONFIRMADO).stream()
                .filter(x -> "2027".equals(x.depois().get("exercício"))).count());
    }

    @Test
    @DisplayName("confirmar o ano exige permissão de protocolar")
    void confirmarExigePermissao() {
        Sessao consulta = amb.operador("leitora", Permissao.CONSULTAR);
        agora.set(Instant.parse("2027-01-04T11:00:00Z"));
        assertThrows(AcessoNegado.class, () -> amb.s.materias().confirmarExercicio(consulta, 2027));
        Sessao protocolista = amb.operador("protocolista", Permissao.PROTOCOLAR);
        amb.s.materias().confirmarExercicio(protocolista, 2027);
        assertFalse(amb.s.materias().precisaConfirmarExercicio(protocolista));
    }

    @Test
    @DisplayName("relógio que voltou no tempo bloqueia protocolo, correção e cancelamento; folga de 5 minutos")
    void relogioAtrasado() throws Exception {
        Materia m = protocolar(ana);
        Instant depoisDoProtocolo = agora.get();
        agora.set(depoisDoProtocolo.minus(Duration.ofHours(3)));
        RelogioAtrasado e = assertThrows(RelogioAtrasado.class, () -> protocolar(ana));
        assertTrue(e.getMessage().contains("2026-12-15T10:15-03:00"), e.getMessage());
        assertEquals(0, reservasPendentes());
        assertThrows(RelogioAtrasado.class, () -> amb.s.materias().corrigir(adm, Ambiente.SENHA, m.id(),
                Correcao.motivo("ementa errada").ementa("Dispõe sobre a Praça Central").montar()));
        assertThrows(RelogioAtrasado.class,
                () -> amb.s.materias().cancelar(adm, Ambiente.SENHA, m.id(), "em duplicidade"));
        assertThrows(RelogioAtrasado.class, () -> amb.s.materias().confirmarExercicio(adm, 2026));

        // Entrar no sistema com o relógio atrasado grava auditoria, mas não desarma a conferência.
        amb.s.identidade().entrar("admin", Ambiente.SENHA);
        assertThrows(RelogioAtrasado.class, () -> protocolar(ana));

        agora.set(depoisDoProtocolo.minus(ConferenciaDoRelogio.TOLERANCIA).plusSeconds(1)); // acerto pequeno
        assertEquals("PL 002/2026", protocolar(ana).vigente().identificacao());
    }

    @Test
    @DisplayName("relógio que esteve adiantado: só o suporte reconhece o acerto, com senha e motivo")
    void relogioAdiantado() throws Exception {
        Instant certo = agora.get();
        agora.set(Instant.parse("2030-06-01T12:00:00Z")); // relógio adiantado por engano
        amb.s.identidade().entrar("admin", Ambiente.SENHA); // grava auditoria em 2030
        agora.set(certo.plus(Duration.ofMinutes(10))); // relógio acertado
        assertThrows(RelogioAtrasado.class, () -> protocolar(ana));

        Sessao op = amb.operador("op-protocolo", Permissao.PROTOCOLAR);
        Sessao suporte = amb.suporte;
        assertThrows(AcessoNegado.class, () -> amb.s.materias().reconhecerAcertoDoRelogio(op, Ambiente.SENHA, "acerto"));
        assertThrows(AcessoNegado.class, () -> amb.s.materias().reconhecerAcertoDoRelogio(adm, Ambiente.SENHA, "acerto"),
                "só o suporte (APROVADO em 2026-12-21)");
        assertThrows(ErroDeDominio.class, () -> amb.s.materias().reconhecerAcertoDoRelogio(suporte, Ambiente.SENHA, " "));
        assertThrows(ErroDeDominio.class,
                () -> amb.s.materias().reconhecerAcertoDoRelogio(suporte, "senha errada", "relógio acertado"));
        assertThrows(RelogioAtrasado.class, () -> protocolar(ana));

        amb.s.materias().reconhecerAcertoDoRelogio(suporte, Ambiente.SENHA, "relógio estava em 2030; acertado pelo suporte");
        EventoDeAuditoria ev = eventos(AcaoAuditada.ACERTO_DO_RELOGIO_RECONHECIDO).getFirst();
        assertEquals("2030-06-01T09:00-03:00", ev.antes().get("data mais alta registrada"));
        assertEquals("relógio estava em 2030; acertado pelo suporte", ev.motivo());
        Materia m = protocolar(ana);
        assertEquals("PL 001/2026", m.vigente().identificacao());

        // A conferência continua valendo para o que vier depois do acerto.
        agora.set(agora.get().minus(Duration.ofHours(1)));
        assertThrows(RelogioAtrasado.class, () -> protocolar(ana));
    }

    @Test
    @DisplayName("rascunho de dezembro protocolado em janeiro: sugere os autores de mesmo nome do ano novo")
    void rascunhoDeDezembroProtocoladoEmJaneiro() throws Exception {
        String beto = amb.s.autores().cadastrar(adm, 2026, "Vereador Beto Sá", NaturezaAutor.PESSOA).id();
        Rascunho r = amb.s.rascunhos().importar(adm, Pdfs.criar(pasta.resolve("Praca.pdf"), 1, "Praca")).rascunho();
        amb.s.rascunhos().salvar(adm, r.id(), pl, "Dispõe sobre a praça", List.of(ana, beto));
        agora.set(Instant.parse("2027-01-04T11:00:00Z"));
        amb.s.materias().confirmarExercicio(adm, 2027);

        // Sem cadastro de 2027: nenhuma sugestão.
        AutoresDeOutroExercicio sem = assertThrows(AutoresDeOutroExercicio.class,
                () -> amb.s.materias().protocolar(adm, r.id()));
        assertEquals(Optional.empty(), sem.autoresSugeridos());
        assertTrue(sem.getMessage().contains("cadastre ou copie os autores para 2027"), sem.getMessage());

        // Ana cadastrada em 2027 com outra grafia; Beto cadastrado e desativado.
        String ana27 = amb.s.autores().cadastrar(adm, 2027, "VEREADORA ANA LIMA", NaturezaAutor.PESSOA).id();
        String beto27 = amb.s.autores().cadastrar(adm, 2027, "Vereador Beto Sa", NaturezaAutor.PESSOA).id();
        amb.s.autores().ativar(adm, beto27, false);
        AutoresDeOutroExercicio parcial = assertThrows(AutoresDeOutroExercicio.class,
                () -> amb.s.materias().protocolar(adm, r.id()));
        assertEquals(Optional.of(ana27), parcial.trocas().get(0).sugeridoId());
        assertEquals(Optional.empty(), parcial.trocas().get(1).sugeridoId(), "inativo não é sugerido");
        assertEquals(Optional.empty(), parcial.autoresSugeridos());

        amb.s.autores().ativar(adm, beto27, true);
        AutoresDeOutroExercicio e = assertThrows(AutoresDeOutroExercicio.class,
                () -> amb.s.materias().protocolar(adm, r.id()));
        assertEquals(2027, e.exercicio());
        assertEquals(Optional.of(List.of(ana27, beto27)), e.autoresSugeridos());
        assertEquals(2026, e.trocas().get(0).exercicioDoAutor());
        assertEquals(0, reservasPendentes(), "nada reservado");
        assertEquals(1, amb.s.rascunhos().abertos(adm).size(), "o rascunho continua aberto, sem troca automática");
        assertEquals(List.of(ana, beto), amb.s.rascunhos().abertos(adm).getFirst().autorIds());

        amb.s.rascunhos().salvar(adm, r.id(), pl, "Dispõe sobre a praça", e.autoresSugeridos().orElseThrow());
        Materia m = amb.s.materias().protocolar(adm, r.id());
        assertEquals("PL 001/2027", m.vigente().identificacao());
        assertEquals(List.of("VEREADORA ANA LIMA", "Vereador Beto Sa"),
                m.vigente().autores().stream().map(a -> a.nome()).toList());
    }

    @Test
    @DisplayName("fuso horário: só o suporte troca, só fusos do Brasil, com auditoria")
    void fuso() {
        assertEquals("America/Fortaleza", amb.s.instituicao().fusoConfigurado(adm).getId());
        assertThrows(AcessoNegado.class, () -> amb.s.instituicao().configurarFuso(adm, "America/Manaus"));
        assertThrows(ErroDeDominio.class, () -> amb.s.instituicao().configurarFuso(amb.suporte, "Europe/Lisbon"));
        assertThrows(ErroDeDominio.class, () -> amb.s.instituicao().configurarFuso(amb.suporte, "America/Fortaleza"));
        amb.s.instituicao().configurarFuso(amb.suporte, "America/Manaus");
        assertEquals("America/Manaus", amb.s.instituicao().fusoConfigurado(adm).getId());
        assertEquals("America/Fortaleza", amb.s.instituicao().fusoEmUso().getId(), "só na próxima abertura");
        EventoDeAuditoria ev = amb.s.auditoria().listar(amb.suporte,
                FiltroDeAuditoria.doRegistro(ObjetoAuditado.SISTEMA, "fuso_institucional")).getFirst();
        assertEquals(AcaoAuditada.FUSO_INSTITUCIONAL_CONFIGURADO, ev.acao());
        assertEquals("America/Fortaleza", ev.antes().get("fuso"));
        assertEquals("America/Manaus", ev.depois().get("fuso"));
    }
}

package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.CodigoDeRecuperacao.Tipo;
import gestormaterias.dominio.identidade.ContaBloqueada;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.PoliticaDeBloqueio;
import gestormaterias.dominio.identidade.SenhaIncorreta;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Recuperação de acesso com os códigos do suporte e da Câmara (§7, APROVADA em 2026-12-21). */
class RecuperacaoDeAcessoSqliteTest {
    static final String NOVA = "nova-senha-recuperada";

    @TempDir
    Path pasta;

    Instant agora = Instant.parse("2026-12-21T12:00:00Z");
    Ambiente amb;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), () -> agora);
    }

    String gerar(Sessao quem, Tipo tipo) {
        return amb.s.identidade().gerarCodigoDeRecuperacao(quem, Ambiente.SENHA, tipo);
    }

    List<EventoDeAuditoria> recentes() {
        return amb.s.auditoria().listar(amb.suporte, FiltroDeAuditoria.recentes(50));
    }

    @Test
    @DisplayName("quem gera cada código; avisos de código ausente; o código não vai para a auditoria")
    void gerar() {
        assertEquals(List.of(Tipo.CAMARA), amb.s.identidade().codigosDeRecuperacaoAusentes(amb.adm));
        assertEquals(List.of(Tipo.SUPORTE, Tipo.CAMARA), amb.s.identidade().codigosDeRecuperacaoAusentes(amb.suporte));

        assertThrows(AcessoNegado.class, () -> gerar(amb.adm, Tipo.SUPORTE), "só o suporte gera o do suporte");
        Sessao op = amb.operador("protocolista", Permissao.PROTOCOLAR);
        assertThrows(AcessoNegado.class, () -> gerar(op, Tipo.CAMARA));
        assertThrows(SenhaIncorreta.class,
                () -> amb.s.identidade().gerarCodigoDeRecuperacao(amb.adm, "senha-errada", Tipo.CAMARA));

        String camara = gerar(amb.adm, Tipo.CAMARA);
        String suporte = gerar(amb.suporte, Tipo.SUPORTE);
        assertEquals(List.of(), amb.s.identidade().codigosDeRecuperacaoAusentes(amb.suporte));
        EventoDeAuditoria ev = recentes().stream()
                .filter(e -> e.acao() == AcaoAuditada.CODIGO_DE_RECUPERACAO_GERADO).findFirst().orElseThrow();
        assertEquals("do suporte", ev.depois().get("código"));
        assertTrue(recentes().stream().noneMatch(e -> e.toString().contains(camara.replace("-", ""))
                || e.toString().contains(camara) || e.toString().contains(suporte)), "o código nunca é gravado");
    }

    @Test
    @DisplayName("o código da Câmara define a senha de um administrador, uma vez só")
    void recuperarAdministrador() {
        String codigo = gerar(amb.adm, Tipo.CAMARA);
        // Administrador com a conta bloqueada por senhas erradas.
        for (int i = 0; i < PoliticaDeBloqueio.TENTATIVAS; i++) {
            assertThrows(ErroDeDominio.class, () -> amb.s.identidade().entrar("admin", "errada-errada"));
        }
        assertThrows(ContaBloqueada.class, () -> amb.s.identidade().entrar("admin", Ambiente.SENHA));

        // Digitado em minúsculas, sem hífens.
        amb.s.identidade().recuperarAcesso(Tipo.CAMARA, codigo.toLowerCase().replace("-", ""), "admin", NOVA);
        Sessao s = amb.s.identidade().entrar("admin", NOVA);
        assertFalse(s.trocarSenha(), "a senha escolhida na recuperação é definitiva");
        assertThrows(SenhaIncorreta.class, () -> amb.s.identidade().entrar("admin", Ambiente.SENHA));
        assertTrue(recentes().stream().anyMatch(e -> e.acao() == AcaoAuditada.ACESSO_RECUPERADO
                && "admin".equals(e.usuarioLogin())));

        ErroDeDominio e = assertThrows(ErroDeDominio.class,
                () -> amb.s.identidade().recuperarAcesso(Tipo.CAMARA, codigo, "admin", "outra-senha-nova"));
        assertTrue(e.getMessage().contains("já foi usado"), e.getMessage());
        assertEquals(List.of(Tipo.CAMARA), amb.s.identidade().codigosDeRecuperacaoAusentes(s));
    }

    @Test
    @DisplayName("o código do suporte vale para o suporte; cada código só para o seu papel")
    void recuperarSuporte() {
        String sup = gerar(amb.suporte, Tipo.SUPORTE);
        String cam = gerar(amb.adm, Tipo.CAMARA);
        assertThrows(ErroDeDominio.class, () -> amb.s.identidade().recuperarAcesso(Tipo.CAMARA, cam, "suporte", NOVA),
                "código da Câmara não serve para o suporte");
        assertThrows(ErroDeDominio.class, () -> amb.s.identidade().recuperarAcesso(Tipo.SUPORTE, sup, "admin", NOVA));
        assertThrows(ErroDeDominio.class, () -> amb.s.identidade().recuperarAcesso(Tipo.SUPORTE, sup, "suporte", "suporte"),
                "senha nova segue as regras de senha");
        // Nenhuma tentativa acima consumiu os códigos.
        amb.s.identidade().recuperarAcesso(Tipo.SUPORTE, sup, "suporte", NOVA);
        assertEquals(Papel.SUPORTE, amb.s.identidade().entrar("suporte", NOVA).papel());
        amb.s.identidade().recuperarAcesso(Tipo.CAMARA, cam, "admin", NOVA);
        amb.s.identidade().entrar("admin", NOVA);
    }

    @Test
    @DisplayName("código novo invalida o anterior; conta desativada não é recuperada")
    void substituicaoEDesativada() {
        String velho = gerar(amb.adm, Tipo.CAMARA);
        String novo = gerar(amb.suporte, Tipo.CAMARA);
        assertThrows(SenhaIncorreta.class, () -> amb.s.identidade().recuperarAcesso(Tipo.CAMARA, velho, "admin", NOVA));

        amb.s.identidade().criar(amb.adm, "admin2", "Outra Administradora", Papel.ADMINISTRADOR, Set.of(),
                Ambiente.SENHA_TEMPORARIA);
        String id2 = amb.s.identidade().listar(amb.adm).stream().filter(u -> u.login().equals("admin2"))
                .findFirst().orElseThrow().id();
        amb.s.identidade().ativar(amb.adm, id2, false);
        assertThrows(AcessoNegado.class, () -> amb.s.identidade().recuperarAcesso(Tipo.CAMARA, novo, "admin2", NOVA));
        amb.s.identidade().recuperarAcesso(Tipo.CAMARA, novo, "admin", NOVA);
    }

    @Test
    @DisplayName("cinco códigos errados bloqueiam a recuperação por 15 minutos")
    void bloqueio() {
        String codigo = gerar(amb.adm, Tipo.CAMARA);
        for (int i = 0; i < PoliticaDeBloqueio.TENTATIVAS; i++) {
            assertThrows(SenhaIncorreta.class,
                    () -> amb.s.identidade().recuperarAcesso(Tipo.CAMARA, "2222-2222-2222-2222-2222-2222", "admin", NOVA));
        }
        assertThrows(ContaBloqueada.class, () -> amb.s.identidade().recuperarAcesso(Tipo.CAMARA, codigo, "admin", NOVA),
                "nem o código certo passa durante o bloqueio");
        String sup = gerar(amb.suporte, Tipo.SUPORTE);
        amb.s.identidade().recuperarAcesso(Tipo.SUPORTE, sup, "suporte", NOVA); // o bloqueio vale por tipo
        agora = agora.plus(PoliticaDeBloqueio.DURACAO).plus(Duration.ofSeconds(1));
        amb.s.identidade().recuperarAcesso(Tipo.CAMARA, codigo, "admin", NOVA);
        assertEquals(5, recentes().stream().filter(e -> e.acao() == AcaoAuditada.RECUPERACAO_RECUSADA).count());
    }
}

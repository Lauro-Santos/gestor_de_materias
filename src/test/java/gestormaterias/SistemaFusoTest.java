package gestormaterias;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.identidade.NovaConta;
import gestormaterias.aplicacao.identidade.Sessao;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Fuso da Câmara guardado no banco e aplicado na abertura (§2, APROVADO em 2026-12-20). */
class SistemaFusoTest {
    static final String SENHA = "senha-de-teste-1";

    @TempDir
    Path pasta;

    @Test
    @DisplayName("instalação nova pede a confirmação do ano; o fuso trocado vale na próxima abertura")
    void fusoNaProximaAbertura() {
        try (Sistema sis = Sistema.abrir(pasta)) {
            var s = sis.servicos();
            s.identidade().configurarPrimeiroAcesso(new NovaConta("suporte", "Suporte", SENHA),
                    new NovaConta("admin", "Administradora", SENHA));
            Sessao suporte = s.identidade().entrar("suporte", SENHA);
            assertTrue(s.materias().precisaConfirmarExercicio(suporte), "primeiro protocolo da instalação");
            assertEquals("America/Fortaleza", s.calendario().fuso().getId());
            s.instituicao().configurarFuso(suporte, "America/Rio_Branco");
            assertEquals("America/Fortaleza", s.calendario().fuso().getId());
        }
        try (Sistema sis = Sistema.abrir(pasta)) {
            assertEquals("America/Rio_Branco", sis.servicos().calendario().fuso().getId());
            assertEquals("America/Rio_Branco", sis.servicos().instituicao().fusoEmUso().getId());
        }
    }
}

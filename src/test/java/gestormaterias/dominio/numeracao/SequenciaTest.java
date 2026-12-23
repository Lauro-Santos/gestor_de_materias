package gestormaterias.dominio.numeracao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import gestormaterias.dominio.MotivoObrigatorio;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SequenciaTest {
    static final Instant AGORA = Instant.parse("2026-12-15T13:00:00Z");

    static Atribuicao protocolar(Sequencia seq, String materia) {
        Atribuicao a = seq.reservarAutomatico(materia, AGORA);
        return seq.confirmar(a.id(), AGORA);
    }

    static List<Integer> numeros(Sequencia seq) {
        return seq.atribuicoes().stream().map(Atribuicao::numero).toList();
    }

    @Nested
    @DisplayName("Critérios de aceitação")
    class Criterios {

        @Test
        @DisplayName("AC01: geral avança em ambos; cada tipo tem sequência própria")
        void ac01() {
            Sequencia geral = new Sequencia(Escopo.geral(2026));
            Sequencia pl = new Sequencia(Escopo.materia(2026, "PL"));
            Sequencia req = new Sequencia(Escopo.materia(2026, "REQ"));
            record Caso(String materia, Sequencia tipo) {}
            for (Caso c : List.of(new Caso("m1", pl), new Caso("m2", req), new Caso("m3", pl),
                    new Caso("m4", req), new Caso("m5", req))) {
                protocolar(geral, c.materia());
                protocolar(c.tipo(), c.materia());
            }
            assertEquals(List.of(1, 2, 3, 4, 5), numeros(geral));
            assertEquals(List.of(1, 2), numeros(pl));
            assertEquals(List.of(1, 2, 3), numeros(req));
        }

        @Test
        @DisplayName("AC02: virada de ano reinicia sem alterar o histórico")
        void ac02() {
            Sequencia s2026 = new Sequencia(Escopo.geral(2026));
            for (String m : List.of("a", "b", "c")) {
                protocolar(s2026, m);
            }
            List<String> antes = s2026.atribuicoes().stream().map(Atribuicao::toString).toList();

            Sequencia s2027 = new Sequencia(Escopo.geral(2027));
            assertEquals(1, protocolar(s2027, "d").numero());
            assertEquals(antes, s2026.atribuicoes().stream().map(Atribuicao::toString).toList());
            assertEquals(3, s2026.maiorAtribuido());
        }

        @Test
        @DisplayName("AC03: cancelar preserva histórico e o número cancelado é o próximo automático")
        void ac03Cancelar() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            protocolar(seq, "m1");
            Atribuicao m2 = protocolar(seq, "m2");
            protocolar(seq, "m3");

            seq.liberar(m2.id(), "cancelamento", AGORA);

            assertEquals(EstadoAtribuicao.LIBERADA, m2.estado());
            assertEquals("cancelamento", m2.motivoEncerramento().orElseThrow());
            assertEquals(2, seq.proximoAutomatico(), "o menor número livre é reutilizado");
            assertEquals(List.of(2), seq.numerosLivresParaReuso());
            Atribuicao m4 = protocolar(seq, "m4");
            assertEquals(2, m4.numero());
            assertEquals(EstadoAtribuicao.LIBERADA, m2.estado(), "o histórico do número fica");
            assertEquals(2, seq.historico(2).size());
            assertEquals(4, seq.proximoAutomatico(), "sem números livres, segue do maior");
        }

        @Test
        @DisplayName("AC03: reutilização manual exige motivo e cria novo vínculo")
        void ac03Reutilizar() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            protocolar(seq, "m1");
            Atribuicao antigo = protocolar(seq, "m2");
            seq.liberar(antigo.id(), "cancelamento", AGORA);

            assertThrows(MotivoObrigatorio.class, () -> seq.reservarManual(2, "m9", "  ", AGORA));

            Atribuicao novo = seq.reservarManual(2, "m9", "reutilização autorizada", AGORA);
            seq.confirmar(novo.id(), AGORA);

            assertNotEquals(antigo.id(), novo.id());
            assertEquals(OrigemAtribuicao.MANUAL, novo.origem());
            assertEquals(List.of("m2:LIBERADA", "m9:VIGENTE"),
                    seq.historico(2).stream().map(a -> a.materiaId() + ":" + a.estado()).toList());
            assertEquals(3, seq.proximoAutomatico());
        }
    }

    @Nested
    @DisplayName("Unicidade")
    class Unicidade {

        @Test
        void naoPermiteNumeroVigenteDuplicado() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            protocolar(seq, "m1");
            assertThrows(NumeroOcupado.class, () -> seq.reservarManual(1, "m2", "tentativa", AGORA));
        }

        @Test
        void naoPermiteReservarNumeroJaReservado() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            seq.reservarAutomatico("m1", AGORA);
            assertThrows(NumeroOcupado.class, () -> seq.reservarManual(1, "m2", "tentativa", AGORA));
            assertEquals(2, seq.reservarAutomatico("m2", AGORA).numero());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void numeroManualInvalido(int numero) {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            assertThrows(NumeroInvalido.class, () -> seq.reservarManual(numero, "m1", "motivo", AGORA));
        }

        @Test
        void materiaNaoTemDoisNumerosVigentesNoMesmoEscopo() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            protocolar(seq, "m1");
            Atribuicao nova = seq.reservarManual(10, "m1", "correção", AGORA);
            assertThrows(TransicaoInvalida.class, () -> seq.confirmar(nova.id(), AGORA));
        }

        @Test
        void correcaoDeNumeroLiberaAntigoEConfirmaNovo() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            Atribuicao antigo = protocolar(seq, "m1");
            Atribuicao novo = seq.reservarManual(7, "m1", "correção", AGORA);
            seq.liberar(antigo.id(), "correção para 7", AGORA);
            seq.confirmar(novo.id(), AGORA);

            assertSame(novo, seq.vigenteDaMateria("m1").orElseThrow());
            assertEquals(7, seq.maiorAtribuido());
            assertEquals(1, seq.proximoAutomatico(), "o menor livre vem antes do maior + 1");
            assertEquals(List.of(1, 2, 3, 4, 5, 6), seq.numerosLivresParaReuso());
        }
    }

    @Nested
    @DisplayName("Reservas")
    class Reservas {

        @Test
        void reservaDescartadaQueEraAUltimaNaoViraLacuna() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            protocolar(seq, "m1");
            Atribuicao r = seq.reservarAutomatico("m2", AGORA);
            seq.descartarReserva(r.id(), "reserva não consolidada", AGORA);

            assertEquals(EstadoAtribuicao.DESCARTADA, r.estado());
            assertEquals(1, seq.maiorAtribuido());
            assertEquals(2, seq.proximoAutomatico());
        }

        @Test
        void reservaDescartadaAbaixoDeConfirmadaEOProximoAutomatico() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            Atribuicao r1 = seq.reservarAutomatico("m1", AGORA);
            Atribuicao r2 = seq.reservarAutomatico("m2", AGORA);
            seq.confirmar(r2.id(), AGORA);
            seq.descartarReserva(r1.id(), "reserva não consolidada", AGORA);

            assertEquals(1, seq.proximoAutomatico());
            assertEquals(List.of(1), seq.numerosLivresParaReuso());
        }

        @Test
        void reservaNaoConsomeMaiorAtribuido() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            seq.reservarAutomatico("m1", AGORA);
            assertEquals(0, seq.maiorAtribuido());
        }

        @Test
        void materiaNaoTemDuasReservasPendentes() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            seq.reservarAutomatico("m1", AGORA);
            assertThrows(TransicaoInvalida.class, () -> seq.reservarAutomatico("m1", AGORA));
        }

        @Test
        void transicoesInvalidas() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            Atribuicao vigente = protocolar(seq, "m1");
            assertThrows(TransicaoInvalida.class, () -> seq.confirmar(vigente.id(), AGORA));
            assertThrows(TransicaoInvalida.class, () -> seq.descartarReserva(vigente.id(), "x", AGORA));
            Atribuicao r = seq.reservarAutomatico("m2", AGORA);
            assertThrows(TransicaoInvalida.class, () -> seq.liberar(r.id(), "motivo", AGORA));
        }

        @Test
        void liberarExigeMotivo() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            Atribuicao a = protocolar(seq, "m1");
            assertThrows(MotivoObrigatorio.class, () -> seq.liberar(a.id(), "", AGORA));
            assertEquals(EstadoAtribuicao.VIGENTE, a.estado());
        }

        @Test
        void atribuicaoInexistente() {
            Sequencia seq = new Sequencia(Escopo.geral(2026));
            assertThrows(AtribuicaoInexistente.class, () -> seq.confirmar("nao-existe", AGORA));
        }
    }

    @Nested
    @DisplayName("Reconstituição a partir da persistência")
    class Reconstituicao {
        final Escopo e = Escopo.geral(2026);

        Atribuicao atrib(Escopo escopo, int numero, String materia, EstadoAtribuicao estado) {
            return new Atribuicao(materia + "-" + numero, escopo, numero, materia, OrigemAtribuicao.AUTOMATICA,
                    null, estado, AGORA, AGORA, null, null);
        }

        @Test
        void valida() {
            Sequencia seq = Sequencia.reconstituir(e, 3, List.of(
                    atrib(e, 1, "m1", EstadoAtribuicao.VIGENTE),
                    atrib(e, 2, "m2", EstadoAtribuicao.LIBERADA),
                    atrib(e, 2, "m3", EstadoAtribuicao.VIGENTE),
                    atrib(e, 3, "m4", EstadoAtribuicao.VIGENTE)));
            assertEquals(4, seq.proximoAutomatico());
        }

        @Test
        void rejeitaDuplicidadeVigente() {
            assertThrows(InvarianteViolada.class, () -> Sequencia.reconstituir(e, 1, List.of(
                    atrib(e, 1, "m1", EstadoAtribuicao.VIGENTE),
                    atrib(e, 1, "m2", EstadoAtribuicao.VIGENTE))));
        }

        @Test
        void rejeitaContadorAbaixoDeConfirmado() {
            assertThrows(InvarianteViolada.class,
                    () -> Sequencia.reconstituir(e, 1, List.of(atrib(e, 5, "m1", EstadoAtribuicao.VIGENTE))));
        }

        @Test
        void rejeitaOutroEscopo() {
            Escopo outro = Escopo.materia(2026, "PL");
            assertThrows(InvarianteViolada.class,
                    () -> Sequencia.reconstituir(e, 1, List.of(atrib(outro, 1, "m1", EstadoAtribuicao.VIGENTE))));
        }
    }

    @Nested
    @DisplayName("Escopo e formato")
    class EscopoEFormato {

        @Test
        void escopoInvalido() {
            assertThrows(IllegalArgumentException.class, () -> Escopo.geral(26));
            assertThrows(IllegalArgumentException.class, () -> Escopo.materia(2026, " "));
            assertThrows(IllegalArgumentException.class, () -> Escopo.materia(2026, null));
        }

        @Test
        void formatar() {
            assertEquals("001/2026", FormatoNumero.formatar(1, 2026, null));
            assertEquals("PL 012/2026", FormatoNumero.formatar(12, 2026, "PL"));
            assertEquals("REQ 1234/2026", FormatoNumero.formatar(1234, 2026, "REQ"));
            assertEquals("5/2026", FormatoNumero.formatar(5, 2026, null, 1));
        }
    }
}

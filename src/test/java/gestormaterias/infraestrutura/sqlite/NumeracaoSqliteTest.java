package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.numeracao.ReservaDeNumeros;
import gestormaterias.aplicacao.numeracao.ServicoDeNumeracao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.EstadoAtribuicao;
import gestormaterias.dominio.numeracao.Sequencia;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NumeracaoSqliteTest {
    static final Relogio RELOGIO = () -> Instant.parse("2026-12-15T13:00:00Z");

    @TempDir
    Path pasta;

    Path arquivo;
    BancoSqlite banco;
    UnidadeDeTrabalhoSqlite uow;
    ServicoDeNumeracao servico;

    final java.util.Map<String, String> tipos = new java.util.HashMap<>();

    /** Identificador do tipo cadastrado com a sigla informada. */
    String tipo(String sigla) {
        return tipos.get(sigla);
    }

    @BeforeEach
    void preparar() {
        abrir();
        cadastrarTipos();
    }

    void cadastrarTipos() {
        var servicoTipos = new gestormaterias.aplicacao.cadastros.ServicoDeTipos(uow, RELOGIO);
        tipos.put("PL", servicoTipos.cadastrar("Projeto de Lei", "PL", null).id());
        tipos.put("REQ", servicoTipos.cadastrar("Requerimento", "REQ", null).id());
    }

    void abrir() {
        arquivo = pasta.resolve("dados/protocolo.db");
        banco = BancoSqlite.abrir(arquivo);
        uow = new UnidadeDeTrabalhoSqlite(banco);
        servico = new ServicoDeNumeracao(uow, RELOGIO, CalendarioInstitucional.padrao());
    }

    /** Simula fechar e reabrir o aplicativo sobre o mesmo arquivo. */
    void reiniciar() {
        abrir();
    }

    ReservaDeNumeros protocolar(String materia, String tipo) {
        ReservaDeNumeros r = servico.reservar(materia, tipo);
        servico.confirmar(r);
        return r;
    }

    Sequencia carregar(Escopo e) {
        return uow.executar(r -> r.sequencias().carregar(e));
    }

    @Nested
    @DisplayName("Persistência")
    class Persistencia {

        @Test
        @DisplayName("AC01 persistido: geral e tipos avançam de forma independente, inclusive após reiniciar")
        void ac01ComReinicio() {
            assertEquals(1, protocolar("m1", tipo("PL")).numeroGeral());
            assertEquals(2, protocolar("m2", tipo("REQ")).numeroGeral());
            reiniciar();
            ReservaDeNumeros r3 = protocolar("m3", tipo("PL"));
            assertEquals(3, r3.numeroGeral());
            assertEquals(2, r3.numeroMateria());
            assertEquals(1, carregar(Escopo.materia(2026, tipo("REQ"))).maiorAtribuido());
        }

        @Test
        @DisplayName("ida e volta preserva todos os campos da atribuição")
        void idaEVolta() {
            uow.executar(r -> {
                Sequencia s = r.sequencias().carregar(Escopo.geral(2026));
                Atribuicao a = s.reservarAutomatico("m1", RELOGIO.agora());
                s.confirmar(a.id(), RELOGIO.agora());
                s.liberar(a.id(), "cancelamento", RELOGIO.agora());
                Atribuicao b = s.reservarManual(1, "m2", "reutilização autorizada", RELOGIO.agora());
                s.confirmar(b.id(), RELOGIO.agora());
                r.sequencias().salvar(s);
                return null;
            });
            reiniciar();
            List<Atribuicao> h = carregar(Escopo.geral(2026)).historico(1);
            assertEquals(2, h.size());
            assertEquals(EstadoAtribuicao.LIBERADA, h.get(0).estado());
            assertEquals("cancelamento", h.get(0).motivoEncerramento().orElseThrow());
            assertEquals("reutilização autorizada", h.get(1).motivo().orElseThrow());
            assertEquals(EstadoAtribuicao.VIGENTE, h.get(1).estado());
            assertEquals(RELOGIO.agora(), h.get(1).confirmadaEm().orElseThrow());
        }

        @Test
        @DisplayName("correção de número (liberar antigo e confirmar novo) grava na ordem certa")
        void correcao() {
            protocolar("m1", tipo("PL"));
            uow.executar(r -> {
                Sequencia s = r.sequencias().carregar(Escopo.geral(2026));
                Atribuicao antigo = s.vigenteDaMateria("m1").orElseThrow();
                Atribuicao novo = s.reservarManual(5, "m1", "correção", RELOGIO.agora());
                s.liberar(antigo.id(), "correção para 5", RELOGIO.agora());
                s.confirmar(novo.id(), RELOGIO.agora());
                r.sequencias().salvar(s);
                return null;
            });
            Sequencia s = carregar(Escopo.geral(2026));
            assertEquals(5, s.vigenteDaMateria("m1").orElseThrow().numero());
            assertEquals(6, s.proximoAutomatico());
        }

        @Test
        @DisplayName("AC02: exercício vem do relógio no fuso da Câmara; numeração reinicia na virada")
        void viradaDeAnoPeloFuso() {
            java.util.concurrent.atomic.AtomicReference<Instant> agora =
                    new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2027-01-01T02:30:00Z"));
            ServicoDeNumeracao s = new ServicoDeNumeracao(uow, agora::get, CalendarioInstitucional.padrao());
            String pl = tipo("PL");
            ReservaDeNumeros r1 = s.reservar("m1", pl); // 23:30 de 31/12/2026 em Brasília
            s.confirmar(r1);
            assertEquals(2026, r1.escopoGeral().exercicio());

            agora.set(Instant.parse("2027-01-01T03:30:00Z")); // 00:30 de 01/01/2027
            ReservaDeNumeros r2 = s.reservar("m2", pl);
            assertEquals(2027, r2.escopoGeral().exercicio());
            assertEquals(1, r2.numeroGeral());
            assertEquals(1, r2.numeroMateria());
        }

        @Test
        @DisplayName("migrações não são reaplicadas ao reabrir")
        void reabrirNaoRecria() {
            protocolar("m1", tipo("PL"));
            reiniciar();
            reiniciar();
            assertEquals(2, servico.reservar("m2", tipo("PL")).numeroGeral());
        }
    }

    @Nested
    @DisplayName("Atomicidade e recuperação")
    class Recuperacao {

        @Test
        @DisplayName("falha no meio da transação não grava nada")
        void falhaDesfazTudo() {
            assertThrows(IllegalStateException.class, () -> uow.executar(r -> {
                Sequencia g = r.sequencias().carregar(Escopo.geral(2026));
                g.reservarAutomatico("m1", RELOGIO.agora());
                r.sequencias().salvar(g);
                throw new IllegalStateException("queda simulada antes de reservar o número do tipo");
            }));
            reiniciar();
            assertEquals(0, carregar(Escopo.geral(2026)).atribuicoes().size());
            assertEquals(1, servico.reservar("m1", tipo("PL")).numeroGeral());
        }

        @Test
        @DisplayName("AC13: queda após reservar e antes de confirmar; recuperação descarta sem criar lacuna")
        void quedaEntreReservaEConfirmacao() {
            protocolar("m1", tipo("PL"));
            servico.reservar("m2", tipo("PL")); // arquivos seriam gerados aqui; o aplicativo cai
            reiniciar();

            assertEquals(2, servico.descartarReservasPendentes("reserva não consolidada após reinício"));
            ReservaDeNumeros r = protocolar("m2", tipo("PL"));
            assertEquals(2, r.numeroGeral(), "o número não consolidado volta a ser o próximo");
            assertEquals(2, r.numeroMateria());
            assertEquals(0, servico.descartarReservasPendentes("nada pendente"));
        }

        @Test
        @DisplayName("operações simultâneas nunca recebem o mesmo número")
        void concorrencia() throws Exception {
            int total = 40;
            ExecutorService pool = Executors.newFixedThreadPool(8);
            try {
                List<Callable<ReservaDeNumeros>> tarefas = new ArrayList<>();
                for (int i = 0; i < total; i++) {
                    String materia = "m" + i;
                    String tipo = i % 2 == 0 ? tipo("PL") : tipo("REQ");
                    // cada thread usa sua própria instância, como dois processos sobre o mesmo arquivo
                    tarefas.add(() -> new ServicoDeNumeracao(
                            new UnidadeDeTrabalhoSqlite(BancoSqlite.abrir(arquivo)), RELOGIO,
                            CalendarioInstitucional.padrao())
                            .reservar(materia, tipo));
                }
                List<Integer> gerais = Collections.synchronizedList(new ArrayList<>());
                for (Future<ReservaDeNumeros> f : pool.invokeAll(tarefas)) {
                    gerais.add(f.get().numeroGeral());
                }
                assertEquals(total, gerais.stream().distinct().count());
                assertEquals(List.copyOf(java.util.stream.IntStream.rangeClosed(1, total).boxed().toList()),
                        gerais.stream().sorted().toList());
            } finally {
                pool.shutdownNow();
            }
        }
    }

    @Nested
    @DisplayName("Proteções no próprio banco (defesa em profundidade)")
    class Protecoes {

        void sql(String comando) throws SQLException {
            try (Connection c = banco.conectar(); Statement st = c.createStatement()) {
                st.executeUpdate(comando);
            }
        }

        void assertRecusa(String comando, String trecho) {
            SQLException e = assertThrows(SQLException.class, () -> sql(comando));
            assertTrue(e.getMessage().contains(trecho), e.getMessage());
        }

        @BeforeEach
        void dados() {
            protocolar("m1", tipo("PL"));
            protocolar("m2", tipo("PL"));
        }

        @Test
        void contadorNaoRetrocede() {
            assertRecusa("UPDATE sequencias SET maior_atribuido = 1", "não pode retroceder");
        }

        @Test
        void historicoNaoPodeSerExcluido() {
            assertRecusa("DELETE FROM numeracoes", "não pode ser excluído");
            assertRecusa("DELETE FROM sequencias", "não podem ser excluídas");
        }

        @Test
        void vinculoHistoricoImutavel() {
            assertRecusa("UPDATE numeracoes SET materia_id = 'outra'", "imutável");
            assertRecusa("UPDATE numeracoes SET numero = numero + 10", "imutável");
        }

        @Test
        void transicaoInvalida() {
            assertRecusa("UPDATE numeracoes SET estado = 'RESERVADA' WHERE materia_id = 'm1'", "transição");
        }

        @Test
        void numeroAtivoDuplicado() {
            assertRecusa("""
                    INSERT INTO numeracoes (id, sequencia_id, numero, materia_id, origem, motivo, estado, reservada_em)
                    SELECT 'x', id, 1, 'm9', 'MANUAL', 'teste', 'RESERVADA', '2026-12-15T13:00:00Z'
                    FROM sequencias WHERE tipo_id IS NULL
                    """, "UNIQUE");
        }

        @Test
        void manualSemMotivo() {
            assertRecusa("""
                    INSERT INTO numeracoes (id, sequencia_id, numero, materia_id, origem, estado, reservada_em)
                    SELECT 'x', id, 50, 'm9', 'MANUAL', 'RESERVADA', '2026-12-15T13:00:00Z'
                    FROM sequencias WHERE tipo_id IS NULL
                    """, "CHECK");
        }

        @Test
        void vigenteAcimaDoContador() {
            assertRecusa("""
                    INSERT INTO numeracoes (id, sequencia_id, numero, materia_id, origem, motivo, estado,
                                            reservada_em, confirmada_em)
                    SELECT 'x', id, 99, 'm9', 'MANUAL', 'teste', 'VIGENTE', '2026-12-15T13:00:00Z',
                           '2026-12-15T13:00:00Z'
                    FROM sequencias WHERE tipo_id IS NULL
                    """, "acima do contador");
        }
    }
}

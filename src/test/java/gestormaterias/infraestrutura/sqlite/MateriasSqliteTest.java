package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.cadastros.ServicoDeAutores;
import gestormaterias.aplicacao.cadastros.ServicoDeTipos;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.materias.ServicoDeMaterias;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.MotivoObrigatorio;
import gestormaterias.dominio.RegistroInativo;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.EstadoAtribuicao;
import gestormaterias.dominio.numeracao.NumeroOcupado;
import gestormaterias.dominio.numeracao.Sequencia;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MateriasSqliteTest {
    /** 15/12/2026 10:00 em Brasília. */
    final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T13:00:00Z"));
    final CalendarioInstitucional cal = CalendarioInstitucional.padrao();

    @TempDir
    Path pasta;

    Ambiente amb;
    BancoSqlite banco;
    UnidadeDeTrabalhoSqlite uow;
    Sessao adm;
    ServicoDeMaterias materias;
    ServicoDeTipos tipos;
    ServicoDeAutores autores;
    String pl;
    String req;
    String ana;
    String bruno;
    String mesa;

    @BeforeEach
    void preparar() {
        abrir();
        tipos = amb.s.tipos();
        autores = amb.s.autores();
        pl = tipos.cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = tipos.cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = autores.cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        bruno = autores.cadastrar(adm, 2026, "Vereador Bruno Costa", NaturezaAutor.PESSOA).id();
        mesa = autores.cadastrar(adm, 2026, "Mesa Diretora", NaturezaAutor.ORGAO).id();
    }

    void abrir() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), agora::get);
        banco = amb.banco;
        uow = amb.uow;
        adm = amb.adm;
        materias = amb.s.materias();
    }

    void reabrir() {
        abrir();
    }

    Materia protocolar(String tipo, String ementa, String... autoresIds) {
        return amb.protocolar(pasta, adm, tipo, ementa, List.of(autoresIds));
    }

    Sequencia sequencia(Escopo e) {
        return uow.ler(r -> r.sequencias().carregar(e));
    }

    @Nested
    @DisplayName("Protocolo")
    class Protocolo {

        @Test
        @DisplayName("cria a versão 1 com os dois números, autores em ordem e nomes da época")
        void protocolo() {
            Materia m = protocolar(pl, "  Dispõe sobre a   coleta seletiva. ", bruno, ana);
            VersaoDaMateria v = m.vigente();
            assertEquals(1, v.versao());
            assertEquals("PL 001/2026", v.identificacao());
            assertEquals("001/2026", v.protocoloGeral());
            assertEquals("Dispõe sobre a coleta seletiva.", v.ementa());
            assertEquals(List.of("Vereador Bruno Costa", "Vereadora Ana Lima"),
                    v.autores().stream().map(AutorDaVersao::nome).toList(), "a ordem informada é preservada");
            assertEquals(agora.get(), v.dataOficial());

            reabrir();
            Materia lida = materias.buscar(adm, m.id()).orElseThrow();
            assertEquals(v, lida.vigente());
            assertEquals(EstadoMateria.PROTOCOLADA, lida.estado());
        }

        @Test
        @DisplayName("AC01 com matérias: geral avança em todos os tipos; listagem em ordem de protocolo")
        void ac01() {
            protocolar(pl, "Lei A", ana);
            protocolar(req, "Requerimento A", bruno);
            protocolar(pl, "Lei B", mesa);
            List<String> ids = materias.listar(adm, 2026).stream()
                    .map(m -> m.vigente().protocoloGeral() + " " + m.vigente().identificacao()).toList();
            assertEquals(List.of("001/2026 PL 001/2026", "002/2026 REQ 001/2026", "003/2026 PL 002/2026"), ids);
            assertTrue(materias.listar(adm, 2027).isEmpty());
        }

        @Test
        @DisplayName("dados inválidos são recusados antes de reservar números")
        void validacoes() {
            String outroAno = autores.cadastrar(adm, 2027, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
            autores.ativar(adm, mesa, false);
            tipos.ativar(adm, req, false);

            assertThrows(ErroDeDominio.class, () -> protocolar(pl, "   ", ana));
            assertThrows(ErroDeDominio.class, () -> protocolar(pl, "Ementa"));
            assertThrows(ErroDeDominio.class, () -> protocolar(pl, "Ementa", ana, ana));
            assertThrows(ErroDeDominio.class, () -> protocolar(pl, "Ementa", outroAno));
            assertThrows(RegistroInativo.class, () -> protocolar(pl, "Ementa", mesa));
            assertThrows(RegistroInativo.class, () -> protocolar(req, "Ementa", ana));

            assertTrue(sequencia(Escopo.geral(2026)).atribuicoes().isEmpty(), "nenhum número foi reservado");
            assertEquals("PL 001/2026", protocolar(pl, "Ementa", ana).vigente().identificacao());
        }

        @Test
        @DisplayName("falha ao gravar a matéria descarta a reserva; o número volta a ser o próximo")
        void falhaNaSegundaEtapa() {
            AtomicInteger chamadas = new AtomicInteger();
            UnidadeDeTrabalho falhaNaSegunda = new UnidadeDeTrabalho() {
                @Override
                public <T> T executar(Function<Repositorios, T> trabalho) {
                    if (chamadas.incrementAndGet() == 2) {
                        throw new IllegalStateException("falha simulada ao gravar a matéria");
                    }
                    return uow.executar(trabalho);
                }

                @Override
                public <T> T ler(Function<Repositorios, T> consulta) {
                    return uow.ler(consulta);
                }
            };
            ServicoDeMaterias comFalha = Ambiente.servicos(falhaNaSegunda, agora::get, amb.armazem).materias();
            String rascunho = amb.prepararRascunho(pasta, adm, pl, "Ementa", List.of(ana));
            assertThrows(IllegalStateException.class, () -> comFalha.protocolar(adm, rascunho));

            assertTrue(materias.listar(adm, 2026).isEmpty());
            assertTrue(sequencia(Escopo.geral(2026)).atribuicoes().stream()
                    .allMatch(a -> a.estado() == EstadoAtribuicao.DESCARTADA));
            assertEquals("001/2026", protocolar(pl, "Ementa", ana).vigente().protocoloGeral());
        }
    }

    @Nested
    @DisplayName("Correção (AC11)")
    class Correcoes {

        @Test
        @DisplayName("ementa: nova versão com motivo; versão anterior intacta")
        void ementa() {
            Materia m = protocolar(pl, "Ementa original", ana);
            agora.set(agora.get().plusSeconds(60));
            Materia c = materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("erro de digitação").ementa("Ementa corrigida").montar());

            assertEquals(2, c.versoes().size());
            VersaoDaMateria v2 = c.vigente();
            assertEquals(Set.of(CampoCorrigivel.EMENTA), v2.camposAlterados());
            assertEquals("erro de digitação", v2.motivoDaCorrecao().orElseThrow());
            assertEquals("Ementa original", c.versoes().getFirst().ementa());
            assertEquals(m.vigente().dataOficial(), v2.dataOficial(), "data oficial não muda sem pedido");
            assertEquals(m.vigente().protocoloGeral(), v2.protocoloGeral());

            reabrir();
            assertEquals(c.versoes(), materias.buscar(adm, m.id()).orElseThrow().versoes());
        }

        @Test
        @DisplayName("motivo é obrigatório e correção sem mudança é recusada")
        void motivoEMudanca() {
            Materia m = protocolar(pl, "Ementa", ana);
            assertThrows(MotivoObrigatorio.class,
                    () -> materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo(" ").ementa("Outra").montar()));
            assertThrows(ErroDeDominio.class,
                    () -> materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("nada").ementa(" Ementa ").montar()));
            assertEquals(1, materias.buscar(adm, m.id()).orElseThrow().versoes().size());
        }

        @Test
        @DisplayName("autores: novo autor precisa estar ativo; autor já vinculado e depois desativado pode ficar")
        void autores() {
            Materia m = protocolar(pl, "Ementa", ana);
            autores.ativar(adm, ana, false);
            autores.ativar(adm, mesa, false);
            assertThrows(RegistroInativo.class,
                    () -> materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("incluir").autores(List.of(ana, mesa)).montar()));
            Materia c = materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("incluir coautor").autores(List.of(ana, bruno)).montar());
            assertEquals(Set.of(CampoCorrigivel.AUTORES), c.vigente().camposAlterados());
            assertEquals(2, c.vigente().autores().size());
        }

        @Test
        @DisplayName("tipo: recebe o próximo número do novo tipo e libera o antigo para reutilização manual")
        void tipo() {
            protocolar(req, "Requerimento existente", bruno);
            Materia m = protocolar(pl, "Era para ser requerimento", ana);
            Materia c = materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("tipo errado").tipo(req).montar());

            VersaoDaMateria v2 = c.vigente();
            assertEquals("REQ 002/2026", v2.identificacao());
            assertEquals("Requerimento", v2.tipoNome());
            assertEquals(Set.of(CampoCorrigivel.TIPO, CampoCorrigivel.NUMERO_MATERIA), v2.camposAlterados());
            assertEquals(m.vigente().protocoloGeral(), v2.protocoloGeral(), "o protocolo geral não muda");
            assertEquals(List.of(1), sequencia(Escopo.materia(2026, pl)).numerosLivresParaReuso());
            assertEquals(1, sequencia(Escopo.materia(2026, pl)).proximoAutomatico(), "o número liberado é o próximo");
        }

        @Test
        @DisplayName("número geral: reutilização manual de número liberado; número em uso é recusado")
        void numeroManual() {
            Materia a = protocolar(pl, "A", ana);
            Materia b = protocolar(pl, "B", ana);
            Materia cMat = protocolar(pl, "C", ana);
            materias.cancelar(adm, Ambiente.SENHA, a.id(), "protocolado por engano");

            assertThrows(NumeroOcupado.class,
                    () -> materias.corrigir(adm, Ambiente.SENHA, cMat.id(), Correcao.motivo("x").numeroGeral(2).montar()));
            Materia c = materias.corrigir(adm, Ambiente.SENHA, cMat.id(), Correcao.motivo("reutilização autorizada").numeroGeral(1).montar());
            assertEquals("001/2026", c.vigente().protocoloGeral());
            assertEquals(Set.of(CampoCorrigivel.NUMERO_GERAL), c.vigente().camposAlterados());
            assertEquals(List.of(3), sequencia(Escopo.geral(2026)).numerosLivresParaReuso());
            assertEquals(3, sequencia(Escopo.geral(2026)).proximoAutomatico(), "o número liberado pela correção é o próximo");
            assertEquals("002/2026", materias.buscar(adm, b.id()).orElseThrow().vigente().protocoloGeral());
        }

        @Test
        @DisplayName("data oficial: dentro do exercício; não pode mudar de ano nem ir para o futuro")
        void dataOficial() {
            Materia m = protocolar(pl, "Ementa", ana);
            Instant ontem = agora.get().minusSeconds(86_400);
            Materia c = materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("data do recebimento").dataOficial(ontem).montar());
            assertEquals(ontem, c.vigente().dataOficial());

            assertThrows(ErroDeDominio.class, () -> materias.corrigir(adm, Ambiente.SENHA, m.id(),
                    Correcao.motivo("x").dataOficial(Instant.parse("2025-12-31T12:00:00Z")).montar()));
            assertThrows(ErroDeDominio.class, () -> materias.corrigir(adm, Ambiente.SENHA, m.id(),
                    Correcao.motivo("x").dataOficial(agora.get().plusSeconds(3600)).montar()));
        }

        @Test
        @DisplayName("renomear tipo ou autor depois não reescreve o histórico")
        void snapshot() {
            Materia m = protocolar(pl, "Ementa", ana);
            tipos.alterar(adm, pl, "Projeto de Lei Ordinária", "PLO", null);
            autores.alterar(adm, ana, "Vereadora Ana Lima Souza", NaturezaAutor.PESSOA);
            VersaoDaMateria v = materias.buscar(adm, m.id()).orElseThrow().vigente();
            assertEquals("Projeto de Lei", v.tipoNome());
            assertEquals("PL 001/2026", v.identificacao());
            assertEquals("Vereadora Ana Lima", v.autores().getFirst().nome());
        }
    }

    @Nested
    @DisplayName("Cancelamento")
    class Cancelamento {

        @Test
        @DisplayName("AC03: libera os dois números, é definitivo e preserva o histórico")
        void cancelar() {
            Materia m = protocolar(pl, "Ementa", ana);
            assertThrows(MotivoObrigatorio.class, () -> materias.cancelar(adm, Ambiente.SENHA, m.id(), ""));
            Materia c = materias.cancelar(adm, Ambiente.SENHA, m.id(), "duplicada");

            assertEquals(EstadoMateria.CANCELADA, c.estado());
            assertEquals(List.of(1), sequencia(Escopo.geral(2026)).numerosLivresParaReuso());
            assertEquals(List.of(1), sequencia(Escopo.materia(2026, pl)).numerosLivresParaReuso());
            assertThrows(ErroDeDominio.class, () -> materias.cancelar(adm, Ambiente.SENHA, m.id(), "de novo"));
            assertThrows(ErroDeDominio.class,
                    () -> materias.corrigir(adm, Ambiente.SENHA, m.id(), Correcao.motivo("x").ementa("y").montar()));

            Materia nova = protocolar(pl, "Ementa", ana);
            assertEquals("001/2026", nova.vigente().protocoloGeral(), "o protocolo cancelado é reutilizado");
            assertEquals("PL 001/2026", nova.vigente().identificacao(), "o número do tipo também");
            assertTrue(sequencia(Escopo.geral(2026)).numerosLivresParaReuso().isEmpty());
            reabrir();
            Materia lida = materias.buscar(adm, m.id()).orElseThrow();
            assertEquals("duplicada", lida.motivoCancelamento().orElseThrow());
            assertEquals(2, materias.listar(adm, 2026).size(), "canceladas continuam listadas");
        }
    }

    @Nested
    @DisplayName("Proteções no banco")
    class Protecoes {
        Materia m;

        @BeforeEach
        void dados() {
            m = protocolar(pl, "Ementa", ana);
        }

        void sql(String comando) throws SQLException {
            try (Connection c = banco.conectar(); Statement st = c.createStatement()) {
                st.executeUpdate(comando);
            }
        }

        void recusa(String comando, String trecho) {
            SQLException e = assertThrows(SQLException.class, () -> sql(comando));
            assertTrue(e.getMessage().contains(trecho), e.getMessage());
        }

        @Test
        void versoesImutaveisEMateriasNaoExcluidas() {
            recusa("UPDATE materia_versoes SET ementa = 'adulterada'", "imutáveis");
            recusa("UPDATE versao_autores SET autor_nome = 'outro'", "imutáveis");
            recusa("DELETE FROM versao_autores", "não podem ser excluídos");
            recusa("DELETE FROM materia_versoes", "não podem ser excluídas");
            recusa("DELETE FROM materias", "não podem ser excluídas");
        }

        @Test
        void canceladaNaoReativa() {
            materias.cancelar(adm, Ambiente.SENHA, m.id(), "teste");
            recusa("UPDATE materias SET estado = 'PROTOCOLADA', cancelada_em = NULL, motivo_cancelamento = NULL",
                    "não pode ser alterada nem reativada");
        }

        @Test
        void versaoComNumerosDeOutraMateriaERecusada() {
            Materia outra = protocolar(pl, "Outra", ana);
            VersaoDaMateria v = outra.vigente();
            recusa("INSERT INTO materia_versoes (materia_id, versao, exercicio, tipo_id, tipo_nome, numero_geral,"
                    + " atribuicao_geral_id, numero_materia, atribuicao_materia_id, ementa, data_oficial,"
                    + " campos_alterados, motivo, criada_em, documento_original, nome_arquivo_original,"
                    + " documento_protocolado, forma_entrega, selo) SELECT materia_id, 2, exercicio, tipo_id,"
                    + " tipo_nome, 2, '" + v.atribuicaoGeralId() + "', 2, '" + v.atribuicaoMateriaId()
                    + "', ementa, data_oficial, 'NUMERO_GERAL', 'teste', criada_em,"
                    + " documento_original, nome_arquivo_original, documento_protocolado, forma_entrega, selo"
                    + " FROM materia_versoes WHERE materia_id = '" + m.id() + "' AND versao = 1",
                    "não correspondem");
        }

        @Test
        void versaoVigenteSoAvancaUmaDeCadaVez() {
            recusa("UPDATE materias SET versao_vigente = 3", "só pode avançar");
            assertFalse(materias.buscar(adm, m.id()).orElseThrow().versoes().size() > 1);
        }
    }
}

package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.cadastros.ServicoDeAutores;
import gestormaterias.aplicacao.cadastros.ServicoDeTipos;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.numeracao.ServicoDeNumeracao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.RegistroInativo;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CadastrosSqliteTest {
    static final Relogio RELOGIO = () -> Instant.parse("2026-12-15T13:00:00Z");

    @TempDir
    Path pasta;

    Ambiente amb;
    BancoSqlite banco;
    ServicoDeTipos tipos;
    ServicoDeAutores autores;
    Sessao adm;

    @BeforeEach
    void abrir() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), RELOGIO);
        banco = amb.banco;
        tipos = amb.s.tipos();
        autores = amb.s.autores();
        adm = amb.adm;
    }

    @Nested
    @DisplayName("Tipos de matéria")
    class Tipos {

        @Test
        void cadastrarAlterarEListar() {
            TipoDeMateria pl = tipos.cadastrar(adm, "Projeto de Lei", "PL", "Proposições de lei ordinária");
            tipos.cadastrar(adm, "Indicação", null, null);
            tipos.alterar(adm, pl.id(), "Projeto de Lei Ordinária", "PLO", null);
            abrir();
            List<TipoDeMateria> lista = tipos.listar(adm, false);
            assertEquals(List.of("Indicação", "Projeto de Lei Ordinária"), lista.stream().map(TipoDeMateria::nome).toList());
            TipoDeMateria lido = lista.get(1);
            assertEquals("PLO", lido.sigla().orElseThrow());
            assertTrue(lido.descricao().isEmpty());
            assertEquals(pl.id(), lido.id(), "o identificador interno não muda");
        }

        @Test
        void nomeESiglaNaoSeRepetem() {
            TipoDeMateria pl = tipos.cadastrar(adm, "Projeto de Lei", "PL", null);
            assertThrows(RegistroDuplicado.class, () -> tipos.cadastrar(adm, "PROJETO DE LEI", "X", null));
            assertThrows(RegistroDuplicado.class, () -> tipos.cadastrar(adm, "Outro", "pl", null));
            TipoDeMateria req = tipos.cadastrar(adm, "Requerimento", "REQ", null);
            assertThrows(RegistroDuplicado.class, () -> tipos.alterar(adm, req.id(), "Requerimento", "PL", null));
            tipos.alterar(adm, pl.id(), "Projeto de Lei", "PL", "só a descrição mudou");
        }

        @Test
        void desativarImpedeNovosProtocolosSemApagarHistorico() {
            TipoDeMateria moc = tipos.cadastrar(adm, "Moção", "MOC", null);
            ServicoDeNumeracao numeracao = amb.s.numeracao();
            numeracao.confirmar(numeracao.reservar("m1", moc.id()));

            tipos.ativar(adm, moc.id(), false);
            assertThrows(RegistroInativo.class, () -> numeracao.reservar("m2", moc.id()));
            assertEquals(0, tipos.listar(adm, false).size());
            assertEquals(1, tipos.listar(adm, true).size());

            tipos.ativar(adm, moc.id(), true);
            assertEquals(2, numeracao.reservar("m2", moc.id()).numeroMateria());
        }

        @Test
        void numeracaoExigeTipoCadastrado() {
            ServicoDeNumeracao numeracao = amb.s.numeracao();
            assertThrows(RegistroInexistente.class, () -> numeracao.reservar("m1", "inexistente"));
        }
    }

    @Nested
    @DisplayName("Autores")
    class Autores {

        @Test
        void cadastroPorExercicio() {
            autores.cadastrar(adm, 2026, "Vereadora Maria Souza", NaturezaAutor.PESSOA);
            autores.cadastrar(adm, 2026, "Mesa Diretora", NaturezaAutor.ORGAO);
            autores.cadastrar(adm, 2027, "Vereadora Maria Souza", NaturezaAutor.PESSOA);
            assertEquals(List.of("Mesa Diretora", "Vereadora Maria Souza"),
                    autores.listar(adm, 2026, false).stream().map(Autor::nome).toList());
            assertEquals(1, autores.listar(adm, 2027, false).size());
            assertEquals(0, autores.listar(adm, 2025, true).size());
        }

        @Test
        void homonimoNoMesmoExercicioEBloqueado() {
            Autor a = autores.cadastrar(adm, 2026, "José da Silva", NaturezaAutor.PESSOA);
            assertThrows(RegistroDuplicado.class, () -> autores.cadastrar(adm, 2026, "JOSE  DA SILVA", NaturezaAutor.PESSOA));
            Autor b = autores.cadastrar(adm, 2026, "Poder Executivo", NaturezaAutor.ORGAO);
            assertThrows(RegistroDuplicado.class, () -> autores.alterar(adm, b.id(), "José da Silva", NaturezaAutor.PESSOA));
            autores.alterar(adm, a.id(), "José da Silva Filho", NaturezaAutor.PESSOA);
        }

        @Test
        void copiarSomenteOsEscolhidos() {
            Autor a = autores.cadastrar(adm, 2026, "Vereador A", NaturezaAutor.PESSOA);
            autores.cadastrar(adm, 2026, "Vereador B", NaturezaAutor.PESSOA);
            Autor mesa = autores.cadastrar(adm, 2026, "Mesa Diretora", NaturezaAutor.ORGAO);

            List<Autor> copiados = autores.copiar(adm, List.of(a.id(), mesa.id(), a.id()), 2027);

            assertEquals(2, copiados.size());
            assertEquals(List.of("Mesa Diretora", "Vereador A"),
                    autores.listar(adm, 2027, false).stream().map(Autor::nome).toList());
            assertEquals(3, autores.listar(adm, 2026, false).size(), "a origem não muda");
        }

        @Test
        void copiaComConflitoNaoCopiaNada() {
            Autor a = autores.cadastrar(adm, 2026, "Vereador A", NaturezaAutor.PESSOA);
            Autor b = autores.cadastrar(adm, 2026, "Vereador B", NaturezaAutor.PESSOA);
            autores.cadastrar(adm, 2027, "Vereador B", NaturezaAutor.PESSOA);

            assertThrows(RegistroDuplicado.class, () -> autores.copiar(adm, List.of(a.id(), b.id()), 2027));
            assertEquals(List.of("Vereador B"), autores.listar(adm, 2027, true).stream().map(Autor::nome).toList());
        }

        @Test
        void desativarMantemNoHistorico() {
            Autor a = autores.cadastrar(adm, 2026, "Vereador A", NaturezaAutor.PESSOA);
            autores.ativar(adm, a.id(), false);
            assertEquals(0, autores.listar(adm, 2026, false).size());
            assertEquals(1, autores.listar(adm, 2026, true).size());
        }
    }

    @Nested
    @DisplayName("Proteções no banco")
    class Protecoes {

        void sql(String comando) throws SQLException {
            try (Connection c = banco.conectar(); Statement st = c.createStatement()) {
                st.executeUpdate(comando);
            }
        }

        @Test
        void naoExcluiUsadosNemMudaExercicio() {
            // Desde a V17, só cadastro nunca usado pode ser excluído (APROVADO em 2026-12-21).
            String pl = tipos.cadastrar(adm, "Projeto de Lei", "PL", null).id();
            String a = autores.cadastrar(adm, 2026, "Vereador A", NaturezaAutor.PESSOA).id();
            autores.copiar(adm, List.of(a), 2027); // o autor passa a ser usado
            amb.s.materias().protocolar(adm, pl, "Dispõe sobre a praça", List.of(a)); // o tipo também
            assertTrue(assertThrows(SQLException.class, () -> sql("DELETE FROM tipos_materia WHERE id = '" + pl + "'"))
                    .getMessage().contains("desative"));
            assertTrue(assertThrows(SQLException.class, () -> sql("DELETE FROM autores WHERE id = '" + a + "'"))
                    .getMessage().contains("desative"));
            assertTrue(assertThrows(SQLException.class, () -> sql("UPDATE autores SET exercicio = 2027"))
                    .getMessage().contains("imutáveis"));
        }

        @Test
        void sequenciaDeTipoInexistente() {
            assertTrue(assertThrows(SQLException.class,
                    () -> sql("INSERT INTO sequencias (exercicio, tipo_id) VALUES (2026, 'nao-existe')"))
                    .getMessage().contains("inexistente"));
        }

        @Test
        void duplicidadeBarradaTambemPeloBanco() {
            tipos.cadastrar(adm, "Projeto de Lei", "PL", null);
            assertTrue(assertThrows(SQLException.class, () -> sql("""
                    INSERT INTO tipos_materia (id, nome, nome_chave, sigla, sigla_chave, criado_em, alterado_em)
                    VALUES ('x', 'Outro', 'outro', 'pl', 'pl', 'a', 'a')
                    """)).getMessage().contains("UNIQUE"));
        }
    }
}

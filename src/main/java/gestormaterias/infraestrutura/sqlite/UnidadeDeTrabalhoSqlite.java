package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.portas.RepositorioDeAuditoria;
import gestormaterias.aplicacao.portas.RepositorioDeAutores;
import gestormaterias.aplicacao.portas.RepositorioDeBackups;
import gestormaterias.aplicacao.portas.RepositorioDeConfiguracoes;
import gestormaterias.aplicacao.portas.RepositorioDeCopiasExternas;
import gestormaterias.aplicacao.portas.RepositorioDeDocumentos;
import gestormaterias.aplicacao.portas.RepositorioDeInstituicao;
import gestormaterias.aplicacao.portas.RepositorioDeMaterias;
import gestormaterias.aplicacao.portas.RepositorioDePesquisa;
import gestormaterias.aplicacao.portas.RepositorioDeRascunhos;
import gestormaterias.aplicacao.portas.RepositorioDeRelatorios;
import gestormaterias.aplicacao.portas.RepositorioDeSequencias;
import gestormaterias.aplicacao.portas.RepositorioDeTipos;
import gestormaterias.aplicacao.portas.RepositorioDeUsuarios;
import gestormaterias.aplicacao.portas.RepositorioDeRecuperacao;
import gestormaterias.aplicacao.portas.RepositorioDeTextos;
import gestormaterias.aplicacao.portas.RepositorioDeVetores;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Function;

/** Uma conexão e uma transação por unidade de trabalho. */
public final class UnidadeDeTrabalhoSqlite implements UnidadeDeTrabalho {
    private final BancoSqlite banco;

    public UnidadeDeTrabalhoSqlite(BancoSqlite banco) {
        this.banco = Objects.requireNonNull(banco);
    }

    @Override
    public <T> T executar(Function<Repositorios, T> trabalho) {
        return emTransacao(true, trabalho);
    }

    @Override
    public <T> T ler(Function<Repositorios, T> consulta) {
        return emTransacao(false, consulta);
    }

    private <T> T emTransacao(boolean gravar, Function<Repositorios, T> trabalho) {
        try (Connection c = gravar ? banco.conectar() : banco.conectarLeitura()) {
            c.setAutoCommit(false);
            try {
                T resultado = trabalho.apply(new RepositoriosSqlite(c));
                if (gravar) {
                    c.commit();
                } else {
                    c.rollback();
                }
                return resultado;
            } catch (RuntimeException | Error e) {
                desfazer(c, e);
                throw e;
            } catch (SQLException e) {
                desfazer(c, e);
                throw new ErroDePersistencia("falha ao confirmar a transação", e);
            }
        } catch (SQLException e) {
            throw new ErroDePersistencia("falha de acesso ao banco", e);
        }
    }

    /** Repositórios criados sob demanda, todos sobre a mesma conexão (mesma transação). */
    private static final class RepositoriosSqlite implements Repositorios {
        private final Connection c;
        private RepositorioDeSequencias sequencias;
        private RepositorioDeTipos tipos;
        private RepositorioDeAutores autores;
        private RepositorioDeMaterias materias;
        private RepositorioDeUsuarios usuarios;
        private RepositorioDeAuditoria auditoria;
        private RepositorioDeDocumentos documentos;
        private RepositorioDeRascunhos rascunhos;
        private RepositorioDeConfiguracoes configuracoes;
        private RepositorioDeCopiasExternas copiasExternas;
        private RepositorioDeInstituicao instituicao;
        private RepositorioDePesquisa pesquisa;
        private RepositorioDeBackups backups;
        private RepositorioDeRelatorios relatorios;
        private RepositorioDeVetores vetores;
        private RepositorioDeTextos textos;
        private RepositorioDeRecuperacao recuperacao;
        private gestormaterias.aplicacao.portas.RepositorioDeLeis leis;

        RepositoriosSqlite(Connection c) {
            this.c = c;
        }

        @Override
        public RepositorioDeSequencias sequencias() {
            if (sequencias == null) {
                sequencias = new RepositorioDeSequenciasSqlite(c);
            }
            return sequencias;
        }

        @Override
        public RepositorioDeTipos tipos() {
            if (tipos == null) {
                tipos = new RepositorioDeTiposSqlite(c);
            }
            return tipos;
        }

        @Override
        public RepositorioDeAutores autores() {
            if (autores == null) {
                autores = new RepositorioDeAutoresSqlite(c);
            }
            return autores;
        }

        @Override
        public RepositorioDeMaterias materias() {
            if (materias == null) {
                materias = new RepositorioDeMateriasSqlite(c);
            }
            return materias;
        }

        @Override
        public RepositorioDeUsuarios usuarios() {
            if (usuarios == null) {
                usuarios = new RepositorioDeUsuariosSqlite(c);
            }
            return usuarios;
        }

        @Override
        public RepositorioDeAuditoria auditoria() {
            if (auditoria == null) {
                auditoria = new RepositorioDeAuditoriaSqlite(c);
            }
            return auditoria;
        }

        @Override
        public RepositorioDeDocumentos documentos() {
            if (documentos == null) {
                documentos = new RepositorioDeDocumentosSqlite(c);
            }
            return documentos;
        }

        @Override
        public RepositorioDeRascunhos rascunhos() {
            if (rascunhos == null) {
                rascunhos = new RepositorioDeRascunhosSqlite(c);
            }
            return rascunhos;
        }

        @Override
        public RepositorioDeConfiguracoes configuracoes() {
            if (configuracoes == null) {
                configuracoes = new RepositorioDeConfiguracoesSqlite(c);
            }
            return configuracoes;
        }

        @Override
        public RepositorioDeCopiasExternas copiasExternas() {
            if (copiasExternas == null) {
                copiasExternas = new RepositorioDeCopiasExternasSqlite(c);
            }
            return copiasExternas;
        }

        @Override
        public RepositorioDeInstituicao instituicao() {
            if (instituicao == null) {
                instituicao = new RepositorioDeInstituicaoSqlite(c);
            }
            return instituicao;
        }

        @Override
        public RepositorioDePesquisa pesquisa() {
            if (pesquisa == null) {
                pesquisa = new RepositorioDePesquisaSqlite(c);
            }
            return pesquisa;
        }

        @Override
        public RepositorioDeBackups backups() {
            if (backups == null) {
                backups = new RepositorioDeBackupsSqlite(c);
            }
            return backups;
        }

        @Override
        public RepositorioDeRelatorios relatorios() {
            if (relatorios == null) {
                relatorios = new RepositorioDeRelatoriosSqlite(c);
            }
            return relatorios;
        }

        @Override
        public RepositorioDeVetores vetores() {
            if (vetores == null) {
                vetores = new RepositorioDeVetoresSqlite(c);
            }
            return vetores;
        }

        @Override
        public RepositorioDeTextos textos() {
            if (textos == null) {
                textos = new RepositorioDeTextosSqlite(c);
            }
            return textos;
        }

        @Override
        public gestormaterias.aplicacao.portas.RepositorioDeLeis leis() {
            if (leis == null) {
                leis = new RepositorioDeLeisSqlite(c);
            }
            return leis;
        }

        @Override
        public RepositorioDeRecuperacao recuperacao() {
            if (recuperacao == null) {
                recuperacao = new RepositorioDeRecuperacaoSqlite(c);
            }
            return recuperacao;
        }
    }

    private static void desfazer(Connection c, Throwable causa) {
        try {
            c.rollback();
        } catch (SQLException e) {
            causa.addSuppressed(e);
        }
    }
}

package gestormaterias;

import gestormaterias.aplicacao.cadastros.ServicoDeAutores;
import gestormaterias.aplicacao.cadastros.ServicoDeTipos;
import gestormaterias.aplicacao.materias.ServicoDeMaterias;
import gestormaterias.aplicacao.numeracao.ServicoDeNumeracao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.infraestrutura.TravaDeInstancia;
import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import gestormaterias.infraestrutura.sqlite.UnidadeDeTrabalhoSqlite;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Montagem do aplicativo: liga os serviços ao banco e faz a recuperação de inicialização.
 *
 * <p>Ordem: obtém a trava de instância única (sem ela, descartar reservas pendentes poderia
 * apagar a reserva de uma operação em andamento em outra janela), abre o banco aplicando as
 * migrações e descarta reservas que sobraram de uma falha anterior (§5).
 */
public final class Sistema implements AutoCloseable {
    public static final String ARQUIVO_DO_BANCO = "gestor-materias.db";

    private final TravaDeInstancia trava;
    private final CalendarioInstitucional calendario;
    private final ServicoDeTipos tipos;
    private final ServicoDeAutores autores;
    private final ServicoDeNumeracao numeracao;
    private final ServicoDeMaterias materias;
    private final int reservasDescartadasNaAbertura;

    private Sistema(TravaDeInstancia trava, UnidadeDeTrabalho uow, Relogio relogio,
            CalendarioInstitucional calendario) {
        this.trava = trava;
        this.calendario = calendario;
        this.tipos = new ServicoDeTipos(uow, relogio);
        this.autores = new ServicoDeAutores(uow, relogio);
        this.numeracao = new ServicoDeNumeracao(uow, relogio, calendario);
        this.materias = new ServicoDeMaterias(uow, relogio, calendario);
        this.reservasDescartadasNaAbertura =
                numeracao.descartarReservasPendentes("recuperação na abertura do aplicativo");
    }

    public static Sistema abrir(Path pastaDeDados) {
        Objects.requireNonNull(pastaDeDados, "pastaDeDados");
        TravaDeInstancia trava = TravaDeInstancia.obter(pastaDeDados);
        try {
            BancoSqlite banco = BancoSqlite.abrir(pastaDeDados.resolve(ARQUIVO_DO_BANCO));
            return new Sistema(trava, new UnidadeDeTrabalhoSqlite(banco), Relogio.sistema(),
                    CalendarioInstitucional.padrao());
        } catch (RuntimeException e) {
            trava.close();
            throw e;
        }
    }

    public CalendarioInstitucional calendario() { return calendario; }
    public ServicoDeTipos tipos() { return tipos; }
    public ServicoDeAutores autores() { return autores; }
    public ServicoDeNumeracao numeracao() { return numeracao; }
    public ServicoDeMaterias materias() { return materias; }
    public int reservasDescartadasNaAbertura() { return reservasDescartadasNaAbertura; }

    @Override
    public void close() {
        trava.close();
    }
}

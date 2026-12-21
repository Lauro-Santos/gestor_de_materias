package gestormaterias;

import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.externa.ServicoDeCopiaExterna;
import gestormaterias.aplicacao.instituicao.ServicoDeInstituicao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.infraestrutura.TravaDeInstancia;
import gestormaterias.infraestrutura.backup.BackupEmZip;
import gestormaterias.infraestrutura.backup.RestauracaoAgendada;
import gestormaterias.infraestrutura.arquivos.ArmazemEmPasta;
import gestormaterias.infraestrutura.arquivos.PastaExternaEmDisco;
import gestormaterias.infraestrutura.ocr.OcrTesseract;
import gestormaterias.infraestrutura.pdf.AnalisadorPdfBox;
import gestormaterias.infraestrutura.pdf.GeradorDeSeloPdfBox;
import gestormaterias.infraestrutura.relatorios.ExportadorDeRelatoriosEmArquivo;
import gestormaterias.infraestrutura.pdf.ValidadorDss;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import gestormaterias.infraestrutura.sqlite.UnidadeDeTrabalhoSqlite;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Montagem do aplicativo: liga os serviços ao banco e faz a recuperação de inicialização.
 *
 * <p>Ordem: obtém a trava de instância única (sem ela, descartar reservas pendentes poderia
 * apagar a reserva de uma operação em andamento em outra janela), aplica a restauração de
 * backup agendada, se houver, abre o banco aplicando as
 * migrações, apaga cópias temporárias de PDF e descarta reservas que sobraram de uma falha
 * anterior (§5). Por fim, repete as cópias externas que ficaram pendentes.
 */
public final class Sistema implements AutoCloseable {
    public static final String ARQUIVO_DO_BANCO = "gestor-materias.db";
    public static final String PASTA_DE_DOCUMENTOS = "documentos";
    /** Modelo de idioma do OCR, copiado do aplicativo na primeira vez (§3). */
    public static final String PASTA_DO_OCR = "ocr";
    /** REFERÊNCIA: limite de tamanho de um PDF importado, a confirmar com o uso real. */
    public static final long TAMANHO_MAXIMO_DO_PDF = 100L * 1024 * 1024;

    private final TravaDeInstancia trava;
    private final Servicos servicos;
    private final int reservasDescartadasNaAbertura;
    private final ServicoDeCopiaExterna.Resumo copiasNaAbertura;
    private final Optional<Map<String, String>> restauracaoNaAbertura;

    private Sistema(TravaDeInstancia trava, Servicos servicos, Path pastaDeDados,
            Optional<Map<String, String>> restauracao) {
        this.trava = trava;
        this.servicos = servicos;
        this.restauracaoNaAbertura = restauracao;
        restauracao.ifPresent(info -> {
            servicos.backup().registrarRestauracao(info);
            RestauracaoAgendada.concluir(pastaDeDados);
        });
        this.reservasDescartadasNaAbertura =
                servicos.numeracao().descartarReservasPendentes("recuperação na abertura do aplicativo");
        this.copiasNaAbertura = servicos.copiaExterna().sincronizarPendentes();
    }

    public static Sistema abrir(Path pastaDeDados) {
        Objects.requireNonNull(pastaDeDados, "pastaDeDados");
        TravaDeInstancia trava = TravaDeInstancia.obter(pastaDeDados);
        try {
            // Restauração agendada: troca o banco antes de abri-lo (§10).
            Optional<Map<String, String>> restauracao = RestauracaoAgendada.aplicar(pastaDeDados, ARQUIVO_DO_BANCO);
            BancoSqlite banco = BancoSqlite.abrir(pastaDeDados.resolve(ARQUIVO_DO_BANCO));
            ArmazemEmPasta armazem = new ArmazemEmPasta(pastaDeDados.resolve(PASTA_DE_DOCUMENTOS), TAMANHO_MAXIMO_DO_PDF);
            armazem.limparTemporarios(); // cópias de importações interrompidas
            UnidadeDeTrabalhoSqlite uow = new UnidadeDeTrabalhoSqlite(banco);
            // Fuso da Câmara guardado no banco (§2): fixo durante toda a abertura.
            CalendarioInstitucional calendario =
                    new CalendarioInstitucional(uow.ler(ServicoDeInstituicao::fusoGuardado));
            return new Sistema(trava, Servicos.montar(uow, Relogio.sistema(),
                    calendario, new Argon2idSenhas(), armazem, new AnalisadorPdfBox(),
                    new GeradorDeSeloPdfBox(), new ValidadorDss(), new PastaExternaEmDisco(),
                    new ExportadorDeRelatoriosEmArquivo(), new BackupEmZip(banco, pastaDeDados),
                    new gestormaterias.infraestrutura.texto.RadicalRslp(), null,
                    new OcrTesseract(pastaDeDados.resolve(PASTA_DO_OCR)),
                    new gestormaterias.infraestrutura.planilhas.LeitorDePlanilhasPoi(),
                    new gestormaterias.infraestrutura.sqlite.InspecaoTecnicaSqlite(banco,
                            pastaDeDados.resolve(ARQUIVO_DO_BANCO), pastaDeDados.resolve(PASTA_DE_DOCUMENTOS),
                            armazem)),
                    pastaDeDados, restauracao);
        } catch (RuntimeException e) {
            trava.close();
            throw e;
        }
    }

    public Servicos servicos() { return servicos; }

    /** Restauração de backup aplicada nesta abertura, com a pasta da cópia preventiva do banco anterior. */
    public Optional<Map<String, String>> restauracaoNaAbertura() { return restauracaoNaAbertura; }
    public int reservasDescartadasNaAbertura() { return reservasDescartadasNaAbertura; }

    /** Cópias externas pendentes refeitas na abertura e as que ainda precisam de atenção. */
    public ServicoDeCopiaExterna.Resumo copiasNaAbertura() { return copiasNaAbertura; }

    @Override
    public void close() {
        trava.close();
    }
}

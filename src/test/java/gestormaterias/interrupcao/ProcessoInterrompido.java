package gestormaterias.interrupcao;

import gestormaterias.Sistema;
import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.portas.AnalisadorDePdf;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.ArquivosExternos;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.aplicacao.portas.GeradorDeSelo;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.ValidadorDeAssinaturas;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.infraestrutura.TravaDeInstancia;
import gestormaterias.infraestrutura.arquivos.ArmazemEmPasta;
import gestormaterias.infraestrutura.arquivos.PastaExternaEmDisco;
import gestormaterias.infraestrutura.backup.BackupEmZip;
import gestormaterias.infraestrutura.pdf.AnalisadorPdfBox;
import gestormaterias.infraestrutura.pdf.GeradorDeSeloPdfBox;
import gestormaterias.infraestrutura.pdf.ValidadorDss;
import gestormaterias.infraestrutura.relatorios.ExportadorDeRelatoriosEmArquivo;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import gestormaterias.infraestrutura.sqlite.BancoSqlite;
import gestormaterias.infraestrutura.sqlite.UnidadeDeTrabalhoSqlite;
import gestormaterias.infraestrutura.texto.RadicalRslp;
import java.nio.file.Path;

/**
 * Processo à parte que executa uma operação e é derrubado num ponto escolhido (AC13).
 *
 * <p>Argumentos: pasta de dados, operação, número do ponto (0 = não cai) ou nome do ponto e, para a importação, o
 * PDF. Monta os serviços com os mesmos adaptadores do aplicativo, com as portas envolvidas pelos
 * {@link PontosDeInterrupcao}, mas sem a recuperação de abertura do {@link Sistema}: o processo
 * está "no meio do expediente". Quem confere a recuperação é o teste, abrindo o {@link Sistema}.
 */
public final class ProcessoInterrompido {
    static final String ADMIN = "admin";
    static final String SENHA = "senha-de-teste-1";
    /** Argon2id mínimo, só para os testes ficarem rápidos (o hash guarda os parâmetros). */
    static final Argon2idSenhas.Parametros KDF = new Argon2idSenhas.Parametros(64, 1, 1);

    /** Operações interrompidas. */
    enum Operacao { IMPORTACAO, PROTOCOLO, CORRECAO, CANCELAMENTO }

    private ProcessoInterrompido() {}

    public static void main(String[] args) {
        Path pasta = Path.of(args[0]);
        Operacao op = Operacao.valueOf(args[1]);
        PontosDeInterrupcao pontos = args[2].matches("\\d+")
                ? new PontosDeInterrupcao(Integer.parseInt(args[2])) : new PontosDeInterrupcao(args[2]);
        Path pdf = args.length > 3 ? Path.of(args[3]) : null;
        // A trava de instância fica com o processo: a queda a solta sem close (o sistema operacional
        // libera o bloqueio do arquivo), como no aplicativo.
        TravaDeInstancia trava = TravaDeInstancia.obter(pasta);
        Servicos s = servicos(pasta, pontos);
        Sessao adm = s.identidade().entrar(ADMIN, SENHA);
        executar(s, adm, op, pdf, pontos);
        trava.close();
        System.out.println("CONCLUIDA\t" + pontos.passados().size() + "\t" + String.join(" | ", pontos.passados()));
        System.out.flush();
        System.exit(0);
    }

    /**
     * Executa a operação. O teste usa o mesmo método para concluir, depois da recuperação, a
     * operação que não chegou ao fim.
     */
    static void executar(Servicos s, Sessao adm, Operacao op, Path pdf, PontosDeInterrupcao pontos) {
        int exercicio = s.materias().exercicioAtual();
        switch (op) {
            case IMPORTACAO -> {
                pontos.armar();
                s.rascunhos().importar(adm, pdf);
            }
            case PROTOCOLO -> {
                String rascunho = s.rascunhos().abertos(adm).getFirst().id();
                pontos.armar();
                s.materias().protocolar(adm, rascunho);
            }
            case CORRECAO -> {
                Materia m = s.materias().listar(adm, exercicio).getFirst();
                String req = s.tipos().listar(adm, false).stream()
                        .filter(t -> t.sigla().orElse("").equals("REQ")).map(TipoDeMateria::id).findFirst().orElseThrow();
                pontos.armar();
                s.materias().corrigir(adm, SENHA, m.id(), Correcao.motivo("tipo informado errado")
                        .tipo(req).ementa("Requer informações sobre a iluminação da Praça Central").montar());
            }
            case CANCELAMENTO -> {
                Materia m = s.materias().listar(adm, exercicio).getFirst();
                pontos.armar();
                s.materias().cancelar(adm, SENHA, m.id(), "protocolado em duplicidade pelo autor");
            }
        }
    }

    /**
     * Serviços sobre a pasta de dados, com os adaptadores e a organização de pastas do {@link
     * Sistema}. Com {@code pontos}, as portas de arquivos e PDFs e as transações passam pelos pontos
     * de interrupção; com {@code null}, não (preparação do teste).
     */
    static Servicos servicos(Path pasta, PontosDeInterrupcao pontos) {
        BancoSqlite banco = BancoSqlite.abrir(pasta.resolve(Sistema.ARQUIVO_DO_BANCO));
        UnidadeDeTrabalho uow = new UnidadeDeTrabalhoSqlite(banco);
        ArmazemDeDocumentos armazem =
                new ArmazemEmPasta(pasta.resolve(Sistema.PASTA_DE_DOCUMENTOS), Sistema.TAMANHO_MAXIMO_DO_PDF);
        AnalisadorDePdf analisador = new AnalisadorPdfBox();
        GeradorDeSelo gerador = new GeradorDeSeloPdfBox();
        ValidadorDeAssinaturas validador = new ValidadorDss();
        ArquivosExternos externos = new PastaExternaEmDisco();
        CopiasDeSeguranca copias = new BackupEmZip(banco, pasta, KDF);
        if (pontos != null) {
            uow = pontos.envolver(uow);
            armazem = pontos.envolver(ArmazemDeDocumentos.class, armazem);
            analisador = pontos.envolver(AnalisadorDePdf.class, analisador);
            gerador = pontos.envolver(GeradorDeSelo.class, gerador);
            validador = pontos.envolver(ValidadorDeAssinaturas.class, validador);
            externos = pontos.envolver(ArquivosExternos.class, externos);
        }
        return Servicos.montar(uow, Relogio.sistema(), CalendarioInstitucional.padrao(), new Argon2idSenhas(KDF),
                armazem, analisador, gerador, validador, externos, new ExportadorDeRelatoriosEmArquivo(), copias,
                new RadicalRslp());
    }
}

package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.identidade.NovaConta;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.aplicacao.portas.ReconhecedorDeTexto;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.infraestrutura.arquivos.ArmazemEmPasta;
import gestormaterias.infraestrutura.backup.BackupEmZip;
import gestormaterias.infraestrutura.arquivos.PastaExternaEmDisco;
import gestormaterias.infraestrutura.pdf.AnalisadorPdfBox;
import gestormaterias.infraestrutura.pdf.GeradorDeSeloPdfBox;
import gestormaterias.infraestrutura.pdf.ValidadorDss;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;

/**
 * Banco de teste com as contas iniciais criadas e as sessões de suporte e administrador abertas.
 * Usa Argon2id com parâmetros mínimos, só para os testes ficarem rápidos.
 */
final class Ambiente {
    static final Argon2idSenhas SENHAS = new Argon2idSenhas(new Argon2idSenhas.Parametros(64, 1, 1));
    /** Senha de todas as contas criadas por este ambiente. */
    static final String SENHA = "senha-de-teste-1";
    static final String SENHA_TEMPORARIA = "temporaria-123";
    /** Dados da Câmara fictícios gravados ao criar o ambiente. */
    static final gestormaterias.dominio.instituicao.DadosInstitucionais DADOS_DE_TESTE =
            new gestormaterias.dominio.instituicao.DadosInstitucionais("Câmara Municipal de Teste", null, null, null,
                    null, null, java.util.Set.of());

    final BancoSqlite banco;
    final UnidadeDeTrabalhoSqlite uow;
    final Servicos s;
    final Sessao suporte;
    final Sessao adm;
    final ArmazemEmPasta armazem;

    private Ambiente(BancoSqlite banco, UnidadeDeTrabalhoSqlite uow, Servicos s, Sessao suporte, Sessao adm,
            ArmazemEmPasta armazem) {
        this.banco = banco;
        this.armazem = armazem;
        this.uow = uow;
        this.s = s;
        this.suporte = suporte;
        this.adm = adm;
    }

    /** Abre (ou reabre) o banco; na primeira vez cria as contas "suporte" e "admin". */
    static Ambiente abrir(Path arquivo, Relogio relogio) {
        return abrir(arquivo, relogio, null);
    }

    /** Com um modelo de IA (falso, nos testes) para a comparação semântica das ementas. */
    static Ambiente abrir(Path arquivo, Relogio relogio, gestormaterias.aplicacao.portas.ModeloDeVetores modelo) {
        return abrir(arquivo, relogio, modelo, true, ReconhecedorDeTexto.AUSENTE);
    }

    /** Com OCR (o real, ou um falso). */
    static Ambiente abrirComOcr(Path arquivo, Relogio relogio, ReconhecedorDeTexto ocr) {
        return abrir(arquivo, relogio, null, true, ocr);
    }

    /** Sem os Dados da Câmara, para os testes do próprio cadastro (protocolo recusado até preenchê-los). */
    static Ambiente abrirSemDadosDaCamara(Path arquivo, Relogio relogio) {
        return abrir(arquivo, relogio, null, false, ReconhecedorDeTexto.AUSENTE);
    }

    private static Ambiente abrir(Path arquivo, Relogio relogio, gestormaterias.aplicacao.portas.ModeloDeVetores modelo,
            boolean comDadosDaCamara, ReconhecedorDeTexto ocr) {
        BancoSqlite banco = BancoSqlite.abrir(arquivo);
        UnidadeDeTrabalhoSqlite uow = new UnidadeDeTrabalhoSqlite(banco);
        ArmazemEmPasta armazem = armazem(arquivo.toAbsolutePath().getParent().resolve("documentos"));
        Servicos s = servicos(uow, relogio, armazem,
                new BackupEmZip(banco, arquivo.toAbsolutePath().getParent(), new Argon2idSenhas.Parametros(64, 1, 1)),
                modelo, ocr, new InspecaoTecnicaSqlite(banco, arquivo,
                        arquivo.toAbsolutePath().getParent().resolve("documentos"), armazem),
                new gestormaterias.infraestrutura.logs.RegistroTecnicoEmArquivo(arquivo.toAbsolutePath().getParent(),
                        relogio));
        if (s.identidade().precisaConfiguracaoInicial()) {
            s.identidade().configurarPrimeiroAcesso(new NovaConta("suporte", "Suporte Técnico", SENHA),
                    new NovaConta("admin", "Administradora", SENHA));
        }
        Sessao adm = s.identidade().entrar("admin", SENHA);
        // Primeiro protocolo do exercício (§2): confirma a data do relógio de teste, como a pessoa
        // faria; os testes da virada do ano e do relógio fazem a confirmação eles mesmos.
        if (s.materias().precisaConfirmarExercicio(adm)) {
            s.materias().confirmarExercicio(adm, s.materias().exercicioAtual());
        }
        // Dados da Câmara são obrigatórios para protocolar (§12); os testes da instituição
        // conferem o próprio cadastro a partir deste.
        if (comDadosDaCamara && s.instituicao().vigente(adm).isEmpty()) {
            s.instituicao().alterar(adm, DADOS_DE_TESTE);
        }
        return new Ambiente(banco, uow, s, s.identidade().entrar("suporte", SENHA), adm, armazem);
    }

    static ArmazemEmPasta armazem(Path pasta) {
        return new ArmazemEmPasta(pasta, 10L * 1024 * 1024);
    }

    /** Serviços com uma pasta de documentos temporária própria. */
    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio) {
        try {
            return servicos(uow, relogio, armazem(Files.createTempDirectory("documentos-teste")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio, ArmazemDeDocumentos armazem) {
        return servicos(uow, relogio, armazem, SEM_BACKUP);
    }

    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio, ArmazemDeDocumentos armazem,
            CopiasDeSeguranca copias) {
        return servicos(uow, relogio, armazem, copias, null);
    }

    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio, ArmazemDeDocumentos armazem,
            CopiasDeSeguranca copias, gestormaterias.aplicacao.portas.ModeloDeVetores modelo) {
        return servicos(uow, relogio, armazem, copias, modelo, ReconhecedorDeTexto.AUSENTE);
    }

    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio, ArmazemDeDocumentos armazem,
            CopiasDeSeguranca copias, gestormaterias.aplicacao.portas.ModeloDeVetores modelo, ReconhecedorDeTexto ocr) {
        return servicos(uow, relogio, armazem, copias, modelo, ocr,
                gestormaterias.aplicacao.portas.InspecaoTecnica.AUSENTE);
    }

    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio, ArmazemDeDocumentos armazem,
            CopiasDeSeguranca copias, gestormaterias.aplicacao.portas.ModeloDeVetores modelo, ReconhecedorDeTexto ocr,
            gestormaterias.aplicacao.portas.InspecaoTecnica inspecao) {
        return servicos(uow, relogio, armazem, copias, modelo, ocr, inspecao,
                gestormaterias.aplicacao.portas.RegistroTecnico.NENHUM);
    }

    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio, ArmazemDeDocumentos armazem,
            CopiasDeSeguranca copias, gestormaterias.aplicacao.portas.ModeloDeVetores modelo, ReconhecedorDeTexto ocr,
            gestormaterias.aplicacao.portas.InspecaoTecnica inspecao, gestormaterias.aplicacao.portas.RegistroTecnico registro) {
        return Servicos.montar(uow, relogio, CalendarioInstitucional.padrao(), SENHAS, armazem,
                new AnalisadorPdfBox(), new GeradorDeSeloPdfBox(), new ValidadorDss(), new PastaExternaEmDisco(),
                new gestormaterias.infraestrutura.relatorios.ExportadorDeRelatoriosEmArquivo(), copias,
                new gestormaterias.infraestrutura.texto.RadicalRslp(), modelo, ocr,
                new gestormaterias.infraestrutura.planilhas.LeitorDePlanilhasPoi(), inspecao, registro);
    }

    /** Para testes que não usam backup: qualquer chamada falha. */
    private static final CopiasDeSeguranca SEM_BACKUP = (CopiasDeSeguranca) Proxy.newProxyInstance(
            CopiasDeSeguranca.class.getClassLoader(), new Class<?>[] {CopiasDeSeguranca.class}, (proxy, metodo, args) -> {
                throw new UnsupportedOperationException("backup não disponível neste teste");
            });

    /** Prepara um PDF distinto e um rascunho pelo mesmo fluxo usado no aplicativo. */
    String prepararRascunho(Path pasta, Sessao sessao, String tipo, String ementa, List<String> autores) {
        String id = java.util.UUID.randomUUID().toString();
        Path pdf = gestormaterias.infraestrutura.pdf.Pdfs.criar(pasta.resolve(id + ".pdf"), 1, "Documento de teste " + id);
        var rascunho = s.rascunhos().importar(sessao, pdf).rascunho();
        return s.rascunhos().salvar(sessao, rascunho.id(), tipo, ementa, autores).id();
    }

    /** Confirma eventuais alertas nos testes que não têm a semelhança como objeto de verificação. */
    gestormaterias.dominio.materias.Materia protocolar(Path pasta, Sessao sessao, String tipo, String ementa,
            List<String> autores) {
        String rascunho = prepararRascunho(pasta, sessao, tipo, ementa, autores);
        try {
            return s.materias().protocolar(sessao, rascunho);
        } catch (gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar e) {
            return s.materias().protocolar(sessao, rascunho, e.semelhancas().stream()
                    .map(gestormaterias.dominio.semelhanca.Semelhanca::materiaId)
                    .collect(java.util.stream.Collectors.toSet()));
        }
    }

    /** Cria um operador com as permissões dadas, já com a senha definitiva {@link #SENHA}. */
    Sessao operador(String login, Permissao... permissoes) {
        EnumSet<Permissao> p = EnumSet.noneOf(Permissao.class);
        p.addAll(List.of(permissoes));
        s.identidade().criar(adm, login, "Operador " + login, Papel.OPERADOR, p, SENHA_TEMPORARIA);
        Sessao temporaria = s.identidade().entrar(login, SENHA_TEMPORARIA);
        return s.identidade().trocarMinhaSenha(temporaria, SENHA_TEMPORARIA, SENHA);
    }
}

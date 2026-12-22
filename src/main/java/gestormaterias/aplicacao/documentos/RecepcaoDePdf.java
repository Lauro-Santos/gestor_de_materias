package gestormaterias.aplicacao.documentos;

import gestormaterias.aplicacao.portas.AnalisadorDePdf;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos.Recebido;
import gestormaterias.aplicacao.portas.GeradorDeSelo;
import gestormaterias.aplicacao.portas.ReconhecedorDeTexto;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.aplicacao.portas.ValidadorDeAssinaturas;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.selo.AvaliacaoDoSelo;
import gestormaterias.dominio.documentos.AnaliseDePdf;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.DocumentoDuplicado;
import gestormaterias.dominio.documentos.PaginaReconhecida;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.ConteudoDoSelo;
import gestormaterias.dominio.selo.DadosDoComprovante;
import gestormaterias.dominio.selo.FormaDeEntrega;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Entrada de PDFs no sistema, comum à importação (rascunho) e à correção do PDF original.
 *
 * <p>Ordem: copiar para a área interna calculando o SHA-256 ({@link #copiar}); conferir
 * duplicidade; analisar a cópia e torná-la definitiva ({@link #guardar}); registrar no banco
 * dentro da transação da operação. A cópia temporária deve ser descartada no fim, em
 * qualquer caso ({@link #descartar}); depois da promoção isso não tem efeito.
 */
public final class RecepcaoDePdf {
    private final ArmazemDeDocumentos armazem;
    private final AnalisadorDePdf analisador;
    private final Relogio relogio;
    private final GeradorDeSelo gerador;
    private final CalendarioInstitucional calendario;
    private final ValidadorDeAssinaturas validador;
    private final ReconhecedorDeTexto ocr;
    private final gestormaterias.aplicacao.portas.RegistroTecnico registro;

    public RecepcaoDePdf(ArmazemDeDocumentos armazem, AnalisadorDePdf analisador, GeradorDeSelo gerador,
            ValidadorDeAssinaturas validador, Relogio relogio, CalendarioInstitucional calendario) {
        this(armazem, analisador, gerador, validador, relogio, calendario, ReconhecedorDeTexto.AUSENTE,
                gestormaterias.aplicacao.portas.RegistroTecnico.NENHUM);
    }

    public RecepcaoDePdf(ArmazemDeDocumentos armazem, AnalisadorDePdf analisador, GeradorDeSelo gerador,
            ValidadorDeAssinaturas validador, Relogio relogio, CalendarioInstitucional calendario,
            ReconhecedorDeTexto ocr, gestormaterias.aplicacao.portas.RegistroTecnico registro) {
        this.registro = Objects.requireNonNull(registro);
        this.ocr = Objects.requireNonNull(ocr);
        this.validador = Objects.requireNonNull(validador);
        this.armazem = Objects.requireNonNull(armazem);
        this.analisador = Objects.requireNonNull(analisador);
        this.gerador = Objects.requireNonNull(gerador);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
    }

    // ------------------------------------------------------------------ emissão

    /**
     * Por que o PDF nunca recebe o selo, se for o caso (§4): protegido (criptografado), ou
     * assinatura certificadora que não permite anotações (DocMDP P1 ou P2). Esses PDFs recebem
     * comprovante separado sem nem tentar o selo.
     */
    public static Optional<String> impedimento(Documento d) {
        if (d.protegido()) {
            return Optional.of("o PDF é protegido (criptografado) e não pode ser alterado");
        }
        if (d.docMdp() != null && d.docMdp() == 1) {
            return Optional.of("a assinatura certifica o documento sem permitir alterações (DocMDP P1)");
        }
        if (d.docMdp() != null && d.docMdp() == 2) {
            return Optional.of("a assinatura certifica o documento sem permitir anotações (DocMDP P2)");
        }
        return Optional.empty();
    }

    /** Forma de entrega esperada antes da emissão. */
    public static FormaDeEntrega formaPrevista(Documento d) {
        return impedimento(d).isPresent() ? FormaDeEntrega.COMPROVANTE : FormaDeEntrega.SELO;
    }

    /**
     * PDF assinado sem impedimento: o selo é gravado e as assinaturas são validadas; se a
     * validação não confirmar que elas continuam íntegras e que o selo é alteração permitida, a
     * entrega passa a ser o comprovante (§4).
     */
    public static boolean dependeDaValidacao(Documento d) {
        return d.assinado() && impedimento(d).isEmpty();
    }

    /**
     * O que o selo e o comprovante mostram.
     *
     * @param instituicao dados da Câmara da época do protocolo (nulo se ainda não configurados)
     */
    public record DadosDaEmissao(DadosInstitucionais instituicao, String protocoloGeral, String identificacao, String tipoNome, Instant dataOficial,
            String ementa, List<String> autores, String nomeArquivo) {}

    /**
     * PDF protocolado emitido.
     *
     * @param selo configuração aplicada; nula quando a entrega é o comprovante
     * @param motivo por que o selo não foi aplicado (nulo se foi, ou se o comprovante foi pedido)
     */
    public record Emissao(Documento documento, FormaDeEntrega forma, ConfiguracaoDoSelo selo, String motivo,
            SobreposicaoDoSelo sobreposicao) {}

    /** Prévia gerada e a forma de entrega que ela mostra. */
    public record Previa(Path arquivo, FormaDeEntrega forma, String motivo, SobreposicaoDoSelo sobreposicao) {}

    private record Gerado(FormaDeEntrega forma, String motivo, SobreposicaoDoSelo sobreposicao) {}

    /**
     * Gera, confere e guarda o PDF protocolado. Sempre a partir do original guardado, nunca sobre
     * um selo anterior (§6). Devolve o documento ainda não registrado no banco.
     *
     * @param selo configuração pedida; nula para emitir o comprovante
     * @throws ErroDeDominio se o selo ficaria sobre a marca de uma assinatura ou outra anotação
     */
    public Emissao emitir(Documento original, ConfiguracaoDoSelo selo, DadosDaEmissao dados) {
        return emitir(original, selo, dados, null);
    }

    public Emissao emitir(Documento original, ConfiguracaoDoSelo selo, DadosDaEmissao dados,
            SobreposicaoDoSelo confirmada) {
        armazem.conferir(original.hash());
        Path temporario = armazem.novoTemporario();
        Recebido recebido = null;
        try {
            Gerado g = gerarEm(temporario, original, selo, dados, false);
            if (g.sobreposicao() != null && !g.sobreposicao().equals(confirmada)) {
                throw new SobreposicaoAConfirmar(g.sobreposicao());
            }
            recebido = armazem.adotar(temporario);
            Documento doc = guardar(recebido);
            return new Emissao(doc, g.forma(), g.forma() == FormaDeEntrega.SELO ? selo : null, g.motivo(), g.sobreposicao());
        } finally {
            if (recebido != null) {
                armazem.descartar(recebido);
            } else {
                apagar(temporario); // sobra na área temporária se falhar; é apagado na próxima abertura
            }
        }
    }

    /** Prévia (não oficial) do que será emitido, num arquivo que pode ser aberto e sobrescrito. */
    public Previa previa(String nome, Documento original, ConfiguracaoDoSelo selo, DadosDaEmissao dados) {
        Path destino = armazem.previa(nome);
        Gerado g = gerarEm(destino, original, selo, dados, true);
        return new Previa(destino, g.forma(), g.motivo(), g.sobreposicao());
    }

    private Gerado gerarEm(Path destino, Documento original, ConfiguracaoDoSelo selo, DadosDaEmissao d,
            boolean previa) {
        String dataHora = calendario.local(d.dataOficial()).format(DATA_HORA);
        Path origem = armazem.caminho(original.hash());
        String motivo = impedimento(original).orElse(null);
        if (selo != null && motivo == null) {
            ConteudoDoSelo conteudo = new ConteudoDoSelo(
                    d.instituicao() == null ? List.of() : d.instituicao().linhasDoSelo(),
                    d.protocoloGeral(), d.identificacao(), dataHora,
                    d.instituicao() == null ? null : d.instituicao().logo());
            gerador.selar(origem, destino, selo, conteudo);
            AvaliacaoDoSelo a = original.assinado() ? validador.avaliar(origem, destino) : null;
            if (a == null || a.aceita()) {
                List<Integer> paginas = gerador.paginasSobrepostas(origem, selo, conteudo);
                SobreposicaoDoSelo alerta = paginas.isEmpty() ? null : new SobreposicaoDoSelo(original.hash(), selo,
                        conteudo.larguraMm(selo.modelo()), conteudo.alturaMm(selo.modelo()), paginas);
                return new Gerado(FormaDeEntrega.SELO, null, alerta);
            }
            apagar(destino);
            if (!a.paginasSobrepostas().isEmpty()) {
                throw new ErroDeDominio("o selo ficaria sobre a marca visível de uma assinatura ou outra anotação ("
                        + (a.paginasSobrepostas().size() == 1 ? "página " : "páginas ")
                        + a.paginasSobrepostas().stream().map(String::valueOf).collect(Collectors.joining(", "))
                        + "); escolha outra posição para o selo");
            }
            motivo = a.motivo();
        }
        gerador.comprovante(destino, new DadosDoComprovante(
                d.instituicao() == null ? List.of() : d.instituicao().linhasDoComprovante(), d.protocoloGeral(), d.identificacao(), d.tipoNome(),
                dataHora, d.ementa(), d.autores(), d.nomeArquivo(), original.hash(), original.paginas(),
                original.assinaturas(), motivo), previa);
        return new Gerado(FormaDeEntrega.COMPROVANTE, motivo, null);
    }

    private static void apagar(Path p) {
        try {
            java.nio.file.Files.deleteIfExists(p);
        } catch (java.io.IOException e) {
            // arquivo temporário ou de prévia; é sobrescrito ou apagado depois
        }
    }

    public Recebido copiar(Path arquivo) {
        return armazem.receber(arquivo);
    }

    /** Analisa a cópia (não o arquivo do usuário, que pode mudar) e a torna definitiva. */
    public Documento guardar(Recebido recebido) {
        AnaliseDePdf a = analisador.analisar(recebido.temporario());
        armazem.promover(recebido);
        return new Documento(recebido.hash(), recebido.tamanho(), a.paginas(), a.assinaturas(), a.docMdp(),
                a.protegido(), relogio.agora());
    }

    /**
     * Lê o texto do PDF guardado para a pesquisa documental (§11). Nunca impede a operação: se a
     * leitura falhar, o resultado registra a falha e o PDF segue normalmente.
     */
    public TextoDoPdf lerTexto(Documento d) {
        try {
            return TextoDoPdf.lido(d.hash(), analisador.textoPorPagina(armazem.caminho(d.hash())), relogio.agora());
        } catch (ErroDeDominio | IllegalArgumentException e) {
            registro.aviso("texto.falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("pdf", gestormaterias.aplicacao.portas.RegistroTecnico.pdf(d.hash()),
                    "paginas", d.paginas(), "erro", e.getMessage()));
            return TextoDoPdf.falhou(d.hash(), d.paginas(), e.getMessage(), relogio.agora());
        }
    }

    /** Vazio se o OCR pode ser usado; senão, o motivo. */
    public Optional<String> ocrIndisponivel() {
        return ocr.indisponivel();
    }

    /**
     * OCR das páginas sem texto do PDF (§3, §11). Lento (segundos por página): nunca é feito
     * dentro de uma transação nem no caminho do protocolo. Falha do OCR fica registrada no
     * resultado, sem impedir nada; o PDF não volta a aguardar até a versão do OCR mudar.
     */
    public TextoDoPdf fazerOcr(Documento d) {
        Path arquivo = armazem.caminho(d.hash());
        List<String> paginas;
        try {
            paginas = analisador.textoPorPagina(arquivo);
        } catch (ErroDeDominio e) {
            registro.aviso("ocr.falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("pdf", gestormaterias.aplicacao.portas.RegistroTecnico.pdf(d.hash()), "etapa", "leitura do texto",
                    "erro", e.getMessage()));
            return TextoDoPdf.falhou(d.hash(), d.paginas(), e.getMessage(), relogio.agora());
        }
        long inicio = System.nanoTime();
        List<Integer> alvo = TextoDoPdf.paginasParaOcr(paginas);
        try {
            List<PaginaReconhecida> lidas = alvo.isEmpty() ? List.of() : ocr.reconhecer(arquivo, alvo);
            registro.info("ocr.concluido", gestormaterias.aplicacao.portas.RegistroTecnico.dados("pdf", gestormaterias.aplicacao.portas.RegistroTecnico.pdf(d.hash()), "paginas", alvo.size(),
                    "ms", (System.nanoTime() - inicio) / 1_000_000));
            return TextoDoPdf.comOcr(d.hash(), paginas, lidas, relogio.agora(), null);
        } catch (ErroDeDominio | IllegalArgumentException e) {
            registro.aviso("ocr.falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("pdf", gestormaterias.aplicacao.portas.RegistroTecnico.pdf(d.hash()), "paginas", alvo.size(),
                    "erro", e.getMessage()));
            return TextoDoPdf.comOcr(d.hash(), paginas, List.of(), relogio.agora(), e.getMessage());
        }
    }

    /** Lê e registra o texto, se ainda não foi lido pela versão atual do leitor (na transação em curso). */
    public static void registrarTexto(Repositorios r, TextoDoPdf texto) {
        if (texto != null && r.textos().situacao(texto.documento()).map(t -> !t.atual()).orElse(true)) {
            r.textos().registrar(texto);
        }
    }

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");

    public void descartar(Recebido recebido) {
        armazem.descartar(recebido);
    }

    /** Imagem da página do PDF guardado, para posicionar o selo na tela. */
    public AnalisadorDePdf.ImagemDePagina desenharPagina(Documento d, int pagina, float pontosPorPolegada) {
        return analisador.desenharPagina(armazem.caminho(d.hash()), pagina, pontosPorPolegada);
    }

    public ArmazemDeDocumentos armazem() {
        return armazem;
    }

    /**
     * Bloqueia PDF idêntico ao original de uma matéria vigente (§8, AC04), sem exceção no fluxo
     * normal. Matéria cancelada não conta. O banco tem a mesma proteção (tabela
     * {@code documentos_vigentes}).
     *
     * @param propriaMateriaId matéria em correção, que não conta como duplicidade de si mesma
     */
    public static void exigirSemDuplicidade(Repositorios r, String hash, String propriaMateriaId) {
        r.materias().vigenteComDocumento(hash)
                .filter(m -> !m.id().equals(propriaMateriaId))
                .ifPresent(RecepcaoDePdf::recusar);
    }

    private static void recusar(Materia m) {
        throw new DocumentoDuplicado(m.id(), m.vigente().identificacao(), m.vigente().protocoloGeral());
    }
}

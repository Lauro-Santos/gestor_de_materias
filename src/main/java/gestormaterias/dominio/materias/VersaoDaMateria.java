package gestormaterias.dominio.materias;

import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.MotivoObrigatorio;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.numeracao.FormatoNumero;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.FormaDeEntrega;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Retrato imutável de uma matéria num momento (§6 e §14). A versão 1 nasce no protocolo; cada
 * correção cria a versão seguinte, com motivo e lista dos campos alterados. Versões anteriores
 * nunca mudam.
 *
 * <p>Nome e sigla do tipo e nomes dos autores são guardados como eram na época, para que
 * alterações posteriores nos cadastros não reescrevam o histórico.
 */
public record VersaoDaMateria(
        int versao,
        int exercicio,
        String tipoId,
        String tipoNome,
        String tipoSigla,
        int numeroGeral,
        String atribuicaoGeralId,
        int numeroMateria,
        String atribuicaoMateriaId,
        String ementa,
        List<AutorDaVersao> autores,
        Instant dataOficial,
        String documentoOriginal,
        String nomeArquivoOriginal,
        String documentoProtocolado,
        FormaDeEntrega formaDeEntrega,
        ConfiguracaoDoSelo selo,
        Long dadosInstitucionaisId,
        Set<CampoCorrigivel> camposAlterados,
        String motivo,
        Instant criadaEm) {

    public static final int MAX_EMENTA = 4000;

    public VersaoDaMateria {
        if (versao < 1) {
            throw new IllegalArgumentException("versão inválida: " + versao);
        }
        Objects.requireNonNull(tipoId, "tipoId");
        Objects.requireNonNull(tipoNome, "tipoNome");
        Objects.requireNonNull(atribuicaoGeralId, "atribuicaoGeralId");
        Objects.requireNonNull(atribuicaoMateriaId, "atribuicaoMateriaId");
        Objects.requireNonNull(dataOficial, "dataOficial");
        Objects.requireNonNull(criadaEm, "criadaEm");
        if (numeroGeral < 1 || numeroMateria < 1) {
            throw new IllegalArgumentException("números devem ser positivos");
        }
        ementa = Textos.exigir(ementa, "ementa", MAX_EMENTA);
        autores = List.copyOf(Objects.requireNonNull(autores, "autores"));
        if ((documentoOriginal == null) != (nomeArquivoOriginal == null)) {
            throw new IllegalArgumentException("PDF original sem nome de arquivo, ou o contrário");
        }
        if (documentoOriginal != null) {
            Documento.exigirHash(documentoOriginal);
        }
        // Com PDF: há o arquivo protocolado (com selo ou comprovante); selo só na forma SELO. Exceção:
        // versões gravadas antes do módulo do selo têm PDF original sem PDF protocolado; a próxima
        // correção gera o protocolado (o banco exige o par completo em toda versão nova).
        if ((documentoOriginal == null && documentoProtocolado != null)
                || (documentoProtocolado == null) != (formaDeEntrega == null)
                || (formaDeEntrega == FormaDeEntrega.SELO) != (selo != null)) {
            throw new IllegalArgumentException("PDF original, PDF protocolado, forma de entrega e selo incoerentes");
        }
        if (documentoProtocolado != null) {
            Documento.exigirHash(documentoProtocolado);
        }
        if (autores.isEmpty()) {
            throw new ErroDeDominio("informe ao menos um autor");
        }
        Set<String> ids = new HashSet<>();
        for (AutorDaVersao a : autores) {
            if (!ids.add(a.autorId())) {
                throw new ErroDeDominio("o autor \"" + a.nome() + "\" foi informado mais de uma vez");
            }
        }
        camposAlterados = camposAlterados == null || camposAlterados.isEmpty()
                ? Set.of()
                : Set.copyOf(EnumSet.copyOf(camposAlterados));
        if (versao == 1) {
            if (!camposAlterados.isEmpty() || motivo != null) {
                throw new IllegalArgumentException("a versão 1 não tem correção nem motivo");
            }
        } else {
            motivo = MotivoObrigatorio.exigir(motivo);
            if (camposAlterados.isEmpty()) {
                throw new ErroDeDominio("a correção não altera nenhum campo");
            }
        }
    }

    /**
     * Próxima versão a partir da atual, calculando sozinha quais campos mudaram. Os dados da
     * Câmara continuam os do protocolo: alterá-los depois não muda a matéria (§12).
     *
     * @throws ErroDeDominio se nada mudar
     */
    public static VersaoDaMateria corrigida(VersaoDaMateria atual, String tipoId, String tipoNome, String tipoSigla,
            int numeroGeral, String atribuicaoGeralId, int numeroMateria, String atribuicaoMateriaId,
            String ementa, List<AutorDaVersao> autores, Instant dataOficial, String documentoOriginal,
            String nomeArquivoOriginal, String documentoProtocolado, FormaDeEntrega forma, ConfiguracaoDoSelo selo,
            String motivo, Instant criadaEm) {
        Set<CampoCorrigivel> d = alteracoes(atual, tipoId, atribuicaoGeralId, atribuicaoMateriaId, ementa, autores,
                dataOficial, documentoOriginal, selo);
        if (d.isEmpty()) {
            throw new ErroDeDominio("a correção não altera nenhum campo");
        }
        if (!d.contains(CampoCorrigivel.PDF_ORIGINAL)) {
            nomeArquivoOriginal = atual.nomeArquivoOriginal(); // mesmo conteúdo: o nome não muda
        }
        return new VersaoDaMateria(atual.versao() + 1, atual.exercicio(), tipoId, tipoNome, tipoSigla,
                numeroGeral, atribuicaoGeralId, numeroMateria, atribuicaoMateriaId,
                ementa, autores, dataOficial, documentoOriginal, nomeArquivoOriginal, documentoProtocolado, forma, selo,
                atual.dadosInstitucionaisId(), d, motivo, criadaEm);
    }

    /**
     * Campos corrigíveis que mudam em relação à versão atual. Serve para recusar correção vazia
     * antes de gerar o PDF protocolado. O PDF protocolado não é campo: é consequência dos demais.
     *
     * @throws ErroDeDominio se o PDF original for removido
     */
    public static Set<CampoCorrigivel> alteracoes(VersaoDaMateria atual, String tipoId, String atribuicaoGeralId,
            String atribuicaoMateriaId, String ementa, List<AutorDaVersao> autores, Instant dataOficial,
            String documentoOriginal, ConfiguracaoDoSelo selo) {
        if (atual.documentoOriginal() != null && documentoOriginal == null) {
            throw new ErroDeDominio("o PDF original pode ser substituído, mas não removido");
        }
        Set<CampoCorrigivel> d = EnumSet.noneOf(CampoCorrigivel.class);
        if (!atual.atribuicaoGeralId().equals(atribuicaoGeralId)) {
            d.add(CampoCorrigivel.NUMERO_GERAL);
        }
        if (!atual.tipoId().equals(tipoId)) {
            d.add(CampoCorrigivel.TIPO);
        }
        if (!atual.atribuicaoMateriaId().equals(atribuicaoMateriaId)) {
            d.add(CampoCorrigivel.NUMERO_MATERIA);
        }
        if (!atual.ementa().equals(Textos.limpar(ementa))) {
            d.add(CampoCorrigivel.EMENTA);
        }
        if (!idsDosAutores(atual.autores()).equals(idsDosAutores(autores))) {
            d.add(CampoCorrigivel.AUTORES);
        }
        if (!atual.dataOficial().equals(dataOficial)) {
            d.add(CampoCorrigivel.DATA_OFICIAL);
        }
        if (!Objects.equals(atual.documentoOriginal(), documentoOriginal)) {
            d.add(CampoCorrigivel.PDF_ORIGINAL);
        }
        // Com o mesmo PDF original, passar a ter selo (versão anterior ao módulo do selo, ou PDF
        // assinado que tinha comprovante) corrige modelo e posição; deixar de ter selo muda a
        // aparência. Com outro PDF, essas mudanças são consequência da troca do PDF.
        boolean mesmoPdf = atual.documentoOriginal() != null && atual.documentoOriginal().equals(documentoOriginal);
        if (mesmoPdf && atual.selo() == null && selo != null) {
            d.add(CampoCorrigivel.APARENCIA_SELO);
            d.add(CampoCorrigivel.POSICAO_SELO);
        } else if (mesmoPdf && atual.selo() != null && selo == null) {
            d.add(CampoCorrigivel.APARENCIA_SELO);
        } else if (atual.selo() != null && selo != null) {
            if (atual.selo().modelo() != selo.modelo()) {
                d.add(CampoCorrigivel.APARENCIA_SELO);
            }
            if (!atual.selo().mesmaPosicao(selo)) {
                d.add(CampoCorrigivel.POSICAO_SELO);
            }
        }
        return d;
    }

    /** Campos que diferem entre duas versões. */
    public static Set<CampoCorrigivel> diferencas(VersaoDaMateria a, VersaoDaMateria b) {
        return alteracoes(a, b.tipoId(), b.atribuicaoGeralId(), b.atribuicaoMateriaId(), b.ementa(), b.autores(),
                b.dataOficial(), b.documentoOriginal(), b.selo());
    }

    /** Ordem importa: o primeiro autor é o autor principal. */
    private static List<String> idsDosAutores(List<AutorDaVersao> autores) {
        return autores.stream().map(AutorDaVersao::autorId).toList();
    }

    public Optional<String> sigla() {
        return Optional.ofNullable(tipoSigla);
    }

    /** SHA-256 do PDF original; vazio nas matérias protocoladas antes do módulo de PDF. */
    public Optional<String> pdfOriginal() {
        return Optional.ofNullable(documentoOriginal);
    }

    public Optional<String> motivoDaCorrecao() {
        return Optional.ofNullable(motivo);
    }

    /** Ex.: "PL 012/2026" (ou "012/2026" se o tipo não tiver sigla). */
    public String identificacao() {
        return FormatoNumero.formatar(numeroMateria, exercicio, tipoSigla);
    }

    /** Ex.: "045/2026". */
    public String protocoloGeral() {
        return FormatoNumero.formatar(numeroGeral, exercicio, null);
    }
}

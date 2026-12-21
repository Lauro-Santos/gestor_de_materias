package gestormaterias.dominio.acervo;

import gestormaterias.dominio.Textos;
import gestormaterias.dominio.documentos.Documento;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Lei do acervo local (§9), cadastrada pela pessoa (manualmente ou por planilha). Não é matéria
 * protocolada: um Projeto de Lei não equivale a lei, e o sistema mostra sempre a diferença.
 *
 * @param documento PDF do texto da lei, guardado internamente (opcional)
 * @param fonte de onde veio o registro, ex.: "cadastro manual" ou "planilha leis-2020.xlsx"
 */
public record Lei(String id, DadosDaLei dados, String documento, String nomeArquivo, String fonte,
        String cadastradaPor, Instant cadastradaEm, Instant alteradaEm) {
    public static final String CADASTRO_MANUAL = "cadastro manual";
    public static final int MAX_FONTE = 200;
    public static final int MAX_NOME_ARQUIVO = 255;

    public Lei {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(dados, "dados");
        if ((documento == null) != (nomeArquivo == null)) {
            throw new IllegalArgumentException("PDF da lei sem nome do arquivo, ou o contrário");
        }
        if (documento != null) {
            Documento.exigirHash(documento);
            nomeArquivo = Textos.exigir(nomeArquivo, "nome do arquivo", MAX_NOME_ARQUIVO);
        }
        fonte = Textos.exigir(fonte, "fonte", MAX_FONTE);
        Objects.requireNonNull(cadastradaPor, "cadastradaPor");
        Objects.requireNonNull(cadastradaEm, "cadastradaEm");
        Objects.requireNonNull(alteradaEm, "alteradaEm");
    }

    public static Lei nova(DadosDaLei dados, String documento, String nomeArquivo, String fonte, String por,
            Instant em) {
        return new Lei(UUID.randomUUID().toString(), dados, documento, nomeArquivo, fonte, por, em, em);
    }

    public Lei comDados(DadosDaLei novos, Instant em) {
        return new Lei(id, novos, documento, nomeArquivo, fonte, cadastradaPor, cadastradaEm, em);
    }

    public Lei comPdf(String hash, String nome, Instant em) {
        return new Lei(id, dados, hash, nome, fonte, cadastradaPor, cadastradaEm, em);
    }

    public String identificacao() {
        return dados.identificacao();
    }

    public Optional<String> pdf() {
        return Optional.ofNullable(documento);
    }
}

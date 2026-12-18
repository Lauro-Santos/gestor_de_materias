package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.selo.AvaliacaoDoSelo;
import java.nio.file.Path;

/**
 * Validação das assinaturas de PDF (§4, RF092–096). Confere a integridade criptográfica e
 * classifica o que mudou entre o PDF assinado e o mesmo PDF com o selo. A confiança na cadeia de
 * certificados (ICP-Brasil, Gov.br) não entra na decisão: o selo não mexe nela, e a sua
 * verificação depende de raízes e listas de revogação ainda não configuradas.
 */
public interface ValidadorDeAssinaturas {

    /**
     * O selo gravado em {@code selado} pode ser entregue sem comprometer as assinaturas de
     * {@code original}? Nunca lança exceção por PDF malformado: um resultado inconclusivo é uma
     * recusa, com o motivo.
     */
    AvaliacaoDoSelo avaliar(Path original, Path selado);
}

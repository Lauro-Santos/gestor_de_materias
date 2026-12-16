package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.externa.ArquivoExterno;
import gestormaterias.dominio.externa.SituacaoDaCopia;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Situação das cópias externas e registro dos arquivos que o sistema gravou na pasta externa. */
public interface RepositorioDeCopiasExternas {
    Optional<SituacaoDaCopia> situacao(String materiaId);

    void marcar(SituacaoDaCopia situacao);

    /** Marca todas as matérias (protocoladas e canceladas) como pendentes. */
    void marcarTodasPendentes(String detalhe, Instant em);

    /** Matérias com cópia pendente, na ordem em que foram marcadas. */
    List<String> pendentes();

    /** Situações que não estão em dia (pendentes e conflitos). */
    List<SituacaoDaCopia> comProblema();

    /** Ids de todas as matérias, para a verificação completa da pasta. */
    List<String> todasAsMaterias();

    List<ArquivoExterno> arquivos(String materiaId);

    /** Registro do arquivo neste caminho (comparação sem distinguir maiúsculas, como no Windows). */
    Optional<ArquivoExterno> arquivo(String caminho);

    /** Grava ou substitui o registro do caminho. */
    void registrar(ArquivoExterno arquivo);

    void esquecer(String caminho);

    /** Esquece todos os arquivos registrados (troca de pasta: os da pasta antiga ficam lá). */
    void esquecerTodos();
}

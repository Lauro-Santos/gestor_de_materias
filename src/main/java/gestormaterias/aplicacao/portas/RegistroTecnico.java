package gestormaterias.aplicacao.portas;

import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Logs técnicos (§13 RNF029): o que o suporte precisa para entender uma falha ou uma lentidão,
 * separado da auditoria, que registra os atos das pessoas.
 *
 * <p>Regras: registrar nunca lança exceção nem impede a operação; os dados registrados são
 * técnicos (eventos, identificadores internos, contagens, durações). Senhas, nomes, logins,
 * ementas e nomes de arquivo do usuário não são passados ao registro; o adaptador ainda retira
 * das mensagens de erro o que pareça dado pessoal (§13 RNF030).
 */
@FunctionalInterface
public interface RegistroTecnico {
    /** Não registra nada (testes e montagens sem pasta de dados). */
    RegistroTecnico NENHUM = (nivel, evento, dados, erro) -> {};

    enum Nivel {
        INFO("INFO"), AVISO("AVISO"), ERRO("ERRO");

        private final String rotulo;

        Nivel(String rotulo) { this.rotulo = rotulo; }

        public String rotulo() { return rotulo; }
    }

    /**
     * @param evento nome técnico curto, como {@code backup.concluido}
     * @param dados pares chave e valor, na ordem; valores nulos aparecem como "-"
     * @param erro exceção a registrar com a pilha; pode ser nula
     */
    void registrar(Nivel nivel, String evento, Map<String, ?> dados, Throwable erro);

    default void info(String evento, Map<String, ?> dados) { registrar(Nivel.INFO, evento, dados, null); }

    default void aviso(String evento, Map<String, ?> dados) { registrar(Nivel.AVISO, evento, dados, null); }

    default void erro(String evento, Map<String, ?> dados, Throwable erro) {
        registrar(Nivel.ERRO, evento, dados, erro);
    }

    /** Erros e avisos registrados desde {@code desde}; vazio se este registro não guarda nada. */
    default Optional<Resumo> resumo(Instant desde) { return Optional.empty(); }

    /** @param ultimoErro a linha do último erro, sem a pilha */
    record Resumo(Path pasta, int erros, int avisos, Optional<String> ultimoErro) {}

    /** Monta os dados na ordem dada: {@code dados("tipo", "completo", "ms", 120)}. */
    static Map<String, Object> dados(Object... chavesEValores) {
        if (chavesEValores.length % 2 != 0) {
            throw new IllegalArgumentException("chaves e valores em pares");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < chavesEValores.length; i += 2) {
            m.put(String.valueOf(chavesEValores[i]), chavesEValores[i + 1]);
        }
        return m;
    }

    /** Começo do SHA-256 de um PDF: identifica o arquivo sem expor o nome que o usuário deu. */
    static String pdf(String hash) {
        return hash == null ? null : hash.substring(0, Math.min(12, hash.length()));
    }
}

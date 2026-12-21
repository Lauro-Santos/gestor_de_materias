package gestormaterias.dominio.identidade;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Código de recuperação de acesso (§7, APROVADO em 2026-12-21): permite definir uma senha nova
 * quando todas as senhas de gestor se perderam, sem internet nem servidor. Há dois: o do
 * suporte, que redefine a senha de uma conta de suporte, e o da Câmara, guardado pelo
 * administrador, que redefine a senha de um administrador. Cada código é mostrado uma única vez
 * ao ser gerado, só o resumo (Argon2id) fica no banco, e vale para um único uso.
 *
 * <p>Formato: 24 caracteres do alfabeto de Crockford (sem I, L, O e U, que se confundem), em
 * seis grupos de quatro: 120 bits aleatórios. Na digitação, espaços, hífens e maiúsculas não
 * importam, e O, I e L são lidos como 0, 1 e 1.
 */
public final class CodigoDeRecuperacao {
    public static final String ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    public static final int CARACTERES = 24;

    /** Qual dos dois códigos. */
    public enum Tipo {
        SUPORTE("do suporte", Papel.SUPORTE),
        CAMARA("da Câmara", Papel.ADMINISTRADOR);

        private final String descricao;
        private final Papel papel;

        Tipo(String descricao, Papel papel) {
            this.descricao = descricao;
            this.papel = papel;
        }

        /** "do suporte", "da Câmara". */
        public String descricao() {
            return descricao;
        }

        /** Papel da conta cuja senha o código redefine. */
        public Papel papel() {
            return papel;
        }
    }

    /**
     * Situação de um dos códigos.
     *
     * @param resumo Argon2id do código vigente; nulo se nunca gerado ou já usado
     */
    public record Estado(Tipo tipo, String resumo, Instant geradoEm, String geradoPor, int tentativasErradas,
            Instant bloqueadoAte) {
        public Estado {
            Objects.requireNonNull(tipo);
            if (tentativasErradas < 0) {
                throw new IllegalArgumentException("tentativas inválidas");
            }
        }

        public boolean vigente() {
            return resumo != null;
        }

        public boolean bloqueado(Instant agora) {
            return bloqueadoAte != null && agora.isBefore(bloqueadoAte);
        }

        /** Código novo: zera tentativas e bloqueio. */
        public static Estado gerado(Tipo tipo, String resumo, Instant em, String usuarioId) {
            return new Estado(tipo, Objects.requireNonNull(resumo), em, usuarioId, 0, null);
        }

        /** Mais uma tentativa errada; na quinta seguida, bloqueia a recuperação por 15 minutos. */
        public Estado comTentativaErrada(Instant agora) {
            int n = bloqueadoAte != null && !agora.isBefore(bloqueadoAte) ? 1 : tentativasErradas + 1;
            Instant ate = n >= PoliticaDeBloqueio.TENTATIVAS ? agora.plus(PoliticaDeBloqueio.DURACAO) : null;
            return new Estado(tipo, resumo, geradoEm, geradoPor, n >= PoliticaDeBloqueio.TENTATIVAS ? 0 : n, ate);
        }

        /** Usado: deixa de valer; é preciso gerar outro. */
        public Estado usado() {
            return new Estado(tipo, null, geradoEm, geradoPor, 0, null);
        }
    }

    private CodigoDeRecuperacao() {}

    /** Código novo, já agrupado ("ABCD-EFGH-…"). */
    public static String gerar(SecureRandom aleatorio) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CARACTERES; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    /**
     * Forma canônica do que foi digitado (sem separadores, maiúsculas, O/I/L corrigidos), ou
     * vazio se não puder ser um código.
     */
    public static Optional<String> normalizar(String digitado) {
        if (digitado == null) {
            return Optional.empty();
        }
        StringBuilder sb = new StringBuilder();
        for (char ch : digitado.toUpperCase(Locale.ROOT).toCharArray()) {
            if (ch == ' ' || ch == '-' || ch == '\t') {
                continue;
            }
            char c = switch (ch) {
                case 'O' -> '0';
                case 'I', 'L' -> '1';
                default -> ch;
            };
            if (ALFABETO.indexOf(c) < 0) {
                return Optional.empty();
            }
            sb.append(c);
        }
        return sb.length() == CARACTERES ? Optional.of(sb.toString()) : Optional.empty();
    }
}

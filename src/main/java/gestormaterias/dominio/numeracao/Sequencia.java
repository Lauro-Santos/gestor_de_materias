package gestormaterias.dominio.numeracao;

import gestormaterias.dominio.MotivoObrigatorio;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Agregado de um escopo de numeração (documento mestre, §2).
 *
 * <p>Como o exercício faz parte do {@link Escopo}, a reinicialização anual é estrutural:
 * um exercício novo é uma sequência nova, e as anteriores não mudam.
 *
 * <p>Regras aprovadas:
 * <ul>
 *   <li>nunca há dois números vigentes ou reservados iguais no mesmo escopo;
 *   <li>o próximo número automático é o menor número livre até o maior já atribuído
 *       (liberado por cancelamento ou correção, ou lacuna); sem nenhum livre, é o maior + 1
 *       (decisão do usuário, §19, 2026-12-23, que substitui "nunca preencher lacunas");
 *   <li>a atribuição manual justificada continua possível (a permissão é verificada na
 *       camada de aplicação);
 *   <li>cada atribuição guarda vínculo histórico com a matéria.
 * </ul>
 *
 * <p>Decisões de referência (documento mestre, §19): {@code maiorAtribuido} só avança na
 * confirmação; reserva descartada que ainda era o maior número em uso volta a ser o próximo
 * automático; atribuição manual acima do maior número é aceita e eleva o limite ao ser confirmada.
 */
public final class Sequencia {
    private final Escopo escopo;
    private int maiorAtribuido;
    private final List<Atribuicao> atribuicoes;

    public Sequencia(Escopo escopo) {
        this(escopo, 0, List.of());
    }

    private Sequencia(Escopo escopo, int maiorAtribuido, Collection<Atribuicao> atribuicoes) {
        this.escopo = Objects.requireNonNull(escopo, "escopo");
        this.maiorAtribuido = maiorAtribuido;
        this.atribuicoes = new ArrayList<>(atribuicoes);
        validarInvariantes();
    }

    /** Recria o agregado a partir da persistência, validando invariantes. */
    public static Sequencia reconstituir(Escopo escopo, int maiorAtribuido, Collection<Atribuicao> atribuicoes) {
        return new Sequencia(escopo, maiorAtribuido, atribuicoes);
    }

    // ------------------------------------------------------------------ consulta

    public Escopo escopo() {
        return escopo;
    }

    public int maiorAtribuido() {
        return maiorAtribuido;
    }

    public List<Atribuicao> atribuicoes() {
        return List.copyOf(atribuicoes);
    }

    /** Próximo número automático: o menor livre até o maior atribuído; sem nenhum, o maior + 1. */
    public int proximoAutomatico() {
        List<Integer> livres = numerosLivresParaReuso();
        if (!livres.isEmpty()) {
            return livres.getFirst();
        }
        int maior = maiorAtribuido;
        for (Atribuicao a : atribuicoes) {
            if (a.estado().ocupaNumero()) {
                maior = Math.max(maior, a.numero());
            }
        }
        return maior + 1;
    }

    public Optional<Atribuicao> ocupante(int numero) {
        return atribuicoes.stream()
                .filter(a -> a.numero() == numero && a.estado().ocupaNumero())
                .findFirst();
    }

    public Optional<Atribuicao> vigenteDaMateria(String materiaId) {
        return daMateria(materiaId, EstadoAtribuicao.VIGENTE);
    }

    /**
     * Números até o maior atribuído que não estão em uso: liberados e lacunas. O menor deles é o
     * próximo automático; os demais também podem ser escolhidos por atribuição manual autorizada.
     */
    public List<Integer> numerosLivresParaReuso() {
        Set<Integer> ocupados = new HashSet<>();
        for (Atribuicao a : atribuicoes) {
            if (a.estado().ocupaNumero()) {
                ocupados.add(a.numero());
            }
        }
        return IntStream.rangeClosed(1, maiorAtribuido).filter(n -> !ocupados.contains(n)).boxed().toList();
    }

    public List<Atribuicao> historico(int numero) {
        return atribuicoes.stream().filter(a -> a.numero() == numero).toList();
    }

    // ------------------------------------------------------------------ comandos

    public Atribuicao reservarAutomatico(String materiaId, Instant em) {
        return reservar(proximoAutomatico(), materiaId, OrigemAtribuicao.AUTOMATICA, null, em);
    }

    /** Reutilização ou correção de número, sempre justificada. */
    public Atribuicao reservarManual(int numero, String materiaId, String motivo, Instant em) {
        return reservar(numero, materiaId, OrigemAtribuicao.MANUAL, MotivoObrigatorio.exigir(motivo), em);
    }

    public Atribuicao confirmar(String atribuicaoId, Instant em) {
        Objects.requireNonNull(em, "em");
        Atribuicao a = obter(atribuicaoId);
        if (a.estado() != EstadoAtribuicao.RESERVADA) {
            throw new TransicaoInvalida("só reservas podem ser confirmadas (" + a.estado() + ")");
        }
        if (vigenteDaMateria(a.materiaId()).isPresent()) {
            throw new TransicaoInvalida("a matéria já tem número vigente neste escopo; libere-o antes");
        }
        a.confirmar(em);
        maiorAtribuido = Math.max(maiorAtribuido, a.numero());
        return a;
    }

    public Atribuicao descartarReserva(String atribuicaoId, String motivo, Instant em) {
        Objects.requireNonNull(em, "em");
        String m = MotivoObrigatorio.exigir(motivo);
        Atribuicao a = obter(atribuicaoId);
        if (a.estado() != EstadoAtribuicao.RESERVADA) {
            throw new TransicaoInvalida("só reservas podem ser descartadas (" + a.estado() + ")");
        }
        a.encerrar(EstadoAtribuicao.DESCARTADA, em, m);
        return a;
    }

    /** Libera número vigente (cancelamento ou correção); ele passa a ser candidato ao próximo automático. */
    public Atribuicao liberar(String atribuicaoId, String motivo, Instant em) {
        Objects.requireNonNull(em, "em");
        String m = MotivoObrigatorio.exigir(motivo);
        Atribuicao a = obter(atribuicaoId);
        if (a.estado() != EstadoAtribuicao.VIGENTE) {
            throw new TransicaoInvalida("só números vigentes podem ser liberados (" + a.estado() + ")");
        }
        a.encerrar(EstadoAtribuicao.LIBERADA, em, m);
        return a;
    }

    // ------------------------------------------------------------------ internos

    private Atribuicao reservar(int numero, String materiaId, OrigemAtribuicao origem, String motivo, Instant em) {
        Objects.requireNonNull(em, "em");
        if (materiaId == null || materiaId.isBlank()) {
            throw new IllegalArgumentException("materiaId obrigatório"); // erro de programação, não do usuário
        }
        if (numero < 1) {
            throw new NumeroInvalido("número deve ser inteiro positivo: " + numero);
        }
        ocupante(numero).ifPresent(o -> {
            throw new NumeroOcupado("número " + numero + " já está " + o.estado() + " em " + escopo);
        });
        if (daMateria(materiaId, EstadoAtribuicao.RESERVADA).isPresent()) {
            throw new TransicaoInvalida("a matéria já tem reserva pendente neste escopo");
        }
        Atribuicao a = new Atribuicao(
                UUID.randomUUID().toString(), escopo, numero, materiaId, origem, motivo,
                EstadoAtribuicao.RESERVADA, em, null, null, null);
        atribuicoes.add(a);
        return a;
    }

    private Atribuicao obter(String atribuicaoId) {
        return atribuicoes.stream()
                .filter(a -> a.id().equals(atribuicaoId))
                .findFirst()
                .orElseThrow(() -> new AtribuicaoInexistente(atribuicaoId));
    }

    private Optional<Atribuicao> daMateria(String materiaId, EstadoAtribuicao estado) {
        return atribuicoes.stream()
                .filter(a -> a.materiaId().equals(materiaId) && a.estado() == estado)
                .findFirst();
    }

    private void validarInvariantes() {
        if (maiorAtribuido < 0) {
            throw new InvarianteViolada("maiorAtribuido negativo");
        }
        Set<String> ids = new HashSet<>();
        Set<Integer> ocupados = new HashSet<>();
        Set<String> porMateria = new HashSet<>();
        int maiorConfirmado = 0;
        for (Atribuicao a : atribuicoes) {
            if (!a.escopo().equals(escopo)) {
                throw new InvarianteViolada("atribuição " + a.id() + " de outro escopo");
            }
            if (!ids.add(a.id())) {
                throw new InvarianteViolada("atribuição repetida: " + a.id());
            }
            if (a.numero() < 1) {
                throw new InvarianteViolada("número inválido: " + a.numero());
            }
            if (a.estado().ocupaNumero()) {
                if (!ocupados.add(a.numero())) {
                    throw new InvarianteViolada("número " + a.numero() + " duplicado em " + escopo);
                }
                if (!porMateria.add(a.materiaId() + "|" + a.estado())) {
                    throw new InvarianteViolada(
                            "matéria " + a.materiaId() + " com mais de uma atribuição " + a.estado());
                }
            }
            if (a.confirmadaEm().isPresent()) {
                maiorConfirmado = Math.max(maiorConfirmado, a.numero());
            }
        }
        if (maiorConfirmado > maiorAtribuido) {
            throw new InvarianteViolada("maiorAtribuido " + maiorAtribuido
                    + " abaixo de número já confirmado " + maiorConfirmado);
        }
    }
}

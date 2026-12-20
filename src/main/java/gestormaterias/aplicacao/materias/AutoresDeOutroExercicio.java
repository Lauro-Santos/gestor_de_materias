package gestormaterias.aplicacao.materias;

import gestormaterias.dominio.ErroDeDominio;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * O rascunho tem autores de outro exercício (§2 e §3, APROVADO pelo usuário em 2026-12-20): o
 * cadastro de autores é anual, então um rascunho preparado em dezembro e protocolado em janeiro
 * precisa dos autores do ano novo. Para cada autor, sugere o autor de mesmo nome (sem diferenciar
 * acentos e maiúsculas) já cadastrado e ativo no exercício atual. Nada é criado nem trocado
 * sozinho: quem protocola confere e grava os autores no rascunho. Nada foi reservado.
 */
public final class AutoresDeOutroExercicio extends ErroDeDominio {
    private static final long serialVersionUID = 1L;

    /** Autor do rascunho e o de mesmo nome no exercício atual, se houver. */
    public record Troca(String autorId, String nome, int exercicioDoAutor, Optional<String> sugeridoId,
            Optional<String> sugeridoNome) {}

    private final int exercicio;
    private final transient List<Troca> trocas;

    public AutoresDeOutroExercicio(int exercicio, List<Troca> trocas) {
        super("o rascunho tem autores de outro exercício, mas o protocolo é de " + exercicio + ": "
                + trocas.stream().filter(t -> t.exercicioDoAutor() != exercicio)
                        .map(t -> t.nome() + " (" + t.exercicioDoAutor() + ")").collect(Collectors.joining(", "))
                + (trocas.stream().allMatch(t -> t.sugeridoId().isPresent())
                        ? "; confira os autores de mesmo nome de " + exercicio
                        : "; cadastre ou copie os autores para " + exercicio + " e escolha-os no rascunho"));
        this.exercicio = exercicio;
        this.trocas = List.copyOf(trocas);
    }

    public int exercicio() { return exercicio; }

    /**
     * Um item por autor do rascunho, na ordem dele. Os que já são do exercício atual vêm com eles
     * mesmos como sugestão.
     */
    public List<Troca> trocas() { return trocas; }

    /** Ids sugeridos, na ordem do rascunho; vazio se algum autor não tiver sugestão. */
    public Optional<List<String>> autoresSugeridos() {
        if (!trocas.stream().allMatch(t -> t.sugeridoId().isPresent())) {
            return Optional.empty();
        }
        return Optional.of(trocas.stream().map(t -> t.sugeridoId().orElseThrow()).toList());
    }
}

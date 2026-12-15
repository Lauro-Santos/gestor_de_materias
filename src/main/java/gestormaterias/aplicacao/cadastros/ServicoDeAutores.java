package gestormaterias.aplicacao.cadastros;

import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.RepositorioDeAutores;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Cadastro anual de autores (§3, RF036–040).
 *
 * <p>A cópia de um exercício para outro é sempre de uma lista escolhida pelo usuário: a tela
 * mostra os autores do exercício anterior e ele confirma quais copiar.
 */
public final class ServicoDeAutores {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;

    public ServicoDeAutores(UnidadeDeTrabalho uow, Relogio relogio) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
    }

    public Autor cadastrar(int exercicio, String nome, NaturezaAutor natureza) {
        return uow.executar(r -> {
            Autor a = Autor.novo(exercicio, nome, natureza, relogio.agora());
            verificarHomonimo(r.autores(), a);
            r.autores().salvar(a);
            return a;
        });
    }

    public Autor alterar(String id, String nome, NaturezaAutor natureza) {
        return uow.executar(r -> {
            Autor a = obter(r.autores(), id);
            a.alterar(nome, natureza, relogio.agora());
            verificarHomonimo(r.autores(), a);
            r.autores().salvar(a);
            return a;
        });
    }

    public Autor ativar(String id, boolean ativo) {
        return uow.executar(r -> {
            Autor a = obter(r.autores(), id);
            if (ativo) {
                a.ativar(relogio.agora());
            } else {
                a.desativar(relogio.agora());
            }
            r.autores().salvar(a);
            return a;
        });
    }

    public List<Autor> listar(int exercicio, boolean incluirInativos) {
        return uow.executar(r -> r.autores().listar(exercicio, incluirInativos));
    }

    /**
     * Copia os autores escolhidos para o exercício de destino, numa única transação.
     * Se algum já existir no destino (mesmo nome), nada é copiado e o conflito é informado.
     */
    public List<Autor> copiar(List<String> idsEscolhidos, int exercicioDestino) {
        if (idsEscolhidos == null || idsEscolhidos.isEmpty()) {
            throw new ErroDeDominio("escolha ao menos um autor para copiar");
        }
        return uow.executar(r -> {
            Instant agora = relogio.agora();
            List<Autor> copiados = new ArrayList<>();
            for (String id : idsEscolhidos.stream().distinct().toList()) {
                Autor origem = obter(r.autores(), id);
                Autor copia = origem.copiarPara(exercicioDestino, agora);
                verificarHomonimo(r.autores(), copia);
                r.autores().salvar(copia);
                copiados.add(copia);
            }
            return copiados;
        });
    }

    static Autor obter(RepositorioDeAutores repo, String id) {
        return repo.buscar(id).orElseThrow(() -> new RegistroInexistente("autor não encontrado"));
    }

    private static void verificarHomonimo(RepositorioDeAutores repo, Autor a) {
        repo.homonimo(a.exercicio(), a.nome(), a.id()).ifPresent(outro -> {
            throw new RegistroDuplicado("já existe o autor \"" + outro.nome() + "\" em " + a.exercicio());
        });
    }
}

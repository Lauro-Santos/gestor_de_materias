package gestormaterias.aplicacao.cadastros;

import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.RepositorioDeTipos;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import java.util.List;
import java.util.Objects;

/**
 * Cadastro permanente de tipos de matéria (§3, RF058–061).
 *
 * <p>Não há exclusão: tipos vinculados a protocolos são preservados, e tipos sem uso podem ser
 * desativados. Permissões e auditoria entram com o módulo de identidade (§7).
 */
public final class ServicoDeTipos {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;

    public ServicoDeTipos(UnidadeDeTrabalho uow, Relogio relogio) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
    }

    public TipoDeMateria cadastrar(String nome, String sigla, String descricao) {
        return uow.executar(r -> {
            TipoDeMateria t = TipoDeMateria.novo(nome, sigla, descricao, relogio.agora());
            verificarDuplicidade(r.tipos(), t);
            r.tipos().salvar(t);
            return t;
        });
    }

    public TipoDeMateria alterar(String id, String nome, String sigla, String descricao) {
        return uow.executar(r -> {
            TipoDeMateria t = obter(r.tipos(), id);
            t.alterar(nome, sigla, descricao, relogio.agora());
            verificarDuplicidade(r.tipos(), t);
            r.tipos().salvar(t);
            return t;
        });
    }

    public TipoDeMateria ativar(String id, boolean ativo) {
        return uow.executar(r -> {
            TipoDeMateria t = obter(r.tipos(), id);
            if (ativo) {
                t.ativar(relogio.agora());
            } else {
                t.desativar(relogio.agora());
            }
            r.tipos().salvar(t);
            return t;
        });
    }

    public List<TipoDeMateria> listar(boolean incluirInativos) {
        return uow.executar(r -> r.tipos().listar(incluirInativos));
    }

    static TipoDeMateria obter(RepositorioDeTipos repo, String id) {
        return repo.buscar(id).orElseThrow(() -> new RegistroInexistente("tipo de matéria não encontrado"));
    }

    private static void verificarDuplicidade(RepositorioDeTipos repo, TipoDeMateria t) {
        repo.conflitante(t.nome(), t.sigla().orElse(null), t.id()).ifPresent(outro -> {
            throw new RegistroDuplicado("já existe o tipo \"" + outro.nome() + "\""
                    + outro.sigla().map(s -> " com sigla " + s).orElse("")
                    + "; nome e sigla não podem se repetir");
        });
    }
}

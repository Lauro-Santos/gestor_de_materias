package gestormaterias.aplicacao.portas;

import gestormaterias.dominio.cadastros.TipoDeMateria;
import java.util.List;
import java.util.Optional;

public interface RepositorioDeTipos {
    Optional<TipoDeMateria> buscar(String id);

    /** Todos os tipos, ordenados por nome. */
    List<TipoDeMateria> listar(boolean incluirInativos);

    /** Outro tipo (diferente de {@code ignorarId}) com o mesmo nome ou sigla, sem diferenciar acentos e caixa. */
    Optional<TipoDeMateria> conflitante(String nome, String sigla, String ignorarId);

    void salvar(TipoDeMateria tipo);

    /** Selo com que o rascunho do tipo começa; vazio: o padrão geral. */
    Optional<gestormaterias.dominio.selo.ConfiguracaoDoSelo> seloPadrao(String tipoId);

    /** @param selo {@code null} volta ao padrão geral */
    void definirSeloPadrao(String tipoId, gestormaterias.dominio.selo.ConfiguracaoDoSelo selo, java.time.Instant em);

    /** Se a ementa das matérias do tipo é comparada com as leis do acervo (§8, Projetos de Lei). */
    boolean comparaComLeis(String tipoId);

    void definirComparaComLeis(String tipoId, boolean compara, java.time.Instant em);

    /** Se o tipo já foi usado em rascunho (mesmo descartado), versão de matéria ou numeração. */
    boolean usado(String tipoId);

    /** Exclui um tipo nunca usado (o banco recusa se tiver sido usado). */
    void excluir(String tipoId);
}

package gestormaterias.aplicacao.identidade;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.portas.CodificadorDeSenhas;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.SenhaIncorreta;
import gestormaterias.dominio.identidade.Usuario;
import java.util.Objects;

/**
 * Verificação de acesso usada por todos os casos de uso (§7; critério AC15: a operação é negada
 * no próprio caso de uso, não só na tela).
 *
 * <p>As verificações rodam dentro da transação da operação, lendo o usuário do banco.
 */
public final class ControleDeAcesso {
    private final UnidadeDeTrabalho uow;
    private final CodificadorDeSenhas senhas;
    private final Auditor auditor;

    public ControleDeAcesso(UnidadeDeTrabalho uow, CodificadorDeSenhas senhas, Auditor auditor) {
        this.uow = Objects.requireNonNull(uow);
        this.senhas = Objects.requireNonNull(senhas);
        this.auditor = Objects.requireNonNull(auditor);
    }

    public Auditor auditor() {
        return auditor;
    }

    /** Conta existente e ativa, mesmo que a senha temporária ainda não tenha sido trocada. */
    public Usuario ativo(Repositorios r, Sessao sessao) {
        Objects.requireNonNull(sessao, "sessão");
        Usuario u = r.usuarios().buscar(sessao.usuarioId())
                .orElseThrow(() -> new AcessoNegado("usuário não encontrado; entre novamente"));
        if (!u.ativo()) {
            throw new AcessoNegado("sua conta está desativada");
        }
        return u;
    }

    /** Conta ativa e com senha definitiva: pode operar o sistema. */
    public Usuario operante(Repositorios r, Sessao sessao) {
        Usuario u = ativo(r, sessao);
        if (u.trocarSenha()) {
            throw new AcessoNegado("troque sua senha temporária antes de continuar");
        }
        return u;
    }

    public Usuario exigir(Repositorios r, Sessao sessao, Permissao permissao) {
        Usuario u = operante(r, sessao);
        if (!u.pode(permissao)) {
            throw new AcessoNegado("você não tem permissão para " + permissao.descricao());
        }
        return u;
    }

    public Usuario exigirGestor(Repositorios r, Sessao sessao) {
        Usuario u = operante(r, sessao);
        u.exigirGestor();
        return u;
    }

    /**
     * Reautenticação de operação sensível (RF084): confere a senha de quem está na sessão. Feita
     * fora da transação da operação, porque o Argon2id é propositalmente lento e não deve segurar
     * o banco. A recusa fica registrada na auditoria.
     */
    public void confirmarSenha(Sessao sessao, String senha) {
        Usuario u = uow.ler(r -> ativo(r, sessao));
        if (senha == null || !senhas.confere(senha, u.senhaCodificada())) {
            uow.executar(r -> {
                auditor.registrar(r, u, AcaoAuditada.REAUTENTICACAO_RECUSADA, ObjetoAuditado.USUARIO, u.id(),
                        null, null, null);
                return null;
            });
            throw new SenhaIncorreta("senha incorreta");
        }
    }
}

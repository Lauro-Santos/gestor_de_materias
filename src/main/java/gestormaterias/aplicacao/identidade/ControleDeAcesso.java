package gestormaterias.aplicacao.identidade;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.portas.CodificadorDeSenhas;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.ContaBloqueada;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.SenhaIncorreta;
import gestormaterias.dominio.identidade.Usuario;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * Verificação de acesso usada por todos os casos de uso (§7; critério AC15: a operação é negada
 * no próprio caso de uso, não só na tela).
 *
 * <p>As verificações rodam dentro da transação da operação, lendo o usuário do banco.
 */
public final class ControleDeAcesso {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;
    private final CodificadorDeSenhas senhas;
    private final Auditor auditor;

    public ControleDeAcesso(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, Auditor auditor) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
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
        conferirSenha(u.id(), senha, AcaoAuditada.REAUTENTICACAO_RECUSADA, null, "senha incorreta");
    }

    /**
     * Único ponto onde uma senha é conferida, aplicando o bloqueio por senhas erradas seguidas
     * ({@link gestormaterias.dominio.identidade.PoliticaDeBloqueio}).
     *
     * <p>Com a conta bloqueada, a senha nem é conferida. Senha errada conta uma tentativa e pode
     * bloquear a conta; senha certa zera a contagem. Recusas e bloqueios ficam na auditoria.
     *
     * @param acaoNaFalha ação registrada quando a senha é recusada
     * @param detalhesNaFalha detalhes dessa ação (pode ser nulo)
     * @param mensagemNaFalha mensagem da {@link SenhaIncorreta}
     * @return o usuário, relido do banco depois de zerar a contagem
     */
    public Usuario conferirSenha(String usuarioId, String senha, AcaoAuditada acaoNaFalha,
            Map<String, String> detalhesNaFalha, String mensagemNaFalha) {
        Usuario u = uow.ler(r -> r.usuarios().buscar(usuarioId))
                .orElseThrow(() -> new AcessoNegado("usuário não encontrado"));
        Instant antes = relogio.agora();
        if (u.bloqueado(antes)) {
            uow.executar(r -> {
                auditor.registrar(r, u, acaoNaFalha, ObjetoAuditado.USUARIO, u.id(), null, detalhesNaFalha,
                        "conta bloqueada");
                return null;
            });
            throw new ContaBloqueada(u.bloqueadoAte().orElseThrow());
        }
        boolean certa = senha != null && senhas.confere(senha, u.senhaCodificada());
        // A recusa é lançada só depois de gravar a tentativa: lançada dentro da transação, ela a desfaria.
        Usuario depois = uow.executar(r -> {
            Instant agora = relogio.agora();
            Usuario atual = r.usuarios().buscar(usuarioId).orElseThrow();
            if (certa) {
                if (atual.registrarSenhaCerta()) {
                    r.usuarios().salvar(atual);
                }
                return atual;
            }
            boolean bloqueou = atual.registrarSenhaErrada(agora);
            r.usuarios().salvar(atual);
            auditor.registrar(r, atual, acaoNaFalha, ObjetoAuditado.USUARIO, atual.id(), null, detalhesNaFalha, null);
            if (bloqueou) {
                auditor.registrar(r, atual, AcaoAuditada.CONTA_BLOQUEADA, ObjetoAuditado.USUARIO, atual.id(), null,
                        Auditor.campos("tentativas", String.valueOf(atual.tentativasErradas()),
                                "bloqueada até", calendario.textoParaRegistro(atual.bloqueadoAte().orElseThrow())), null);
            }
            return atual;
        });
        if (!certa) {
            if (depois.bloqueado(relogio.agora())) {
                throw new ContaBloqueada(depois.bloqueadoAte().orElseThrow());
            }
            throw new SenhaIncorreta(mensagemNaFalha);
        }
        return depois;
    }
}

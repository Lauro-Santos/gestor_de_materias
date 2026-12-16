package gestormaterias.infraestrutura.sqlite;

import gestormaterias.aplicacao.Servicos;
import gestormaterias.aplicacao.identidade.NovaConta;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.infraestrutura.seguranca.Argon2idSenhas;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;

/**
 * Banco de teste com as contas iniciais criadas e as sessões de suporte e administrador abertas.
 * Usa Argon2id com parâmetros mínimos, só para os testes ficarem rápidos.
 */
final class Ambiente {
    static final Argon2idSenhas SENHAS = new Argon2idSenhas(new Argon2idSenhas.Parametros(64, 1, 1));
    /** Senha de todas as contas criadas por este ambiente. */
    static final String SENHA = "senha-de-teste-1";
    static final String SENHA_TEMPORARIA = "temporaria-123";

    final BancoSqlite banco;
    final UnidadeDeTrabalhoSqlite uow;
    final Servicos s;
    final Sessao suporte;
    final Sessao adm;

    private Ambiente(BancoSqlite banco, UnidadeDeTrabalhoSqlite uow, Servicos s, Sessao suporte, Sessao adm) {
        this.banco = banco;
        this.uow = uow;
        this.s = s;
        this.suporte = suporte;
        this.adm = adm;
    }

    /** Abre (ou reabre) o banco; na primeira vez cria as contas "suporte" e "admin". */
    static Ambiente abrir(Path arquivo, Relogio relogio) {
        BancoSqlite banco = BancoSqlite.abrir(arquivo);
        UnidadeDeTrabalhoSqlite uow = new UnidadeDeTrabalhoSqlite(banco);
        Servicos s = servicos(uow, relogio);
        if (s.identidade().precisaConfiguracaoInicial()) {
            s.identidade().configurarPrimeiroAcesso(new NovaConta("suporte", "Suporte Técnico", SENHA),
                    new NovaConta("admin", "Administradora", SENHA));
        }
        return new Ambiente(banco, uow, s, s.identidade().entrar("suporte", SENHA),
                s.identidade().entrar("admin", SENHA));
    }

    static Servicos servicos(UnidadeDeTrabalho uow, Relogio relogio) {
        return Servicos.montar(uow, relogio, CalendarioInstitucional.padrao(), SENHAS);
    }

    /** Cria um operador com as permissões dadas, já com a senha definitiva {@link #SENHA}. */
    Sessao operador(String login, Permissao... permissoes) {
        EnumSet<Permissao> p = EnumSet.noneOf(Permissao.class);
        p.addAll(List.of(permissoes));
        s.identidade().criar(adm, login, "Operador " + login, Papel.OPERADOR, p, SENHA_TEMPORARIA);
        Sessao temporaria = s.identidade().entrar(login, SENHA_TEMPORARIA);
        return s.identidade().trocarMinhaSenha(temporaria, SENHA_TEMPORARIA, SENHA);
    }
}

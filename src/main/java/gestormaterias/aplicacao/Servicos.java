package gestormaterias.aplicacao;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.auditoria.ServicoDeAuditoria;
import gestormaterias.aplicacao.cadastros.ServicoDeAutores;
import gestormaterias.aplicacao.cadastros.ServicoDeTipos;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.ServicoDeIdentidade;
import gestormaterias.aplicacao.materias.ServicoDeMaterias;
import gestormaterias.aplicacao.numeracao.ServicoDeNumeracao;
import gestormaterias.aplicacao.portas.CodificadorDeSenhas;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;

/** Todos os casos de uso, ligados às mesmas portas. */
public record Servicos(
        CalendarioInstitucional calendario,
        ServicoDeIdentidade identidade,
        ServicoDeAuditoria auditoria,
        ServicoDeTipos tipos,
        ServicoDeAutores autores,
        ServicoDeNumeracao numeracao,
        ServicoDeMaterias materias) {

    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas) {
        ControleDeAcesso acesso = new ControleDeAcesso(uow, relogio, calendario, senhas, new Auditor(relogio));
        return new Servicos(
                calendario,
                new ServicoDeIdentidade(uow, relogio, senhas, acesso),
                new ServicoDeAuditoria(uow, acesso),
                new ServicoDeTipos(uow, relogio, acesso),
                new ServicoDeAutores(uow, relogio, acesso),
                new ServicoDeNumeracao(uow, relogio, calendario, acesso),
                new ServicoDeMaterias(uow, relogio, calendario, acesso));
    }
}

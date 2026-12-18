package gestormaterias.aplicacao;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.auditoria.ServicoDeAuditoria;
import gestormaterias.aplicacao.backup.ServicoDeBackup;
import gestormaterias.aplicacao.cadastros.ServicoDeAutores;
import gestormaterias.aplicacao.cadastros.ServicoDeTipos;
import gestormaterias.aplicacao.documentos.RecepcaoDePdf;
import gestormaterias.aplicacao.externa.ServicoDeCopiaExterna;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.instituicao.ServicoDeInstituicao;
import gestormaterias.aplicacao.identidade.ServicoDeIdentidade;
import gestormaterias.aplicacao.materias.ServicoDeMaterias;
import gestormaterias.aplicacao.numeracao.ServicoDeNumeracao;
import gestormaterias.aplicacao.portas.AnalisadorDePdf;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos;
import gestormaterias.aplicacao.portas.ArquivosExternos;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.aplicacao.portas.CodificadorDeSenhas;
import gestormaterias.aplicacao.portas.CopiasDeSeguranca;
import gestormaterias.aplicacao.portas.ExportadorDeRelatorios;
import gestormaterias.aplicacao.portas.GeradorDeSelo;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.ValidadorDeAssinaturas;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.aplicacao.relatorios.ServicoDeRelatorios;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.backup.PoliticaDeBackup;

/** Todos os casos de uso, ligados às mesmas portas. */
public record Servicos(
        CalendarioInstitucional calendario,
        ServicoDeIdentidade identidade,
        ServicoDeAuditoria auditoria,
        ServicoDeTipos tipos,
        ServicoDeAutores autores,
        ServicoDeNumeracao numeracao,
        ServicoDeRascunhos rascunhos,
        ServicoDeMaterias materias,
        ServicoDeCopiaExterna copiaExterna,
        ServicoDeInstituicao instituicao,
        ServicoDePesquisa pesquisa,
        ServicoDeRelatorios relatorios,
        ServicoDeBackup backup) {

    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, ArmazemDeDocumentos armazem, AnalisadorDePdf analisador,
            GeradorDeSelo gerador, ValidadorDeAssinaturas validador, ArquivosExternos externos,
            ExportadorDeRelatorios exportador, CopiasDeSeguranca copias) {
        ControleDeAcesso acesso = new ControleDeAcesso(uow, relogio, calendario, senhas, new Auditor(relogio));
        RecepcaoDePdf recepcao = new RecepcaoDePdf(armazem, analisador, gerador, validador, relogio, calendario);
        ServicoDeCopiaExterna copia = new ServicoDeCopiaExterna(uow, relogio, acesso, armazem, externos);
        ServicoDePesquisa pesquisa = new ServicoDePesquisa(uow, calendario, acesso);
        return new Servicos(
                calendario,
                new ServicoDeIdentidade(uow, relogio, senhas, acesso),
                new ServicoDeAuditoria(uow, acesso),
                new ServicoDeTipos(uow, relogio, acesso),
                new ServicoDeAutores(uow, relogio, acesso),
                new ServicoDeNumeracao(uow, relogio, calendario, acesso),
                new ServicoDeRascunhos(uow, relogio, calendario, acesso, recepcao),
                new ServicoDeMaterias(uow, relogio, calendario, acesso, recepcao, copia),
                copia,
                new ServicoDeInstituicao(uow, relogio, acesso),
                pesquisa,
                new ServicoDeRelatorios(uow, relogio, calendario, acesso, pesquisa, exportador),
                new ServicoDeBackup(uow, relogio, calendario, acesso, armazem, copias, PoliticaDeBackup.PADRAO));
    }
}

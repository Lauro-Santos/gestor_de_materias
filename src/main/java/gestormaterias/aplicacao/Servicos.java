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
import gestormaterias.aplicacao.portas.ModeloDeVetores;
import gestormaterias.aplicacao.portas.ReconhecedorDeTexto;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.ValidadorDeAssinaturas;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.aplicacao.relatorios.ServicoDeRelatorios;
import gestormaterias.aplicacao.semelhanca.ComparacaoSemantica;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.backup.PoliticaDeBackup;
import gestormaterias.dominio.semelhanca.CombinacaoDeNotas;
import gestormaterias.dominio.semelhanca.ComparacaoLexica;
import gestormaterias.dominio.semelhanca.MetodoDeComparacao;
import gestormaterias.dominio.semelhanca.PreparadorDeTexto;
import gestormaterias.dominio.semelhanca.Radical;
import java.util.ArrayList;
import java.util.List;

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
        ServicoDeBackup backup,
        ServicoDeSemelhanca semelhanca,
        gestormaterias.aplicacao.acervo.ServicoDeAcervo acervo,
        gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico diagnostico,
        gestormaterias.aplicacao.portas.RegistroTecnico registro) {

    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, ArmazemDeDocumentos armazem, AnalisadorDePdf analisador,
            GeradorDeSelo gerador, ValidadorDeAssinaturas validador, ArquivosExternos externos,
            ExportadorDeRelatorios exportador, CopiasDeSeguranca copias, Radical radical) {
        return montar(uow, relogio, calendario, senhas, armazem, analisador, gerador, validador, externos, exportador,
                copias, radical, null);
    }

    /**
     * @param modelo modelo de IA de contexto para a comparação semântica das ementas (§8), ou
     *     {@code null} enquanto não houver: só a comparação por palavras é usada
     */
    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, ArmazemDeDocumentos armazem, AnalisadorDePdf analisador,
            GeradorDeSelo gerador, ValidadorDeAssinaturas validador, ArquivosExternos externos,
            ExportadorDeRelatorios exportador, CopiasDeSeguranca copias, Radical radical, ModeloDeVetores modelo) {
        return montar(uow, relogio, calendario, senhas, armazem, analisador, gerador, validador, externos, exportador,
                copias, radical, modelo, ReconhecedorDeTexto.AUSENTE);
    }

    /** @param ocr OCR das páginas digitalizadas para a pesquisa no texto (§3, §11) */
    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, ArmazemDeDocumentos armazem, AnalisadorDePdf analisador,
            GeradorDeSelo gerador, ValidadorDeAssinaturas validador, ArquivosExternos externos,
            ExportadorDeRelatorios exportador, CopiasDeSeguranca copias, Radical radical, ModeloDeVetores modelo,
            ReconhecedorDeTexto ocr) {
        return montar(uow, relogio, calendario, senhas, armazem, analisador, gerador, validador, externos, exportador,
                copias, radical, modelo, ocr, gestormaterias.aplicacao.portas.LeitorDePlanilhas.AUSENTE);
    }

    /** @param planilhas leitor das planilhas de leis do acervo (§9) */
    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, ArmazemDeDocumentos armazem, AnalisadorDePdf analisador,
            GeradorDeSelo gerador, ValidadorDeAssinaturas validador, ArquivosExternos externos,
            ExportadorDeRelatorios exportador, CopiasDeSeguranca copias, Radical radical, ModeloDeVetores modelo,
            ReconhecedorDeTexto ocr, gestormaterias.aplicacao.portas.LeitorDePlanilhas planilhas) {
        return montar(uow, relogio, calendario, senhas, armazem, analisador, gerador, validador, externos, exportador,
                copias, radical, modelo, ocr, planilhas, gestormaterias.aplicacao.portas.InspecaoTecnica.AUSENTE);
    }

    /** @param inspecao leituras técnicas para o diagnóstico do suporte (§7, RF091) */
    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, ArmazemDeDocumentos armazem, AnalisadorDePdf analisador,
            GeradorDeSelo gerador, ValidadorDeAssinaturas validador, ArquivosExternos externos,
            ExportadorDeRelatorios exportador, CopiasDeSeguranca copias, Radical radical, ModeloDeVetores modelo,
            ReconhecedorDeTexto ocr, gestormaterias.aplicacao.portas.LeitorDePlanilhas planilhas,
            gestormaterias.aplicacao.portas.InspecaoTecnica inspecao) {
        return montar(uow, relogio, calendario, senhas, armazem, analisador, gerador, validador, externos, exportador,
                copias, radical, modelo, ocr, planilhas, inspecao, gestormaterias.aplicacao.portas.RegistroTecnico.NENHUM);
    }

    /** @param registro logs técnicos (§13 RNF029) */
    public static Servicos montar(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            CodificadorDeSenhas senhas, ArmazemDeDocumentos armazem, AnalisadorDePdf analisador,
            GeradorDeSelo gerador, ValidadorDeAssinaturas validador, ArquivosExternos externos,
            ExportadorDeRelatorios exportador, CopiasDeSeguranca copias, Radical radical, ModeloDeVetores modelo,
            ReconhecedorDeTexto ocr, gestormaterias.aplicacao.portas.LeitorDePlanilhas planilhas,
            gestormaterias.aplicacao.portas.InspecaoTecnica inspecao, gestormaterias.aplicacao.portas.RegistroTecnico registro) {
        ControleDeAcesso acesso = new ControleDeAcesso(uow, relogio, calendario, senhas, new Auditor(relogio));
        PreparadorDeTexto preparador = new PreparadorDeTexto(radical);
        List<MetodoDeComparacao> metodos = new ArrayList<>(List.of(new ComparacaoLexica(preparador)));
        if (modelo != null) {
            metodos.add(new ComparacaoSemantica(modelo, uow, relogio, preparador));
        }
        ServicoDeSemelhanca semelhanca = new ServicoDeSemelhanca(uow, relogio, calendario, acesso, metodos,
                CombinacaoDeNotas.PESOS_IGUAIS);
        RecepcaoDePdf recepcao = new RecepcaoDePdf(armazem, analisador, gerador, validador, relogio, calendario, ocr,
                registro);
        ServicoDeCopiaExterna copia = new ServicoDeCopiaExterna(uow, relogio, acesso, armazem, externos, registro);
        ServicoDePesquisa pesquisa = new ServicoDePesquisa(uow, calendario, acesso, recepcao);
        ServicoDeIdentidade identidade = new ServicoDeIdentidade(uow, relogio, senhas, acesso);
        ServicoDeInstituicao instituicao = new ServicoDeInstituicao(uow, relogio, acesso, calendario);
        ServicoDeMaterias materias = new ServicoDeMaterias(uow, relogio, calendario, acesso, recepcao, copia, semelhanca,
                registro);
        ServicoDeBackup backup = new ServicoDeBackup(uow, relogio, calendario, acesso, armazem, copias,
                PoliticaDeBackup.PADRAO, registro);
        return new Servicos(
                calendario,
                identidade,
                new ServicoDeAuditoria(uow, acesso),
                new ServicoDeTipos(uow, relogio, acesso),
                new ServicoDeAutores(uow, relogio, acesso),
                new ServicoDeNumeracao(uow, relogio, calendario, acesso),
                new ServicoDeRascunhos(uow, relogio, calendario, acesso, recepcao),
                materias,
                copia,
                instituicao,
                pesquisa,
                new ServicoDeRelatorios(uow, relogio, calendario, acesso, pesquisa, exportador),
                backup,
                semelhanca,
                new gestormaterias.aplicacao.acervo.ServicoDeAcervo(uow, relogio, acesso, recepcao, planilhas),
                new gestormaterias.aplicacao.diagnostico.ServicoDeDiagnostico(uow, relogio, calendario, acesso,
                        inspecao, identidade, instituicao, materias, backup, copia, pesquisa, registro),
                registro);
    }
}

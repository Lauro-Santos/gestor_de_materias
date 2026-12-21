package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.documentos.TextoDoPdf.Situacao;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.OrdemDaPesquisa;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Pesquisa no texto dos PDFs (§11, pesquisa documental), com PDFs fictícios. */
class PesquisaNoTextoSqliteTest {
    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    String pl;
    String req;
    String ana;
    Materia praca;
    Materia hortas;
    Materia poda;

    @BeforeEach
    void preparar() {
        amb = Ambiente.abrir(pasta.resolve("protocolo.db"), () -> Instant.parse("2026-12-15T13:15:00Z"));
        adm = amb.adm;
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        req = amb.s.tipos().cadastrar(adm, "Requerimento", "REQ", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        praca = protocolar(pl, "Dispõe sobre a denominação de logradouro público",
                Pdfs.comTexto(pasta.resolve("praca.pdf"),
                        "Art. 1º Fica denominada Praça José da Silva a área pública\nsituada no bairro Centro.",
                        "Art. 2º Esta lei entra em vigor na data de sua publicação."));
        hortas = protocolar(pl, "Institui programa municipal de agricultura urbana",
                Pdfs.comTexto(pasta.resolve("hortas.pdf"),
                        "O programa de hortas comunitárias será coordenado pela Secretaria de Meio Ambiente."));
        poda = protocolar(req, "Requer serviço de manutenção de árvores na avenida",
                Pdfs.comTexto(pasta.resolve("poda.pdf"), (String) null, null));
    }

    Materia protocolar(String tipo, String ementa, Path pdf) {
        Rascunho r = amb.s.rascunhos().importar(adm, pdf).rascunho();
        amb.s.rascunhos().salvar(adm, r.id(), tipo, ementa, List.of(ana));
        return amb.s.materias().protocolar(adm, r.id());
    }

    FiltroDeMaterias.Construtor texto(String palavras) {
        return new FiltroDeMaterias.Construtor().textoIntegral(palavras);
    }

    List<String> ids(FiltroDeMaterias.Construtor f) {
        return amb.s.pesquisa().pesquisar(adm, f.montar(), 1, 20).materias().stream().map(Materia::id).toList();
    }

    @Test
    @DisplayName("encontra pelo texto do PDF, sem diferenciar acentos e maiúsculas, com o começo da palavra")
    void encontraPeloTexto() {
        assertEquals(List.of(praca.id()), ids(texto("jose silva")));
        assertEquals(List.of(praca.id()), ids(texto("PRACA denomin")));
        assertEquals(List.of(praca.id()), ids(texto("publicação vigor")), "palavras em páginas diferentes");
        assertEquals(List.of(hortas.id()), ids(texto("hortas comunitarias")));
        assertEquals(List.of(), ids(texto("jose hortas")), "todas as palavras precisam aparecer");
        assertEquals(List.of(), ids(texto("institui")), "palavra só da ementa não está no texto do PDF");
        assertEquals(List.of(), ids(texto("arvores")), "PDF digitalizado (sem OCR) não tem texto");
        assertEquals(List.of(), ids(texto("jose\" OR praça NEAR(x) -")), "nada do texto vira sintaxe da pesquisa");

        // Combinada com os outros filtros.
        assertEquals(List.of(praca.id()), ids(texto("publica").palavras("logradouro")));
        assertEquals(List.of(), ids(texto("publica").palavras("agricultura")));
        assertEquals(List.of(), ids(texto("jose").tipos(java.util.Set.of(req))));
        assertEquals(List.of(praca.id()), ids(texto("publica").ordem(OrdemDaPesquisa.RELEVANCIA)));
    }

    @Test
    @DisplayName("o resultado mostra o trecho do texto com as palavras encontradas")
    void trecho() {
        ServicoDePesquisa.Pagina p = amb.s.pesquisa().pesquisar(adm, texto("jose silva").montar(), 1, 20);
        String trecho = p.trecho(praca.id()).orElseThrow();
        assertTrue(trecho.contains("[José] da [Silva]"), trecho);
        assertTrue(amb.s.pesquisa().pesquisar(adm, new FiltroDeMaterias.Construtor().palavras("praça").montar(), 1, 20)
                .trechos().isEmpty(), "sem pesquisa no texto, sem trechos");
    }

    @Test
    @DisplayName("situação do texto de cada PDF; digitalizado fica sem texto")
    void situacao() {
        assertEquals(Situacao.COM_TEXTO, amb.s.pesquisa().textoDaMateria(adm, praca.id()).orElseThrow().situacao());
        TextoDoPdf digitalizado = amb.s.pesquisa().textoDaMateria(adm, poda.id()).orElseThrow();
        assertEquals(Situacao.SEM_TEXTO, digitalizado.situacao());
        assertEquals(0, digitalizado.paginasComTexto());
        ServicoDePesquisa.SituacaoDosTextos st = amb.s.pesquisa().situacaoDosTextos(adm);
        assertEquals(0, st.pendentes());
        assertEquals(2, st.materias(Situacao.COM_TEXTO));
        assertEquals(1, st.materias(Situacao.SEM_TEXTO));

        // PDF protegido sem senha de abertura: o texto é lido.
        Rascunho r = amb.s.rascunhos().importar(adm, Pdfs.protegido(pasta.resolve("prot.pdf"),
                "Texto do documento protegido de teste", "")).rascunho();
        assertEquals(Situacao.COM_TEXTO, amb.uow.ler(x -> x.textos().situacao(r.documentoHash())).orElseThrow().situacao());
    }

    @Test
    @DisplayName("rascunho não aparece; cancelada só se pedida; correção do PDF troca o texto")
    void rascunhoCanceladaECorrecao() {
        amb.s.rascunhos().importar(adm, Pdfs.comTexto(pasta.resolve("orc.pdf"), "Orçamento participativo do bairro"));
        assertEquals(List.of(), ids(texto("orcamento participativo")), "rascunho não é registro oficial");

        amb.s.materias().cancelar(adm, Ambiente.SENHA, hortas.id(), "protocolada em duplicidade");
        assertEquals(List.of(), ids(texto("hortas")));
        assertEquals(List.of(hortas.id()), ids(texto("hortas").situacao(SituacaoNaPesquisa.TODAS)));

        Path novo = Pdfs.comTexto(pasta.resolve("praca2.pdf"), "Art. 1º Fica denominada Praça Maria Souza a área pública.");
        amb.s.materias().corrigir(adm, Ambiente.SENHA, praca.id(),
                Correcao.motivo("PDF com o nome errado").pdfOriginal(novo).montar());
        assertEquals(List.of(), ids(texto("jose silva")), "a pesquisa olha o PDF da versão vigente");
        assertEquals(List.of(praca.id()), ids(texto("maria souza")));
    }

    @Test
    @DisplayName("PDFs guardados antes da função são lidos depois, aos poucos, por quem consulta")
    void pendentes() throws Exception {
        amb.s.rascunhos().importar(adm, Pdfs.comTexto(pasta.resolve("orc.pdf"), "Orçamento participativo do bairro"));
        try (Connection c = amb.banco.conectar(); Statement st = c.createStatement()) {
            st.executeUpdate("DELETE FROM pesquisa_textos");
            st.executeUpdate("DELETE FROM textos_documentos");
        }
        assertEquals(4, amb.s.pesquisa().situacaoDosTextos(adm).pendentes(), "3 matérias e 1 rascunho aberto");
        assertEquals(List.of(), ids(texto("jose")));

        Sessao semConsulta = amb.operador("protocolista", Permissao.PROTOCOLAR);
        assertThrows(AcessoNegado.class, () -> amb.s.pesquisa().lerPendentes(semConsulta, 10));

        assertEquals(3, amb.s.pesquisa().lerPendentes(adm, 3));
        assertEquals(1, amb.s.pesquisa().situacaoDosTextos(adm).pendentes());
        assertEquals(1, amb.s.pesquisa().lerPendentes(adm, 50));
        assertEquals(0, amb.s.pesquisa().lerPendentes(adm, 50));
        assertEquals(List.of(praca.id()), ids(texto("jose")));
        assertEquals(1, amb.s.pesquisa().situacaoDosTextos(adm).materias(Situacao.SEM_TEXTO));
    }
}

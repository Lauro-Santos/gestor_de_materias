package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.documentos.TextoDoPdf.Situacao;
import gestormaterias.dominio.extracao.ExtracaoAssistida;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Extração assistida no rascunho (§3), com PDFs fictícios. */
class ExtracaoAssistidaSqliteTest {
    static final String PAGINA = """
            PROJETO DE LEI Nº 9/2026
            Institui a Semana Municipal da Leitura nas escolas.
            Art. 1º Fica instituída a Semana Municipal da Leitura.
            Vereadora Ana Lima""";

    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    String pl;
    String ana;
    String inativo;

    void abrir(gestormaterias.aplicacao.portas.ReconhecedorDeTexto ocr) {
        amb = Ambiente.abrirComOcr(pasta.resolve("protocolo.db"), () -> Instant.parse("2026-12-15T13:15:00Z"), ocr);
        adm = amb.adm;
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
        inativo = amb.s.autores().cadastrar(adm, 2026, "Vereador Bruno Costa", NaturezaAutor.PESSOA).id();
        amb.s.autores().ativar(adm, inativo, false);
    }

    @Test
    @DisplayName("sugere a partir do texto do PDF sem gravar nada; só cadastros ativos")
    void sugere() {
        abrir(gestormaterias.aplicacao.portas.ReconhecedorDeTexto.AUSENTE);
        Rascunho r = amb.s.rascunhos().importar(adm, Pdfs.comTexto(pasta.resolve("p.pdf"), PAGINA
                + "\nVereador Bruno Costa")).rascunho();
        ServicoDeRascunhos.Extracao x = amb.s.rascunhos().sugerir(adm, r.id());
        assertEquals(Situacao.COM_TEXTO, x.texto().situacao());
        assertFalse(x.ocrDisponivel());
        ExtracaoAssistida.Sugestao s = x.sugestao();
        assertEquals(Optional.of(pl), s.tipo().map(ExtracaoAssistida.Achado::id));
        assertEquals(Optional.of("Institui a Semana Municipal da Leitura nas escolas."), s.ementa());
        assertEquals(List.of(ana), s.autores().stream().map(ExtracaoAssistida.Achado::id).toList(),
                "autor desativado não é sugerido");
        Rascunho igual = amb.s.rascunhos().buscar(adm, r.id()).orElseThrow();
        assertTrue(igual.tipoId().isEmpty() && igual.ementa().isEmpty(), "sugerir não grava");

        Sessao outro = amb.operador("protocolista", Permissao.PROTOCOLAR);
        assertThrows(gestormaterias.dominio.RegistroInexistente.class, () -> amb.s.rascunhos().sugerir(outro, r.id()),
                "rascunho de outra pessoa");
    }

    @Test
    @DisplayName("PDF digitalizado: o OCR sob demanda permite a sugestão")
    void comOcr() {
        gestormaterias.aplicacao.portas.ReconhecedorDeTexto falso = new gestormaterias.aplicacao.portas.ReconhecedorDeTexto() {
            @Override
            public Optional<String> indisponivel() {
                return Optional.empty();
            }

            @Override
            public List<gestormaterias.dominio.documentos.PaginaReconhecida> reconhecer(Path pdf, List<Integer> paginas) {
                return List.of(new gestormaterias.dominio.documentos.PaginaReconhecida(1, PAGINA, 90));
            }
        };
        abrir(falso);
        Rascunho r = amb.s.rascunhos().importar(adm, Pdfs.comTexto(pasta.resolve("d.pdf"), (String) null)).rascunho();
        ServicoDeRascunhos.Extracao antes = amb.s.rascunhos().sugerir(adm, r.id());
        assertTrue(antes.ocrDisponivel());
        assertEquals(java.util.Set.of(ExtracaoAssistida.Campo.values()), antes.sugestao().ausentes());

        assertEquals(1, amb.s.rascunhos().fazerOcr(adm, r.id()).paginasPorOcr());
        ServicoDeRascunhos.Extracao depois = amb.s.rascunhos().sugerir(adm, r.id());
        assertFalse(depois.ocrDisponivel());
        assertEquals(Optional.of(pl), depois.sugestao().tipo().map(ExtracaoAssistida.Achado::id));
        assertEquals(List.of(ana), depois.sugestao().autores().stream().map(ExtracaoAssistida.Achado::id).toList());
    }
}

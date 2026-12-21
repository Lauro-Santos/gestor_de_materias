package gestormaterias.infraestrutura.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.ReconhecedorDeTexto;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.documentos.PaginaReconhecida;
import gestormaterias.dominio.documentos.PdfInvalido;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.documentos.TextoDoPdf.Situacao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.rascunhos.Rascunho;
import gestormaterias.infraestrutura.ocr.OcrTesseract;
import gestormaterias.infraestrutura.pdf.Pdfs;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** OCR dos PDFs digitalizados para a pesquisa no texto (§3, §11), com PDFs fictícios. */
class OcrSqliteTest {
    @TempDir
    Path pasta;

    Ambiente amb;
    Sessao adm;
    String pl;
    String ana;

    void abrir(ReconhecedorDeTexto ocr) {
        amb = Ambiente.abrirComOcr(pasta.resolve("protocolo.db"), () -> Instant.parse("2026-12-15T13:15:00Z"), ocr);
        adm = amb.adm;
        pl = amb.s.tipos().cadastrar(adm, "Projeto de Lei", "PL", null).id();
        ana = amb.s.autores().cadastrar(adm, 2026, "Vereadora Ana Lima", NaturezaAutor.PESSOA).id();
    }

    Materia protocolar(String ementa, Path pdf) {
        Rascunho r = amb.s.rascunhos().importar(adm, pdf).rascunho();
        amb.s.rascunhos().salvar(adm, r.id(), pl, ementa, List.of(ana));
        return amb.s.materias().protocolar(adm, r.id());
    }

    List<String> pelo(String palavras) {
        return amb.s.pesquisa().pesquisar(adm, new FiltroDeMaterias.Construtor().textoIntegral(palavras).montar(), 1, 20)
                .materias().stream().map(Materia::id).toList();
    }

    int aguardando() {
        return amb.s.pesquisa().situacaoDosTextos(adm).aguardandoOcr();
    }

    @Test
    @DisplayName("PDF digitalizado: protocolado sem esperar o OCR; depois do OCR, encontrado pelo texto")
    void ocrReal() {
        OcrTesseract ocr = new OcrTesseract(pasta.resolve("ocr"));
        assumeTrue(ocr.indisponivel().isEmpty(), () -> "OCR indisponível: " + ocr.indisponivel().orElse(""));
        abrir(ocr);
        Materia m = protocolar("Denomina logradouro no bairro Jardim Esperança",
                Pdfs.digitalizado(pasta.resolve("d.pdf"), "PROJETO DE LEI FICTÍCIO\nDenomina Praça das Flores o logradouro"));
        assertEquals(List.of(), pelo("flores"), "sem OCR, o digitalizado não tem texto");
        assertEquals(1, aguardando());

        List<TextoDoPdf> vistos = new ArrayList<>();
        assertEquals(1, amb.s.pesquisa().fazerOcr(adm, 10, vistos::add));
        assertEquals(List.of(m.id()), pelo("praca flores"));
        TextoDoPdf t = amb.s.pesquisa().textoDaMateria(adm, m.id()).orElseThrow();
        assertEquals(Situacao.COM_TEXTO, t.situacao());
        assertEquals(1, t.paginasPorOcr());
        assertEquals(List.of(t.descricao()), vistos.stream().map(TextoDoPdf::descricao).toList());
        assertEquals(0, aguardando());
        assertEquals(0, amb.s.pesquisa().fazerOcr(adm, 10, null), "nada mais aguarda");
    }

    /** OCR falso: devolve um texto fixo e conta as páginas pedidas. */
    static final class OcrFalso implements ReconhecedorDeTexto {
        final List<Integer> pedidas = new ArrayList<>();
        final AtomicInteger falhas = new AtomicInteger();

        @Override
        public Optional<String> indisponivel() {
            return Optional.empty();
        }

        @Override
        public List<PaginaReconhecida> reconhecer(Path pdf, List<Integer> paginas) {
            pedidas.addAll(paginas);
            if (falhas.getAndDecrement() > 0) {
                throw new PdfInvalido("falha simulada do OCR");
            }
            return paginas.stream().map(p -> new PaginaReconhecida(p, "Anexo digitalizado com a planta do loteamento", 88))
                    .toList();
        }
    }

    @Test
    @DisplayName("só as páginas sem texto vão para o OCR; falha registrada não trava nem se repete")
    void paginasMistasEFalha() {
        OcrFalso falso = new OcrFalso();
        abrir(falso);
        Materia mista = protocolar("Aprova o loteamento Recanto Verde", Pdfs.comTexto(pasta.resolve("m.pdf"),
                "Art. 1º Fica aprovado o loteamento Recanto Verde.", null));
        assertEquals(Situacao.PARCIAL, amb.s.pesquisa().textoDaMateria(adm, mista.id()).orElseThrow().situacao());
        falso.falhas.set(1);
        Materia outra = protocolar("Institui a semana da leitura", Pdfs.comTexto(pasta.resolve("o.pdf"), (String) null));
        assertEquals(2, aguardando());

        assertEquals(2, amb.s.pesquisa().fazerOcr(adm, 10, null));
        assertEquals(List.of(1, 2), falso.pedidas.stream().sorted().toList(), "só a página 2 da mista e a 1 da outra");
        TextoDoPdf t = amb.s.pesquisa().textoDaMateria(adm, mista.id()).orElseThrow();
        TextoDoPdf f = amb.s.pesquisa().textoDaMateria(adm, outra.id()).orElseThrow();
        // A ordem de processamento segue o SHA-256; a falha simulada caiu no primeiro.
        TextoDoPdf comFalha = t.detalhe() != null ? t : f;
        TextoDoPdf semFalha = comFalha == t ? f : t;
        assertTrue(comFalha.detalhe().contains("falha simulada do OCR"), comFalha.detalhe());
        assertEquals(1, semFalha.paginasPorOcr());
        assertEquals(0, aguardando(), "a falha não volta para a fila");
        assertEquals(1, pelo("planta loteamento").size());
    }

    @Test
    @DisplayName("sem OCR no computador: avisa o motivo e não altera nada")
    void semOcr() {
        abrir(ReconhecedorDeTexto.AUSENTE);
        protocolar("Institui a semana da leitura", Pdfs.comTexto(pasta.resolve("o.pdf"), (String) null));
        assertTrue(amb.s.pesquisa().situacaoDosTextos(adm).ocrIndisponivel().isPresent());
        ErroDeDominio e = assertThrows(ErroDeDominio.class, () -> amb.s.pesquisa().fazerOcr(adm, 10, null));
        assertTrue(e.getMessage().contains("OCR indisponível"), e.getMessage());
        assertEquals(1, aguardando());
    }
}

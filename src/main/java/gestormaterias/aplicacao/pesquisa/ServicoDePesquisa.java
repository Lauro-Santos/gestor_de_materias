package gestormaterias.aplicacao.pesquisa;

import gestormaterias.aplicacao.documentos.RecepcaoDePdf;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.RepositorioDePesquisa;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.OrdemDaPesquisa;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pesquisa de matérias (§11): rápida (número ou palavras) e avançada (filtros combináveis), em
 * todos os exercícios registrados, pela versão vigente. Exige a permissão de consultar. Consultas
 * não são registradas na auditoria (§7). Rascunhos nunca aparecem: não são registros oficiais.
 */
public final class ServicoDePesquisa {
    public static final int TAMANHO_PADRAO = 20;
    public static final int TAMANHO_MAXIMO = 200;

    /** "45", "45/2026": protocolo geral. */
    private static final Pattern GERAL = Pattern.compile("(\\d{1,6})(?:\\s*/\\s*(\\d{4}))?");
    /** "PL 12", "pl12/2026", "REQ. 3/2026": sigla do tipo e número da matéria. */
    private static final Pattern MATERIA = Pattern.compile("(\\p{L}{1,12})\\.?\\s*(\\d{1,6})(?:\\s*/\\s*(\\d{4}))?");

    private final UnidadeDeTrabalho uow;
    private final CalendarioInstitucional calendario;
    private final ControleDeAcesso acesso;
    private final RecepcaoDePdf recepcao;

    public ServicoDePesquisa(UnidadeDeTrabalho uow, CalendarioInstitucional calendario, ControleDeAcesso acesso,
            RecepcaoDePdf recepcao) {
        this.recepcao = Objects.requireNonNull(recepcao);
        this.uow = Objects.requireNonNull(uow);
        this.calendario = Objects.requireNonNull(calendario);
        this.acesso = Objects.requireNonNull(acesso);
    }

    /**
     * Uma página do resultado.
     *
     * @param trechos com pesquisa no texto do PDF: por id da matéria, trecho com as palavras
     *     encontradas entre colchetes
     */
    public record Pagina(List<Materia> materias, int total, int pagina, int tamanho, Map<String, String> trechos) {
        public Pagina {
            materias = List.copyOf(materias);
            trechos = Map.copyOf(trechos);
        }

        public Optional<String> trecho(String materiaId) {
            return Optional.ofNullable(trechos.get(materiaId));
        }

        public int paginas() {
            return Math.max(1, (total + tamanho - 1) / tamanho);
        }
    }

    /** @param pagina a partir de 1 */
    public Pagina pesquisar(Sessao sessao, FiltroDeMaterias filtro, int pagina, int tamanho) {
        if (pagina < 1 || tamanho < 1 || tamanho > TAMANHO_MAXIMO) {
            throw new ErroDeDominio("página ou tamanho de página inválido");
        }
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            RepositorioDePesquisa.Resultado res = r.pesquisa().pesquisar(filtro, calendario,
                    (pagina - 1) * tamanho, tamanho);
            return new Pagina(r.materias().buscarVarios(res.ids()), res.total(), pagina, tamanho, res.trechos());
        });
    }

    /** Todas as matérias que atendem ao filtro, na ordem dele (para relatórios). */
    public List<Materia> todas(Repositorios r, FiltroDeMaterias filtro) {
        RepositorioDePesquisa.Resultado res = r.pesquisa().pesquisar(filtro, calendario, 0, Integer.MAX_VALUE);
        return r.materias().buscarVarios(res.ids());
    }

    // ------------------------------------------------------------------ texto dos PDFs

    /**
     * Situação da pesquisa documental: quantos PDFs aguardam a leitura do texto e quantas
     * matérias vigentes têm o PDF com texto, parcialmente digitalizado, digitalizado (sem texto,
     * depende de OCR) ou com leitura que falhou.
     */
    public record SituacaoDosTextos(int pendentes, Map<TextoDoPdf.Situacao, Integer> materias, int aguardandoOcr,
            Optional<String> ocrIndisponivel) {
        public SituacaoDosTextos {
            materias = Map.copyOf(materias);
        }

        public int materias(TextoDoPdf.Situacao s) {
            return materias.getOrDefault(s, 0);
        }
    }

    public SituacaoDosTextos situacaoDosTextos(Sessao sessao) {
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            return new SituacaoDosTextos(r.textos().contarPendentes(), r.textos().resumo(),
                    r.textos().contarAguardandoOcr(), recepcao.ocrIndisponivel());
        });
    }

    /** Situação da leitura do texto do PDF original vigente da matéria (vazio se não tiver PDF ou não foi lido). */
    public Optional<TextoDoPdf> textoDaMateria(Sessao sessao, String materiaId) {
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            return r.materias().buscar(materiaId)
                    .flatMap(m -> Optional.ofNullable(m.vigente().documentoOriginal()))
                    .flatMap(h -> r.textos().situacao(h));
        });
    }

    /**
     * Lê o texto dos PDFs que ainda aguardam (guardados antes desta função existir, ou lidos por
     * versão anterior do leitor), até {@code limite} PDFs. Cada PDF é lido fora de transação e
     * gravado na sua própria; uma interrupção não perde os já lidos. Não altera matéria nenhuma,
     * por isso não vai para a auditoria.
     *
     * @return quantos PDFs foram lidos
     */
    public int lerPendentes(Sessao sessao, int limite) {
        if (limite < 1) {
            throw new ErroDeDominio("limite inválido");
        }
        List<Documento> pendentes = uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            return r.textos().pendentes(limite).stream()
                    .map(h -> r.documentos().buscar(h).orElseThrow()).toList();
        });
        for (Documento d : pendentes) {
            TextoDoPdf texto = recepcao.lerTexto(d);
            uow.executar(r -> {
                RecepcaoDePdf.registrarTexto(r, texto);
                return null;
            });
        }
        return pendentes.size();
    }

    /**
     * Faz o OCR das páginas sem texto dos PDFs que aguardam, até {@code limite} PDFs, um de cada
     * vez (segundos por página). Cada PDF é gravado na sua própria transação; uma interrupção não
     * perde os já feitos. Não altera matéria nenhuma, por isso não vai para a auditoria.
     *
     * @param aoTerminar chamado depois de cada PDF (para mostrar o andamento); pode ser nulo
     * @return quantos PDFs foram processados
     */
    public int fazerOcr(Sessao sessao, int limite, java.util.function.Consumer<TextoDoPdf> aoTerminar) {
        if (limite < 1) {
            throw new ErroDeDominio("limite inválido");
        }
        List<Documento> fila = uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            return r.textos().aguardandoOcr(limite).stream()
                    .map(h -> r.documentos().buscar(h).orElseThrow()).toList();
        });
        if (fila.isEmpty()) {
            return 0;
        }
        recepcao.ocrIndisponivel().ifPresent(motivo -> {
            throw new ErroDeDominio("OCR indisponível neste computador: " + motivo);
        });
        for (Documento d : fila) {
            TextoDoPdf texto = recepcao.fazerOcr(d);
            uow.executar(r -> {
                r.textos().registrar(texto);
                return null;
            });
            if (aoTerminar != null) {
                aoTerminar.accept(texto);
            }
        }
        return fila.size();
    }

    /**
     * Pesquisa rápida: um campo só. Número ("45" ou "45/2026") procura o protocolo geral;
     * sigla e número ("PL 12/2026") procura a matéria daquele tipo; qualquer outra coisa procura
     * as palavras. Inclui canceladas, para que nada fique escondido de quem procura.
     */
    public FiltroDeMaterias rapida(Sessao sessao, String texto) {
        String t = Textos.limpar(texto);
        if (t == null || t.isEmpty()) {
            throw new ErroDeDominio("digite um número ou palavras para pesquisar");
        }
        FiltroDeMaterias.Construtor f = new FiltroDeMaterias.Construtor().situacao(SituacaoNaPesquisa.TODAS);
        Matcher g = GERAL.matcher(t);
        if (g.matches()) {
            int n = Integer.parseInt(g.group(1));
            return f.geral(n, n).exercicio(g.group(2) == null ? null : Integer.parseInt(g.group(2))).montar();
        }
        Matcher m = MATERIA.matcher(t);
        if (m.matches()) {
            Optional<TipoDeMateria> tipo = uow.ler(r -> {
                acesso.exigir(r, sessao, Permissao.CONSULTAR);
                return r.tipos().listar(true).stream()
                        .filter(x -> x.sigla().map(s -> Textos.chave(s).equals(Textos.chave(m.group(1)))).orElse(false))
                        .findFirst();
            });
            if (tipo.isPresent()) {
                int n = Integer.parseInt(m.group(2));
                return f.tipos(Set.of(tipo.get().id())).materia(n, n)
                        .exercicio(m.group(3) == null ? null : Integer.parseInt(m.group(3))).montar();
            }
        }
        return f.palavras(t).ordem(OrdemDaPesquisa.RELEVANCIA).montar();
    }
}

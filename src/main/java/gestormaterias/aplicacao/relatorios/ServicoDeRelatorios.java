package gestormaterias.aplicacao.relatorios;

import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.aplicacao.portas.ExportadorDeRelatorios;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.aplicacao.relatorios.Relatorio.Coluna;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.pesquisa.FiltroDeMaterias;
import gestormaterias.dominio.pesquisa.OrdemDaPesquisa;
import gestormaterias.dominio.pesquisa.SituacaoNaPesquisa;
import gestormaterias.dominio.selo.FormaDeEntrega;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Relatórios de matérias (§11). Montar exige a permissão de consultar; exportar, também a de
 * exportar. Só registros oficiais: rascunhos nunca entram.
 *
 * <p>APROVADO (2026-12-18): o livro geral lista só as matérias protocoladas (as canceladas têm
 * relatório próprio), na ordem do protocolo geral; no relatório por autor, a matéria conta para
 * cada coautor, e o total geral conta cada matéria uma vez.
 */
public final class ServicoDeRelatorios {
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter NOME_ARQUIVO = DateTimeFormatter.ofPattern("uuuu-MM-dd HHmm");
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MM/uuuu");

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;
    private final ControleDeAcesso acesso;
    private final ServicoDePesquisa pesquisa;
    private final ExportadorDeRelatorios exportador;

    public ServicoDeRelatorios(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            ControleDeAcesso acesso, ServicoDePesquisa pesquisa, ExportadorDeRelatorios exportador) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
        this.acesso = Objects.requireNonNull(acesso);
        this.pesquisa = Objects.requireNonNull(pesquisa);
        this.exportador = Objects.requireNonNull(exportador);
    }

    public Relatorio montar(Sessao sessao, TipoDeRelatorio tipo, FiltroDeMaterias filtro) {
        return uow.ler(r -> montar(r, acesso.exigir(r, sessao, Permissao.CONSULTAR), tipo, filtro));
    }

    /**
     * Monta e grava o relatório na pasta, com nome como "Livro geral de protocolos - 2026-12-18
     * 1015.pdf". Nunca sobrescreve: se o nome existir, acrescenta " (2)", " (3)"...
     *
     * @return o arquivo gravado
     */
    public Path exportar(Sessao sessao, TipoDeRelatorio tipo, FiltroDeMaterias filtro, FormatoDeRelatorio formato,
            Path pasta, char separadorCsv) {
        if (separadorCsv != ';' && separadorCsv != ',' && separadorCsv != '\t') {
            throw new ErroDeDominio("separador do CSV deve ser ponto e vírgula, vírgula ou tabulação");
        }
        Relatorio rel = uow.ler(r -> {
            Usuario u = acesso.exigir(r, sessao, Permissao.CONSULTAR);
            acesso.exigir(r, sessao, Permissao.EXPORTAR);
            return montar(r, u, tipo, filtro);
        });
        Path destino;
        try {
            Files.createDirectories(pasta);
            String base = tipo.titulo() + " - " + calendario.local(relogio.agora()).format(NOME_ARQUIVO);
            destino = pasta.resolve(base + "." + formato.extensao());
            for (int i = 2; Files.exists(destino); i++) {
                destino = pasta.resolve(base + " (" + i + ")." + formato.extensao());
            }
        } catch (IOException | InvalidPathException e) {
            throw new ErroDeDominio("não foi possível usar a pasta " + pasta + ": " + e.getMessage());
        }
        try {
            exportador.exportar(rel, formato, destino, separadorCsv);
        } catch (RuntimeException e) {
            try {
                Files.deleteIfExists(destino); // não deixa arquivo pela metade
            } catch (IOException apagar) {
                e.addSuppressed(apagar);
            }
            if (e instanceof UncheckedIOException u) {
                throw new ErroDeDominio("não foi possível gravar o relatório: " + u.getCause().getMessage());
            }
            throw e;
        }
        return destino;
    }

    // ------------------------------------------------------------------ montagem

    private Relatorio montar(Repositorios r, Usuario emissor, TipoDeRelatorio tipo, FiltroDeMaterias filtro) {
        Objects.requireNonNull(filtro);
        FiltroDeMaterias f = switch (tipo) {
            case LIVRO_GERAL -> filtro.comSituacao(SituacaoNaPesquisa.VIGENTES).comOrdem(OrdemDaPesquisa.PROTOCOLO_GERAL);
            case CANCELADAS -> filtro.comSituacao(SituacaoNaPesquisa.CANCELADAS).comOrdem(OrdemDaPesquisa.PROTOCOLO_GERAL);
            case POR_TIPO, POR_AUTOR, PRODUCAO_MENSAL -> filtro.comOrdem(OrdemDaPesquisa.PROTOCOLO_GERAL);
            case RESULTADO_DA_PESQUISA -> filtro;
        };
        List<Materia> materias = pesquisa.todas(r, f);
        List<String> instituicao = r.instituicao().vigente().map(i -> i.dados().linhasDoComprovante()).orElse(List.of());
        String emissao = "Emitido em " + calendario.local(relogio.agora()).format(DATA_HORA) + " por "
                + emissor.nome() + " (" + emissor.login() + ")";
        List<String> filtros = descrever(r, f, tipo);
        return switch (tipo) {
            case LIVRO_GERAL -> lista(instituicao, tipo, filtros, emissao, materias, false, List.of(
                    total(materias.size()),
                    "Matérias canceladas não constam deste livro; estão no relatório de matérias canceladas. "
                            + "Por isso pode haver números ausentes na sequência."));
            case RESULTADO_DA_PESQUISA -> lista(instituicao, tipo, filtros, emissao, materias, true,
                    List.of(total(materias.size())));
            case CANCELADAS -> canceladas(instituicao, filtros, emissao, materias);
            case POR_TIPO -> porTipo(instituicao, filtros, emissao, materias);
            case POR_AUTOR -> porAutor(instituicao, filtros, emissao, materias);
            case PRODUCAO_MENSAL -> producaoMensal(instituicao, filtros, emissao, materias);
        };
    }

    private static String total(int n) {
        return "Total: " + n + (n == 1 ? " matéria." : " matérias.");
    }

    private Relatorio lista(List<String> inst, TipoDeRelatorio tipo, List<String> filtros, String emissao,
            List<Materia> materias, boolean comSituacao, List<String> notas) {
        List<Coluna> col = new ArrayList<>(List.of(
                Coluna.texto("Protocolo geral", 1.1), Coluna.texto("Identificação", 1.2), Coluna.texto("Tipo", 1.4),
                Coluna.texto("Data e hora oficial", 1.3), Coluna.texto("Autoria", 2.2), Coluna.texto("Ementa", 5),
                Coluna.texto("Entrega", 1.1), Coluna.numero("Versão", 0.7)));
        if (comSituacao) {
            col.add(Coluna.texto("Situação", 1));
        }
        List<List<Object>> linhas = new ArrayList<>();
        for (Materia m : materias) {
            VersaoDaMateria v = m.vigente();
            List<Object> l = new ArrayList<>(List.of(v.protocoloGeral(), v.identificacao(), v.tipoNome(),
                    calendario.local(v.dataOficial()).format(DATA_HORA), autoria(v), v.ementa(), entrega(v)));
            l.add(v.versao());
            if (comSituacao) {
                l.add(m.estado() == EstadoMateria.CANCELADA ? "Cancelada" : "Protocolada");
            }
            linhas.add(l);
        }
        return new Relatorio(inst, tipo.titulo(), filtros, emissao, col, linhas, notas);
    }

    private Relatorio canceladas(List<String> inst, List<String> filtros, String emissao, List<Materia> materias) {
        List<Coluna> col = List.of(Coluna.texto("Protocolo geral", 1.1), Coluna.texto("Identificação", 1.2),
                Coluna.texto("Tipo", 1.4), Coluna.texto("Data e hora oficial", 1.3),
                Coluna.texto("Cancelada em", 1.3), Coluna.texto("Motivo do cancelamento", 3),
                Coluna.texto("Ementa", 4));
        List<List<Object>> linhas = new ArrayList<>();
        for (Materia m : materias) {
            VersaoDaMateria v = m.vigente();
            linhas.add(List.of(v.protocoloGeral(), v.identificacao(), v.tipoNome(),
                    calendario.local(v.dataOficial()).format(DATA_HORA),
                    calendario.local(m.canceladaEm().orElseThrow()).format(DATA_HORA),
                    m.motivoCancelamento().orElse(""), v.ementa()));
        }
        return new Relatorio(inst, TipoDeRelatorio.CANCELADAS.titulo(), filtros, emissao, col, linhas,
                List.of(total(materias.size()),
                        "Os números das matérias canceladas ficam livres para reutilização manual autorizada."));
    }

    private Relatorio porTipo(List<String> inst, List<String> filtros, String emissao, List<Materia> materias) {
        Map<String, Integer> contagem = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Materia m : materias) {
            contagem.merge(rotuloDoTipo(m.vigente()), 1, Integer::sum);
        }
        List<List<Object>> linhas = new ArrayList<>();
        contagem.forEach((t, n) -> linhas.add(List.of(t, n)));
        linhas.add(List.of("Total", materias.size()));
        return new Relatorio(inst, TipoDeRelatorio.POR_TIPO.titulo(), filtros, emissao,
                List.of(Coluna.texto("Tipo", 4), Coluna.numero("Matérias", 1)), linhas,
                List.of("O tipo é o da versão vigente de cada matéria."));
    }

    private Relatorio porAutor(List<String> inst, List<String> filtros, String emissao, List<Materia> materias) {
        record Linha(String nome, int exercicio, int[] contagem) {}
        Map<String, Linha> porAutor = new LinkedHashMap<>();
        for (Materia m : materias) {
            VersaoDaMateria v = m.vigente();
            for (int i = 0; i < v.autores().size(); i++) {
                AutorDaVersao a = v.autores().get(i);
                Linha l = porAutor.computeIfAbsent(a.autorId(), k -> new Linha(a.nome(), v.exercicio(), new int[2]));
                l.contagem()[i == 0 ? 0 : 1]++;
            }
        }
        List<Linha> ordenadas = new ArrayList<>(porAutor.values());
        ordenadas.sort(Comparator.comparingInt((Linha l) -> -(l.contagem()[0] + l.contagem()[1]))
                .thenComparing(Linha::nome, String.CASE_INSENSITIVE_ORDER).thenComparingInt(Linha::exercicio));
        List<List<Object>> linhas = new ArrayList<>();
        for (Linha l : ordenadas) {
            linhas.add(List.of(l.nome(), l.exercicio(), l.contagem()[0] + l.contagem()[1], l.contagem()[0],
                    l.contagem()[1]));
        }
        return new Relatorio(inst, TipoDeRelatorio.POR_AUTOR.titulo(), filtros, emissao,
                List.of(Coluna.texto("Autor", 4), Coluna.numero("Exercício", 1), Coluna.numero("Matérias", 1),
                        Coluna.numero("Como autor principal", 1.5), Coluna.numero("Como coautor", 1.2)),
                linhas, List.of(
                        "Total de matérias: " + materias.size() + " (cada matéria conta uma vez).",
                        "Uma matéria com mais de um autor conta para cada um deles; por isso a soma da coluna "
                                + "Matérias pode ser maior que o total.",
                        "O cadastro de autores é anual: o mesmo autor aparece uma vez por exercício."));
    }

    private Relatorio producaoMensal(List<String> inst, List<String> filtros, String emissao, List<Materia> materias) {
        TreeMap<String, Integer> tipos = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        TreeMap<YearMonth, Map<String, Integer>> meses = new TreeMap<>();
        for (Materia m : materias) {
            VersaoDaMateria v = m.vigente();
            String t = rotuloDoTipo(v);
            tipos.merge(t, 1, Integer::sum);
            meses.computeIfAbsent(YearMonth.from(calendario.local(v.dataOficial())), k -> new LinkedHashMap<>())
                    .merge(t, 1, Integer::sum);
        }
        List<Coluna> col = new ArrayList<>();
        col.add(Coluna.texto("Mês", 1.2));
        tipos.keySet().forEach(t -> col.add(Coluna.numero(t, 1)));
        col.add(Coluna.numero("Total", 1));
        List<List<Object>> linhas = new ArrayList<>();
        meses.forEach((mes, cont) -> {
            List<Object> l = new ArrayList<>();
            l.add(mes.format(MES));
            int soma = 0;
            for (String t : tipos.keySet()) {
                int n = cont.getOrDefault(t, 0);
                l.add(n);
                soma += n;
            }
            l.add(soma);
            linhas.add(l);
        });
        List<Object> totalGeral = new ArrayList<>();
        totalGeral.add("Total");
        tipos.values().forEach(totalGeral::add);
        totalGeral.add(materias.size());
        linhas.add(totalGeral);
        return new Relatorio(inst, TipoDeRelatorio.PRODUCAO_MENSAL.titulo(), filtros, emissao, col, linhas,
                List.of("Mês da data oficial de cada matéria; meses sem matérias não aparecem."));
    }

    private static String rotuloDoTipo(VersaoDaMateria v) {
        return v.sigla().map(s -> v.tipoNome() + " (" + s + ")").orElse(v.tipoNome());
    }

    private static String autoria(VersaoDaMateria v) {
        return v.autores().stream().map(AutorDaVersao::nome).collect(Collectors.joining("; "));
    }

    private static String entrega(VersaoDaMateria v) {
        if (v.formaDeEntrega() == FormaDeEntrega.SELO) {
            return "PDF com selo";
        }
        if (v.formaDeEntrega() == FormaDeEntrega.COMPROVANTE) {
            return "Comprovante";
        }
        return v.pdfOriginal().isPresent() ? "PDF sem selo" : "Sem PDF";
    }

    // ------------------------------------------------------------------ descrição dos filtros

    private List<String> descrever(Repositorios r, FiltroDeMaterias f, TipoDeRelatorio tipo) {
        List<String> d = new ArrayList<>();
        d.add(f.exercicio() == null ? "Exercícios: todos" : "Exercício: " + f.exercicio());
        if (f.dataDe() != null || f.dataAte() != null) {
            d.add("Período (data oficial): " + (f.dataDe() == null ? "até " + f.dataAte().format(DATA)
                    : f.dataAte() == null ? "a partir de " + f.dataDe().format(DATA)
                    : f.dataDe().format(DATA) + " a " + f.dataAte().format(DATA)));
        }
        intervalo(d, "Protocolo geral", f.geralDe(), f.geralAte());
        intervalo(d, "Número da matéria", f.materiaDe(), f.materiaAte());
        if (!f.tipoIds().isEmpty()) {
            d.add("Tipos: " + f.tipoIds().stream().map(id -> r.tipos().buscar(id).map(t -> t.nome()).orElse(id))
                    .sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", ")));
        }
        if (!f.autorIds().isEmpty()) {
            d.add("Autores: " + f.autorIds().stream()
                    .map(id -> r.autores().buscar(id).map(a -> a.nome() + " (" + a.exercicio() + ")").orElse(id))
                    .sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", ")));
        }
        if (f.palavras() != null) {
            d.add("Palavras: " + f.palavras());
        }
        if (tipo != TipoDeRelatorio.LIVRO_GERAL && tipo != TipoDeRelatorio.CANCELADAS) {
            d.add("Situação: " + f.situacao().descricao());
        }
        if (f.comCorrecao() != null) {
            d.add(f.comCorrecao() ? "Somente matérias corrigidas" : "Somente matérias nunca corrigidas");
        }
        if (f.comAssinatura() != null) {
            d.add(f.comAssinatura() ? "Somente com PDF assinado digitalmente" : "Somente sem PDF assinado");
        }
        if (tipo == TipoDeRelatorio.RESULTADO_DA_PESQUISA) {
            d.add("Ordem: " + f.ordem().descricao());
        }
        return d;
    }

    private static void intervalo(List<String> d, String rotulo, Integer de, Integer ate) {
        if (de == null && ate == null) {
            return;
        }
        if (Objects.equals(de, ate)) {
            d.add(rotulo + ": " + de);
        } else if (de == null) {
            d.add(rotulo + ": até " + ate);
        } else if (ate == null) {
            d.add(rotulo + ": a partir de " + de);
        } else {
            d.add(rotulo + ": de " + de + " a " + ate);
        }
    }
}

package gestormaterias.aplicacao.relatorios;

import gestormaterias.aplicacao.auditoria.FiltroDeAuditoria;
import gestormaterias.aplicacao.portas.RepositorioDeRelatorios;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.EventoDeAuditoria;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.numeracao.FormatoNumero;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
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
 * <p>O relatório de auditoria é só do administrador e do suporte, como a consulta à auditoria.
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
    private static final DateTimeFormatter DATA_HORA_SEGUNDOS = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss");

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
        return montar(sessao, tipo, filtro, Periodo.todo());
    }

    /**
     * @param periodo para correções, a data da correção; para números escolhidos manualmente, a
     *     data em que o número foi confirmado; os demais relatórios usam o período do filtro (data oficial)
     */
    public Relatorio montar(Sessao sessao, TipoDeRelatorio tipo, FiltroDeMaterias filtro, Periodo periodo) {
        exigirDeMaterias(tipo);
        return uow.ler(r -> montar(r, acesso.exigir(r, sessao, Permissao.CONSULTAR), tipo, filtro, periodo));
    }

    /** Relatório de auditoria (§7): só administrador e suporte, como a consulta à auditoria. */
    public Relatorio montarAuditoria(Sessao sessao, FiltroDoRelatorioDeAuditoria filtro) {
        return uow.ler(r -> auditoria(r, exigirGestor(r, sessao), filtro));
    }

    public Path exportar(Sessao sessao, TipoDeRelatorio tipo, FiltroDeMaterias filtro, FormatoDeRelatorio formato,
            Path pasta, char separadorCsv) {
        return exportar(sessao, tipo, filtro, Periodo.todo(), formato, pasta, separadorCsv);
    }

    /**
     * Monta e grava o relatório na pasta, com nome como "Livro geral de protocolos - 2026-12-18
     * 1015.pdf". Nunca sobrescreve: se o nome existir, acrescenta " (2)", " (3)"...
     *
     * @return o arquivo gravado
     */
    public Path exportar(Sessao sessao, TipoDeRelatorio tipo, FiltroDeMaterias filtro, Periodo periodo,
            FormatoDeRelatorio formato, Path pasta, char separadorCsv) {
        exigirDeMaterias(tipo);
        exigirSeparador(separadorCsv);
        Relatorio rel = uow.ler(r -> {
            Usuario u = acesso.exigir(r, sessao, Permissao.CONSULTAR);
            acesso.exigir(r, sessao, Permissao.EXPORTAR);
            return montar(r, u, tipo, filtro, periodo);
        });
        return gravar(rel, tipo, formato, pasta, separadorCsv);
    }

    public Path exportarAuditoria(Sessao sessao, FiltroDoRelatorioDeAuditoria filtro, FormatoDeRelatorio formato,
            Path pasta, char separadorCsv) {
        exigirSeparador(separadorCsv);
        Relatorio rel = uow.ler(r -> auditoria(r, exigirGestor(r, sessao), filtro));
        return gravar(rel, TipoDeRelatorio.AUDITORIA, formato, pasta, separadorCsv);
    }

    private static void exigirDeMaterias(TipoDeRelatorio tipo) {
        if (tipo == TipoDeRelatorio.AUDITORIA) {
            throw new IllegalArgumentException("o relatório de auditoria tem filtro próprio: use montarAuditoria");
        }
    }

    private static void exigirSeparador(char separadorCsv) {
        if (separadorCsv != ';' && separadorCsv != ',' && separadorCsv != '\t') {
            throw new ErroDeDominio("separador do CSV deve ser ponto e vírgula, vírgula ou tabulação");
        }
    }

    private Usuario exigirGestor(Repositorios r, Sessao sessao) {
        Usuario u = acesso.operante(r, sessao);
        if (!u.papel().gestor()) {
            throw new AcessoNegado("somente administrador ou suporte pode consultar a auditoria");
        }
        return u;
    }

    private Path gravar(Relatorio rel, TipoDeRelatorio tipo, FormatoDeRelatorio formato, Path pasta, char separadorCsv) {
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

    private Relatorio montar(Repositorios r, Usuario emissor, TipoDeRelatorio tipo, FiltroDeMaterias filtro,
            Periodo periodo) {
        Objects.requireNonNull(filtro);
        Objects.requireNonNull(periodo);
        if (tipo == TipoDeRelatorio.REUTILIZACOES) {
            return reutilizacoes(r, emissor, filtro.exercicio(), periodo);
        }
        FiltroDeMaterias f = switch (tipo) {
            case LIVRO_GERAL -> filtro.comSituacao(SituacaoNaPesquisa.VIGENTES).comOrdem(OrdemDaPesquisa.PROTOCOLO_GERAL);
            case CANCELADAS -> filtro.comSituacao(SituacaoNaPesquisa.CANCELADAS).comOrdem(OrdemDaPesquisa.PROTOCOLO_GERAL);
            case POR_TIPO, POR_AUTOR, PRODUCAO_MENSAL -> filtro.comOrdem(OrdemDaPesquisa.PROTOCOLO_GERAL);
            case RESULTADO_DA_PESQUISA -> filtro;
            case CORRECOES -> filtro.alterar().comCorrecao(true).ordem(OrdemDaPesquisa.PROTOCOLO_GERAL).montar();
            case REUTILIZACOES, AUDITORIA -> throw new IllegalStateException();
        };
        List<Materia> materias = pesquisa.todas(r, f);
        List<String> instituicao = instituicao(r);
        String emissao = emissao(emissor);
        List<String> filtros = descrever(r, f, tipo);
        if (tipo == TipoDeRelatorio.CORRECOES && periodo.limitado()) {
            filtros.add(periodo.descrever("data da correção"));
        }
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
            case CORRECOES -> correcoes(r, instituicao, filtros, emissao, materias, periodo);
            case REUTILIZACOES, AUDITORIA -> throw new IllegalStateException();
        };
    }

    private String emissao(Usuario emissor) {
        return "Emitido em " + calendario.local(relogio.agora()).format(DATA_HORA) + " por "
                + emissor.nome() + " (" + emissor.login() + ")";
    }

    private static List<String> instituicao(Repositorios r) {
        return r.instituicao().vigente().map(i -> i.dados().linhasDoComprovante()).orElse(List.of());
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
                        "Os números das matérias canceladas ficam livres: o próximo protocolo usa o menor número livre."));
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

    // ------------------------------------------------------------------ correções, reutilizações, auditoria

    private Relatorio correcoes(Repositorios r, List<String> inst, List<String> filtros, String emissao,
            List<Materia> materias, Periodo periodo) {
        Map<String, List<RepositorioDeRelatorios.Responsavel>> quem = r.relatorios()
                .responsaveisPelasCorrecoes(materias.stream().map(Materia::id).toList());
        record Linha(Instant em, List<Object> celulas) {}
        List<Linha> linhas = new ArrayList<>();
        Set<String> corrigidas = new HashSet<>();
        for (Materia m : materias) {
            List<RepositorioDeRelatorios.Responsavel> responsaveis = quem.getOrDefault(m.id(), List.of());
            for (VersaoDaMateria v : m.versoes()) {
                if (v.versao() == 1 || !periodo.contem(v.criadaEm(), calendario.fuso())) {
                    continue;
                }
                corrigidas.add(m.id());
                String por = v.versao() - 2 < responsaveis.size()
                        ? responsaveis.get(v.versao() - 2).descricao() : "(não encontrado na auditoria)";
                linhas.add(new Linha(v.criadaEm(), List.of(calendario.local(v.criadaEm()).format(DATA_HORA),
                        v.protocoloGeral(), v.identificacao(), v.versao(),
                        v.camposAlterados().stream().map(CampoCorrigivel::descricao).sorted()
                                .collect(Collectors.joining("; ")),
                        v.motivo() == null ? "" : v.motivo(), por,
                        m.estado() == EstadoMateria.CANCELADA ? "Cancelada" : "Protocolada")));
            }
        }
        linhas.sort(Comparator.comparing(Linha::em));
        return new Relatorio(inst, TipoDeRelatorio.CORRECOES.titulo(), filtros, emissao,
                List.of(Coluna.texto("Corrigida em", 1.3), Coluna.texto("Protocolo geral", 1.1),
                        Coluna.texto("Identificação", 1.2), Coluna.numero("Versão", 0.7),
                        Coluna.texto("Campos alterados", 2.2), Coluna.texto("Motivo", 3.5),
                        Coluna.texto("Corrigida por", 1.8), Coluna.texto("Situação atual", 1.1)),
                linhas.stream().map(Linha::celulas).toList(),
                List.of("Total: " + linhas.size() + (linhas.size() == 1 ? " correção" : " correções") + " em "
                                + corrigidas.size() + (corrigidas.size() == 1 ? " matéria." : " matérias."),
                        "A identificação e o protocolo geral são os da versão criada pela correção; a versão 1 é a "
                                + "do protocolo. Os filtros de tipo, autor e palavras olham a versão vigente."));
    }

    private Relatorio reutilizacoes(Repositorios r, Usuario emissor, Integer exercicio, Periodo periodo) {
        List<RepositorioDeRelatorios.Reutilizacao> lista = r.relatorios().reutilizacoes(exercicio,
                periodo.inicio(calendario.fuso()), periodo.fimExclusivo(calendario.fuso()));
        Map<String, Optional<Materia>> materias = new HashMap<>();
        Map<String, String> tipos = new HashMap<>();
        List<List<Object>> linhas = new ArrayList<>();
        for (RepositorioDeRelatorios.Reutilizacao u : lista) {
            String sigla = null;
            String escopo = "Protocolo geral";
            if (u.tipoId() != null) {
                var t = r.tipos().buscar(u.tipoId());
                sigla = t.flatMap(TipoDeMateria::sigla).orElse(null);
                escopo = tipos.computeIfAbsent(u.tipoId(), id -> t.map(TipoDeMateria::nome).orElse(id));
            }
            Optional<Materia> m = materias.computeIfAbsent(u.materiaId(), id -> r.materias().buscar(id));
            String materia = m.map(x -> x.vigente().identificacao() + " (geral " + x.vigente().protocoloGeral() + ")")
                    .orElse(u.materiaId());
            String situacao = u.vigente() ? "Em uso"
                    : "Liberado em " + calendario.local(u.encerradaEm()).format(DATA)
                            + (u.motivoEncerramento() == null ? "" : ": " + u.motivoEncerramento());
            linhas.add(List.of(calendario.local(u.confirmadaEm()).format(DATA_HORA), escopo,
                    FormatoNumero.formatar(u.numero(), u.exercicio(), sigla), materia,
                    u.usosAnteriores() == 0 ? "Não"
                            : "Sim (" + u.usosAnteriores() + (u.usosAnteriores() == 1 ? " vez)" : " vezes)"),
                    u.motivo() == null ? "" : u.motivo(),
                    u.escolhidoPor().map(RepositorioDeRelatorios.Responsavel::descricao).orElse("(não encontrado)"),
                    situacao));
        }
        List<String> filtros = new ArrayList<>();
        filtros.add(exercicio == null ? "Exercícios: todos" : "Exercício: " + exercicio);
        if (periodo.limitado()) {
            filtros.add(periodo.descrever("data da escolha do número"));
        }
        return new Relatorio(instituicao(r), TipoDeRelatorio.REUTILIZACOES.titulo(), filtros, emissao(emissor),
                List.of(Coluna.texto("Escolhido em", 1.3), Coluna.texto("Numeração", 1.4), Coluna.texto("Número", 1.1),
                        Coluna.texto("Matéria", 2), Coluna.texto("Número já usado antes", 1.2),
                        Coluna.texto("Motivo", 3.2), Coluna.texto("Escolhido por", 1.8), Coluna.texto("Situação", 1.8)),
                linhas,
                List.of("Total: " + lista.size() + (lista.size() == 1 ? " número escolhido manualmente."
                                : " números escolhidos manualmente."),
                        "Números atribuídos automaticamente nunca se repetem e não constam deste relatório. "
                                + "\"Número já usado antes\" indica que outra matéria teve o mesmo número antes "
                                + "(reutilização de número liberado por cancelamento ou correção)."));
    }

    /** REFERÊNCIA: limite de linhas do relatório de auditoria; acima disso, pede-se um período menor. */
    static final int LIMITE_DA_AUDITORIA = 20_000;

    private Relatorio auditoria(Repositorios r, Usuario emissor, FiltroDoRelatorioDeAuditoria f) {
        Objects.requireNonNull(f);
        List<EventoDeAuditoria> eventos = r.auditoria().listar(new FiltroDeAuditoria(null, null, f.usuarioId(),
                f.acoes(), f.periodo().inicio(calendario.fuso()), f.periodo().fimExclusivo(calendario.fuso()),
                LIMITE_DA_AUDITORIA + 1, true));
        boolean cortado = eventos.size() > LIMITE_DA_AUDITORIA;
        if (cortado) {
            eventos = eventos.subList(0, LIMITE_DA_AUDITORIA);
        }
        Map<String, String> registros = new HashMap<>();
        List<List<Object>> linhas = new ArrayList<>();
        for (EventoDeAuditoria e : eventos) {
            linhas.add(List.of(calendario.local(e.ocorridoEm()).format(DATA_HORA_SEGUNDOS),
                    e.usuario().orElse("(sistema)"), e.acao().descricao(),
                    registros.computeIfAbsent(e.objeto() + ":" + e.objetoId(), k -> registro(r, e.objeto(), e.objetoId())),
                    alteracoes(e), e.motivoInformado().orElse("")));
        }
        List<String> filtros = new ArrayList<>();
        filtros.add(f.periodo().limitado() ? f.periodo().descrever("data do registro") : "Período: todo o registro");
        if (f.usuarioId() != null) {
            filtros.add("Usuário: " + r.usuarios().buscar(f.usuarioId()).map(u -> u.nome() + " (" + u.login() + ")")
                    .orElse(f.usuarioId()));
        }
        if (!f.acoes().isEmpty()) {
            filtros.add("Ações: " + f.acoes().stream().map(AcaoAuditada::descricao).sorted()
                    .collect(Collectors.joining(", ")));
        }
        List<String> notas = new ArrayList<>();
        notas.add("Total: " + linhas.size() + (linhas.size() == 1 ? " registro." : " registros."));
        if (cortado) {
            notas.add("ATENÇÃO: o relatório mostra só os primeiros " + LIMITE_DA_AUDITORIA
                    + " registros do período; escolha um período menor para ver os demais.");
        }
        notas.add("Data e hora reais do registro, no fuso institucional. Consultas não são registradas. "
                + "O registro de auditoria não pode ser alterado nem excluído.");
        return new Relatorio(instituicao(r), TipoDeRelatorio.AUDITORIA.titulo(), filtros, emissao(emissor),
                List.of(Coluna.texto("Data e hora", 1.4), Coluna.texto("Usuário", 1.1), Coluna.texto("Ação", 1.8),
                        Coluna.texto("Registro", 1.6), Coluna.texto("Alterações", 6), Coluna.texto("Motivo", 2)),
                linhas, notas);
    }

    /** Nome legível do registro afetado. */
    private static String registro(Repositorios r, ObjetoAuditado objeto, String id) {
        if (id == null) {
            return rotulo(objeto);
        }
        Optional<String> nome = switch (objeto) {
            case MATERIA -> r.materias().buscar(id).map(m -> m.vigente().identificacao());
            case USUARIO -> r.usuarios().buscar(id).map(u -> "usuário " + u.login());
            case TIPO_DE_MATERIA -> r.tipos().buscar(id).map(t -> "tipo " + t.nome());
            case AUTOR -> r.autores().buscar(id).map(a -> "autor " + a.nome() + " (" + a.exercicio() + ")");
            case RASCUNHO -> Optional.of("rascunho");
            case LEI -> r.leis().buscar(id).map(l -> l.identificacao());
            case SISTEMA -> Optional.of(switch (id) {
                case "dados_institucionais" -> "dados da Câmara";
                case "pasta_externa" -> "pasta externa";
                case "pasta_backup" -> "pasta de backup";
                case "politica_backup" -> "regra de backup";
                default -> "sistema";
            });
            default -> Optional.empty();
        };
        return nome.orElse(rotulo(objeto) + " " + id);
    }

    private static String rotulo(ObjetoAuditado objeto) {
        return switch (objeto) {
            case SISTEMA -> "sistema";
            case USUARIO -> "usuário";
            case TIPO_DE_MATERIA -> "tipo de matéria";
            case AUTOR -> "autor";
            case MATERIA -> "matéria";
            case RASCUNHO -> "rascunho";
            case NUMERACAO -> "numeração";
            case BACKUP -> "backup";
            case LEI -> "lei do acervo";
        };
    }

    /** "campo: antes → depois" para o que mudou; "campo: valor" para o que só tem um lado. */
    static String alteracoes(EventoDeAuditoria e) {
        List<String> partes = new ArrayList<>();
        Set<String> campos = new java.util.LinkedHashSet<>(e.antes().keySet());
        campos.addAll(e.depois().keySet());
        for (String c : campos) {
            boolean antes = e.antes().containsKey(c);
            boolean depois = e.depois().containsKey(c);
            String a = valor(e.antes().get(c));
            String d = valor(e.depois().get(c));
            if (antes && depois) {
                partes.add(c + ": " + a + " → " + d);
            } else if (depois) {
                partes.add(c + ": " + d);
            } else {
                partes.add(c + ": " + a + " (antes)");
            }
        }
        return String.join(" | ", partes);
    }

    private static String valor(String v) {
        return v == null || v.isBlank() ? "-" : v;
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
        if (!f.protocoladoPor().isEmpty()) {
            d.add("Protocoladas por: " + f.protocoladoPor().stream()
                    .map(id -> r.usuarios().buscar(id).map(u -> u.nome() + " (" + u.login() + ")").orElse(id))
                    .sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", ")));
        }
        if (f.palavras() != null) {
            d.add("Palavras: " + f.palavras());
        }
        if (f.textoIntegral() != null) {
            d.add("Texto do PDF: " + f.textoIntegral());
        }
        if (tipo != TipoDeRelatorio.LIVRO_GERAL && tipo != TipoDeRelatorio.CANCELADAS) {
            d.add("Situação: " + f.situacao().descricao());
        }
        if (f.comCorrecao() != null && tipo != TipoDeRelatorio.CORRECOES) {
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

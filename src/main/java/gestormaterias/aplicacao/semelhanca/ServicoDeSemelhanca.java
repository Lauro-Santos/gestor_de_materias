package gestormaterias.aplicacao.semelhanca;

import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.semelhanca.CombinacaoDeNotas;
import gestormaterias.dominio.semelhanca.MetodoDeComparacao;
import gestormaterias.dominio.semelhanca.Semelhanca;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Alerta de ementas semelhantes (§8, RF126–141, AC05): compara a ementa com as das matérias
 * protocoladas do mesmo exercício, por todos os métodos disponíveis, e devolve as que passam do
 * limiar, das mais às menos parecidas. A decisão é sempre de quem protocola.
 *
 * <p>REFERÊNCIA: entram todos os tipos de matéria do exercício; canceladas não entram; a própria
 * matéria não entra (correção). A exceção dos Projetos de Lei (comparar com as leis existentes)
 * depende do acervo legislativo (§9), ainda não feito.
 */
public final class ServicoDeSemelhanca {
    public static final String CHAVE_LIMIAR = "limiar_semelhanca";
    /** Sugestão do §8 (75/100), ainda não calibrada com ementas reais. */
    public static final int LIMIAR_PADRAO = 75;
    public static final int LIMIAR_MINIMO = 30;
    public static final int LIMIAR_MAXIMO = 100;
    /** Quantas semelhantes mostrar, no máximo (REFERÊNCIA). */
    public static final int MAXIMO_DE_ALERTAS = 10;

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;
    private final ControleDeAcesso acesso;
    private final List<MetodoDeComparacao> metodos;
    private final CombinacaoDeNotas combinacao;

    public ServicoDeSemelhanca(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            ControleDeAcesso acesso, List<MetodoDeComparacao> metodos, CombinacaoDeNotas combinacao) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
        this.acesso = Objects.requireNonNull(acesso);
        if (metodos.isEmpty()) {
            throw new IllegalArgumentException("ao menos um método de comparação");
        }
        this.metodos = List.copyOf(metodos);
        this.combinacao = Objects.requireNonNull(combinacao);
    }

    /**
     * @param semelhancas acima do limiar, das mais às menos parecidas (no máximo {@link
     *     #MAXIMO_DE_ALERTAS})
     * @param comparadas quantas ementas foram comparadas
     * @param metodos descrição dos métodos usados (ex.: "por palavras")
     */
    public record Analise(List<Semelhanca> semelhancas, int limiar, int comparadas, List<String> metodos) {
        public Analise {
            semelhancas = List.copyOf(semelhancas);
            metodos = List.copyOf(metodos);
        }
    }

    /** Métodos em uso, na ordem em que são aplicados. */
    public List<String> metodos() {
        return metodos.stream().map(MetodoDeComparacao::descricao).toList();
    }

    /**
     * Análise de uma ementa contra o exercício atual, para quem protocola, corrige ou consulta.
     *
     * @param materiaExcluida matéria que não entra na comparação (a que está sendo corrigida), ou
     *     {@code null}
     */
    public Analise analisar(Sessao sessao, String ementa, String materiaExcluida) {
        int exercicio = uow.ler(r -> {
            Usuario u = acesso.operante(r, sessao);
            if (!u.pode(Permissao.PROTOCOLAR) && !u.pode(Permissao.CORRIGIR) && !u.pode(Permissao.CONSULTAR)) {
                throw new AcessoNegado("você não tem permissão para consultar matérias");
            }
            return materiaExcluida == null ? calendario.exercicioDe(relogio.agora())
                    : r.materias().buscar(materiaExcluida).map(m -> m.vigente().exercicio())
                            .orElseThrow(() -> new ErroDeDominio("matéria não encontrada"));
        });
        return analisar(ementa, exercicio, materiaExcluida);
    }

    /** Sem conferir permissão: para os serviços que já conferiram (protocolo e correção). */
    public Analise analisar(String ementa, int exercicio, String materiaExcluida) {
        record Candidata(Materia materia, VersaoDaMateria v) {}
        record Leitura(List<Candidata> candidatas, int limiar) {}
        Leitura l = uow.ler(r -> new Leitura(r.materias().listar(exercicio).stream()
                .filter(m -> m.estado() == EstadoMateria.PROTOCOLADA && !m.id().equals(materiaExcluida))
                .map(m -> new Candidata(m, m.vigente())).toList(), limiar(r)));
        if (l.candidatas().isEmpty() || ementa == null || ementa.isBlank()) {
            return new Analise(List.of(), l.limiar(), 0, metodos());
        }
        List<String> ementas = l.candidatas().stream().map(c -> c.v().ementa()).toList();
        Map<MetodoDeComparacao, List<MetodoDeComparacao.Nota>> porMetodo = new LinkedHashMap<>();
        for (MetodoDeComparacao m : metodos) {
            List<MetodoDeComparacao.Nota> notas = m.comparar(ementa, ementas);
            if (notas.size() != ementas.size()) {
                throw new IllegalStateException("o método " + m.id() + " devolveu " + notas.size() + " notas para "
                        + ementas.size() + " ementas");
            }
            porMetodo.put(m, notas);
        }
        List<Semelhanca> acima = new ArrayList<>();
        for (int i = 0; i < ementas.size(); i++) {
            Map<String, Double> notas = new LinkedHashMap<>();
            Map<String, Double> paraMostrar = new LinkedHashMap<>();
            Set<String> emComum = new LinkedHashSet<>();
            for (Map.Entry<MetodoDeComparacao, List<MetodoDeComparacao.Nota>> e : porMetodo.entrySet()) {
                MetodoDeComparacao.Nota n = e.getValue().get(i);
                notas.put(e.getKey().id(), n.valor());
                paraMostrar.put(e.getKey().descricao(), n.valor());
                emComum.addAll(n.emComum());
            }
            int nota = combinacao.combinar(notas);
            if (nota >= l.limiar()) {
                VersaoDaMateria v = l.candidatas().get(i).v();
                acima.add(new Semelhanca(l.candidatas().get(i).materia().id(), v.identificacao(), v.protocoloGeral(),
                        v.tipoNome(), v.ementa(), nota, CombinacaoDeNotas.emPorcento(paraMostrar),
                        List.copyOf(emComum)));
            }
        }
        acima.sort(Comparator.comparingInt(Semelhanca::nota).reversed().thenComparing(Semelhanca::protocoloGeral));
        return new Analise(acima.stream().limit(MAXIMO_DE_ALERTAS).toList(), l.limiar(), ementas.size(), metodos());
    }

    /**
     * Exige que todas as semelhanças tenham sido vistas: lança {@link SemelhancasAConfirmar} com as
     * que faltam. Devolve as confirmadas, para a auditoria.
     */
    public static List<Semelhanca> exigirConfirmadas(Analise a, Set<String> confirmadas) {
        List<Semelhanca> faltam = a.semelhancas().stream().filter(s -> !confirmadas.contains(s.materiaId())).toList();
        if (!faltam.isEmpty()) {
            throw new SemelhancasAConfirmar(a.semelhancas());
        }
        return a.semelhancas();
    }

    /** "PL 001/2026 (82); IND 004/2026 (77)" para a auditoria. */
    public static String resumo(List<Semelhanca> s) {
        return s.stream().map(Semelhanca::resumo).collect(Collectors.joining("; "));
    }

    // ------------------------------------------------------------------ sensibilidade (RF131)

    public int limiar(Sessao sessao) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return limiar(r);
        });
    }

    private static int limiar(UnidadeDeTrabalho.Repositorios r) {
        return r.configuracoes().ler(CHAVE_LIMIAR).map(Integer::parseInt).orElse(LIMIAR_PADRAO);
    }

    /** Muda a nota mínima para o alerta. Só administrador ou suporte; fica na auditoria. */
    public void configurarLimiar(Sessao sessao, int novo) {
        if (novo < LIMIAR_MINIMO || novo > LIMIAR_MAXIMO) {
            throw new ErroDeDominio("a nota mínima do alerta deve ficar entre " + LIMIAR_MINIMO + " e " + LIMIAR_MAXIMO);
        }
        uow.executar(r -> {
            Usuario ator = acesso.exigirGestor(r, sessao);
            int atual = limiar(r);
            if (atual == novo) {
                throw new ErroDeDominio("a nota mínima já é " + novo);
            }
            r.configuracoes().gravar(CHAVE_LIMIAR, Integer.toString(novo), relogio.agora());
            acesso.auditor().registrar(r, ator, AcaoAuditada.LIMIAR_DE_SEMELHANCA_CONFIGURADO, ObjetoAuditado.SISTEMA,
                    CHAVE_LIMIAR, Map.of("nota mínima", Integer.toString(atual)),
                    Map.of("nota mínima", Integer.toString(novo)), null);
            return null;
        });
    }
}

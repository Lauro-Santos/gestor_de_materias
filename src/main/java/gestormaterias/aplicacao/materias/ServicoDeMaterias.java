package gestormaterias.aplicacao.materias;

import gestormaterias.aplicacao.numeracao.ReservaDeNumeros;
import gestormaterias.aplicacao.numeracao.ServicoDeNumeracao;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.MotivoObrigatorio;
import gestormaterias.dominio.RegistroInativo;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.Sequencia;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Protocolo, correção, cancelamento e consulta de matérias (§2 e §6).
 *
 * <p>Ainda sem PDF, selo, duplicidade por hash, permissões e auditoria: entram com os módulos
 * correspondentes. O ponto em que o PDF será gerado e validado está marcado em {@link #protocolar}.
 */
public final class ServicoDeMaterias {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;
    private final ServicoDeNumeracao numeracao;

    public ServicoDeMaterias(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
        this.numeracao = new ServicoDeNumeracao(uow, relogio, calendario);
    }

    // ------------------------------------------------------------------ protocolo

    /**
     * Protocola uma matéria do exercício corrente.
     *
     * <ol>
     *   <li>Transação 1: valida tipo e autores e reserva os dois números.
     *   <li>(Futuro) Gera o PDF com selo, valida e grava em arquivo temporário, fora de transação.
     *   <li>Transação 2: confirma os números e grava a matéria com a versão 1.
     * </ol>
     * Se a etapa 2 ou 3 falhar, a reserva é descartada; se nem isso for possível (queda de
     * energia), a recuperação ao iniciar o aplicativo a descarta.
     */
    public Materia protocolar(String tipoId, String ementa, List<String> autorIds) {
        Textos.exigir(ementa, "ementa", VersaoDaMateria.MAX_EMENTA);
        String materiaId = UUID.randomUUID().toString();
        ReservaDeNumeros reserva = uow.executar(r -> {
            int exercicio = calendario.exercicioDe(relogio.agora());
            validarTipo(r, tipoId);
            validarAutores(r, autorIds, exercicio, List.of());
            return numeracao.reservar(r, materiaId, tipoId);
        });
        try {
            // Etapa 2 (módulo de PDF): gerar, validar e preparar os arquivos aqui.
            return uow.executar(r -> {
                numeracao.confirmar(r, reserva);
                TipoDeMateria tipo = validarTipo(r, tipoId);
                List<AutorDaVersao> autores =
                        validarAutores(r, autorIds, reserva.escopoGeral().exercicio(), List.of());
                VersaoDaMateria v1 = new VersaoDaMateria(1, reserva.escopoGeral().exercicio(),
                        tipo.id(), tipo.nome(), tipo.sigla().orElse(null),
                        reserva.numeroGeral(), reserva.atribuicaoGeralId(),
                        reserva.numeroMateria(), reserva.atribuicaoMateriaId(),
                        ementa, autores, reserva.reservadaEm(), Set.of(), null, relogio.agora());
                Materia m = Materia.protocolar(materiaId, v1);
                r.materias().salvar(m);
                return m;
            });
        } catch (RuntimeException e) {
            try {
                numeracao.descartar(reserva, "protocolo não concluído: " + e.getMessage());
            } catch (RuntimeException falhaAoDescartar) {
                e.addSuppressed(falhaAoDescartar); // a recuperação ao iniciar resolve
            }
            throw e;
        }
    }

    // ------------------------------------------------------------------ correção

    /** Corrige campos da matéria, criando nova versão numa única transação. */
    public Materia corrigir(String materiaId, Correcao c) {
        String motivo = MotivoObrigatorio.exigir(c.motivo());
        return uow.executar(r -> {
            Instant agora = relogio.agora();
            Materia m = obter(r, materiaId);
            m.exigirProtocolada(); // antes de mexer em qualquer número
            VersaoDaMateria atual = m.vigente();
            int exercicio = atual.exercicio();

            // tipo
            TipoDeMateria tipo;
            if (c.tipoId() != null && !c.tipoId().equals(atual.tipoId())) {
                tipo = validarTipo(r, c.tipoId());
            } else {
                tipo = r.tipos().buscar(atual.tipoId()).orElseThrow();
            }
            boolean mudouTipo = !tipo.id().equals(atual.tipoId());

            // número geral
            Atribuicao geral = trocarNumero(r, Escopo.geral(exercicio), materiaId,
                    atual.atribuicaoGeralId(), c.numeroGeral(), motivo, agora);

            // número da matéria (no mesmo tipo ou no novo tipo)
            Atribuicao doTipo = trocarNumero(r, Escopo.materia(exercicio, tipo.id()), materiaId,
                    mudouTipo ? null : atual.atribuicaoMateriaId(), c.numeroMateria(), motivo, agora);
            if (mudouTipo) {
                Sequencia antiga = r.sequencias().carregar(Escopo.materia(exercicio, atual.tipoId()));
                antiga.liberar(atual.atribuicaoMateriaId(), "mudança de tipo: " + motivo, agora);
                r.sequencias().salvar(antiga);
            }

            // autores
            List<AutorDaVersao> autores = c.autorIds() == null
                    ? atual.autores()
                    : validarAutores(r, c.autorIds(), exercicio,
                            atual.autores().stream().map(AutorDaVersao::autorId).toList());

            // data oficial
            Instant dataOficial = c.dataOficial() == null ? atual.dataOficial() : c.dataOficial();
            if (dataOficial.isAfter(agora)) {
                throw new ErroDeDominio("a data oficial não pode estar no futuro");
            }

            String ementa = c.ementa() == null ? atual.ementa() : c.ementa();
            VersaoDaMateria nova = VersaoDaMateria.corrigida(atual,
                    tipo.id(), tipo.nome(), tipo.sigla().orElse(null),
                    geral.numero(), geral.id(), doTipo.numero(), doTipo.id(),
                    ementa, autores, dataOficial, motivo, agora);
            m.corrigir(nova, calendario);
            r.materias().salvar(m);
            return m;
        });
    }

    /**
     * Mantém, troca manualmente ou atribui automaticamente o número de um escopo.
     *
     * @param atualNoEscopo atribuição vigente da matéria neste escopo, ou {@code null} se a
     *     matéria está entrando no escopo (mudança de tipo); nesse caso, sem número manual,
     *     recebe o próximo automático
     */
    private Atribuicao trocarNumero(Repositorios r, Escopo escopo, String materiaId, String atualNoEscopo,
            Integer manual, String motivo, Instant agora) {
        Sequencia s = r.sequencias().carregar(escopo);
        if (atualNoEscopo != null && manual == null) {
            return s.vigenteDaMateria(materiaId).orElseThrow();
        }
        if (atualNoEscopo != null && s.vigenteDaMateria(materiaId).orElseThrow().numero() == manual) {
            return s.vigenteDaMateria(materiaId).orElseThrow(); // pediu o mesmo número: nada muda
        }
        Atribuicao nova = manual != null
                ? s.reservarManual(manual, materiaId, motivo, agora)
                : s.reservarAutomatico(materiaId, agora);
        if (atualNoEscopo != null) {
            s.liberar(atualNoEscopo, "correção: " + motivo, agora);
        }
        s.confirmar(nova.id(), agora);
        r.sequencias().salvar(s);
        return nova;
    }

    // ------------------------------------------------------------------ cancelamento

    /** Cancelamento definitivo: libera os dois números para reutilização manual (§6). */
    public Materia cancelar(String materiaId, String motivo) {
        String m0 = MotivoObrigatorio.exigir(motivo);
        return uow.executar(r -> {
            Instant agora = relogio.agora();
            Materia m = obter(r, materiaId);
            m.cancelar(m0, agora);
            VersaoDaMateria v = m.vigente();
            for (var par : List.of(
                    java.util.Map.entry(Escopo.geral(v.exercicio()), v.atribuicaoGeralId()),
                    java.util.Map.entry(Escopo.materia(v.exercicio(), v.tipoId()), v.atribuicaoMateriaId()))) {
                Sequencia s = r.sequencias().carregar(par.getKey());
                s.liberar(par.getValue(), "cancelamento: " + m0, agora);
                r.sequencias().salvar(s);
            }
            r.materias().salvar(m);
            return m;
        });
    }

    // ------------------------------------------------------------------ consulta

    public Optional<Materia> buscar(String materiaId) {
        return uow.ler(r -> r.materias().buscar(materiaId));
    }

    public List<Materia> listar(int exercicio) {
        return uow.ler(r -> r.materias().listar(exercicio));
    }

    /** Exercício corrente no fuso institucional. */
    public int exercicioAtual() {
        return calendario.exercicioDe(relogio.agora());
    }

    // ------------------------------------------------------------------ validações

    private static Materia obter(Repositorios r, String id) {
        return r.materias().buscar(id).orElseThrow(() -> new RegistroInexistente("matéria não encontrada"));
    }

    private static TipoDeMateria validarTipo(Repositorios r, String tipoId) {
        if (tipoId == null || tipoId.isBlank()) {
            throw new ErroDeDominio("informe o tipo da matéria");
        }
        TipoDeMateria t = r.tipos().buscar(tipoId)
                .orElseThrow(() -> new RegistroInexistente("tipo de matéria não encontrado"));
        if (!t.ativo()) {
            throw new RegistroInativo("o tipo \"" + t.nome() + "\" está inativo");
        }
        return t;
    }

    /**
     * Autores devem estar cadastrados no exercício e ativos. Na correção, um autor que já
     * constava da versão vigente pode permanecer mesmo que tenha sido desativado depois.
     */
    private static List<AutorDaVersao> validarAutores(Repositorios r, List<String> ids, int exercicio,
            List<String> jaVinculados) {
        if (ids == null || ids.isEmpty()) {
            throw new ErroDeDominio("informe ao menos um autor");
        }
        Set<String> vistos = new HashSet<>();
        List<AutorDaVersao> lista = new ArrayList<>();
        for (String id : ids) {
            Autor a = r.autores().buscar(id).orElseThrow(() -> new RegistroInexistente("autor não encontrado"));
            if (!vistos.add(id)) {
                throw new ErroDeDominio("o autor \"" + a.nome() + "\" foi informado mais de uma vez");
            }
            if (a.exercicio() != exercicio) {
                throw new ErroDeDominio("o autor \"" + a.nome() + "\" é do exercício " + a.exercicio()
                        + ", não de " + exercicio);
            }
            if (!a.ativo() && !jaVinculados.contains(id)) {
                throw new RegistroInativo("o autor \"" + a.nome() + "\" está inativo");
            }
            lista.add(new AutorDaVersao(a.id(), a.nome()));
        }
        return lista;
    }
}

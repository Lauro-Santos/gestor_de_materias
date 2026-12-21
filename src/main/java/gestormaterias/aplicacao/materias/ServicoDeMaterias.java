package gestormaterias.aplicacao.materias;

import static gestormaterias.aplicacao.auditoria.Auditor.campos;

import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.documentos.RecepcaoDePdf;
import gestormaterias.aplicacao.externa.ServicoDeCopiaExterna;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.numeracao.ConferenciaDoRelogio;
import gestormaterias.aplicacao.numeracao.ReservaDeNumeros;
import gestormaterias.aplicacao.numeracao.ServicoDeNumeracao;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos.Recebido;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.semelhanca.SemelhancasAConfirmar;
import gestormaterias.aplicacao.semelhanca.ServicoDeSemelhanca;
import gestormaterias.dominio.semelhanca.Semelhanca;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.aplicacao.rascunhos.ServicoDeRascunhos;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.MotivoObrigatorio;
import gestormaterias.dominio.RegistroInativo;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.Textos;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import gestormaterias.dominio.instituicao.RegistroInstitucional;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.FormatoNumero;
import gestormaterias.dominio.numeracao.Sequencia;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.selo.FormaDeEntrega;
import gestormaterias.dominio.rascunhos.Rascunho;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Protocolo, correção, cancelamento e consulta de matérias (§2 e §6).
 *
 * <p>Cada operação confere a permissão do usuário no banco e grava a auditoria na mesma
 * transação. Correção e cancelamento exigem também a senha de quem os faz (§6).
 *
 * <p>O PDF original vem do rascunho e pode ser substituído por correção. Depois de confirmada
 * cada operação, a cópia externa da versão vigente é atualizada ({@link ServicoDeCopiaExterna});
 * uma falha nela não desfaz a operação.
 */
public final class ServicoDeMaterias {
    private final gestormaterias.aplicacao.portas.RegistroTecnico registro;
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;
    private final ServicoDeNumeracao numeracao;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;
    private final RecepcaoDePdf recepcao;
    private final ServicoDeCopiaExterna copiaExterna;
    private final ServicoDeSemelhanca semelhanca;

    public ServicoDeMaterias(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            ControleDeAcesso acesso, RecepcaoDePdf recepcao, ServicoDeCopiaExterna copiaExterna,
            ServicoDeSemelhanca semelhanca, gestormaterias.aplicacao.portas.RegistroTecnico registro) {
        this.registro = Objects.requireNonNull(registro);
        this.copiaExterna = Objects.requireNonNull(copiaExterna);
        this.semelhanca = Objects.requireNonNull(semelhanca);
        this.uow = Objects.requireNonNull(uow);
        this.recepcao = Objects.requireNonNull(recepcao);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
        this.numeracao = new ServicoDeNumeracao(uow, relogio, calendario, acesso);
    }

    // ------------------------------------------------------------------ protocolo

    /**
     * Protocola a matéria preparada num rascunho (§2, passo 6).
     *
     * <ol>
     *   <li>Transação 1: confere permissão, rascunho, tipo, ementa, autores e duplicidade do PDF,
     *       e reserva os dois números.
     *   <li>Fora de transação: confere o PDF guardado (existe e o conteúdo bate com o hash). O
     *       selo será gerado e validado aqui.
     *   <li>Transação 2: confirma os números, grava a matéria com a versão 1 e encerra o rascunho.
     * </ol>
     * Se a etapa 2 ou 3 falhar, a reserva é descartada; se nem isso for possível (queda de
     * energia), a recuperação ao iniciar o aplicativo a descarta. O rascunho continua aberto.
     */
    public Materia protocolar(Sessao sessao, String rascunhoId) {
        return protocolar(sessao, rascunhoId, Set.of());
    }

    /**
     * Protocola conferindo as ementas semelhantes (§2 passo 4, §8): se houver matéria do exercício
     * com ementa semelhante que não esteja em {@code semelhancasConfirmadas}, para com {@link
     * SemelhancasAConfirmar} (com a lista) e nada é reservado. As confirmadas vão para a auditoria.
     */
    public Materia protocolar(Sessao sessao, String rascunhoId, Set<String> semelhancasConfirmadas) {
        Objects.requireNonNull(semelhancasConfirmadas);
        Rascunho rascunho = uow.ler(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Rascunho ra = ServicoDeRascunhos.doUsuario(r, rascunhoId, ator);
            ra.exigirAberto();
            Instant agora = relogio.agora();
            ConferenciaDoRelogio.exigirRelogioCoerente(r, agora, calendario);
            ConferenciaDoRelogio.exigirExercicioConfirmado(r, agora, calendario);
            exigirDadosDaCamara(r);
            exigirAutoresDoExercicio(r, ra.autorIds(), calendario.exercicioDe(agora));
            return ra;
        });
        return protocolar(sessao, rascunho.tipoId().orElse(null), rascunho.ementa().orElse(null),
                rascunho.autorIds(), rascunho, semelhancasConfirmadas);
    }

    /**
     * PROVISÓRIO: protocolo sem PDF, usado nos testes de numeração e de correção. O fluxo do
     * aplicativo é importar o PDF, preparar o rascunho e protocolar com {@link #protocolar(Sessao,
     * String)}. Será removido quando o selo for implementado. Não confere ementas semelhantes.
     */
    public Materia protocolar(Sessao sessao, String tipoId, String ementa, List<String> autorIds) {
        return protocolar(sessao, tipoId, ementa, autorIds, null, null);
    }

    /** @param confirmadas {@code null}: não confere ementas semelhantes (só o caminho provisório) */
    private Materia protocolar(Sessao sessao, String tipoId, String ementa, List<String> autorIds,
            Rascunho rascunho, Set<String> confirmadas) {
        Textos.exigir(ementa, "ementa", VersaoDaMateria.MAX_EMENTA);
        String hash = rascunho == null ? null : rascunho.documentoHash();
        if (hash != null) { // o PDF repetido é bloqueio; a ementa semelhante, só alerta: o bloqueio vem antes
            uow.ler(r -> {
                RecepcaoDePdf.exigirSemDuplicidade(r, hash, null);
                return null;
            });
        }
        // §8: antes de reservar números; a análise lê o banco e pode ser lenta (modelo de IA)
        ServicoDeSemelhanca.Conferidas vistas = ServicoDeSemelhanca.Conferidas.NENHUMA;
        if (confirmadas != null) {
            boolean comLeis = tipoId != null && uow.ler(r -> r.tipos().comparaComLeis(tipoId));
            vistas = ServicoDeSemelhanca.exigirConfirmadas(
                    semelhanca.analisar(ementa, calendario.exercicioDe(relogio.agora()), null, comLeis), confirmadas);
        }
        ServicoDeSemelhanca.Conferidas conferidas = vistas;
        String materiaId = UUID.randomUUID().toString();
        long inicio = System.nanoTime();
        record Etapa1(ReservaDeNumeros reserva, TipoDeMateria tipo, List<AutorDaVersao> autores, Documento original,
                RegistroInstitucional instituicao) {}
        Etapa1 e1 = uow.executar(r -> {
            acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Instant agora = relogio.agora();
            ConferenciaDoRelogio.exigirRelogioCoerente(r, agora, calendario);
            ConferenciaDoRelogio.exigirExercicioConfirmado(r, agora, calendario);
            exigirDadosDaCamara(r);
            int exercicio = calendario.exercicioDe(agora);
            TipoDeMateria tipo = validarTipo(r, tipoId);
            List<AutorDaVersao> autores = validarAutores(r, autorIds, exercicio, List.of());
            Documento original = null;
            if (hash != null) {
                RecepcaoDePdf.exigirSemDuplicidade(r, hash, null);
                original = r.documentos().buscar(hash).orElseThrow();
                rascunho.selo().exigirPaginas(original.paginas());
            }
            return new Etapa1(numeracao.reservar(r, materiaId, tipoId), tipo, autores, original,
                    r.instituicao().vigente().orElse(null));
        });
        ReservaDeNumeros reserva = e1.reserva();
        boolean confirmada = false;
        try {
            // Etapa 2, fora de transação: gerar, conferir e guardar o PDF protocolado.
            // PDF assinado: o selo só é entregue se a validação das assinaturas o aceitar (§4).
            RecepcaoDePdf.Emissao emissao = null;
            if (e1.original() != null) {
                ConfiguracaoDoSelo pedido = RecepcaoDePdf.impedimento(e1.original()).isPresent() ? null : rascunho.selo();
                int ex = reserva.escopoGeral().exercicio();
                emissao = recepcao.emitir(e1.original(), pedido, new RecepcaoDePdf.DadosDaEmissao(
                        e1.instituicao() == null ? null : e1.instituicao().dados(),
                        FormatoNumero.formatar(reserva.numeroGeral(), ex, null),
                        FormatoNumero.formatar(reserva.numeroMateria(), ex, e1.tipo().sigla().orElse(null)),
                        e1.tipo().nome(), reserva.reservadaEm(), Textos.limpar(ementa),
                        e1.autores().stream().map(AutorDaVersao::nome).toList(), rascunho.nomeArquivo()));
            }
            RecepcaoDePdf.Emissao em = emissao;
            Documento emitido = em == null ? null : em.documento();
            FormaDeEntrega formaFinal = em == null ? null : em.forma();
            ConfiguracaoDoSelo seloFinal = em == null ? null : em.selo();
            Materia protocolada = uow.executar(r -> {
                Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
                numeracao.confirmar(r, reserva);
                TipoDeMateria tipo = validarTipo(r, tipoId);
                List<AutorDaVersao> autores =
                        validarAutores(r, autorIds, reserva.escopoGeral().exercicio(), List.of());
                Rascunho ra = null;
                if (rascunho != null) {
                    ra = ServicoDeRascunhos.doUsuario(r, rascunho.id(), ator);
                    ra.exigirAberto(); // outra janela pode ter protocolado ou descartado
                    if (!ra.alteradoEm().equals(rascunho.alteradoEm()) || !ra.selo().equals(rascunho.selo())) {
                        throw new ErroDeDominio("o rascunho foi alterado enquanto era protocolado; confira e tente de novo");
                    }
                    RecepcaoDePdf.exigirSemDuplicidade(r, hash, null);
                }
                VersaoDaMateria v1 = new VersaoDaMateria(1, reserva.escopoGeral().exercicio(),
                        tipo.id(), tipo.nome(), tipo.sigla().orElse(null),
                        reserva.numeroGeral(), reserva.atribuicaoGeralId(),
                        reserva.numeroMateria(), reserva.atribuicaoMateriaId(),
                        ementa, autores, reserva.reservadaEm(),
                        hash, ra == null ? null : ra.nomeArquivo(),
                        emitido == null ? null : emitido.hash(), formaFinal, seloFinal,
                        e1.instituicao() == null ? null : e1.instituicao().id(), Set.of(), null, relogio.agora());
                if (emitido != null) {
                    r.documentos().registrar(emitido);
                }
                Materia m = Materia.protocolar(materiaId, v1);
                r.materias().salvar(m);
                if (ra != null) {
                    ra.marcarProtocolado(m.id(), relogio.agora());
                    r.rascunhos().salvar(ra);
                }
                Map<String, String> depois = descrever(v1);
                if (em != null && em.motivo() != null) {
                    depois.put(MOTIVO_COMPROVANTE, em.motivo());
                }
                if (ra != null) {
                    depois.put("rascunho", ra.id());
                }
                registrarConferidas(depois, conferidas);
                auditor.registrar(r, ator, AcaoAuditada.MATERIA_PROTOCOLADA, ObjetoAuditado.MATERIA, m.id(), null,
                        depois, null);
                copiaExterna.marcarPendente(r, m.id());
                return m;
            });
            confirmada = true;
            copiaExterna.copiarSemFalhar(protocolada.id()); // falha aqui não desfaz o protocolo (§5)
            registro.info("protocolo.concluido", gestormaterias.aplicacao.portas.RegistroTecnico.dados("materia", protocolada.id(),
                    "pdf", gestormaterias.aplicacao.portas.RegistroTecnico.pdf(hash), "ms", (System.nanoTime() - inicio) / 1_000_000));
            return protocolada;
        } catch (RuntimeException e) {
            if (confirmada) {
                throw e; // o protocolo já vale: a reserva foi consumida
            }
            if (e instanceof ErroDeDominio) {
                registro.aviso("protocolo.nao_concluido", gestormaterias.aplicacao.portas.RegistroTecnico.dados("materia", materiaId, "erro", e.getMessage()));
            } else {
                registro.erro("protocolo.falhou", gestormaterias.aplicacao.portas.RegistroTecnico.dados("materia", materiaId), e);
            }
            try {
                numeracao.descartar(reserva, "protocolo não concluído: " + e.getMessage());
            } catch (RuntimeException falhaAoDescartar) {
                e.addSuppressed(falhaAoDescartar); // a recuperação ao iniciar resolve
            }
            throw e;
        }
    }

    /**
     * Confirma a data e a hora do computador para o primeiro protocolo do exercício atual (ver
     * {@link ConferenciaDoRelogio}). Exige a permissão de protocolar; fica na auditoria. Não faz
     * nada se o exercício já tem protocolo ou já foi confirmado.
     *
     * @param exercicio o exercício que a pessoa viu e confirmou; precisa ser o atual
     */
    public void confirmarExercicio(Sessao sessao, int exercicio) {
        uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Instant agora = relogio.agora();
            ConferenciaDoRelogio.exigirRelogioCoerente(r, agora, calendario);
            int atual = calendario.exercicioDe(agora);
            if (exercicio != atual) {
                throw new ErroDeDominio("o exercício pela data do computador é " + atual + ", não " + exercicio);
            }
            if (!ConferenciaDoRelogio.precisaConfirmar(r, atual)) {
                return null;
            }
            r.configuracoes().gravar(ConferenciaDoRelogio.CHAVE_EXERCICIO_CONFIRMADO, String.valueOf(atual), agora);
            auditor.registrar(r, ator, AcaoAuditada.EXERCICIO_CONFIRMADO, ObjetoAuditado.SISTEMA,
                    ConferenciaDoRelogio.CHAVE_EXERCICIO_CONFIRMADO, null,
                    campos("exercício", String.valueOf(atual),
                            "data e hora do computador", calendario.textoParaRegistro(agora)), null);
            return null;
        });
    }

    /**
     * Reconhece que o relógio do computador esteve adiantado e foi acertado (ver {@link
     * ConferenciaDoRelogio}): só o suporte (APROVADO em 2026-12-21), com senha e motivo, na auditoria. Os
     * registros gravados até aqui deixam de contar na conferência do relógio; eles mesmos não
     * mudam (a auditoria é imutável) e continuam com a data com que foram gravados.
     */
    public void reconhecerAcertoDoRelogio(Sessao sessao, String senha, String motivo) {
        String m0 = MotivoObrigatorio.exigir(motivo);
        uow.ler(r -> exigirSuporte(r, sessao)); // antes de pedir a senha
        acesso.confirmarSenha(sessao, senha);
        uow.executar(r -> {
            Usuario ator = exigirSuporte(r, sessao);
            Instant agora = relogio.agora();
            long ate = r.auditoria().ultimaOrdem();
            Optional<Instant> maior = r.auditoria().maiorData(0);
            r.configuracoes().gravar(ConferenciaDoRelogio.CHAVE_ACERTO_DO_RELOGIO, Long.toString(ate), agora);
            auditor.registrar(r, ator, AcaoAuditada.ACERTO_DO_RELOGIO_RECONHECIDO, ObjetoAuditado.SISTEMA,
                    ConferenciaDoRelogio.CHAVE_ACERTO_DO_RELOGIO,
                    campos("data mais alta registrada", maior.map(calendario::textoParaRegistro).orElse("nenhuma")),
                    campos("data e hora do computador", calendario.textoParaRegistro(agora)), m0);
            return null;
        });
    }

    private Usuario exigirSuporte(Repositorios r, Sessao sessao) {
        Usuario u = acesso.operante(r, sessao);
        if (u.papel() != Papel.SUPORTE) {
            throw new AcessoNegado("somente o suporte pode registrar o acerto do relógio");
        }
        return u;
    }

    /** Se o primeiro protocolo do exercício atual ainda precisa da confirmação da data e da hora. */
    public boolean precisaConfirmarExercicio(Sessao sessao) {
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            return ConferenciaDoRelogio.precisaConfirmar(r, calendario.exercicioDe(relogio.agora()));
        });
    }

    /**
     * Dados da Câmara obrigatórios para protocolar (§12, APROVADO em 2026-12-21): sem eles, o selo
     * e o comprovante sairiam sem o nome da instituição. Município, UF e CNPJ continuam opcionais.
     */
    private static void exigirDadosDaCamara(Repositorios r) {
        if (r.instituicao().vigente().isEmpty()) {
            throw new ErroDeDominio("preencha os Dados da Câmara (pelo menos o nome da instituição) antes de "
                    + "protocolar; o administrador ou o suporte faz isso em Dados da Câmara");
        }
    }

    /** @throws AutoresDeOutroExercicio se algum autor do rascunho não for do exercício atual */
    private static void exigirAutoresDoExercicio(Repositorios r, List<String> autorIds, int exercicio) {
        List<AutoresDeOutroExercicio.Troca> trocas = new ArrayList<>();
        boolean outro = false;
        for (String id : autorIds) {
            Autor a = r.autores().buscar(id).orElse(null);
            if (a == null) {
                return; // a conferência completa do protocolo informa o erro
            }
            if (a.exercicio() == exercicio) {
                trocas.add(new AutoresDeOutroExercicio.Troca(a.id(), a.nome(), a.exercicio(), Optional.of(a.id()),
                        Optional.of(a.nome())));
                continue;
            }
            outro = true;
            Optional<Autor> mesmoNome = r.autores().homonimo(exercicio, a.nome(), null).filter(Autor::ativo);
            trocas.add(new AutoresDeOutroExercicio.Troca(a.id(), a.nome(), a.exercicio(),
                    mesmoNome.map(Autor::id), mesmoNome.map(Autor::nome)));
        }
        if (outro) {
            throw new AutoresDeOutroExercicio(exercicio, trocas);
        }
    }

    // ------------------------------------------------------------------ correção

    /**
     * Corrige campos da matéria, criando nova versão numa única transação. Exige a permissão de
     * corrigir, a senha de quem corrige e, se algum número for escolhido manualmente, a
     * permissão de reutilizar números.
     */
    public Materia corrigir(Sessao sessao, String senha, String materiaId, Correcao c) {
        String motivo = MotivoObrigatorio.exigir(c.motivo());
        String ementaAtual = uow.ler(r -> { // antes de pedir a senha
            acesso.exigir(r, sessao, Permissao.CORRIGIR);
            ConferenciaDoRelogio.exigirRelogioCoerente(r, relogio.agora(), calendario);
            return obter(r, materiaId).vigente().ementa();
        });
        ServicoDeSemelhanca.Conferidas vistas = ServicoDeSemelhanca.Conferidas.NENHUMA;
        if (c.ementa() != null && !Textos.limpar(c.ementa()).equals(ementaAtual)) {
            vistas = ServicoDeSemelhanca.exigirConfirmadas(
                    semelhanca.analisar(sessao, c.ementa(), materiaId, c.tipoId()), c.semelhancasConfirmadas());
        }
        acesso.confirmarSenha(sessao, senha);
        if (c.pdfOriginal() == null) {
            return corrigir(sessao, materiaId, c, motivo, null, null, null, vistas);
        }
        Recebido recebido = recepcao.copiar(c.pdfOriginal());
        try {
            uow.ler(r -> {
                RecepcaoDePdf.exigirSemDuplicidade(r, recebido.hash(), materiaId);
                return null;
            });
            Documento novoPdf = recepcao.guardar(recebido);
            TextoDoPdf texto = recepcao.lerTexto(novoPdf); // pesquisa documental (§11)
            Path nome = c.pdfOriginal().getFileName();
            return corrigir(sessao, materiaId, c, motivo, novoPdf, texto,
                    Rascunho.nomeDoArquivo(nome == null ? null : nome.toString()), vistas);
        } finally {
            recepcao.descartar(recebido);
        }
    }

    private Materia corrigir(Sessao sessao, String materiaId, Correcao c, String motivo, Documento novoPdf,
            TextoDoPdf textoDoNovoPdf, String nomeDoNovoPdf, ServicoDeSemelhanca.Conferidas vistas) {
        Materia corrigida = uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.CORRIGIR);
            if (c.numeroGeral() != null || c.numeroMateria() != null) {
                acesso.exigir(r, sessao, Permissao.REUTILIZAR_NUMEROS);
            }
            Instant agora = relogio.agora();
            ConferenciaDoRelogio.exigirRelogioCoerente(r, agora, calendario);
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

            // PDF original
            String pdf = atual.documentoOriginal();
            String nomePdf = atual.nomeArquivoOriginal();
            if (novoPdf != null) {
                RecepcaoDePdf.exigirSemDuplicidade(r, novoPdf.hash(), materiaId);
                r.documentos().registrar(novoPdf);
                RecepcaoDePdf.registrarTexto(r, textoDoNovoPdf);
                pdf = novoPdf.hash();
                nomePdf = nomeDoNovoPdf;
            }

            // Selo pedido. A forma de entrega da versão atual é mantida, salvo troca do PDF original
            // ou pedido expresso de selo: uma correção de ementa não muda comprovante para selo.
            ConfiguracaoDoSelo pedido = null;
            Documento original = pdf == null ? null : r.documentos().buscar(pdf).orElseThrow();
            if (original == null) {
                if (c.selo() != null) {
                    throw new ErroDeDominio("a matéria não tem PDF; não há selo a corrigir");
                }
            } else if (RecepcaoDePdf.impedimento(original).isPresent()) {
                if (c.selo() != null) {
                    throw new ErroDeDominio("o PDF recebe comprovante separado ("
                            + RecepcaoDePdf.impedimento(original).get() + "); o selo não se aplica");
                }
            } else if (c.selo() != null) {
                pedido = c.selo();
            } else if (novoPdf != null || atual.formaDeEntrega() != FormaDeEntrega.COMPROVANTE) {
                pedido = atual.selo() != null ? atual.selo() : ConfiguracaoDoSelo.PADRAO;
            }
            if (pedido != null) {
                pedido.exigirPaginas(original.paginas());
            }

            if (VersaoDaMateria.alteracoes(atual, tipo.id(), geral.id(), doTipo.id(), ementa, autores, dataOficial,
                    pdf, pedido).isEmpty()) {
                throw new ErroDeDominio("a correção não altera nenhum campo");
            }

            // Regenera o PDF protocolado a partir do original (§6). REFERÊNCIA: dentro da
            // transação, para que a versão nova só exista com o seu arquivo; numa falha, sobra no
            // máximo um arquivo sem referência.
            String protocolado = null;
            FormaDeEntrega forma = null;
            ConfiguracaoDoSelo selo = null;
            String motivoDoComprovante = null;
            if (original != null) {
                // Dados da Câmara da época do protocolo, não os atuais (§12).
                DadosInstitucionais instituicao = atual.dadosInstitucionaisId() == null ? null
                        : r.instituicao().buscar(atual.dadosInstitucionaisId()).orElseThrow().dados();
                RecepcaoDePdf.Emissao em = recepcao.emitir(original, pedido, new RecepcaoDePdf.DadosDaEmissao(
                        instituicao,
                        FormatoNumero.formatar(geral.numero(), exercicio, null),
                        FormatoNumero.formatar(doTipo.numero(), exercicio, tipo.sigla().orElse(null)),
                        tipo.nome(), dataOficial, Textos.limpar(ementa),
                        autores.stream().map(AutorDaVersao::nome).toList(), nomePdf));
                if (c.selo() != null && em.forma() != FormaDeEntrega.SELO) {
                    throw new ErroDeDominio("o selo não pode ser aplicado sem comprometer a assinatura: " + em.motivo());
                }
                r.documentos().registrar(em.documento());
                protocolado = em.documento().hash();
                forma = em.forma();
                selo = em.selo();
                motivoDoComprovante = em.motivo();
                if (VersaoDaMateria.alteracoes(atual, tipo.id(), geral.id(), doTipo.id(), ementa, autores, dataOficial,
                        pdf, selo).isEmpty()) {
                    throw new ErroDeDominio("a correção não altera nenhum campo");
                }
            }

            VersaoDaMateria nova = VersaoDaMateria.corrigida(atual,
                    tipo.id(), tipo.nome(), tipo.sigla().orElse(null),
                    geral.numero(), geral.id(), doTipo.numero(), doTipo.id(),
                    ementa, autores, dataOficial, pdf, nomePdf, protocolado, forma, selo, motivo, agora);
            m.corrigir(nova, calendario);
            r.materias().salvar(m);
            Map<String, String> antes = new LinkedHashMap<>();
            Map<String, String> depois = new LinkedHashMap<>();
            for (CampoCorrigivel campo : nova.camposAlterados()) {
                antes.put(campo.descricao(), valor(atual, campo));
                depois.put(campo.descricao(), valor(nova, campo));
            }
            if (!java.util.Objects.equals(atual.documentoProtocolado(), nova.documentoProtocolado())) {
                antes.put(PDF_PROTOCOLADO, protocolado(atual));
                depois.put(PDF_PROTOCOLADO, protocolado(nova));
            }
            if (motivoDoComprovante != null) {
                depois.put(MOTIVO_COMPROVANTE, motivoDoComprovante);
            }
            registrarConferidas(depois, vistas);
            auditor.registrar(r, ator, AcaoAuditada.MATERIA_CORRIGIDA, ObjetoAuditado.MATERIA, m.id(), antes, depois,
                    motivo);
            copiaExterna.marcarPendente(r, m.id());
            return m;
        });
        copiaExterna.copiarSemFalhar(corrigida.id());
        return corrigida;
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
    public Materia cancelar(Sessao sessao, String senha, String materiaId, String motivo) {
        String m0 = MotivoObrigatorio.exigir(motivo);
        uow.ler(r -> { // antes de pedir a senha
            acesso.exigir(r, sessao, Permissao.CANCELAR);
            ConferenciaDoRelogio.exigirRelogioCoerente(r, relogio.agora(), calendario);
            return null;
        });
        acesso.confirmarSenha(sessao, senha);
        Materia cancelada = uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.CANCELAR);
            Instant agora = relogio.agora();
            ConferenciaDoRelogio.exigirRelogioCoerente(r, agora, calendario);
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
            auditor.registrar(r, ator, AcaoAuditada.MATERIA_CANCELADA, ObjetoAuditado.MATERIA, m.id(), null,
                    campos("identificação", v.identificacao(), "protocolo geral", v.protocoloGeral()), m0);
            copiaExterna.marcarPendente(r, m.id());
            return m;
        });
        copiaExterna.copiarSemFalhar(cancelada.id()); // retira a cópia externa (§6)
        return cancelada;
    }

    // ------------------------------------------------------------------ consulta

    public Optional<Materia> buscar(Sessao sessao, String materiaId) {
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            return r.materias().buscar(materiaId);
        });
    }

    public List<Materia> listar(Sessao sessao, int exercicio) {
        return uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.CONSULTAR);
            return r.materias().listar(exercicio);
        });
    }

    /** Exercício corrente no fuso institucional. */
    public int exercicioAtual() {
        return calendario.exercicioDe(relogio.agora());
    }

    // ------------------------------------------------------------------ auditoria

    private Map<String, String> descrever(VersaoDaMateria v) {
        Map<String, String> m = new LinkedHashMap<>();
        for (CampoCorrigivel campo : List.of(CampoCorrigivel.NUMERO_GERAL, CampoCorrigivel.NUMERO_MATERIA,
                CampoCorrigivel.TIPO, CampoCorrigivel.EMENTA, CampoCorrigivel.AUTORES, CampoCorrigivel.DATA_OFICIAL,
                CampoCorrigivel.PDF_ORIGINAL, CampoCorrigivel.APARENCIA_SELO, CampoCorrigivel.POSICAO_SELO)) {
            String valor = valor(v, campo);
            if (valor != null) {
                m.put(campo.descricao(), valor);
            }
        }
        if (v.documentoProtocolado() != null) {
            m.put(PDF_PROTOCOLADO, protocolado(v));
        }
        return m;
    }

    /** Valor legível de um campo, para a auditoria. Datas com o fuso institucional explícito. */
    private String valor(VersaoDaMateria v, CampoCorrigivel campo) {
        return switch (campo) {
            case NUMERO_GERAL -> v.protocoloGeral();
            case NUMERO_MATERIA -> v.identificacao();
            case TIPO -> v.tipoNome();
            case EMENTA -> v.ementa();
            case AUTORES -> String.join("; ", v.autores().stream().map(AutorDaVersao::nome).toList());
            case DATA_OFICIAL -> calendario.textoParaRegistro(v.dataOficial());
            case PDF_ORIGINAL -> v.documentoOriginal() == null ? null
                    : v.nomeArquivoOriginal() + " (SHA-256 " + v.documentoOriginal() + ")";
            case APARENCIA_SELO -> v.selo() == null ? null : v.selo().modelo().descricao();
            case POSICAO_SELO -> v.selo() == null ? null : posicao(v);
        };
    }

    private static final String PDF_PROTOCOLADO = "PDF protocolado";
    private static final String MOTIVO_COMPROVANTE = "selo não aplicado";
    /** Na auditoria do protocolo e da correção: matérias semelhantes que a pessoa conferiu (§8). */
    static final String SEMELHANCAS_CONFERIDAS = "ementas semelhantes conferidas";
    static final String LEIS_CONFERIDAS = "leis do acervo semelhantes conferidas";

    private static void registrarConferidas(Map<String, String> depois, ServicoDeSemelhanca.Conferidas c) {
        if (!c.materias().isEmpty()) {
            depois.put(SEMELHANCAS_CONFERIDAS, ServicoDeSemelhanca.resumo(c.materias()));
        }
        if (!c.leis().isEmpty()) {
            depois.put(LEIS_CONFERIDAS, ServicoDeSemelhanca.resumoDasLeis(c.leis()));
        }
    }

    private static String protocolado(VersaoDaMateria v) {
        return v.documentoProtocolado() == null ? null
                : v.formaDeEntrega().descricao() + " (SHA-256 " + v.documentoProtocolado() + ")";
    }

    private static String posicao(VersaoDaMateria v) {
        String d = v.selo().descricao();
        return d.substring(d.indexOf("; ") + 2); // sem o modelo, que é outro campo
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

package gestormaterias.aplicacao.rascunhos;

import static gestormaterias.aplicacao.auditoria.Auditor.campos;

import gestormaterias.aplicacao.cadastros.ServicoDeTipos;
import gestormaterias.aplicacao.auditoria.Auditor;
import gestormaterias.aplicacao.documentos.RecepcaoDePdf;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos.Recebido;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.selo.ConfiguracaoDoSelo;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.extracao.ExtracaoAssistida;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.rascunhos.Rascunho;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Importação de PDF e rascunhos (§2 passos 1–3, §6 e §8). Exige a permissão de protocolar.
 *
 * <p>APROVADO: cada rascunho é visto, retomado, protocolado e descartado só por quem o criou,
 * inclusive em relação a administrador e suporte. Para os demais, o rascunho alheio simplesmente
 * não existe ("rascunho não encontrado"), sem revelar de quem é.
 *
 * <p>REFERÊNCIA: dois usuários podem preparar rascunhos do mesmo PDF sem saber um do outro; o
 * primeiro a protocolar vence e o outro recebe o aviso de duplicidade (§8). Somente criação e
 * descarte vão para a auditoria: o preenchimento do rascunho não é ato oficial.
 */
public final class ServicoDeRascunhos {
    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final ControleDeAcesso acesso;
    private final Auditor auditor;
    private final RecepcaoDePdf recepcao;

    private final CalendarioInstitucional calendario;

    public ServicoDeRascunhos(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            ControleDeAcesso acesso, RecepcaoDePdf recepcao) {
        this.calendario = Objects.requireNonNull(calendario);
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.acesso = Objects.requireNonNull(acesso);
        this.auditor = acesso.auditor();
        this.recepcao = Objects.requireNonNull(recepcao);
    }

    /** Resultado da importação: rascunho novo, ou o rascunho aberto que já tinha este PDF. */
    public record Importacao(Rascunho rascunho, Documento documento, boolean retomado) {}

    /**
     * Importa um PDF e cria o rascunho. Recusa PDF idêntico ao de matéria vigente; se já houver
     * rascunho aberto com o mesmo PDF, devolve esse rascunho para ser retomado.
     */
    public Importacao importar(Sessao sessao, Path arquivo) {
        uow.ler(r -> acesso.exigir(r, sessao, Permissao.PROTOCOLAR));
        Recebido recebido = recepcao.copiar(arquivo);
        try {
            Optional<Importacao> existente = uow.ler(r -> existente(r, recebido.hash(), sessao.usuarioId()));
            if (existente.isPresent()) {
                return existente.get();
            }
            Documento doc = recepcao.guardar(recebido);
            // Texto para a pesquisa documental (§11), lido fora da transação; PDF já lido não é relido.
            TextoDoPdf texto = uow.ler(r -> r.textos().situacao(doc.hash()).filter(TextoDoPdf::atual).isPresent())
                    ? null : recepcao.lerTexto(doc);
            String nome = arquivo.getFileName() == null ? null : arquivo.getFileName().toString();
            return uow.executar(r -> {
                Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
                Optional<Importacao> agora = existente(r, doc.hash(), ator.id()); // outra janela pode ter importado
                if (agora.isPresent()) {
                    return agora.get();
                }
                r.documentos().registrar(doc);
                RecepcaoDePdf.registrarTexto(r, texto);
                Rascunho novo = Rascunho.novo(UUID.randomUUID().toString(), doc.hash(), nome, ator.id(),
                        relogio.agora());
                r.rascunhos().salvar(novo);
                auditor.registrar(r, ator, AcaoAuditada.RASCUNHO_CRIADO, ObjetoAuditado.RASCUNHO, novo.id(), null,
                        campos("arquivo", novo.nomeArquivo(), "SHA-256", doc.hash(), "conteúdo", doc.resumo()), null);
                return new Importacao(novo, r.documentos().buscar(doc.hash()).orElseThrow(), false);
            });
        } finally {
            recepcao.descartar(recebido);
        }
    }

    private static Optional<Importacao> existente(Repositorios r, String hash, String usuarioId) {
        RecepcaoDePdf.exigirSemDuplicidade(r, hash, null);
        return r.rascunhos().abertoComDocumento(hash, usuarioId)
                .map(ra -> new Importacao(ra, r.documentos().buscar(hash).orElseThrow(), true));
    }

    /**
     * Guarda os dados em preparação. Pode ficar incompleto; tipo e autores, quando informados,
     * precisam existir. A conferência completa acontece no protocolo.
     */
    public Rascunho salvar(Sessao sessao, String rascunhoId, String tipoId, String ementa, List<String> autorIds) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Rascunho ra = doUsuario(r, rascunhoId, ator);
            if (tipoId != null && !tipoId.isBlank() && r.tipos().buscar(tipoId).isEmpty()) {
                throw new RegistroInexistente("tipo de matéria não encontrado");
            }
            for (String a : autorIds == null ? List.<String>of() : autorIds) {
                if (r.autores().buscar(a).isEmpty()) {
                    throw new RegistroInexistente("autor não encontrado");
                }
            }
            // Selo padrão por tipo (§4, APROVADO em 2026-12-21): ao escolher ou trocar o tipo, o
            // rascunho passa ao selo padrão do novo tipo, se o selo ainda não foi ajustado (igual
            // ao padrão do tipo anterior). Ajuste feito pela pessoa é mantido.
            String novoTipo = tipoId == null || tipoId.isBlank() ? null : tipoId;
            String tipoAnterior = ra.tipoId().orElse(null);
            boolean trocaDoSelo = !Objects.equals(novoTipo, tipoAnterior)
                    && ra.selo().equals(ServicoDeTipos.seloPadrao(r, tipoAnterior));
            Instant agora = relogio.agora();
            ra.atualizar(tipoId, ementa, autorIds, agora);
            if (trocaDoSelo) {
                int paginas = r.documentos().buscar(ra.documentoHash()).orElseThrow().paginas();
                ra.definirSelo(ServicoDeTipos.seloPadrao(r, novoTipo), paginas, agora);
            }
            r.rascunhos().salvar(ra);
            return ra;
        });
    }

    /** Modelo e posição do selo. Ajustes por página precisam caber no número de páginas do PDF. */
    public Rascunho definirSelo(Sessao sessao, String rascunhoId, ConfiguracaoDoSelo selo) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Rascunho ra = doUsuario(r, rascunhoId, ator);
            Documento doc = r.documentos().buscar(ra.documentoHash()).orElseThrow();
            ra.definirSelo(selo, doc.paginas(), relogio.agora());
            r.rascunhos().salvar(ra);
            return ra;
        });
    }

    /**
     * Prévia provisória (RF111): o PDF com o selo, ou o comprovante, com números fictícios
     * "000" e a data e hora atuais. Não consome número e não é arquivo oficial. Em PDF assinado,
     * as assinaturas são validadas como no protocolo, e a prévia mostra a entrega que resultará.
     */
    public RecepcaoDePdf.Previa previa(Sessao sessao, String rascunhoId) {
        record Dados(Rascunho rascunho, Documento documento, TipoDeMateria tipo, List<String> autores,
                gestormaterias.dominio.instituicao.DadosInstitucionais instituicao) {}
        Dados d = uow.ler(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Rascunho ra = doUsuario(r, rascunhoId, ator);
            ra.exigirAberto();
            List<String> autores = new java.util.ArrayList<>();
            for (String id : ra.autorIds()) {
                r.autores().buscar(id).ifPresent(a -> autores.add(a.nome()));
            }
            return new Dados(ra, r.documentos().buscar(ra.documentoHash()).orElseThrow(),
                    ra.tipoId().flatMap(t -> r.tipos().buscar(t)).orElse(null), autores,
                    r.instituicao().vigente().map(i -> i.dados()).orElse(null));
        });
        int exercicio = calendario.exercicioDe(relogio.agora());
        String sigla = d.tipo() == null ? null : d.tipo().sigla().orElse(null);
        return recepcao.previa(rascunhoId + ".pdf", d.documento(), d.rascunho().selo(), new RecepcaoDePdf.DadosDaEmissao(d.instituicao(),
                "000/" + exercicio + " (prévia)",
                (sigla == null ? "" : sigla + " ") + "000/" + exercicio,
                d.tipo() == null ? "(tipo não informado)" : d.tipo().nome(), relogio.agora(),
                d.rascunho().ementa().orElse("(ementa não informada)"), d.autores(), d.rascunho().nomeArquivo()));
    }

    /** Descarta o rascunho. O PDF continua guardado; nenhum número foi consumido. */
    public Rascunho descartar(Sessao sessao, String rascunhoId) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Rascunho ra = doUsuario(r, rascunhoId, ator);
            ra.descartar(relogio.agora());
            r.rascunhos().salvar(ra);
            auditor.registrar(r, ator, AcaoAuditada.RASCUNHO_DESCARTADO, ObjetoAuditado.RASCUNHO, ra.id(),
                    campos("arquivo", ra.nomeArquivo(), "SHA-256", ra.documentoHash()), null, null);
            return ra;
        });
    }

    /** Rascunhos abertos do próprio usuário, do mais recente para o mais antigo. */
    public List<Rascunho> abertos(Sessao sessao) {
        return uow.ler(r -> r.rascunhos().abertos(acesso.exigir(r, sessao, Permissao.PROTOCOLAR).id()));
    }

    /** Rascunho do próprio usuário (em qualquer estado); o de outro usuário não é encontrado. */
    public Optional<Rascunho> buscar(Sessao sessao, String rascunhoId) {
        return uow.ler(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            return r.rascunhos().buscar(rascunhoId).filter(ra -> ra.criadoPor().equals(ator.id()));
        });
    }

    /** Dados de um PDF guardado. Basta estar ativo: o hash vem de algo que o usuário já pode ver. */
    public Optional<Documento> documento(Sessao sessao, String hash) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return r.documentos().buscar(hash);
        });
    }

    /**
     * Imagem de uma página do PDF do rascunho, para posicionar o selo arrastando (§4). Só o dono
     * do rascunho a vê; nada é gravado.
     */
    public gestormaterias.aplicacao.portas.AnalisadorDePdf.ImagemDePagina desenharPagina(Sessao sessao,
            String rascunhoId, int pagina, float pontosPorPolegada) {
        Documento doc = uow.ler(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            Rascunho ra = doUsuario(r, rascunhoId, ator);
            return r.documentos().buscar(ra.documentoHash()).orElseThrow();
        });
        return recepcao.desenharPagina(doc, pagina, pontosPorPolegada);
    }

    /**
     * Imagem de uma página de um PDF guardado (por exemplo, o original de uma matéria, para
     * corrigir o selo). Basta estar ativo, como em {@link #caminhoDoPdf}.
     */
    public gestormaterias.aplicacao.portas.AnalisadorDePdf.ImagemDePagina desenharDocumento(Sessao sessao,
            String hash, int pagina, float pontosPorPolegada) {
        Documento doc = uow.ler(r -> {
            acesso.operante(r, sessao);
            return r.documentos().buscar(hash).orElseThrow(() -> new RegistroInexistente("documento não encontrado"));
        });
        return recepcao.desenharPagina(doc, pagina, pontosPorPolegada);
    }

    /** Arquivo guardado, para abrir no visualizador. Não deve ser alterado. */
    public Path caminhoDoPdf(Sessao sessao, String hash) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            r.documentos().buscar(hash).orElseThrow(() -> new RegistroInexistente("documento não encontrado"));
            return recepcao.armazem().caminho(hash);
        });
    }

    // ------------------------------------------------------------------ extração assistida (§3)

    /**
     * Sugestão da extração assistida para o rascunho, e a situação do texto do PDF de onde ela
     * saiu. Nada é gravado no rascunho: a pessoa confere e salva o que aceitar.
     *
     * @param ocrDisponivel o PDF tem páginas sem texto que o OCR ainda pode ler ({@link #fazerOcr})
     */
    public record Extracao(ExtracaoAssistida.Sugestao sugestao, TextoDoPdf texto, boolean ocrDisponivel) {}

    /**
     * Sugere tipo, ementa e autores a partir do texto do PDF (§3, RF030–035): só tipos ativos e
     * autores ativos do exercício atual. Se o texto do PDF ainda não foi lido, lê agora.
     */
    public Extracao sugerir(Sessao sessao, String rascunhoId) {
        Documento doc = uow.ler(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            return r.documentos().buscar(doUsuario(r, rascunhoId, ator).documentoHash()).orElseThrow();
        });
        boolean lido = uow.ler(r -> r.textos().situacao(doc.hash()).filter(TextoDoPdf::atual).isPresent());
        if (!lido) {
            TextoDoPdf texto = recepcao.lerTexto(doc);
            uow.executar(r -> {
                RecepcaoDePdf.registrarTexto(r, texto);
                return null;
            });
        }
        int exercicio = calendario.exercicioDe(relogio.agora());
        return uow.ler(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            doUsuario(r, rascunhoId, ator);
            TextoDoPdf situacao = r.textos().situacao(doc.hash()).orElseThrow();
            List<ExtracaoAssistida.TipoConhecido> tipos = r.tipos().listar(false).stream()
                    .map(t -> new ExtracaoAssistida.TipoConhecido(t.id(), t.nome(), t.sigla().orElse(null))).toList();
            List<ExtracaoAssistida.AutorConhecido> autores = r.autores().listar(exercicio, false).stream()
                    .map(a -> new ExtracaoAssistida.AutorConhecido(a.id(), a.nome())).toList();
            ExtracaoAssistida.Sugestao s = ExtracaoAssistida.extrair(r.textos().texto(doc.hash()).orElse(""), tipos,
                    autores);
            return new Extracao(s, situacao, situacao.aguardaOcr() && recepcao.ocrIndisponivel().isEmpty());
        });
    }

    /** OCR das páginas sem texto do PDF do rascunho, agora (segundos por página), para a extração assistida. */
    public TextoDoPdf fazerOcr(Sessao sessao, String rascunhoId) {
        Documento doc = uow.ler(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.PROTOCOLAR);
            return r.documentos().buscar(doUsuario(r, rascunhoId, ator).documentoHash()).orElseThrow();
        });
        recepcao.ocrIndisponivel().ifPresent(motivo -> {
            throw new ErroDeDominio("OCR indisponível neste computador: " + motivo);
        });
        TextoDoPdf texto = recepcao.fazerOcr(doc);
        uow.executar(r -> {
            r.textos().registrar(texto);
            return null;
        });
        return texto;
    }

    /** Rascunho de quem pede; o de outro usuário é tratado como inexistente. */
    public static Rascunho doUsuario(Repositorios r, String id, Usuario usuario) {
        return r.rascunhos().buscar(id).filter(ra -> ra.criadoPor().equals(usuario.id()))
                .orElseThrow(() -> new RegistroInexistente("rascunho não encontrado"));
    }
}

package gestormaterias.aplicacao.acervo;

import gestormaterias.aplicacao.documentos.RecepcaoDePdf;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.portas.ArmazemDeDocumentos.Recebido;
import gestormaterias.aplicacao.portas.LeitorDePlanilhas;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.RepositorioDeLeis;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho.Repositorios;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.RegistroDuplicado;
import gestormaterias.dominio.RegistroInexistente;
import gestormaterias.dominio.acervo.DadosDaLei;
import gestormaterias.dominio.acervo.FiltroDeLeis;
import gestormaterias.dominio.acervo.Lei;
import gestormaterias.dominio.acervo.PlanilhaDeLeis;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.documentos.TextoDoPdf;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Permissao;
import gestormaterias.dominio.identidade.Usuario;
import gestormaterias.dominio.instituicao.DadosInstitucionais;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Acervo local de leis (§9). APROVADO (2026-12-21): por enquanto as leis são colocadas pela
 * pessoa, uma a uma ou por planilha, com PDF opcional; não há consulta a portal. Consultar exige
 * "consultar"; cadastrar, importar, alterar e excluir exigem "gerir acervo". Tudo fica na
 * auditoria.
 */
public final class ServicoDeAcervo {
    public static final int POR_PAGINA = 20;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final ControleDeAcesso acesso;
    private final RecepcaoDePdf recepcao;
    private final LeitorDePlanilhas planilhas;

    public ServicoDeAcervo(UnidadeDeTrabalho uow, Relogio relogio, ControleDeAcesso acesso, RecepcaoDePdf recepcao,
            LeitorDePlanilhas planilhas) {
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.acesso = Objects.requireNonNull(acesso);
        this.recepcao = Objects.requireNonNull(recepcao);
        this.planilhas = Objects.requireNonNull(planilhas);
    }

    // ------------------------------------------------------------------ consulta

    /** Jurisdição sugerida: o município dos Dados da Câmara, ex.: "Município de Vila Serena (SP)". */
    public Optional<String> jurisdicaoPadrao(Sessao sessao) {
        return uow.ler(r -> {
            acesso.operante(r, sessao);
            return jurisdicaoPadrao(r);
        });
    }

    private static Optional<String> jurisdicaoPadrao(Repositorios r) {
        return r.instituicao().vigente().map(x -> x.dados()).filter(d -> d.municipio() != null)
                .map(ServicoDeAcervo::jurisdicao);
    }

    static String jurisdicao(DadosInstitucionais d) {
        return "Município de " + d.municipio() + " (" + d.uf() + ")";
    }

    public Optional<Lei> buscar(Sessao sessao, String id) {
        return uow.ler(r -> {
            exigirConsulta(r, sessao);
            return r.leis().buscar(id);
        });
    }

    public int quantidade(Sessao sessao) {
        return uow.ler(r -> {
            exigirConsulta(r, sessao);
            return r.leis().contar();
        });
    }

    /** Página da pesquisa (a primeira é 1). */
    public record Pagina(List<Lei> leis, int total, int pagina, int paginas, Map<String, String> trechos) {
        public Pagina {
            leis = List.copyOf(leis);
            trechos = Map.copyOf(trechos);
        }

        public Optional<String> trecho(String leiId) {
            return Optional.ofNullable(trechos.get(leiId));
        }
    }

    public Pagina pesquisar(Sessao sessao, FiltroDeLeis filtro, int pagina) {
        int p = Math.max(1, pagina);
        RepositorioDeLeis.Resultado res = uow.ler(r -> {
            exigirConsulta(r, sessao);
            return r.leis().pesquisar(filtro, POR_PAGINA, (p - 1) * POR_PAGINA);
        });
        int paginas = Math.max(1, (res.total() + POR_PAGINA - 1) / POR_PAGINA);
        return new Pagina(res.leis(), res.total(), p, paginas, res.trechos());
    }

    /** Situação do texto do PDF da lei, para a pesquisa (com texto, digitalizado...). */
    public Optional<TextoDoPdf> textoDoPdf(Sessao sessao, String leiId) {
        return uow.ler(r -> {
            exigirConsulta(r, sessao);
            return r.leis().buscar(leiId).flatMap(l -> l.pdf()).flatMap(h -> r.textos().situacao(h));
        });
    }

    /** Caminho do PDF guardado da lei, para abrir (somente leitura). */
    public Optional<Path> caminhoDoPdf(Sessao sessao, String leiId) {
        return buscar(sessao, leiId).flatMap(Lei::pdf).map(h -> recepcao.armazem().caminho(h));
    }

    private void exigirConsulta(Repositorios r, Sessao sessao) {
        Usuario u = acesso.operante(r, sessao);
        if (!u.pode(Permissao.CONSULTAR) && !u.pode(Permissao.GERIR_ACERVO)) {
            throw new AcessoNegado("você não tem permissão para consultar o acervo de leis");
        }
    }

    // ------------------------------------------------------------------ cadastro manual

    /**
     * Cadastra uma lei. Lei com a mesma jurisdição, tipo, número e ano já cadastrada é recusada.
     *
     * @param pdf PDF do texto da lei, opcional; o texto é lido no computador para a pesquisa
     */
    public Lei cadastrar(Sessao sessao, DadosDaLei dados, Path pdf) {
        Objects.requireNonNull(dados);
        uow.ler(r -> {
            exigirSemDuplicidade(r, dados, null);
            return acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
        });
        PdfRecebido recebido = pdf == null ? null : receber(pdf);
        try {
            return uow.executar(r -> {
                Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
                exigirSemDuplicidade(r, dados, null);
                String hash = null;
                String nome = null;
                if (recebido != null) {
                    registrarPdf(r, recebido, null);
                    hash = recebido.documento().hash();
                    nome = recebido.nome();
                }
                Lei lei = Lei.nova(dados, hash, nome, Lei.CADASTRO_MANUAL, ator.id(), relogio.agora());
                r.leis().salvar(lei);
                acesso.auditor().registrar(r, ator, AcaoAuditada.LEI_CADASTRADA, ObjetoAuditado.LEI, lei.id(), null,
                        descrever(lei), null);
                return lei;
            });
        } finally {
            if (recebido != null) {
                recepcao.descartar(recebido.recebido());
            }
        }
    }

    /** Altera os dados (não o PDF). As diferenças ficam na auditoria. */
    public Lei alterar(Sessao sessao, String id, DadosDaLei dados) {
        Objects.requireNonNull(dados);
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
            Lei antes = obter(r, id);
            if (antes.dados().equals(dados)) {
                return antes;
            }
            exigirSemDuplicidade(r, dados, id);
            Lei depois = antes.comDados(dados, relogio.agora());
            r.leis().salvar(depois);
            registrarDiferencas(r, ator, antes, depois);
            return depois;
        });
    }

    /** Anexa ou troca o PDF da lei. O PDF anterior continua guardado (os PDFs nunca são apagados). */
    public Lei anexarPdf(Sessao sessao, String id, Path pdf) {
        Objects.requireNonNull(pdf);
        uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
            return obter(r, id);
        });
        PdfRecebido recebido = receber(pdf);
        try {
            return uow.executar(r -> {
                Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
                Lei antes = obter(r, id);
                registrarPdf(r, recebido, id);
                Lei depois = antes.comPdf(recebido.documento().hash(), recebido.nome(), relogio.agora());
                r.leis().salvar(depois);
                registrarDiferencas(r, ator, antes, depois);
                return depois;
            });
        } finally {
            recepcao.descartar(recebido.recebido());
        }
    }

    /** Tira o PDF da lei (o arquivo continua na guarda interna). */
    public Lei removerPdf(Sessao sessao, String id) {
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
            Lei antes = obter(r, id);
            if (antes.documento() == null) {
                throw new ErroDeDominio("a lei não tem PDF");
            }
            Lei depois = antes.comPdf(null, null, relogio.agora());
            r.leis().salvar(depois);
            registrarDiferencas(r, ator, antes, depois);
            return depois;
        });
    }

    /** Exclui uma lei cadastrada por engano. Os dados ficam na auditoria; o PDF, na guarda interna. */
    public void excluir(Sessao sessao, String id) {
        uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
            Lei lei = obter(r, id);
            r.leis().excluir(id);
            acesso.auditor().registrar(r, ator, AcaoAuditada.LEI_EXCLUIDA, ObjetoAuditado.LEI, id, descrever(lei),
                    null, null);
            return null;
        });
    }

    private record PdfRecebido(Recebido recebido, Documento documento, TextoDoPdf texto, String nome) {}

    /** Copia, analisa e guarda o PDF, e lê o texto; fora de transação (pode demorar). */
    private PdfRecebido receber(Path pdf) {
        Recebido recebido = recepcao.copiar(pdf);
        try {
            Documento d = recepcao.guardar(recebido);
            Path nome = pdf.getFileName();
            return new PdfRecebido(recebido, d, recepcao.lerTexto(d), nome == null ? "lei.pdf" : nome.toString());
        } catch (RuntimeException e) {
            recepcao.descartar(recebido);
            throw e;
        }
    }

    private static void registrarPdf(Repositorios r, PdfRecebido p, String propriaLei) {
        r.leis().porDocumento(p.documento().hash()).filter(l -> !l.id().equals(propriaLei)).ifPresent(l -> {
            throw new RegistroDuplicado("este PDF já é o texto da " + l.identificacao());
        });
        r.documentos().registrar(p.documento());
        RecepcaoDePdf.registrarTexto(r, p.texto());
    }

    private static void exigirSemDuplicidade(Repositorios r, DadosDaLei dados, String propria) {
        r.leis().porChave(dados.chave()).filter(l -> !l.id().equals(propria)).ifPresent(l -> {
            throw new RegistroDuplicado("a " + l.identificacao() + " (" + l.dados().jurisdicao()
                    + ") já está no acervo");
        });
    }

    private static Lei obter(Repositorios r, String id) {
        return r.leis().buscar(id).orElseThrow(() -> new RegistroInexistente("lei não encontrada no acervo"));
    }

    private void registrarDiferencas(Repositorios r, Usuario ator, Lei antes, Lei depois) {
        Map<String, String> a = descrever(antes);
        Map<String, String> d = descrever(depois);
        Map<String, String> de = new LinkedHashMap<>();
        Map<String, String> para = new LinkedHashMap<>();
        Set<String> chaves = new java.util.LinkedHashSet<>(a.keySet());
        chaves.addAll(d.keySet());
        for (String k : chaves) {
            if (!Objects.equals(a.get(k), d.get(k))) {
                de.put(k, a.getOrDefault(k, "—"));
                para.put(k, d.getOrDefault(k, "—"));
            }
        }
        acesso.auditor().registrar(r, ator, AcaoAuditada.LEI_ALTERADA, ObjetoAuditado.LEI, depois.id(), de, para,
                null);
    }

    /** Campos para a auditoria e para a tela. */
    public static Map<String, String> descrever(Lei l) {
        DadosDaLei d = l.dados();
        Map<String, String> m = new LinkedHashMap<>();
        m.put("lei", d.identificacao());
        m.put("jurisdição", d.jurisdicao());
        m.put("ementa", d.ementa());
        if (d.publicacao() != null) {
            m.put("publicação", d.publicacao().format(DATA));
        }
        m.put("situação", d.situacao().descricao());
        if (d.notaDaSituacao() != null) {
            m.put("observação da situação", d.notaDaSituacao());
        }
        if (d.link() != null) {
            m.put("link", d.link());
        }
        if (l.documento() != null) {
            m.put("PDF", l.nomeArquivo() + " (SHA-256 " + l.documento() + ")");
        }
        m.put("fonte", l.fonte());
        return m;
    }

    // ------------------------------------------------------------------ planilha

    /** O que acontecerá com cada linha da planilha. */
    public enum Destino {
        NOVA("será cadastrada"),
        JA_CADASTRADA("já está no acervo, igual; ignorada"),
        DIVERGENTE("já está no acervo com outros dados; ignorada (confira e altere à mão, se for o caso)"),
        REPETIDA("repete uma linha anterior da planilha; ignorada"),
        ERRO("com erro; ignorada");

        private final String descricao;

        Destino(String descricao) {
            this.descricao = descricao;
        }

        public String descricao() {
            return descricao;
        }
    }

    /**
     * @param diferencas para {@link Destino#DIVERGENTE}: campo → "no acervo" → "na planilha"
     */
    public record LinhaDaPrevia(int linha, DadosDaLei dados, Destino destino, String detalhe,
            Map<String, String[]> diferencas) {
        public LinhaDaPrevia {
            diferencas = diferencas == null ? Map.of() : Map.copyOf(diferencas);
        }
    }

    /** Prévia da importação: nada foi gravado ainda. */
    public record Previa(String arquivo, List<LinhaDaPrevia> linhas, List<String> colunasIgnoradas) {
        public Previa {
            linhas = List.copyOf(linhas);
            colunasIgnoradas = List.copyOf(colunasIgnoradas);
        }

        public long quantas(Destino d) {
            return linhas.stream().filter(l -> l.destino() == d).count();
        }
    }

    /** Lê a planilha (CSV ou XLSX) e mostra o que seria feito, sem gravar. */
    public Previa prever(Sessao sessao, Path arquivo) {
        String jurisdicao = uow.ler(r -> {
            acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
            return jurisdicaoPadrao(r).orElse(null);
        });
        PlanilhaDeLeis.Leitura leitura = PlanilhaDeLeis.interpretar(planilhas.ler(arquivo), jurisdicao);
        Path nome = arquivo.getFileName();
        String nomeDoArquivo = nome == null ? arquivo.toString() : nome.toString();
        return uow.ler(r -> {
            List<LinhaDaPrevia> linhas = new ArrayList<>();
            Set<String> vistas = new HashSet<>();
            for (PlanilhaDeLeis.Linha l : leitura.linhas()) {
                linhas.add(destino(r, l, vistas));
            }
            return new Previa(nomeDoArquivo, linhas, leitura.ignoradas());
        });
    }

    private static LinhaDaPrevia destino(Repositorios r, PlanilhaDeLeis.Linha l, Set<String> vistas) {
        if (l.dados() == null) {
            return new LinhaDaPrevia(l.linha(), null, Destino.ERRO, l.erro(), null);
        }
        DadosDaLei d = l.dados();
        if (!vistas.add(d.chave())) {
            return new LinhaDaPrevia(l.linha(), d, Destino.REPETIDA, d.identificacao(), null);
        }
        Optional<Lei> existente = r.leis().porChave(d.chave());
        if (existente.isEmpty()) {
            return new LinhaDaPrevia(l.linha(), d, Destino.NOVA, d.identificacao(), null);
        }
        Map<String, String[]> dif = diferencas(existente.get().dados(), d);
        return dif.isEmpty() ? new LinhaDaPrevia(l.linha(), d, Destino.JA_CADASTRADA, d.identificacao(), null)
                : new LinhaDaPrevia(l.linha(), d, Destino.DIVERGENTE, d.identificacao(), dif);
    }

    private static Map<String, String[]> diferencas(DadosDaLei acervo, DadosDaLei planilha) {
        Map<String, String[]> m = new LinkedHashMap<>();
        comparar(m, "ementa", acervo.ementa(), planilha.ementa());
        comparar(m, "publicação", acervo.publicacao() == null ? null : acervo.publicacao().format(DATA),
                planilha.publicacao() == null ? null : planilha.publicacao().format(DATA));
        comparar(m, "situação", acervo.situacao().descricao(), planilha.situacao().descricao());
        comparar(m, "observação da situação", acervo.notaDaSituacao(), planilha.notaDaSituacao());
        comparar(m, "link", acervo.link(), planilha.link());
        return m;
    }

    private static void comparar(Map<String, String[]> m, String campo, String a, String b) {
        if (!Objects.equals(a, b)) {
            m.put(campo, new String[] {a == null ? "—" : a, b == null ? "—" : b});
        }
    }

    /**
     * Grava as linhas novas da prévia, numa única transação. Uma lei cadastrada por outra pessoa
     * depois da prévia é ignorada. Devolve quantas foram cadastradas.
     */
    public int importar(Sessao sessao, Previa previa) {
        List<DadosDaLei> novas = previa.linhas().stream().filter(l -> l.destino() == Destino.NOVA)
                .map(LinhaDaPrevia::dados).toList();
        if (novas.isEmpty()) {
            throw new ErroDeDominio("a planilha não tem leis novas para cadastrar");
        }
        return uow.executar(r -> {
            Usuario ator = acesso.exigir(r, sessao, Permissao.GERIR_ACERVO);
            String fonte = "planilha " + previa.arquivo();
            if (fonte.length() > Lei.MAX_FONTE) {
                fonte = fonte.substring(0, Lei.MAX_FONTE);
            }
            int gravadas = 0;
            for (DadosDaLei d : novas) {
                if (r.leis().porChave(d.chave()).isPresent()) {
                    continue;
                }
                r.leis().salvar(Lei.nova(d, null, null, fonte, ator.id(), relogio.agora()));
                gravadas++;
            }
            Map<String, String> resumo = new LinkedHashMap<>();
            resumo.put("arquivo", previa.arquivo());
            resumo.put("leis cadastradas", String.valueOf(gravadas));
            for (Destino d : List.of(Destino.JA_CADASTRADA, Destino.DIVERGENTE, Destino.REPETIDA, Destino.ERRO)) {
                long n = previa.quantas(d);
                if (n > 0) {
                    resumo.put("linhas ignoradas: " + d.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' '),
                            String.valueOf(n));
                }
            }
            acesso.auditor().registrar(r, ator, AcaoAuditada.LEIS_IMPORTADAS, ObjetoAuditado.LEI, null, null, resumo,
                    null);
            return gravadas;
        });
    }
}

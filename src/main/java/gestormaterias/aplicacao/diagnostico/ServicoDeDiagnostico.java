package gestormaterias.aplicacao.diagnostico;

import gestormaterias.aplicacao.backup.ServicoDeBackup;
import gestormaterias.aplicacao.externa.ServicoDeCopiaExterna;
import gestormaterias.aplicacao.identidade.ControleDeAcesso;
import gestormaterias.aplicacao.identidade.ServicoDeIdentidade;
import gestormaterias.aplicacao.identidade.Sessao;
import gestormaterias.aplicacao.instituicao.ServicoDeInstituicao;
import gestormaterias.aplicacao.materias.ServicoDeMaterias;
import gestormaterias.aplicacao.numeracao.ConferenciaDoRelogio;
import gestormaterias.aplicacao.pesquisa.ServicoDePesquisa;
import gestormaterias.aplicacao.portas.InspecaoTecnica;
import gestormaterias.aplicacao.portas.Relogio;
import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import gestormaterias.dominio.CalendarioInstitucional;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.auditoria.AcaoAuditada;
import gestormaterias.dominio.auditoria.ObjetoAuditado;
import gestormaterias.dominio.documentos.Documento;
import gestormaterias.dominio.identidade.AcessoNegado;
import gestormaterias.dominio.identidade.Papel;
import gestormaterias.dominio.identidade.Usuario;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

/**
 * Diagnóstico técnico do suporte (§7 RF091, §12): confere o computador, o banco, os índices de
 * pesquisa, a guarda dos PDFs, o relógio, os backups, as cópias externas, os textos para a
 * pesquisa e as contas. Só lê e aponta; nada é corrigido automaticamente.
 *
 * <p>REFERÊNCIA: exclusivo do suporte (§7: "diagnóstico, reparação, migração e parâmetros
 * técnicos exclusivos do suporte"). O relatório não traz nomes, logins, ementas nem textos de
 * documentos: só contagens, situações e impressões digitais (SHA-256), para poder ser enviado ao
 * suporte. A execução fica na auditoria, com o resumo.
 */
public final class ServicoDeDiagnostico {
    private final gestormaterias.aplicacao.portas.RegistroTecnico registro;
    /** Abaixo disso de espaço livre, aviso; abaixo de {@link #DISCO_CRITICO}, problema (REFERÊNCIA). */
    public static final long DISCO_BAIXO = 1024L * 1024 * 1024;
    public static final long DISCO_CRITICO = 200L * 1024 * 1024;
    private static final int MAXIMO_DE_HASHES = 10;
    private static final DateTimeFormatter EXIBICAO = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");
    private static final DateTimeFormatter NOME = DateTimeFormatter.ofPattern("uuuu-MM-dd HHmmss");

    /** Gravidade de cada item, da mais leve à mais grave. */
    public enum Gravidade {
        OK("ok"),
        INFORMACAO("informação"),
        AVISO("aviso"),
        PROBLEMA("PROBLEMA");

        private final String descricao;

        Gravidade(String descricao) {
            this.descricao = descricao;
        }

        public String descricao() {
            return descricao;
        }
    }

    public record Item(String area, Gravidade gravidade, String titulo, String detalhe) {}

    public record Diagnostico(Instant feitoEm, boolean completo, List<Item> itens) {
        public Diagnostico {
            itens = List.copyOf(itens);
        }

        public long quantos(Gravidade g) {
            return itens.stream().filter(i -> i.gravidade() == g).count();
        }

        /** "2 problemas, 3 avisos" ou "nenhum problema ou aviso". */
        public String resumo() {
            long p = quantos(Gravidade.PROBLEMA);
            long a = quantos(Gravidade.AVISO);
            if (p == 0 && a == 0) {
                return "nenhum problema ou aviso";
            }
            List<String> partes = new ArrayList<>();
            if (p > 0) {
                partes.add(p + (p == 1 ? " problema" : " problemas"));
            }
            if (a > 0) {
                partes.add(a + (a == 1 ? " aviso" : " avisos"));
            }
            return String.join(", ", partes);
        }
    }

    private final UnidadeDeTrabalho uow;
    private final Relogio relogio;
    private final CalendarioInstitucional calendario;
    private final ControleDeAcesso acesso;
    private final InspecaoTecnica inspecao;
    private final ServicoDeIdentidade identidade;
    private final ServicoDeInstituicao instituicao;
    private final ServicoDeMaterias materias;
    private final ServicoDeBackup backup;
    private final ServicoDeCopiaExterna copiaExterna;
    private final ServicoDePesquisa pesquisa;

    public ServicoDeDiagnostico(UnidadeDeTrabalho uow, Relogio relogio, CalendarioInstitucional calendario,
            ControleDeAcesso acesso, InspecaoTecnica inspecao, ServicoDeIdentidade identidade,
            ServicoDeInstituicao instituicao, ServicoDeMaterias materias, ServicoDeBackup backup,
            ServicoDeCopiaExterna copiaExterna, ServicoDePesquisa pesquisa, gestormaterias.aplicacao.portas.RegistroTecnico registro) {
        this.registro = Objects.requireNonNull(registro);
        this.uow = Objects.requireNonNull(uow);
        this.relogio = Objects.requireNonNull(relogio);
        this.calendario = Objects.requireNonNull(calendario);
        this.acesso = Objects.requireNonNull(acesso);
        this.inspecao = Objects.requireNonNull(inspecao);
        this.identidade = Objects.requireNonNull(identidade);
        this.instituicao = Objects.requireNonNull(instituicao);
        this.materias = Objects.requireNonNull(materias);
        this.backup = Objects.requireNonNull(backup);
        this.copiaExterna = Objects.requireNonNull(copiaExterna);
        this.pesquisa = Objects.requireNonNull(pesquisa);
    }

    private Usuario exigirSuporte(Sessao sessao) {
        return uow.ler(r -> {
            Usuario u = acesso.operante(r, sessao);
            if (u.papel() != Papel.SUPORTE) {
                throw new AcessoNegado("o diagnóstico técnico é exclusivo do suporte");
            }
            return u;
        });
    }

    /**
     * Faz o diagnóstico.
     *
     * @param completo também confere a estrutura inteira do banco e o SHA-256 de cada PDF (lento:
     *     lê todos os arquivos); o rápido confere existência e tamanho
     * @param progresso recebe quantos PDFs já foram conferidos (pode ser nulo)
     */
    public Diagnostico executar(Sessao sessao, boolean completo, IntConsumer progresso) {
        Usuario ator = exigirSuporte(sessao);
        Instant agora = relogio.agora();
        long inicio = System.nanoTime();
        List<Item> itens = new ArrayList<>();
        conferir(itens, "Computador", () -> computador(itens));
        conferir(itens, "Banco de dados", () -> bancoDeDados(itens, completo));
        conferir(itens, "PDFs guardados", () -> guarda(itens, completo, progresso));
        conferir(itens, "Relógio e exercício", () -> relogio(itens, sessao, agora));
        conferir(itens, "Câmara", () -> camara(itens, sessao));
        conferir(itens, "Contas", () -> contas(itens, sessao, agora));
        conferir(itens, "Backup", () -> backup(itens, sessao));
        conferir(itens, "Pasta externa", () -> pastaExterna(itens, sessao));
        conferir(itens, "Texto dos PDFs", () -> textos(itens, sessao));
        conferir(itens, "Logs técnicos", () -> logs(itens, agora));
        Diagnostico d = new Diagnostico(agora, completo, itens);
        uow.executar(r -> {
            Map<String, String> depois = new LinkedHashMap<>();
            depois.put("modo", completo ? "completo" : "rápido");
            depois.put("resultado", d.resumo());
            acesso.auditor().registrar(r, ator, AcaoAuditada.DIAGNOSTICO_EXECUTADO, ObjetoAuditado.SISTEMA,
                    "diagnostico", null, depois, null);
            return null;
        });
        registro.info("diagnostico.executado", gestormaterias.aplicacao.portas.RegistroTecnico.dados("modo", completo ? "completo" : "rapido",
                "problemas", d.quantos(Gravidade.PROBLEMA), "avisos", d.quantos(Gravidade.AVISO),
                "ms", (System.nanoTime() - inicio) / 1_000_000));
        return d;
    }

    /** Uma área que falhe por inteiro vira aviso, sem impedir as outras. */
    private static void conferir(List<Item> itens, String area, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            itens.add(new Item(area, Gravidade.AVISO, "não foi possível conferir", e.getMessage()));
        }
    }

    private static Item item(String area, Gravidade g, String titulo, String detalhe) {
        return new Item(area, g, titulo, detalhe);
    }

    private void computador(List<Item> itens) {
        String a = "Computador";
        InspecaoTecnica.Ambiente amb = inspecao.ambiente();
        itens.add(item(a, Gravidade.INFORMACAO, "aplicativo", "versão " + amb.versaoDoAplicativo() + "; Java "
                + amb.java() + "; " + amb.sistemaOperacional()));
        itens.add(item(a, Gravidade.INFORMACAO, "pasta de dados", amb.pastaDeDados().toString()));
        if (amb.livreEmDisco() < 0) {
            itens.add(item(a, Gravidade.AVISO, "espaço livre em disco", "não foi possível saber"));
        } else {
            Gravidade g = amb.livreEmDisco() < DISCO_CRITICO ? Gravidade.PROBLEMA
                    : amb.livreEmDisco() < DISCO_BAIXO ? Gravidade.AVISO : Gravidade.OK;
            itens.add(item(a, g, "espaço livre em disco", ServicoDeBackup.tamanho(amb.livreEmDisco()) + " de "
                    + ServicoDeBackup.tamanho(amb.totalEmDisco())
                    + (g == Gravidade.OK ? "" : "; libere espaço: protocolos e backups precisam de disco")));
        }
    }

    private void bancoDeDados(List<Item> itens, boolean completo) {
        String a = "Banco de dados";
        InspecaoTecnica.Ambiente amb = inspecao.ambiente();
        itens.add(item(a, Gravidade.INFORMACAO, "versão e tamanho", "esquema " + amb.versaoDoEsquema() + "; SQLite "
                + amb.versaoDoSqlite() + "; banco " + ServicoDeBackup.tamanho(amb.tamanhoDoBanco()) + " + diário "
                + ServicoDeBackup.tamanho(Math.max(0, amb.tamanhoDoWal()))));
        List<String> estrutura = inspecao.integridadeDoBanco(completo);
        itens.add(estrutura.isEmpty()
                ? item(a, Gravidade.OK, "estrutura", completo ? "conferência completa sem erro"
                        : "conferência rápida sem erro (a completa lê o banco inteiro)")
                : item(a, Gravidade.PROBLEMA, "estrutura", "o banco tem erro de estrutura: "
                        + String.join("; ", estrutura) + ". Não altere nada; restaure o último backup íntegro."));
        List<String> fk = inspecao.chavesEstrangeiras();
        itens.add(fk.isEmpty() ? item(a, Gravidade.OK, "referências entre registros", "sem referência quebrada")
                : item(a, Gravidade.PROBLEMA, "referências entre registros", String.join("; ", fk)));
        List<String> indices = inspecao.indicesDePesquisa();
        itens.add(indices.isEmpty() ? item(a, Gravidade.OK, "índices de pesquisa", "íntegros")
                : item(a, Gravidade.PROBLEMA, "índices de pesquisa", String.join("; ", indices)
                        + ". O protocolo não depende deles; a pesquisa pode falhar ou omitir resultados."));
        InspecaoTecnica.Contagens c = inspecao.contagens();
        itens.add(item(a, Gravidade.INFORMACAO, "registros", c.materias() + " matérias protocoladas, " + c.canceladas()
                + " canceladas, " + c.rascunhosAbertos() + " rascunhos abertos, " + c.leis() + " leis no acervo, "
                + c.documentos() + " PDFs registrados, " + c.usuariosAtivos() + " usuários ativos, "
                + c.eventosDeAuditoria() + " registros de auditoria"));
        itens.add(c.reservasPendentes() == 0 ? item(a, Gravidade.OK, "reservas de número", "nenhuma pendente")
                : item(a, Gravidade.AVISO, "reservas de número", c.reservasPendentes()
                        + " reserva(s) pendente(s): um protocolo pode estar em andamento agora; se não estiver,"
                        + " elas são descartadas na próxima abertura do aplicativo"));
    }

    private void guarda(List<Item> itens, boolean completo, IntConsumer progresso) {
        String a = "PDFs guardados";
        InspecaoTecnica.Guarda g = inspecao.conferirGuarda(completo, progresso);
        itens.add(item(a, Gravidade.INFORMACAO, "guarda interna", g.registrados() + " PDFs registrados, "
                + ServicoDeBackup.tamanho(g.bytes())));
        if (g.ausentes().isEmpty() && g.alterados().isEmpty()) {
            itens.add(item(a, Gravidade.OK, completo ? "conteúdo (SHA-256)" : "existência e tamanho",
                    completo ? "todos os PDFs conferem com a impressão digital"
                            : "todos os PDFs existem com o tamanho registrado (o completo recalcula o SHA-256)"));
        }
        if (!g.ausentes().isEmpty()) {
            itens.add(item(a, Gravidade.PROBLEMA, "PDFs ausentes", g.ausentes().size()
                    + " PDF(s) registrado(s) sem o arquivo: " + hashes(g.ausentes())
                    + ". Recupere-os de um backup (menu de backup)."));
        }
        if (!g.alterados().isEmpty()) {
            itens.add(item(a, Gravidade.PROBLEMA, "PDFs alterados fora do sistema", g.alterados().size()
                    + " PDF(s) com conteúdo diferente do registrado: " + hashes(g.alterados())
                    + ". Recupere-os de um backup (menu de backup)."));
        }
        if (g.semRegistro() > 0) {
            itens.add(item(a, Gravidade.INFORMACAO, "PDFs sem registro", g.semRegistro()
                    + " arquivo(s) na guarda sem registro no banco (sobras de operações interrompidas;"
                    + " mantidos de propósito, decisão de 2026-12-20)"));
        }
        if (g.temporarios() > 0) {
            itens.add(item(a, Gravidade.INFORMACAO, "temporários", g.temporarios()
                    + " cópia(s) temporária(s) de importação interrompida; apagadas na próxima abertura"));
        }
    }

    private static String hashes(List<String> h) {
        String lista = h.stream().limit(MAXIMO_DE_HASHES).map(Documento::abreviar).collect(Collectors.joining(", "));
        return h.size() > MAXIMO_DE_HASHES ? lista + " e mais " + (h.size() - MAXIMO_DE_HASHES) : lista;
    }

    private void relogio(List<Item> itens, Sessao sessao, Instant agora) {
        String a = "Relógio e exercício";
        itens.add(item(a, Gravidade.INFORMACAO, "data e hora", EXIBICAO.format(calendario.local(agora))
                + " no fuso da Câmara (" + calendario.fuso().getId() + ")"));
        Optional<String> atrasado = uow.ler(r -> {
            try {
                ConferenciaDoRelogio.exigirRelogioCoerente(r, agora, calendario);
                return Optional.<String>empty();
            } catch (ErroDeDominio e) {
                return Optional.of(e.getMessage());
            }
        });
        itens.add(atrasado.map(m -> item(a, Gravidade.PROBLEMA, "relógio do computador", m))
                .orElse(item(a, Gravidade.OK, "relógio do computador", "não está antes do último registro")));
        if (materias.precisaConfirmarExercicio(sessao)) {
            itens.add(item(a, Gravidade.INFORMACAO, "exercício " + calendario.exercicioDe(agora),
                    "a data será confirmada no primeiro protocolo do ano"));
        }
    }

    private void camara(List<Item> itens, Sessao sessao) {
        itens.add(instituicao.vigente(sessao).isPresent() ? item("Câmara", Gravidade.OK, "dados da Câmara", "preenchidos")
                : item("Câmara", Gravidade.AVISO, "dados da Câmara", "não preenchidos: o protocolo exige o nome"));
    }

    private void contas(List<Item> itens, Sessao sessao, Instant agora) {
        String a = "Contas";
        List<Usuario> usuarios = identidade.listar(sessao);
        long bloqueadas = usuarios.stream().filter(u -> u.ativo() && u.bloqueado(agora)).count();
        itens.add(bloqueadas == 0 ? item(a, Gravidade.OK, "contas bloqueadas", "nenhuma")
                : item(a, Gravidade.AVISO, "contas bloqueadas", bloqueadas
                        + " conta(s) bloqueada(s) por senhas erradas agora (veja no menu de usuários)"));
        boolean semAdministrador = usuarios.stream().noneMatch(u -> u.ativo() && u.papel() == Papel.ADMINISTRADOR);
        if (semAdministrador) {
            itens.add(item(a, Gravidade.AVISO, "administrador", "nenhum administrador ativo"));
        }
        List<String> ausentes = identidade.codigosDeRecuperacaoAusentes(sessao).stream()
                .map(t -> t == gestormaterias.dominio.identidade.CodigoDeRecuperacao.Tipo.SUPORTE ? "suporte" : "Câmara")
                .toList();
        itens.add(ausentes.isEmpty() ? item(a, Gravidade.OK, "códigos de recuperação", "suporte e Câmara vigentes")
                : item(a, Gravidade.AVISO, "códigos de recuperação", "sem código vigente: "
                        + String.join(" e ", ausentes) + " (menu de usuários, opção k)"));
    }

    private void backup(List<Item> itens, Sessao sessao) {
        String a = "Backup";
        ServicoDeBackup.Situacao s = backup.situacao(sessao);
        itens.add(item(a, Gravidade.INFORMACAO, "último backup concluído", s.ultimoConcluido()
                .map(b -> EXIBICAO.format(calendario.local(b.concluidoEm())) + " (" + b.tipo().descricao() + ", "
                        + ServicoDeBackup.tamanho(b.tamanho()) + ")")
                .orElse("nenhum")));
        if (s.alertas().isEmpty()) {
            itens.add(item(a, Gravidade.OK, "situação", "sem alerta"));
        }
        for (String alerta : s.alertas()) {
            itens.add(item(a, Gravidade.AVISO, "alerta", alerta));
        }
    }

    private void pastaExterna(List<Item> itens, Sessao sessao) {
        String a = "Pasta externa";
        if (copiaExterna.pasta(sessao).isEmpty()) {
            itens.add(item(a, Gravidade.INFORMACAO, "pasta externa", "não configurada"));
            return;
        }
        int problemas = copiaExterna.comProblema(sessao).size();
        itens.add(problemas == 0 ? item(a, Gravidade.OK, "cópias", "em dia")
                : item(a, Gravidade.AVISO, "cópias", problemas
                        + " matéria(s) com cópia pendente ou em conflito (menu 11, verificar)"));
    }

    /** REFERÊNCIA: erros dos últimos 7 dias nos logs técnicos. */
    static final int DIAS_DOS_LOGS = 7;

    private void logs(List<Item> itens, Instant agora) {
        String a = "Logs técnicos";
        Optional<gestormaterias.aplicacao.portas.RegistroTecnico.Resumo> resumo = registro.resumo(agora.minus(java.time.Duration.ofDays(DIAS_DOS_LOGS)));
        if (resumo.isEmpty()) {
            itens.add(item(a, Gravidade.INFORMACAO, "logs técnicos", "não são gravados nesta instalação"));
            return;
        }
        gestormaterias.aplicacao.portas.RegistroTecnico.Resumo r = resumo.get();
        itens.add(item(a, Gravidade.INFORMACAO, "pasta", r.pasta().toString()));
        if (r.erros() == 0) {
            itens.add(item(a, Gravidade.OK, "erros", "nenhum nos últimos " + DIAS_DOS_LOGS + " dias"
                    + (r.avisos() == 0 ? "" : "; " + r.avisos() + " aviso(s)")));
        } else {
            itens.add(item(a, Gravidade.AVISO, "erros", r.erros() + " erro(s) e " + r.avisos()
                    + " aviso(s) nos últimos " + DIAS_DOS_LOGS + " dias"
                    + r.ultimoErro().map(l -> "; o último: " + l).orElse("")));
        }
        r.ultimoErro().filter(l -> r.erros() == 0).ifPresent(l ->
                itens.add(item(a, Gravidade.AVISO, "leitura", l)));
    }

    private void textos(List<Item> itens, Sessao sessao) {
        String a = "Texto dos PDFs";
        ServicoDePesquisa.SituacaoDosTextos t = pesquisa.situacaoDosTextos(sessao);
        if (t.pendentes() > 0) {
            itens.add(item(a, Gravidade.INFORMACAO, "leitura pendente", t.pendentes()
                    + " PDF(s) ainda sem o texto lido para a pesquisa (menu 13, T)"));
        }
        if (t.aguardandoOcr() > 0) {
            itens.add(item(a, Gravidade.INFORMACAO, "OCR pendente", t.aguardandoOcr()
                    + " PDF(s) digitalizado(s) aguardando o OCR (menu 13, T)"));
        }
        itens.add(t.ocrIndisponivel().map(m -> item(a, Gravidade.AVISO, "OCR", "indisponível: " + m))
                .orElse(item(a, Gravidade.OK, "OCR", "disponível")));
    }

    // ------------------------------------------------------------------ relatório

    /** O diagnóstico em texto, para ler ou enviar ao suporte. */
    public String texto(Diagnostico d) {
        StringBuilder b = new StringBuilder();
        b.append("DIAGNÓSTICO TÉCNICO - Gestor de Matérias\n");
        b.append("Feito em ").append(EXIBICAO.format(calendario.local(d.feitoEm()))).append(" (")
                .append(d.completo() ? "completo" : "rápido").append("): ").append(d.resumo()).append("\n");
        b.append("Sem nomes, logins, ementas ou textos de documentos: só contagens e situações.\n");
        String area = null;
        for (Item i : d.itens()) {
            if (!i.area().equals(area)) {
                area = i.area();
                b.append('\n').append(area).append('\n');
            }
            b.append(String.format("  [%-10s] %s: %s%n", i.gravidade().descricao(), i.titulo(), i.detalhe()));
        }
        return b.toString();
    }

    /** Grava o relatório em texto na pasta de diagnósticos (só o suporte). */
    public Path gravar(Sessao sessao, Diagnostico d) {
        exigirSuporte(sessao);
        return inspecao.gravarRelatorio("diagnostico " + NOME.format(calendario.local(d.feitoEm())), texto(d));
    }
}

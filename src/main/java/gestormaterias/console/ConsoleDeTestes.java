package gestormaterias.console;

import gestormaterias.Sistema;
import gestormaterias.aplicacao.materias.Correcao;
import gestormaterias.dominio.ErroDeDominio;
import gestormaterias.dominio.cadastros.Autor;
import gestormaterias.dominio.cadastros.NaturezaAutor;
import gestormaterias.dominio.cadastros.TipoDeMateria;
import gestormaterias.dominio.materias.AutorDaVersao;
import gestormaterias.dominio.materias.CampoCorrigivel;
import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.numeracao.Atribuicao;
import gestormaterias.dominio.numeracao.Escopo;
import gestormaterias.dominio.numeracao.FormatoNumero;
import gestormaterias.dominio.numeracao.Sequencia;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Console de testes: menu em texto para experimentar o que já foi implementado.
 *
 * <p><b>Não é a interface definitiva</b> (documento mestre, §11: a interface depende de
 * autorização). Serve para o usuário testar, de tempos em tempos, as regras já construídas, com
 * um banco separado do que um dia será o de produção.
 */
public final class ConsoleDeTestes {
    private static final DateTimeFormatter DATA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATA_HORA_SEGUNDOS = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss");

    private final Sistema sistema;
    private final Terminal t;

    private ConsoleDeTestes(Sistema sistema, Terminal terminal) {
        this.sistema = sistema;
        this.t = terminal;
    }

    public static void main(String[] args) {
        Terminal terminal = new Terminal();
        Path pasta = Path.of(args.length > 0 ? args[0] : "dados-de-teste").toAbsolutePath().normalize();
        Sistema sistema;
        try {
            sistema = Sistema.abrir(pasta);
        } catch (ErroDeDominio e) {
            terminal.linha("Não foi possível abrir: " + e.getMessage());
            System.exit(1);
            return;
        }
        try (sistema) {
            terminal.linha("==============================================================");
            terminal.linha(" CONSOLE DE TESTES - Gestor de Matérias");
            terminal.linha(" Ferramenta provisória para testes. NÃO é a interface definitiva.");
            terminal.linha("==============================================================");
            terminal.linha("Dados de teste em: " + pasta);
            terminal.linha("Fuso institucional: " + sistema.calendario().fuso());
            if (sistema.reservasDescartadasNaAbertura() > 0) {
                terminal.linha("Recuperação: " + sistema.reservasDescartadasNaAbertura()
                        + " reserva(s) pendente(s) de uma falha anterior foram descartadas.");
            }
            new ConsoleDeTestes(sistema, terminal).executar();
        } catch (Terminal.FimDaEntrada e) {
            terminal.linha();
        }
        terminal.linha("Até logo.");
    }

    // ------------------------------------------------------------------ menu principal

    private void executar() {
        while (true) {
            t.linha();
            t.linha("--- MENU PRINCIPAL --- (exercício atual: " + sistema.materias().exercicioAtual() + ")");
            t.linha(" 1  Tipos de matéria");
            t.linha(" 2  Autores");
            t.linha(" 3  Protocolar matéria");
            t.linha(" 4  Listar matérias");
            t.linha(" 5  Ver matéria e histórico de versões");
            t.linha(" 6  Corrigir matéria");
            t.linha(" 7  Cancelar matéria");
            t.linha(" 8  Situação da numeração");
            t.linha(" 0  Sair");
            String op = t.perguntar("Opção: ");
            if (op.equals("0")) {
                return;
            }
            tentar(() -> {
                switch (op) {
                    case "1" -> menuTipos();
                    case "2" -> menuAutores();
                    case "3" -> protocolar();
                    case "4" -> listarMaterias();
                    case "5" -> verMateria();
                    case "6" -> corrigir();
                    case "7" -> cancelar();
                    case "8" -> numeracao();
                    default -> t.linha("Opção inválida.");
                }
            });
        }
    }

    /** Executa uma ação mostrando erros de regra como mensagem, sem encerrar o console. */
    private void tentar(Runnable acao) {
        try {
            acao.run();
        } catch (Terminal.FimDaEntrada e) {
            throw e;
        } catch (Desistencia e) {
            t.linha("Operação cancelada; nada foi alterado.");
        } catch (ErroDeDominio e) {
            t.linha(">> Não foi possível: " + e.getMessage());
        } catch (RuntimeException e) {
            t.linha(">> ERRO INESPERADO (anote e me envie): " + e);
            for (Throwable c = e.getCause(); c != null; c = c.getCause()) {
                t.linha("   causa: " + c);
            }
        }
    }

    /** O usuário digitou "-" para desistir da operação em andamento. */
    private static final class Desistencia extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    // ------------------------------------------------------------------ tipos

    private void menuTipos() {
        while (true) {
            t.linha();
            t.linha("--- TIPOS DE MATÉRIA ---");
            List<TipoDeMateria> tipos = sistema.tipos().listar(true);
            mostrarTipos(tipos);
            t.linha(" c  cadastrar   a  alterar   d  ativar/desativar   0  voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.isEmpty()) {
                return;
            }
            tentar(() -> {
                switch (op) {
                    case "c" -> {
                        t.linha("(digite - em qualquer pergunta para desistir)");
                        String nome = ler("Nome: ");
                        String sigla = ler("Sigla (ex.: PL; vazio = sem sigla): ");
                        String descricao = ler("Descrição (opcional): ");
                        TipoDeMateria novo = sistema.tipos().cadastrar(nome, sigla, descricao);
                        t.linha("Cadastrado: " + descreverTipo(novo));
                    }
                    case "a" -> {
                        TipoDeMateria tipo = escolher(tipos, "Número do tipo: ");
                        t.linha("(Enter mantém o valor atual)");
                        String nome = lerOuManter("Nome [" + tipo.nome() + "]: ", tipo.nome());
                        String sigla = lerOuManter("Sigla [" + tipo.sigla().orElse("") + "]: ",
                                tipo.sigla().orElse(""));
                        String desc = lerOuManter("Descrição [" + tipo.descricao().orElse("") + "]: ",
                                tipo.descricao().orElse(""));
                        t.linha("Alterado: " + descreverTipo(sistema.tipos().alterar(tipo.id(), nome, sigla, desc)));
                    }
                    case "d" -> {
                        TipoDeMateria tipo = escolher(tipos, "Número do tipo: ");
                        TipoDeMateria r = sistema.tipos().ativar(tipo.id(), !tipo.ativo());
                        t.linha((r.ativo() ? "Ativado: " : "Desativado: ") + r.nome());
                    }
                    default -> t.linha("Opção inválida.");
                }
            });
        }
    }

    private void mostrarTipos(List<TipoDeMateria> tipos) {
        if (tipos.isEmpty()) {
            t.linha("  (nenhum tipo cadastrado)");
        }
        for (int i = 0; i < tipos.size(); i++) {
            t.linha(String.format("  %2d) %s", i + 1, descreverTipo(tipos.get(i))));
        }
    }

    private static String descreverTipo(TipoDeMateria tipo) {
        return tipo.nome() + tipo.sigla().map(s -> " [" + s + "]").orElse("")
                + (tipo.ativo() ? "" : "  (INATIVO)")
                + tipo.descricao().map(d -> " - " + d).orElse("");
    }

    // ------------------------------------------------------------------ autores

    private void menuAutores() {
        int exercicio = sistema.materias().exercicioAtual();
        while (true) {
            t.linha();
            t.linha("--- AUTORES DO EXERCÍCIO " + exercicio + " ---");
            List<Autor> autores = sistema.autores().listar(exercicio, true);
            mostrarAutores(autores);
            t.linha(" c  cadastrar   a  alterar   d  ativar/desativar   p  copiar de outro exercício");
            t.linha(" e  trocar o exercício exibido   0  voltar");
            String op = t.perguntar("Opção: ").toLowerCase();
            if (op.equals("0") || op.isEmpty()) {
                return;
            }
            if (op.equals("e")) {
                Integer novo = lerInteiroOpcional("Exercício (ano): ");
                if (novo != null) {
                    exercicio = novo;
                }
                continue;
            }
            int ex = exercicio;
            tentar(() -> {
                switch (op) {
                    case "c" -> {
                        t.linha("(digite - em qualquer pergunta para desistir)");
                        String nome = ler("Nome: ");
                        NaturezaAutor natureza = lerNatureza(null);
                        Autor a = sistema.autores().cadastrar(ex, nome, natureza);
                        t.linha("Cadastrado: " + descreverAutor(a));
                    }
                    case "a" -> {
                        Autor autor = escolher(autores, "Número do autor: ");
                        t.linha("(Enter mantém o valor atual)");
                        String nome = lerOuManter("Nome [" + autor.nome() + "]: ", autor.nome());
                        NaturezaAutor natureza = lerNatureza(autor.natureza());
                        t.linha("Alterado: " + descreverAutor(sistema.autores().alterar(autor.id(), nome, natureza)));
                    }
                    case "d" -> {
                        Autor autor = escolher(autores, "Número do autor: ");
                        Autor r = sistema.autores().ativar(autor.id(), !autor.ativo());
                        t.linha((r.ativo() ? "Ativado: " : "Desativado: ") + r.nome());
                    }
                    case "p" -> copiarAutores(ex);
                    default -> t.linha("Opção inválida.");
                }
            });
        }
    }

    private void copiarAutores(int destino) {
        Integer origem = lerInteiroOpcional("Copiar de qual exercício (ano)? ");
        if (origem == null) {
            return;
        }
        List<Autor> candidatos = sistema.autores().listar(origem, false);
        if (candidatos.isEmpty()) {
            t.linha("Não há autores ativos em " + origem + ".");
            return;
        }
        t.linha("Autores ativos de " + origem + ":");
        mostrarAutores(candidatos);
        String resp = ler("Quais copiar para " + destino + "? (números separados por vírgula, ou T para todos): ");
        List<Autor> escolhidos = resp.equalsIgnoreCase("t") ? candidatos : escolherVarios(candidatos, resp);
        t.linha("Serão copiados " + escolhidos.size() + " autor(es) para " + destino + ".");
        if (!confirmar()) {
            throw new Desistencia();
        }
        List<Autor> copiados = sistema.autores().copiar(escolhidos.stream().map(Autor::id).toList(), destino);
        t.linha("Copiados: " + copiados.size());
    }

    private NaturezaAutor lerNatureza(NaturezaAutor atual) {
        String sufixo = atual == null ? "" : " [" + (atual == NaturezaAutor.PESSOA ? "P" : "O") + "]";
        while (true) {
            String r = ler("Natureza: P = pessoa, O = órgão" + sufixo + ": ").toLowerCase();
            if (r.isEmpty() && atual != null) {
                return atual;
            }
            if (r.equals("p")) {
                return NaturezaAutor.PESSOA;
            }
            if (r.equals("o")) {
                return NaturezaAutor.ORGAO;
            }
            t.linha("Responda P ou O.");
        }
    }

    private void mostrarAutores(List<Autor> autores) {
        if (autores.isEmpty()) {
            t.linha("  (nenhum autor)");
        }
        for (int i = 0; i < autores.size(); i++) {
            t.linha(String.format("  %2d) %s", i + 1, descreverAutor(autores.get(i))));
        }
    }

    private static String descreverAutor(Autor a) {
        return a.nome() + " (" + (a.natureza() == NaturezaAutor.PESSOA ? "pessoa" : "órgão") + ")"
                + (a.ativo() ? "" : "  (INATIVO)");
    }

    // ------------------------------------------------------------------ matérias

    private void protocolar() {
        int exercicio = sistema.materias().exercicioAtual();
        t.linha();
        t.linha("--- PROTOCOLAR MATÉRIA (exercício " + exercicio + ") ---");
        t.linha("(digite - em qualquer pergunta para desistir)");
        List<TipoDeMateria> tipos = sistema.tipos().listar(false);
        if (tipos.isEmpty()) {
            t.linha("Cadastre antes um tipo de matéria ativo (menu 1).");
            return;
        }
        mostrarTipos(tipos);
        TipoDeMateria tipo = escolher(tipos, "Tipo: ");
        String ementa = ler("Ementa: ");
        List<Autor> autores = sistema.autores().listar(exercicio, false);
        if (autores.isEmpty()) {
            t.linha("Cadastre antes ao menos um autor ativo em " + exercicio + " (menu 2).");
            return;
        }
        mostrarAutores(autores);
        List<Autor> escolhidos = escolherVarios(autores,
                ler("Autores (números separados por vírgula; o primeiro é o principal): "));
        Materia m = sistema.materias().protocolar(tipo.id(), ementa,
                escolhidos.stream().map(Autor::id).toList());
        VersaoDaMateria v = m.vigente();
        t.linha();
        t.linha("PROTOCOLADA: " + v.identificacao() + "   protocolo geral " + v.protocoloGeral()
                + "   em " + dataHora(v.dataOficial()));
    }

    private void listarMaterias() {
        int exercicio = escolherExercicio();
        List<Materia> lista = sistema.materias().listar(exercicio);
        t.linha();
        t.linha("--- MATÉRIAS DE " + exercicio + " (" + lista.size() + ") ---");
        mostrarMaterias(lista);
    }

    private void mostrarMaterias(List<Materia> lista) {
        if (lista.isEmpty()) {
            t.linha("  (nenhuma matéria)");
        }
        for (int i = 0; i < lista.size(); i++) {
            Materia m = lista.get(i);
            VersaoDaMateria v = m.vigente();
            t.linha(String.format("  %2d) geral %s | %-14s | %s | %s%s%s", i + 1, v.protocoloGeral(),
                    v.identificacao(), dataHora(v.dataOficial()), resumir(v.ementa(), 50),
                    v.versao() > 1 ? "  (v" + v.versao() + ")" : "",
                    m.estado() == EstadoMateria.CANCELADA ? "  ** CANCELADA **" : ""));
        }
    }

    private Materia escolherMateria() {
        int exercicio = escolherExercicio();
        List<Materia> lista = sistema.materias().listar(exercicio);
        mostrarMaterias(lista);
        if (lista.isEmpty()) {
            throw new Desistencia();
        }
        return escolher(lista, "Número da matéria na lista: ");
    }

    private void verMateria() {
        Materia m = escolherMateria();
        t.linha();
        t.linha("=== " + m.vigente().identificacao() + " - situação: " + m.estado()
                + " - " + m.versoes().size() + " versão(ões) ===");
        m.canceladaEm().ifPresent(em -> t.linha("Cancelada em " + dataHora(em) + ". Motivo: "
                + m.motivoCancelamento().orElse("")));
        for (VersaoDaMateria v : m.versoes()) {
            t.linha();
            t.linha("--- Versão " + v.versao() + (v == m.vigente() ? " (vigente)" : "")
                    + " - registrada em " + dataHora(v.criadaEm()));
            if (v.versao() > 1) {
                t.linha("  Campos corrigidos: " + v.camposAlterados().stream()
                        .map(CampoCorrigivel::descricao).collect(Collectors.joining(", ")));
                t.linha("  Motivo: " + v.motivoDaCorrecao().orElse(""));
            }
            t.linha("  Identificação: " + v.identificacao() + "   protocolo geral " + v.protocoloGeral());
            t.linha("  Tipo: " + v.tipoNome());
            t.linha("  Data oficial: " + dataHora(v.dataOficial()));
            t.linha("  Autores: " + v.autores().stream().map(AutorDaVersao::nome).collect(Collectors.joining("; ")));
            t.linha("  Ementa: " + v.ementa());
        }
    }

    private void corrigir() {
        Materia m = escolherMateria();
        VersaoDaMateria v = m.vigente();
        int exercicio = v.exercicio();
        t.linha();
        t.linha("--- CORRIGIR " + v.identificacao() + " ---");
        t.linha("(Enter mantém o valor atual; digite - para desistir)");
        String motivo = ler("Motivo da correção (obrigatório): ");
        Correcao.Builder c = Correcao.motivo(motivo);

        String ementa = ler("Ementa [" + resumir(v.ementa(), 60) + "]: ");
        if (!ementa.isEmpty()) {
            c.ementa(ementa);
        }

        List<TipoDeMateria> tipos = sistema.tipos().listar(false);
        mostrarTipos(tipos);
        String respTipo = ler("Tipo [" + v.tipoNome() + "]: ");
        boolean trocouTipo = false;
        if (!respTipo.isEmpty()) {
            TipoDeMateria tipo = item(tipos, respTipo);
            if (!tipo.id().equals(v.tipoId())) {
                c.tipo(tipo.id());
                trocouTipo = true;
                t.linha("  (o novo tipo recebe o próximo número automático, a menos que você informe um abaixo)");
            }
        }

        Integer numMateria = lerInteiroOpcional("Número da matéria" + (trocouTipo ? " no novo tipo [automático]: "
                : " [" + v.numeroMateria() + "]: "));
        if (numMateria != null) {
            c.numeroMateria(numMateria);
        }
        Integer numGeral = lerInteiroOpcional("Número do protocolo geral [" + v.numeroGeral() + "]: ");
        if (numGeral != null) {
            c.numeroGeral(numGeral);
        }

        t.linha("Autores atuais: " + v.autores().stream().map(AutorDaVersao::nome).collect(Collectors.joining("; ")));
        List<Autor> autores = sistema.autores().listar(exercicio, true);
        mostrarAutores(autores);
        String respAutores = ler("Novos autores (números separados por vírgula) [manter]: ");
        if (!respAutores.isEmpty()) {
            c.autores(escolherVarios(autores, respAutores).stream().map(Autor::id).toList());
        }

        Instant data = lerDataOpcional("Data oficial (dd/mm/aaaa hh:mm) [" + dataHora(v.dataOficial()) + "]: ");
        if (data != null) {
            c.dataOficial(data);
        }

        Materia corrigida = sistema.materias().corrigir(m.id(), c.montar());
        VersaoDaMateria nova = corrigida.vigente();
        t.linha("Corrigida. Versão " + nova.versao() + ": " + nova.identificacao() + "   protocolo geral "
                + nova.protocoloGeral() + ". Campos: " + nova.camposAlterados().stream()
                        .map(CampoCorrigivel::descricao).collect(Collectors.joining(", ")));
    }

    private void cancelar() {
        Materia m = escolherMateria();
        t.linha("Cancelar " + m.vigente().identificacao() + " libera os dois números para reutilização manual.");
        t.linha("O cancelamento é definitivo.");
        String motivo = ler("Motivo do cancelamento (obrigatório; - desiste): ");
        if (!confirmar()) {
            throw new Desistencia();
        }
        sistema.materias().cancelar(m.id(), motivo);
        t.linha("Cancelada.");
    }

    // ------------------------------------------------------------------ numeração

    private void numeracao() {
        int exercicio = escolherExercicio();
        t.linha();
        t.linha("--- NUMERAÇÃO DE " + exercicio + " ---");
        mostrarSequencia("Protocolo geral", sistema.numeracao().consultar(Escopo.geral(exercicio)), null);
        for (TipoDeMateria tipo : sistema.tipos().listar(true)) {
            Sequencia s = sistema.numeracao().consultar(Escopo.materia(exercicio, tipo.id()));
            if (s.maiorAtribuido() > 0 || !s.atribuicoes().isEmpty()) {
                mostrarSequencia(tipo.nome(), s, tipo.sigla().orElse(null));
            }
        }
        String r = t.perguntar("Ver o histórico de um número? Digite G (geral) ou a sigla/nome do tipo [Enter = não]: ");
        if (r.isEmpty()) {
            return;
        }
        Sequencia s;
        String sigla = null;
        if (r.equalsIgnoreCase("g")) {
            s = sistema.numeracao().consultar(Escopo.geral(exercicio));
        } else {
            TipoDeMateria tipo = sistema.tipos().listar(true).stream()
                    .filter(x -> x.nome().equalsIgnoreCase(r) || x.sigla().map(r::equalsIgnoreCase).orElse(false))
                    .findFirst().orElseThrow(() -> new ErroDeDominio("tipo não encontrado: " + r));
            s = sistema.numeracao().consultar(Escopo.materia(exercicio, tipo.id()));
            sigla = tipo.sigla().orElse(null);
        }
        Integer numero = lerInteiroOpcional("Número: ");
        if (numero == null) {
            return;
        }
        List<Atribuicao> hist = s.historico(numero);
        if (hist.isEmpty()) {
            t.linha("  Nenhum registro para " + FormatoNumero.formatar(numero, exercicio, sigla) + ".");
        }
        for (Atribuicao a : hist) {
            t.linha("  " + a.estado() + " | " + a.origem() + " | reservado " + dataHoraSeg(a.reservadaEm())
                    + a.confirmadaEm().map(x -> " | confirmado " + dataHoraSeg(x)).orElse("")
                    + a.encerradaEm().map(x -> " | encerrado " + dataHoraSeg(x)).orElse("")
                    + a.motivo().map(x -> " | motivo: " + x).orElse("")
                    + a.motivoEncerramento().map(x -> " | motivo do encerramento: " + x).orElse(""));
        }
    }

    private void mostrarSequencia(String rotulo, Sequencia s, String sigla) {
        List<Integer> livres = s.numerosLivresParaReuso();
        t.linha(String.format("  %-28s maior atribuído: %s | próximo: %s | livres para reuso: %s", rotulo,
                s.maiorAtribuido() == 0 ? "-" : FormatoNumero.formatar(s.maiorAtribuido(), s.escopo().exercicio(), sigla),
                FormatoNumero.formatar(s.proximoAutomatico(), s.escopo().exercicio(), sigla),
                livres.isEmpty() ? "nenhum" : livres.stream().map(String::valueOf).collect(Collectors.joining(", "))));
    }

    // ------------------------------------------------------------------ leitura

    /** Lê uma resposta; "-" desiste da operação. */
    private String ler(String pergunta) {
        String r = t.perguntar(pergunta);
        if (r.equals("-")) {
            throw new Desistencia();
        }
        return r;
    }

    private String lerOuManter(String pergunta, String atual) {
        String r = ler(pergunta);
        return r.isEmpty() ? atual : r;
    }

    private Integer lerInteiroOpcional(String pergunta) {
        while (true) {
            String r = ler(pergunta);
            if (r.isEmpty()) {
                return null;
            }
            try {
                return Integer.parseInt(r);
            } catch (NumberFormatException e) {
                t.linha("Digite apenas números.");
            }
        }
    }

    private Instant lerDataOpcional(String pergunta) {
        while (true) {
            String r = ler(pergunta);
            if (r.isEmpty()) {
                return null;
            }
            try {
                LocalDateTime local = LocalDateTime.parse(r, DATA_HORA);
                return local.atZone(sistema.calendario().fuso()).toInstant();
            } catch (DateTimeParseException e) {
                t.linha("Formato esperado: dd/mm/aaaa hh:mm (ex.: 05/03/2026 14:30).");
            }
        }
    }

    private int escolherExercicio() {
        int atual = sistema.materias().exercicioAtual();
        Integer r = lerInteiroOpcional("Exercício [" + atual + "]: ");
        return r == null ? atual : r;
    }

    private boolean confirmar() {
        return t.perguntar("Confirma? (S/N): ").equalsIgnoreCase("s");
    }

    private <T> T escolher(List<T> itens, String pergunta) {
        if (itens.isEmpty()) {
            t.linha("Não há itens para escolher.");
            throw new Desistencia();
        }
        while (true) {
            String r = ler(pergunta);
            if (r.isEmpty()) {
                throw new Desistencia();
            }
            Optional<T> item = itemOpcional(itens, r);
            if (item.isPresent()) {
                return item.get();
            }
            t.linha("Escolha um número de 1 a " + itens.size() + ".");
        }
    }

    private static <T> T item(List<T> itens, String resposta) {
        return itemOpcional(itens, resposta)
                .orElseThrow(() -> new ErroDeDominio("número fora da lista: " + resposta));
    }

    private static <T> Optional<T> itemOpcional(List<T> itens, String resposta) {
        try {
            int i = Integer.parseInt(resposta.strip());
            return i >= 1 && i <= itens.size() ? Optional.of(itens.get(i - 1)) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static <T> List<T> escolherVarios(List<T> itens, String resposta) {
        List<T> escolhidos = new ArrayList<>();
        for (String parte : resposta.split("[,;\\s]+")) {
            if (!parte.isBlank()) {
                escolhidos.add(item(itens, parte));
            }
        }
        return escolhidos;
    }

    // ------------------------------------------------------------------ formatação

    private String dataHora(Instant instante) {
        return sistema.calendario().local(instante).format(DATA_HORA);
    }

    private String dataHoraSeg(Instant instante) {
        return sistema.calendario().local(instante).format(DATA_HORA_SEGUNDOS);
    }

    private static String resumir(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}

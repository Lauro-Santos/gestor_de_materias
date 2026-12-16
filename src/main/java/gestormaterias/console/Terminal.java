package gestormaterias.console;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;

/**
 * Entrada e saída de texto do console de testes.
 *
 * <p>Quando há um console de verdade (janela do Prompt de Comando ou PowerShell), usa
 * {@link System#console()}, que conversa com o Windows na codificação certa e preserva os
 * acentos. Sem console (entrada redirecionada, testes automáticos), lê da entrada padrão.
 */
final class Terminal {
    /** Sinaliza que a entrada acabou (Ctrl+Z no Windows, Ctrl+D no Linux, ou fim do arquivo). */
    static final class FimDaEntrada extends RuntimeException {
        private static final long serialVersionUID = 1L;

        FimDaEntrada() {
            super("fim da entrada");
        }
    }

    private final Console console;
    private final BufferedReader leitor;
    private final PrintWriter saida;

    Terminal() {
        this.console = System.console();
        if (console != null) {
            this.leitor = null;
            this.saida = console.writer();
        } else {
            Charset entrada = Charset.forName(System.getProperty("stdin.encoding", "UTF-8"));
            Charset codificacaoSaida = Charset.forName(System.getProperty("stdout.encoding", "UTF-8"));
            this.leitor = new BufferedReader(new InputStreamReader(System.in, entrada));
            this.saida = new PrintWriter(new java.io.OutputStreamWriter(System.out, codificacaoSaida), true);
        }
    }

    void linha(String texto) {
        saida.println(texto);
        saida.flush();
    }

    void linha() {
        linha("");
    }

    /** Pergunta e devolve a resposta sem espaços nas pontas (pode ser vazia). */
    String perguntar(String pergunta) {
        saida.print(pergunta);
        saida.flush();
        String lido;
        if (console != null) {
            lido = console.readLine();
        } else {
            try {
                lido = leitor.readLine();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (lido != null) {
                // Sem console, o texto digitado não aparece; repetimos para o registro ficar legível.
                saida.println(lido);
            }
        }
        if (lido == null) {
            throw new FimDaEntrada();
        }
        return lido.strip();
    }

    /** Pergunta uma senha sem mostrá-la na tela (quando há console). Espaços nas pontas contam. */
    String perguntarSenha(String pergunta) {
        if (console != null) {
            char[] lido = console.readPassword("%s", pergunta);
            if (lido == null) {
                throw new FimDaEntrada();
            }
            String senha = new String(lido);
            java.util.Arrays.fill(lido, ' ');
            return senha;
        }
        saida.print(pergunta);
        saida.flush();
        String lido;
        try {
            lido = leitor.readLine();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (lido == null) {
            throw new FimDaEntrada();
        }
        saida.println("********");
        return lido;
    }
}

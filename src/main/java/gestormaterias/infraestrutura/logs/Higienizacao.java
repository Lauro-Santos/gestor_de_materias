package gestormaterias.infraestrutura.logs;

import java.util.regex.Pattern;

/**
 * Retira do texto de um log o que pareça dado pessoal (§13 RNF030): trechos entre aspas (as
 * mensagens do sistema põem entre aspas nomes, ementas e textos digitados), caminhos de arquivo
 * (podem trazer o nome da pessoa ou do arquivo), e-mails, CPF e CNPJ. Também tira quebras de
 * linha e limita o tamanho. É uma rede de segurança: quem registra já não passa dados pessoais.
 */
public final class Higienizacao {
    public static final int TAMANHO_MAXIMO = 300;

    private static final Pattern ASPAS = Pattern.compile("\"[^\"]*\"|“[^”]*”|«[^»]*»|'[^']*'");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern CNPJ = Pattern.compile("\\b\\d{2}\\.\\d{3}\\.\\d{3}/\\d{4}-\\d{2}\\b|\\b\\d{14}\\b");
    private static final Pattern CPF = Pattern.compile("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b|\\b\\d{11}\\b");
    private static final Pattern CAMINHO_WINDOWS = Pattern.compile("(?i)\\b[a-z]:[\\\\/][^\\s;,:]*|\\\\\\\\[^\\s;,]+");
    private static final Pattern CAMINHO = Pattern.compile("(?<![\\w.:/])(?:~|\\.{1,2})?/[^\\s;,:]+");
    private static final Pattern CONTROLE = Pattern.compile("[\\p{Cntrl}&&[^\\t]]+|\\t");

    private Higienizacao() {}

    public static String limpar(String texto) {
        if (texto == null) {
            return null;
        }
        String s = CONTROLE.matcher(texto).replaceAll(" ");
        s = ASPAS.matcher(s).replaceAll("\"…\"");
        s = EMAIL.matcher(s).replaceAll("<e-mail>");
        s = CNPJ.matcher(s).replaceAll("<cnpj>");
        s = CPF.matcher(s).replaceAll("<cpf>");
        s = CAMINHO_WINDOWS.matcher(s).replaceAll("<caminho>");
        s = CAMINHO.matcher(s).replaceAll("<caminho>");
        s = s.strip();
        return s.length() <= TAMANHO_MAXIMO ? s : s.substring(0, TAMANHO_MAXIMO) + "…";
    }
}

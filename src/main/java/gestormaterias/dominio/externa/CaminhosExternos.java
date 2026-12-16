package gestormaterias.dominio.externa;

import gestormaterias.dominio.materias.EstadoMateria;
import gestormaterias.dominio.materias.Materia;
import gestormaterias.dominio.materias.VersaoDaMateria;
import gestormaterias.dominio.selo.FormaDeEntrega;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Nomes dos arquivos da pasta externa (§5).
 *
 * <p>REFERÊNCIA: {@code <exercício>/<nome do tipo>/<identificação>.pdf}, por exemplo
 * {@code 2026/Projeto de Lei/PL 001-2026.pdf}. O nome do tipo é o gravado na versão (não muda se
 * o cadastro do tipo for renomeado depois) e é usado como está, sem gerar plural. Quando o PDF
 * assinado recebe comprovante separado, o comprovante fica ao lado:
 * {@code PL 001-2026 - comprovante.pdf} (APROVADO).
 */
public final class CaminhosExternos {
    public static final String SUFIXO_COMPROVANTE = " - comprovante";
    private static final int MAX_SEGMENTO = 80;
    private static final String PROIBIDOS = "<>:\"/\\|?*";
    private static final Set<String> RESERVADOS_WINDOWS = Set.of("CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");

    private CaminhosExternos() {}

    /**
     * Arquivos que a pasta externa deve ter para a matéria: caminho relativo → SHA-256 do
     * conteúdo. Vazio para matéria cancelada ou sem PDF.
     */
    public static Map<String, String> desejados(Materia m) {
        Map<String, String> r = new LinkedHashMap<>();
        if (m.estado() == EstadoMateria.CANCELADA) {
            return r;
        }
        VersaoDaMateria v = m.vigente();
        String base = v.exercicio() + "/" + nomeSeguro(v.tipoNome()) + "/" + nomeSeguro(v.identificacao());
        if (v.documentoProtocolado() != null) {
            if (v.formaDeEntrega() == FormaDeEntrega.COMPROVANTE) {
                r.put(base + ".pdf", v.documentoOriginal());
                r.put(base + SUFIXO_COMPROVANTE + ".pdf", v.documentoProtocolado());
            } else {
                r.put(base + ".pdf", v.documentoProtocolado());
            }
        } else if (v.documentoOriginal() != null) {
            r.put(base + ".pdf", v.documentoOriginal()); // protocolada antes do selo
        }
        return r;
    }

    /**
     * Nome aceito pelo Windows, macOS e Linux: troca "/" e os caracteres proibidos no Windows
     * por "-", junta espaços, tira pontos e espaços do fim, evita nomes reservados (CON, NUL...)
     * e limita o tamanho.
     */
    public static String nomeSeguro(String texto) {
        StringBuilder b = new StringBuilder();
        (texto == null ? "" : texto).codePoints().forEach(cp -> {
            if (cp < 32 || cp == 127 || PROIBIDOS.indexOf(cp) >= 0) {
                b.append('-');
            } else if (Character.isWhitespace(cp)) {
                b.append(' ');
            } else {
                b.appendCodePoint(cp);
            }
        });
        String s = b.toString().replaceAll(" {2,}", " ").strip();
        if (s.length() > MAX_SEGMENTO) {
            int corte = Character.isLowSurrogate(s.charAt(MAX_SEGMENTO)) ? MAX_SEGMENTO - 1 : MAX_SEGMENTO;
            s = s.substring(0, corte);
        }
        s = s.replaceAll("[. ]+$", "");
        if (s.isEmpty() || s.chars().allMatch(c -> c == '.')) {
            return "_";
        }
        int ponto = s.indexOf('.');
        String raiz = (ponto < 0 ? s : s.substring(0, ponto)).strip().toUpperCase(Locale.ROOT);
        return RESERVADOS_WINDOWS.contains(raiz) ? "_" + s : s;
    }
}

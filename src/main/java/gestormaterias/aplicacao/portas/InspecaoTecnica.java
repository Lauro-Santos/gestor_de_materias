package gestormaterias.aplicacao.portas;

import java.nio.file.Path;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Leituras técnicas para o diagnóstico do suporte (§7, RF091; §12, configurações técnicas):
 * computador, banco, índices e guarda dos PDFs. Só lê; nada é corrigido aqui.
 */
public interface InspecaoTecnica {
    /** Sem inspeção: o diagnóstico fica indisponível (montagens de teste). */
    InspecaoTecnica AUSENTE = (InspecaoTecnica) java.lang.reflect.Proxy.newProxyInstance(
            InspecaoTecnica.class.getClassLoader(), new Class<?>[] {InspecaoTecnica.class}, (proxy, metodo, args) -> {
                if (metodo.getDeclaringClass() == Object.class) {
                    return switch (metodo.getName()) {
                        case "toString" -> "InspecaoTecnica.AUSENTE";
                        case "hashCode" -> 0;
                        case "equals" -> proxy == args[0];
                        default -> null;
                    };
                }
                throw new gestormaterias.dominio.ErroDeDominio("o diagnóstico técnico não está disponível");
            });

    /**
     * @param livreEmDisco bytes livres na unidade da pasta de dados (-1 se não for possível saber)
     */
    record Ambiente(String versaoDoAplicativo, String java, String sistemaOperacional, Path pastaDeDados,
            long livreEmDisco, long totalEmDisco, long tamanhoDoBanco, long tamanhoDoWal, int versaoDoEsquema,
            String versaoDoSqlite) {}

    Ambiente ambiente();

    /**
     * Conferência da estrutura do banco: {@code PRAGMA quick_check} ou, completa, {@code
     * integrity_check}. Vazia: sem problema.
     */
    List<String> integridadeDoBanco(boolean completa);

    /** Referências quebradas entre tabelas ({@code PRAGMA foreign_key_check}). Vazia: sem problema. */
    List<String> chavesEstrangeiras();

    /** Conferência dos índices de pesquisa (FTS5): nome do índice com problema e o motivo. */
    List<String> indicesDePesquisa();

    record Contagens(long materias, long canceladas, long rascunhosAbertos, long leis, long documentos,
            long reservasPendentes, long usuariosAtivos, long eventosDeAuditoria) {}

    Contagens contagens();

    /**
     * Guarda interna dos PDFs.
     *
     * @param ausentes hashes registrados no banco cujo arquivo não existe
     * @param alterados hashes cujo arquivo tem outro tamanho (rápida) ou outro conteúdo (completa)
     * @param semRegistro arquivos da guarda que o banco não conhece (mantidos de propósito, §5)
     * @param temporarios sobras de importação interrompida (apagadas na próxima abertura)
     */
    record Guarda(int registrados, List<String> ausentes, List<String> alterados, int semRegistro, int temporarios,
            long bytes) {
        public Guarda {
            ausentes = List.copyOf(ausentes);
            alterados = List.copyOf(alterados);
        }
    }

    /**
     * @param completa recalcula o SHA-256 de cada PDF (lento); senão confere existência e tamanho
     * @param progresso recebe quantos PDFs já foram conferidos (pode ser nulo)
     */
    Guarda conferirGuarda(boolean completa, IntConsumer progresso);

    /** Grava o relatório do diagnóstico em texto na pasta de diagnósticos e devolve o arquivo. */
    Path gravarRelatorio(String nome, String conteudo);
}

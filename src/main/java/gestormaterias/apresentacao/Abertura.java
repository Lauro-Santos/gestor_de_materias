package gestormaterias.apresentacao;

import gestormaterias.Sistema;
import gestormaterias.aplicacao.backup.ServicoDeBackup;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * O que acontece ao abrir, igual ao console de testes: avisos da recuperação, cópias externas
 * pendentes, backup devido, limpeza das cópias preventivas e verificação periódica (§10).
 */
final class Abertura {

    private Abertura() {
    }

    static List<Ui.Aviso> executar(Sistema sistema) {
        List<Ui.Aviso> avisos = new ArrayList<>();
        var s = sistema.servicos();
        sistema.restauracaoNaAbertura().ifPresent(info -> avisos.add(new Ui.Aviso(Ui.Nivel.INFO,
                "Restauração aplicada.", "Os dados voltaram ao backup de " + s.calendario().local(
                        Instant.parse(info.get("backup_criado_em"))).format(Ui.DATA_HORA) + ", pedida por "
                        + info.get("solicitado_por") + ". O banco anterior ficou guardado em "
                        + info.get("copia_preventiva") + ".")));
        if (sistema.reservasDescartadasNaAbertura() > 0) {
            avisos.add(new Ui.Aviso(Ui.Nivel.INFO, "Recuperação.", sistema.reservasDescartadasNaAbertura()
                    + " reserva(s) de número de uma falha anterior foram descartadas; nenhum número foi perdido."));
        }
        var copias = sistema.copiasNaAbertura();
        if (copias.emDia() > 0) {
            avisos.add(new Ui.Aviso(Ui.Nivel.OK, "Pasta externa.",
                    copias.emDia() + " cópia(s) pendente(s) gravada(s) agora."));
        }
        var automatico = s.backup().executarSeDevido();
        automatico.feito().ifPresent(r -> avisos.add(new Ui.Aviso(Ui.Nivel.OK, "Backup feito.",
                "Backup " + r.manifesto().tipo().descricao() + " automático: " + r.arquivo().getFileName()
                        + " (" + ServicoDeBackup.tamanho(r.tamanho()) + ")"
                        + (r.removidos().isEmpty() ? "" : "; " + r.removidos().size() + " antigo(s) apagado(s)")
                        + ".")));
        automatico.falha().ifPresent(f -> avisos.add(new Ui.Aviso(Ui.Nivel.ERRO, "Backup automático não feito.",
                Ui.maiuscula(f) + ". Nada foi apagado; ele será tentado de novo na próxima abertura.")));
        var apagadas = s.backup().limparCopiasPreventivas();
        if (!apagadas.isEmpty()) {
            avisos.add(new Ui.Aviso(Ui.Nivel.INFO, "Limpeza.", apagadas.size()
                    + " cópia(s) preventiva(s) do banco com mais de " + ServicoDeBackup.DIAS_DAS_COPIAS_PREVENTIVAS
                    + " dias apagada(s)."));
        }
        s.backup().verificarSeDevido().ifPresent(v -> {
            if (v.comProblema().isEmpty()) {
                avisos.add(new Ui.Aviso(Ui.Nivel.OK, "Backups conferidos.", v.verificados()
                        + " backup(s) relido(s) por inteiro; todos íntegros."));
            }
            v.comProblema().forEach(p -> avisos.add(new Ui.Aviso(Ui.Nivel.ERRO, "Backup com problema.",
                    p.arquivo().getFileName() + ": " + p.problema() + ". O arquivo não foi apagado.")));
        });
        return avisos;
    }
}

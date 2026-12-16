package gestormaterias.infraestrutura;

import gestormaterias.dominio.ErroDeDominio;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Garante que só uma instância do aplicativo use a pasta de dados por vez (§15).
 *
 * <p>Necessário porque, ao iniciar, o aplicativo descarta reservas de numeração pendentes: uma
 * segunda instância descartaria a reserva que a primeira está usando naquele momento.
 *
 * <p>Usa a trava de arquivo do sistema operacional, liberada automaticamente se o processo
 * terminar de forma anormal (queda de energia, encerramento forçado).
 */
public final class TravaDeInstancia implements AutoCloseable {
    public static final String ARQUIVO = ".em-uso";

    private final FileChannel canal;
    private final FileLock trava;

    private TravaDeInstancia(FileChannel canal, FileLock trava) {
        this.canal = canal;
        this.trava = trava;
    }

    /**
     * Obtém a trava da pasta de dados.
     *
     * @throws ErroDeDominio se outra instância já estiver aberta
     */
    public static TravaDeInstancia obter(Path pastaDeDados) {
        FileChannel canal = null;
        try {
            Files.createDirectories(pastaDeDados);
            canal = FileChannel.open(pastaDeDados.resolve(ARQUIVO),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock trava = canal.tryLock();
            if (trava == null) {
                throw new ErroDeDominio(
                        "o aplicativo já está aberto neste computador; feche a outra janela antes de continuar");
            }
            return new TravaDeInstancia(canal, trava);
        } catch (OverlappingFileLockException e) {
            fecharSilenciosamente(canal);
            throw new ErroDeDominio("o aplicativo já está aberto neste processo");
        } catch (IOException e) {
            fecharSilenciosamente(canal);
            throw new IllegalStateException("não foi possível travar a pasta de dados " + pastaDeDados, e);
        } catch (RuntimeException e) {
            fecharSilenciosamente(canal);
            throw e;
        }
    }

    @Override
    public void close() {
        try {
            trava.release();
        } catch (IOException ignorada) {
            // o canal será fechado a seguir, o que também libera a trava
        } finally {
            fecharSilenciosamente(canal);
        }
    }

    private static void fecharSilenciosamente(FileChannel canal) {
        if (canal != null) {
            try {
                canal.close();
            } catch (IOException ignorada) {
                // nada a fazer
            }
        }
    }
}

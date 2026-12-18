package gestormaterias.dominio.backup;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Quando fazer backup e quais guardar (§10, APROVADO): completo semanal, incremental diário,
 * retenção diária de 30 dias e mensal de 12 meses.
 *
 * <p>Os dias são contados no fuso institucional. Um backup "diário" é o primeiro do dia; outros
 * feitos à mão no mesmo dia também ficam, e saem pela mesma regra de retenção.
 *
 * @param diasEntreCompletos intervalo, em dias, entre dois completos
 * @param diasDeRetencao todos os backups dos últimos N dias são guardados
 * @param mesesDeRetencao além disso, o último completo de cada um dos últimos N meses
 */
public record PoliticaDeBackup(int diasEntreCompletos, int diasDeRetencao, int mesesDeRetencao) {

    public static final PoliticaDeBackup PADRAO = new PoliticaDeBackup(7, 30, 12);

    public PoliticaDeBackup {
        if (diasEntreCompletos < 1 || diasDeRetencao < 1 || mesesDeRetencao < 1) {
            throw new IllegalArgumentException("parâmetros de backup inválidos");
        }
    }

    /**
     * Backup devido hoje, se houver: completo quando não há completo ou o último tem
     * {@link #diasEntreCompletos} dias ou mais; incremental quando ainda não houve backup hoje.
     */
    public Optional<TipoDeBackup> devido(List<ManifestoDeBackup> existentes, LocalDate hoje, ZoneId fuso) {
        Optional<ManifestoDeBackup> completo = ultimoCompleto(existentes);
        if (completo.isEmpty() || !dia(completo.get(), fuso).plusDays(diasEntreCompletos).isAfter(hoje)) {
            return Optional.of(TipoDeBackup.COMPLETO);
        }
        boolean feitoHoje = existentes.stream().anyMatch(m -> !dia(m, fuso).isBefore(hoje));
        return feitoHoje ? Optional.empty() : Optional.of(TipoDeBackup.INCREMENTAL);
    }

    /** O completo mais recente, base de um novo incremental. */
    public static Optional<ManifestoDeBackup> ultimoCompleto(List<ManifestoDeBackup> existentes) {
        return existentes.stream().filter(m -> m.tipo() == TipoDeBackup.COMPLETO)
                .max(Comparator.comparing(ManifestoDeBackup::criadoEm));
    }

    /**
     * Backups que a retenção permite apagar. Nunca inclui o mais recente nem um completo do
     * qual dependa um incremental guardado.
     */
    public Set<String> descartaveis(List<ManifestoDeBackup> existentes, LocalDate hoje, ZoneId fuso) {
        Map<String, ManifestoDeBackup> porId = new HashMap<>();
        existentes.forEach(m -> porId.put(m.id(), m));
        Set<String> guardar = new HashSet<>();
        existentes.stream().max(Comparator.comparing(ManifestoDeBackup::criadoEm)).ifPresent(m -> guardar.add(m.id()));
        LocalDate limiteDiario = hoje.minusDays(diasDeRetencao);
        for (ManifestoDeBackup m : existentes) {
            if (!dia(m, fuso).isBefore(limiteDiario)) {
                guardar.add(m.id());
            }
        }
        YearMonth mesAtual = YearMonth.from(hoje);
        Map<YearMonth, ManifestoDeBackup> ultimoDoMes = existentes.stream()
                .filter(m -> m.tipo() == TipoDeBackup.COMPLETO)
                .collect(Collectors.toMap(m -> YearMonth.from(dia(m, fuso)), m -> m,
                        (a, b) -> a.criadoEm().isAfter(b.criadoEm()) ? a : b));
        ultimoDoMes.forEach((mes, m) -> {
            if (!mes.isBefore(mesAtual.minusMonths(mesesDeRetencao - 1L))) {
                guardar.add(m.id());
            }
        });
        for (String id : Set.copyOf(guardar)) {
            String base = porId.get(id).baseId();
            if (base != null && porId.containsKey(base)) {
                guardar.add(base);
            }
        }
        return existentes.stream().map(ManifestoDeBackup::id).filter(id -> !guardar.contains(id))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Backups necessários para restaurar o escolhido: ele mesmo e, se for incremental, o seu
     * completo de base (primeiro da lista).
     *
     * @throws BackupInvalido se o completo de base não estiver entre os existentes
     */
    public static List<ManifestoDeBackup> cadeia(ManifestoDeBackup escolhido, List<ManifestoDeBackup> existentes) {
        Objects.requireNonNull(escolhido, "escolhido");
        if (escolhido.baseId() == null) {
            return List.of(escolhido);
        }
        ManifestoDeBackup base = existentes.stream().filter(m -> m.id().equals(escolhido.baseId())).findFirst()
                .orElseThrow(() -> new BackupInvalido(
                        "o backup completo do qual este incremental depende não foi encontrado na pasta"));
        return List.of(base, escolhido);
    }

    public static LocalDate dia(ManifestoDeBackup m, ZoneId fuso) {
        return m.criadoEm().atZone(fuso).toLocalDate();
    }
}

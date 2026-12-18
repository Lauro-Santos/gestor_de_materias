package gestormaterias.dominio.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gestormaterias.dominio.backup.ManifestoDeBackup.DocumentoNoBackup;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Agenda e retenção dos backups (§10). */
class PoliticaDeBackupTest {
    static final ZoneId FUSO = ZoneId.of("America/Fortaleza");
    static final String H1 = "a".repeat(64);
    static final String H2 = "b".repeat(64);
    final PoliticaDeBackup p = PoliticaDeBackup.PADRAO;

    static ManifestoDeBackup backup(LocalDate dia, TipoDeBackup tipo, ManifestoDeBackup base) {
        String id = UUID.randomUUID().toString();
        List<DocumentoNoBackup> docs = List.of(new DocumentoNoBackup(H1, 10, base == null ? id : base.id()),
                new DocumentoNoBackup(H2, 20, id));
        return new ManifestoDeBackup(id, tipo, dia.atTime(LocalTime.of(9, 0)).atZone(FUSO).toInstant(),
                base == null ? null : base.id(), 12, "c".repeat(64), 4096, docs);
    }

    @Test
    void agendaCompletoSemanalEIncrementalDiario() {
        LocalDate seg = LocalDate.of(2026, 12, 14);
        assertEquals(Optional.of(TipoDeBackup.COMPLETO), p.devido(List.of(), seg, FUSO), "sem nenhum backup");
        ManifestoDeBackup completo = backup(seg, TipoDeBackup.COMPLETO, null);
        assertEquals(Optional.empty(), p.devido(List.of(completo), seg, FUSO), "já houve backup hoje");
        assertEquals(Optional.of(TipoDeBackup.INCREMENTAL), p.devido(List.of(completo), seg.plusDays(1), FUSO));
        ManifestoDeBackup inc = backup(seg.plusDays(1), TipoDeBackup.INCREMENTAL, completo);
        assertEquals(Optional.empty(), p.devido(List.of(completo, inc), seg.plusDays(1), FUSO));
        assertEquals(Optional.of(TipoDeBackup.INCREMENTAL), p.devido(List.of(completo, inc), seg.plusDays(6), FUSO));
        assertEquals(Optional.of(TipoDeBackup.COMPLETO), p.devido(List.of(completo, inc), seg.plusDays(7), FUSO),
                "o completo tem 7 dias");
        assertEquals(Optional.of(TipoDeBackup.COMPLETO), p.devido(List.of(inc), seg.plusDays(2), FUSO),
                "incremental sem completo não serve de base");
    }

    @Test
    void retencaoDe30DiasE12Meses() {
        // Um ano e meio de backups diários: completo aos domingos, incremental nos outros dias.
        LocalDate inicio = LocalDate.of(2025, 6, 1);
        LocalDate hoje = LocalDate.of(2026, 12, 18);
        List<ManifestoDeBackup> todos = new ArrayList<>();
        ManifestoDeBackup base = null;
        for (LocalDate d = inicio; !d.isAfter(hoje); d = d.plusDays(1)) {
            boolean completo = base == null || d.getDayOfWeek() == java.time.DayOfWeek.SUNDAY;
            ManifestoDeBackup m = backup(d, completo ? TipoDeBackup.COMPLETO : TipoDeBackup.INCREMENTAL,
                    completo ? null : base);
            if (completo) {
                base = m;
            }
            todos.add(m);
        }
        Set<String> sai = p.descartaveis(todos, hoje, FUSO);
        List<ManifestoDeBackup> ficam = todos.stream().filter(m -> !sai.contains(m.id())).toList();
        Map<String, ManifestoDeBackup> porId = new HashMap<>();
        ficam.forEach(m -> porId.put(m.id(), m));

        LocalDate limite = hoje.minusDays(30);
        for (ManifestoDeBackup m : todos) {
            if (!PoliticaDeBackup.dia(m, FUSO).isBefore(limite)) {
                assertFalse(sai.contains(m.id()), "os últimos 30 dias ficam");
            }
        }
        for (ManifestoDeBackup m : ficam) {
            if (m.baseId() != null) {
                assertTrue(porId.containsKey(m.baseId()), "todo incremental guardado tem o seu completo");
            }
        }
        List<ManifestoDeBackup> antigos = ficam.stream()
                .filter(m -> PoliticaDeBackup.dia(m, FUSO).isBefore(limite.minusDays(7))).toList();
        assertTrue(antigos.stream().allMatch(m -> m.tipo() == TipoDeBackup.COMPLETO), "fora dos 30 dias, só completos");
        List<YearMonth> meses = antigos.stream().map(m -> YearMonth.from(PoliticaDeBackup.dia(m, FUSO))).toList();
        assertEquals(meses.stream().distinct().count(), meses.size(), "um por mês");
        assertTrue(meses.stream().allMatch(m -> !m.isBefore(YearMonth.of(2026, 1))), "só os últimos 12 meses");
        assertTrue(meses.contains(YearMonth.of(2026, 1)) && meses.contains(YearMonth.of(2026, 10)));
        assertFalse(ficam.isEmpty());
        assertTrue(sai.size() > 400);
    }

    @Test
    void oMaisRecenteNuncaSai() {
        ManifestoDeBackup velho = backup(LocalDate.of(2020, 1, 5), TipoDeBackup.COMPLETO, null);
        ManifestoDeBackup inc = backup(LocalDate.of(2020, 1, 6), TipoDeBackup.INCREMENTAL, velho);
        assertEquals(Set.of(), p.descartaveis(List.of(velho, inc), LocalDate.of(2026, 12, 18), FUSO),
                "o mais recente e a sua base ficam, mesmo antigos");
    }

    @Test
    void cadeiaDeRestauracao() {
        ManifestoDeBackup completo = backup(LocalDate.of(2026, 12, 13), TipoDeBackup.COMPLETO, null);
        ManifestoDeBackup inc = backup(LocalDate.of(2026, 12, 14), TipoDeBackup.INCREMENTAL, completo);
        assertEquals(List.of(completo), PoliticaDeBackup.cadeia(completo, List.of(completo, inc)));
        assertEquals(List.of(completo, inc), PoliticaDeBackup.cadeia(inc, List.of(inc, completo)));
        assertThrows(BackupInvalido.class, () -> PoliticaDeBackup.cadeia(inc, List.of(inc)));
    }

    @Test
    void manifestoIdaEVolta() {
        ManifestoDeBackup completo = backup(LocalDate.of(2026, 12, 13), TipoDeBackup.COMPLETO, null);
        ManifestoDeBackup inc = backup(LocalDate.of(2026, 12, 14), TipoDeBackup.INCREMENTAL, completo);
        assertEquals(inc, ManifestoDeBackup.ler(inc.texto()));
        assertEquals(completo, ManifestoDeBackup.ler(completo.texto()));
        assertEquals(1, inc.contidosAqui().size());
        assertEquals(1, inc.naBase().size());
        assertEquals(30, completo.tamanhoDosDocumentosAqui());
        assertThrows(BackupInvalido.class, () -> ManifestoDeBackup.ler("qualquer coisa"));
        assertThrows(BackupInvalido.class, () -> ManifestoDeBackup.ler(inc.texto().replace("tipo=INCREMENTAL", "tipo=COMPLETO")),
                "completo não tem base");
        assertThrows(BackupInvalido.class, () -> ManifestoDeBackup.ler(inc.texto().replace(" 20 ", " -1 ")));
        String outro = UUID.randomUUID().toString();
        assertThrows(BackupInvalido.class, () -> ManifestoDeBackup.ler(
                inc.texto().replace(" " + completo.id(), " " + outro)), "PDF num terceiro backup");
    }

    @Test
    void regraConfiguravelDentroDosLimites() {
        assertThrows(gestormaterias.dominio.ErroDeDominio.class, () -> new PoliticaDeBackup(0, 30, 12));
        assertThrows(gestormaterias.dominio.ErroDeDominio.class, () -> new PoliticaDeBackup(32, 30, 12));
        assertThrows(gestormaterias.dominio.ErroDeDominio.class, () -> new PoliticaDeBackup(7, 6, 12),
                "menos de uma semana de guarda");
        assertThrows(gestormaterias.dominio.ErroDeDominio.class, () -> new PoliticaDeBackup(7, 3651, 12));
        assertThrows(gestormaterias.dominio.ErroDeDominio.class, () -> new PoliticaDeBackup(7, 30, -1));
        assertThrows(gestormaterias.dominio.ErroDeDominio.class, () -> new PoliticaDeBackup(7, 30, 121));
        PoliticaDeBackup q = new PoliticaDeBackup(1, 7, 0);
        assertEquals(q, PoliticaDeBackup.deConfiguracao(q.paraConfiguracao()));
        assertEquals("7 30 12", PoliticaDeBackup.PADRAO.paraConfiguracao());
        assertThrows(IllegalArgumentException.class, () -> PoliticaDeBackup.deConfiguracao("7 30"));
        assertEquals("completo a cada 7 dias, incremental nos demais; guarda todos os backups de 30 dias "
                + "e o último completo de cada mês por 12 meses", PoliticaDeBackup.PADRAO.descricao());
        assertEquals("completo todos os dias; guarda todos os backups de 7 dias sem guarda mensal", q.descricao());
    }

    @Test
    void completoDiarioESemGuardaMensal() {
        PoliticaDeBackup q = new PoliticaDeBackup(1, 7, 0);
        LocalDate seg = LocalDate.of(2026, 12, 14);
        ManifestoDeBackup c = backup(seg, TipoDeBackup.COMPLETO, null);
        assertEquals(Optional.of(TipoDeBackup.COMPLETO), q.devido(List.of(c), seg.plusDays(1), FUSO));
        List<ManifestoDeBackup> todos = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            todos.add(backup(seg.minusDays(i), TipoDeBackup.COMPLETO, null));
        }
        Set<String> fora = q.descartaveis(todos, seg, FUSO);
        assertEquals(60 - 8, fora.size(), "só os de hoje e dos 7 dias anteriores ficam, sem os mensais");
    }
}

package com.askarev.misfinanzas;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;
import org.junit.Test;

/** Lo que muestra el widget «Para gastar» con distintas cuentas del mes. */
public class WidgetModelTest {

    // Noviembre como en las pruebas de la app: 45 % de 2.880,57 = 1.296,26; gastado 500,
    // y un gasto fijo de 120 que aún no llega → quedan 676,26
    private static final String NOVEMBER =
        "{\"v\":1,\"pending\":0,\"months\":[" +
        "{\"key\":\"2026-11\",\"pct\":45,\"base\":2880.57,\"spent\":500,\"fixedToCome\":120}," +
        "{\"key\":\"2026-12\",\"pct\":45,\"base\":2880.57,\"spent\":0,\"fixedToCome\":620}]}";

    private static final List<WidgetModel.Notice> NONE = Collections.emptyList();

    private static WidgetModel november(int day, List<WidgetModel.Notice> unsynced) {
        return WidgetModel.compute(WidgetModel.Snapshot.parse(NOVEMBER), unsynced, 2026, 11, day, 30);
    }

    @Test
    public void showsWhatIsLeftAndHowMuchPerDay() {
        WidgetModel m = november(11, NONE);
        assertEquals(WidgetModel.OK, m.state);
        assertEquals("PARA GASTAR EN NOVIEMBRE", m.title);
        assertEquals("Bs. 676,26", m.main);
        // Del 11 al 30 quedan 20 días
        assertEquals("Bs. 33,81 por día · 20 días", m.footer);
        // (500 + 120) / 1.296,26
        assertEquals(478, m.progress);
        assertEquals(0, m.pending);
        assertEquals(
            "para gastar en noviembre: te quedan Bs. 676,26. Bs. 33,81 por día · 20 días",
            m.description()
        );
    }

    @Test
    public void onTheLastDayThereIsNoPerDayAmount() {
        assertEquals("Hoy es el último día del mes", november(30, NONE).footer);
    }

    @Test
    public void paymentsTheAppHasNotSeenAreSubtractedAndCountedForReview() {
        List<WidgetModel.Notice> unsynced = Arrays.asList(
            new WidgetModel.Notice("2026-11", 76.26, false),
            // Lo que entra cuenta cuando se revisa en la app (puede ser el sueldo ya anotado como fijo)
            new WidgetModel.Notice("2026-11", 2880.57, true),
            // Un pago de otro mes no cambia lo de este
            new WidgetModel.Notice("2026-10", 50, false)
        );
        WidgetModel m = november(11, unsynced);
        assertEquals("Bs. 600,00", m.main);
        assertEquals("Bs. 30,00 por día · 20 días", m.footer);
        assertEquals(3, m.pending);
    }

    @Test
    public void pendingFromTheAppAndNewNoticesAddUp() {
        String json = NOVEMBER.replace("\"pending\":0", "\"pending\":2");
        WidgetModel m = WidgetModel.compute(
            WidgetModel.Snapshot.parse(json),
            Collections.singletonList(new WidgetModel.Notice("2026-11", 10, false)),
            2026,
            11,
            11,
            30
        );
        assertEquals(3, m.pending);
        assertEquals(
            "para gastar en noviembre: te quedan Bs. 666,26. Bs. 33,31 por día · 20 días. 3 movimientos por revisar",
            m.description()
        );
    }

    @Test
    public void warnsWhenLittleIsLeft() {
        // 45 % de 1.000 = 450; gastado 400 → quedan 50 (89 % usado)
        WidgetModel m = compute("{\"months\":[{\"key\":\"2026-11\",\"pct\":45,\"base\":1000,\"spent\":400,\"fixedToCome\":0}]}", 11);
        assertEquals(WidgetModel.WARN, m.state);
        assertEquals("Bs. 50,00", m.main);
        assertEquals(889, m.progress);
    }

    @Test
    public void saysWhenTheMonthIsOverBudget() {
        WidgetModel m = compute("{\"months\":[{\"key\":\"2026-11\",\"pct\":45,\"base\":1000,\"spent\":520.5,\"fixedToCome\":0}]}", 11);
        assertEquals(WidgetModel.OVER, m.state);
        assertEquals("−Bs. 70,50", m.main);
        assertEquals("Te pasaste del 45 % para gastos", m.footer);
        assertEquals(WidgetModel.PROGRESS_MAX, m.progress);
        assertEquals("para gastar en noviembre: te pasaste por Bs. 70,50. Te pasaste del 45 % para gastos", m.description());
    }

    @Test
    public void bigAmountsUseThousandsSeparators() {
        WidgetModel m = compute("{\"months\":[{\"key\":\"2026-11\",\"pct\":70,\"base\":12000,\"spent\":0,\"fixedToCome\":0}]}", 1);
        assertEquals("Bs. 8.400,00", m.main);
        assertEquals("Bs. 280,00 por día · 30 días", m.footer);
    }

    @Test
    public void whenTheMonthChangesItUsesTheNextMonthTheAppPrepared() {
        // 1 de diciembre sin abrir la app: sueldo fijo por llegar y gastos fijos por 620
        WidgetModel m = WidgetModel.compute(WidgetModel.Snapshot.parse(NOVEMBER), NONE, 2026, 12, 1, 31);
        assertEquals("PARA GASTAR EN DICIEMBRE", m.title);
        assertEquals("Bs. 676,26", m.main);
        assertEquals("Bs. 21,81 por día · 31 días", m.footer);
    }

    @Test
    public void asksToOpenTheAppWhenItKnowsNothingOfThisMonth() {
        WidgetModel m = WidgetModel.compute(WidgetModel.Snapshot.parse(NOVEMBER), NONE, 2027, 1, 5, 31);
        assertEquals(WidgetModel.INFO, m.state);
        assertEquals("PARA GASTAR EN ENERO", m.title);
        assertEquals("Toca para actualizar", m.main);
        assertEquals("", m.footer);
    }

    @Test
    public void withoutDataItAsksToOpenTheApp() {
        WidgetModel m = WidgetModel.compute(null, Collections.singletonList(new WidgetModel.Notice("2026-11", 10, false)), 2026, 11, 11, 30);
        assertEquals(WidgetModel.INFO, m.state);
        assertEquals("MIS FINANZAS", m.title);
        assertEquals("Abre la app para ver cuánto te queda este mes.", m.main);
        assertEquals(1, m.pending);
    }

    @Test
    public void withoutIncomeItExplainsWhatToWriteDown() {
        WidgetModel m = compute("{\"months\":[{\"key\":\"2026-11\",\"pct\":45,\"base\":0,\"spent\":50,\"fixedToCome\":0}]}", 11);
        assertEquals(WidgetModel.INFO, m.state);
        assertEquals("Anota lo que ganas este mes para ver cuánto te queda.", m.main);
    }

    @Test
    public void ignoresBrokenData() {
        assertNull(WidgetModel.Snapshot.parse(null));
        assertNull(WidgetModel.Snapshot.parse(""));
        assertNull(WidgetModel.Snapshot.parse("{no es json"));
        assertNull(WidgetModel.Snapshot.parse("{\"v\":1}"));
        // Un mes con datos raros se descarta; el resto sirve
        WidgetModel.Snapshot s = WidgetModel.Snapshot.parse(
            "{\"pending\":-3,\"months\":[{\"key\":\"noviembre\",\"pct\":45,\"base\":1,\"spent\":0,\"fixedToCome\":0}," +
            "{\"key\":\"2026-11\",\"pct\":45,\"base\":\"mucho\",\"spent\":0,\"fixedToCome\":0}," +
            "{\"key\":\"2026-12\",\"pct\":45,\"base\":1000,\"spent\":0,\"fixedToCome\":0}]}"
        );
        assertEquals(0, s.pending);
        assertEquals(1, s.months.size());
        assertEquals("2026-12", s.months.get(0).key);
    }

    @Test
    public void percentagesWithDecimals() {
        WidgetModel m = compute("{\"months\":[{\"key\":\"2026-11\",\"pct\":45.5,\"base\":1000,\"spent\":500,\"fixedToCome\":0}]}", 11);
        assertEquals("Te pasaste del 45,5 % para gastos", m.footer);
    }

    @Test
    public void monthOfANoticeFollowsThePhoneClock() {
        TimeZone laPaz = TimeZone.getTimeZone("America/La_Paz");
        // 30/11 a las 23:30 en Bolivia ya es 1/12 en UTC
        long lateNovember = 1796095800000L; // 2026-12-01T03:30:00Z
        assertEquals("2026-11", WidgetModel.monthKey(lateNovember, laPaz));
        assertEquals("2026-12", WidgetModel.monthKey(lateNovember, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void amountsLookLikeInTheApp() {
        assertEquals("Bs. 1.296,26", Money.format(1296.26));
        assertEquals("Bs. 0,50", Money.format(0.5));
        assertEquals("Bs. 33,81", Money.format(676.26 / 20));
    }

    private static WidgetModel compute(String json, int day) {
        return WidgetModel.compute(WidgetModel.Snapshot.parse(json), NONE, 2026, 11, day, 30);
    }
}

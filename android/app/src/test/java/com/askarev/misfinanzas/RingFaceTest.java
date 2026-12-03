package com.askarev.misfinanzas;

import static org.junit.Assert.assertEquals;

import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Lo que muestra el widget del anillo. */
public class RingFaceTest {

    private static final List<WidgetModel.Notice> NONE = Collections.emptyList();

    private static RingFace face(String month) {
        return RingFace.of(WidgetModel.compute(WidgetModel.Snapshot.parse("{\"months\":[" + month + "]}"), NONE, 2026, 11, 11, 30));
    }

    @Test
    public void halfSpentHalfLeft() {
        // Ganaste 2.000 y apartas la mitad para gastar: gastaste 500, quedan 500
        RingFace f = face("{\"key\":\"2026-11\",\"pct\":50,\"base\":2000,\"spent\":500,\"fixedToCome\":0}");
        assertEquals(RingFace.OK, f.state);
        assertEquals("Para gastar", f.label);
        assertEquals("Bs. 500", f.amount);
        assertEquals("Gastado Bs. 500", f.sub);
        assertEquals(0.5f, f.spent, 1e-6);
        assertEquals(0f, f.fixed, 1e-6);
    }

    @Test
    public void fixedExpensesStillToComeAreSetApart() {
        // 45 % de 2.880,57 = 1.296,26; gastado 500 y 120 de fijos por llegar → quedan 676,26
        RingFace f = face("{\"key\":\"2026-11\",\"pct\":45,\"base\":2880.57,\"spent\":500,\"fixedToCome\":120}");
        assertEquals("Bs. 676", f.amount);
        assertEquals("Gastado Bs. 500", f.sub);
        assertEquals(500 / 1296.26, f.spent, 1e-4);
        assertEquals(120 / 1296.26, f.fixed, 1e-4);
    }

    @Test
    public void overBudgetIsRed() {
        RingFace f = face("{\"key\":\"2026-11\",\"pct\":50,\"base\":2000,\"spent\":1070.4,\"fixedToCome\":0}");
        assertEquals(RingFace.OVER, f.state);
        assertEquals("Te pasaste", f.label);
        assertEquals("−Bs. 70", f.amount);
        assertEquals("Gastado Bs. 1.070", f.sub);
    }

    @Test
    public void paymentsTheAppHasNotSeenCountAsSpent() {
        RingFace f = RingFace.of(WidgetModel.compute(
            WidgetModel.Snapshot.parse("{\"pending\":1,\"months\":[{\"key\":\"2026-11\",\"pct\":50,\"base\":2000,\"spent\":500,\"fixedToCome\":0}]}"),
            Collections.singletonList(new WidgetModel.Notice("2026-11", 100, false)),
            2026, 11, 11, 30
        ));
        assertEquals("Bs. 400", f.amount);
        assertEquals("Gastado Bs. 600", f.sub);
        assertEquals(2, f.pending);
    }

    @Test
    public void shortMessagesWhenThereIsNoFigure() {
        assertEquals("Abre la app", RingFace.of(WidgetModel.compute(null, NONE, 2026, 11, 11, 30)).amount);
        RingFace noIncome = face("{\"key\":\"2026-11\",\"pct\":50,\"base\":0,\"spent\":10,\"fixedToCome\":0}");
        assertEquals(RingFace.INFO, noIncome.state);
        assertEquals("Anota tus\ningresos", noIncome.amount);
        assertEquals("Toca para\nactualizar", face("{\"key\":\"2026-09\",\"pct\":50,\"base\":2000,\"spent\":0,\"fixedToCome\":0}").amount);
    }

    @Test
    public void wholeAmounts() {
        assertEquals("Bs. 1.296", Money.whole(1296.26));
        assertEquals("Bs. 677", Money.whole(676.5));
        assertEquals("Bs. 0", Money.whole(0.2));
    }
}

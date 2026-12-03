package com.askarev.misfinanzas;

/**
 * Lo que muestra el widget del anillo (RingWidget). Está separado de Android para poder probarlo.
 *
 * El anillo es lo que hay para gastar en el mes: en amarillo lo que ya se gastó (y, más tenue,
 * los gastos fijos que aún no llegan), en verde lo que queda. Si te pasaste, todo en rojo. En el
 * centro, lo que queda: en verde, o en rojo si te pasaste.
 */
final class RingFace {

    static final int OK = 0;
    static final int OVER = 1;
    /** Sin cifra: el anillo va en gris con un mensaje corto. */
    static final int INFO = 2;

    final int state;
    /** Texto chico de arriba ("Para gastar"); vacío si no hay. */
    final String label;
    /** La cifra del centro, o el mensaje si el estado es INFO (puede tener saltos de línea). */
    final String amount;
    /** Texto chico de abajo ("Gastado Bs. 500"); vacío si no hay. */
    final String sub;
    /** Parte del anillo ya gastada y parte separada para gastos fijos que faltan (de 0 a 1). */
    final float spent, fixed;
    final int pending;
    /** Para el lector de pantalla. */
    final String description;

    private RingFace(int state, String label, String amount, String sub, float spent, float fixed, int pending, String description) {
        this.state = state;
        this.label = label;
        this.amount = amount;
        this.sub = sub;
        this.spent = spent;
        this.fixed = fixed;
        this.pending = pending;
        this.description = description;
    }

    static RingFace of(WidgetModel m) {
        if (m.state == WidgetModel.INFO) {
            String text;
            if (m.info == WidgetModel.STALE) text = "Toca para\nactualizar";
            else if (m.info == WidgetModel.NO_INCOME) text = "Anota tus\ningresos";
            else text = "Abre la app";
            return new RingFace(INFO, "", text, "", 0, 0, m.pending, m.description());
        }
        String spentText = "Gastado " + Money.whole(m.spent);
        if (m.state == WidgetModel.OVER) {
            return new RingFace(OVER, "Te pasaste", "−" + Money.whole(-m.remaining), spentText, 1, 0, m.pending, describe(m, spentText));
        }
        float spent = 0, fixed = 0;
        if (m.allowance > 0) {
            spent = clamp((float) (m.spent / m.allowance));
            fixed = clamp((float) (m.fixedToCome / m.allowance));
            if (spent + fixed > 1) fixed = 1 - spent;
        }
        return new RingFace(OK, "Para gastar", Money.whole(m.remaining), spentText, spent, fixed, m.pending, describe(m, spentText));
    }

    private static String describe(WidgetModel m, String spentText) {
        return m.description() + ". " + spentText;
    }

    private static float clamp(float f) {
        return Float.isNaN(f) ? 0 : Math.max(0, Math.min(1, f));
    }
}

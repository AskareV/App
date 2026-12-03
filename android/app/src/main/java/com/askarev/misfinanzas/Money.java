package com.askarev.misfinanzas;

import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Montos como los muestra la app: "Bs. 1.296,26" (fmtMoney en www/index.html). */
final class Money {

    private static final Locale BOLIVIA = Locale.forLanguageTag("es-BO");

    private Money() {}

    static String format(double value) {
        // NumberFormat no se puede compartir entre hilos: se crea uno cada vez
        NumberFormat f = NumberFormat.getNumberInstance(BOLIVIA);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        f.setRoundingMode(RoundingMode.HALF_UP);
        return "Bs. " + f.format(value);
    }

    /** Sin centavos, para el anillo: "Bs. 1.296". */
    static String whole(double value) {
        NumberFormat f = NumberFormat.getNumberInstance(BOLIVIA);
        f.setMaximumFractionDigits(0);
        f.setRoundingMode(RoundingMode.HALF_UP);
        return "Bs. " + f.format(value);
    }
}

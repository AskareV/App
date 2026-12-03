package com.askarev.misfinanzas;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Lo que muestra el widget «Para gastar». Está separado de Android para poder probarlo.
 *
 * La app le pasa la cuenta del mes (la misma que su tarjeta «Para gastar») y la del mes
 * siguiente, por si el mes cambia sin que se abra la app: ver widgetSnapshot() en
 * www/index.html. Aquí se descuentan los pagos que el banco avisó y la app todavía no
 * procesó, y se reparte lo que queda entre los días que faltan.
 */
final class WidgetModel {

    static final int OK = 0;
    /** Queda poco: ya se usó el 85 % o más (como en la app). */
    static final int WARN = 1;
    static final int OVER = 2;
    /** Sin cifra: hay que abrir la app, o no hay ingresos en el mes. */
    static final int INFO = 3;

    static final double WARN_RATIO = 0.85;
    static final int PROGRESS_MAX = 1000;

    private static final Locale SPANISH = Locale.forLanguageTag("es");
    private static final String[] MONTHS = {
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    };
    private static final Pattern MONTH_KEY = Pattern.compile("\\d{4}-\\d{2}");

    final int state;
    final String title;
    /** La cifra grande, o un mensaje si el estado es INFO. */
    final String main;
    /** Línea de abajo; vacía si no hay. */
    final String footer;
    /** Parte de lo disponible ya usada, de 0 a PROGRESS_MAX. */
    final int progress;
    /** Movimientos por revisar en la app. */
    final int pending;
    /** Por qué no hay cifra (si el estado es INFO): NO_DATA, STALE o NO_INCOME. */
    final int info;
    /** Las cuentas del mes (en cero si el estado es INFO). */
    final double allowance, spent, fixedToCome, remaining;

    static final int NO_DATA = 1;
    static final int STALE = 2;
    static final int NO_INCOME = 3;

    private WidgetModel(int state, String title, String main, String footer, int progress, int pending) {
        this(state, title, main, footer, progress, pending, 0, 0, 0, 0, 0);
    }

    private WidgetModel(
        int state, String title, String main, String footer, int progress, int pending,
        int info, double allowance, double spent, double fixedToCome, double remaining
    ) {
        this.state = state;
        this.title = title.toUpperCase(SPANISH);
        this.main = main;
        this.footer = footer;
        this.progress = progress;
        this.pending = pending;
        this.info = info;
        this.allowance = allowance;
        this.spent = spent;
        this.fixedToCome = fixedToCome;
        this.remaining = remaining;
    }

    private static WidgetModel info(int reason, String title, String main, int pending) {
        return new WidgetModel(INFO, title, main, "", 0, pending, reason, 0, 0, 0, 0);
    }

    /** Lo mismo en una frase, para quien usa el lector de pantalla. */
    String description() {
        StringBuilder s = new StringBuilder(title.toLowerCase(SPANISH)).append(": ");
        if (state == INFO) s.append(main);
        else if (state == OVER) s.append("te pasaste por ").append(main.substring(1));
        else s.append("te quedan ").append(main);
        if (!footer.isEmpty()) s.append(". ").append(footer);
        if (pending > 0) s.append(". ").append(pending).append(pending == 1 ? " movimiento" : " movimientos").append(" por revisar");
        return s.toString();
    }

    /** Un aviso del banco que la app todavía no convirtió en movimiento. */
    static final class Notice {

        /** Mes del aviso, "AAAA-MM". */
        final String month;
        final double amount;
        final boolean incoming;

        Notice(String month, double amount, boolean incoming) {
            this.month = month;
            this.amount = amount;
            this.incoming = incoming;
        }
    }

    /** La cuenta de un mes tal como la hace monthBudget() en la app. */
    static final class Month {

        final String key;
        final double pct;
        /** Ingresos del mes, contando los fijos que aún no llegan. */
        final double base;
        /** Gastado en el mes, sin diezmo ni préstamos. */
        final double spent;
        /** Gastos fijos del mes que todavía no se anotaron. */
        final double fixedToCome;

        Month(String key, double pct, double base, double spent, double fixedToCome) {
            this.key = key;
            this.pct = pct;
            this.base = base;
            this.spent = spent;
            this.fixedToCome = fixedToCome;
        }
    }

    /** Lo último que mandó la app. */
    static final class Snapshot {

        final int pending;
        final List<Month> months;

        Snapshot(int pending, List<Month> months) {
            this.pending = pending;
            this.months = months;
        }

        Month month(String key) {
            for (Month m : months) if (m.key.equals(key)) return m;
            return null;
        }

        /** Devuelve null si no hay nada guardado o no se entiende. */
        static Snapshot parse(String json) {
            if (json == null || json.isEmpty()) return null;
            try {
                JSONObject root = new JSONObject(json);
                JSONArray list = root.optJSONArray("months");
                if (list == null) return null;
                List<Month> months = new ArrayList<>();
                for (int i = 0; i < list.length(); i++) {
                    JSONObject m = list.optJSONObject(i);
                    if (m == null) continue;
                    String key = m.optString("key");
                    double pct = m.optDouble("pct"), base = m.optDouble("base");
                    double spent = m.optDouble("spent"), fixedToCome = m.optDouble("fixedToCome");
                    if (!MONTH_KEY.matcher(key).matches() || !finite(pct, base, spent, fixedToCome)) continue;
                    months.add(new Month(key, pct, base, spent, fixedToCome));
                }
                return new Snapshot(Math.max(0, root.optInt("pending", 0)), Collections.unmodifiableList(months));
            } catch (JSONException e) {
                return null;
            }
        }

        private static boolean finite(double... values) {
            for (double v : values) if (Double.isNaN(v) || Double.isInfinite(v)) return false;
            return true;
        }
    }

    /**
     * @param snapshot lo último que mandó la app (null si nunca mandó nada)
     * @param unsynced avisos del banco que la app aún no procesó
     * @param month de 1 a 12
     */
    static WidgetModel compute(Snapshot snapshot, List<Notice> unsynced, int year, int month, int day, int daysInMonth) {
        String key = monthKey(year, month);
        String title = "Para gastar en " + MONTHS[month - 1];

        // Los avisos sin procesar se verán en «por revisar». Lo que salió se descuenta ya; lo que
        // entró cuenta cuando se revisa en la app (puede ser el sueldo, que ya cuenta como fijo,
        // o dinero que pasaste entre tus cuentas), igual que en la tarjeta de la app.
        int detected = 0;
        double detectedSpent = 0;
        if (unsynced != null) {
            for (Notice n : unsynced) {
                detected++;
                if (!n.incoming && key.equals(n.month)) detectedSpent += n.amount;
            }
        }

        if (snapshot == null) {
            return info(NO_DATA, "Mis Finanzas", "Abre la app para ver cuánto te queda este mes.", detected);
        }
        int pending = snapshot.pending + detected;
        Month m = snapshot.month(key);
        if (m == null) {
            // La app no se abrió desde hace más de un mes: no sabe los ingresos de este
            return info(STALE, title, "Toca para actualizar", pending);
        }
        if (m.base <= 0) {
            return info(NO_INCOME, title, "Anota lo que ganas este mes para ver cuánto te queda.", pending);
        }

        double allowance = round2(m.base * m.pct / 100);
        double spent = round2(m.spent + detectedSpent);
        double remaining = round2(allowance - spent - m.fixedToCome);
        double ratio = allowance > 0 ? (spent + m.fixedToCome) / allowance : 1;
        int progress = (int) Math.round(Math.max(0, Math.min(1, ratio)) * PROGRESS_MAX);

        if (remaining < 0) {
            return new WidgetModel(OVER, title, "−" + Money.format(-remaining), "Te pasaste del " + percent(m.pct) + " para gastos", progress, pending,
                0, allowance, spent, m.fixedToCome, remaining);
        }
        int daysLeft = daysInMonth - day + 1;
        String footer = daysLeft > 1
            ? Money.format(remaining / daysLeft) + " por día · " + daysLeft + " días"
            : "Hoy es el último día del mes";
        return new WidgetModel(ratio >= WARN_RATIO ? WARN : OK, title, Money.format(remaining), footer, progress, pending,
            0, allowance, spent, m.fixedToCome, remaining);
    }

    static String monthKey(int year, int month) {
        return String.format(Locale.ROOT, "%04d-%02d", year, month);
    }

    /** Mes de un momento según la hora del teléfono (de noche en Bolivia, en UTC ya es mañana). */
    static String monthKey(long when, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(when);
        return monthKey(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
    }

    /** Igual que round2() de la app. */
    static double round2(double n) {
        return Math.round(n * 100) / 100.0;
    }

    private static String percent(double pct) {
        if (pct == Math.rint(pct)) return (long) pct + " %";
        return String.format(SPANISH, "%.1f %%", pct);
    }
}

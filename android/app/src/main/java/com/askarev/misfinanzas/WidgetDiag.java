package com.askarev.misfinanzas;

import android.content.Context;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Qué pasó la última vez que se intentó dibujar cada widget, para verlo en ⚙ (detalle técnico).
 * Sirve para saber si el problema está en la app o en la pantalla de inicio del teléfono.
 */
final class WidgetDiag {

    private static final String PREFS = "budget_widget";

    private WidgetDiag() {}

    static void ok(Context context, String which, int count) {
        put(context, which, time() + " · enviado a " + count + (count == 1 ? " widget" : " widgets"));
    }

    /** Android dice que no hay ninguno puesto. */
    static void none(Context context, String which) {
        put(context, which, time() + " · Android dice que no hay ninguno puesto");
    }

    static void skipped(Context context, String which) {
        put(context, which, time() + " · sin cambios");
    }

    static void error(Context context, String which, Throwable e) {
        StringBuilder s = new StringBuilder(time()).append(" · ERROR ").append(e.getClass().getName());
        if (e.getMessage() != null) s.append(": ").append(e.getMessage());
        StackTraceElement[] trace = e.getStackTrace();
        for (int i = 0; i < trace.length && i < 6; i++) s.append("\n  en ").append(trace[i]);
        Throwable cause = e.getCause();
        if (cause != null) s.append("\n  causa: ").append(cause);
        put(context, which, s.toString());
    }

    static String read(Context context, String which) {
        return prefs(context).getString("diag_" + which, "");
    }

    private static void put(Context context, String which, String text) {
        try {
            prefs(context).edit().putString("diag_" + which, text).apply();
        } catch (RuntimeException ignored) {
            // Es solo informativo
        }
    }

    private static android.content.SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String time() {
        return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT).format(new Date());
    }
}

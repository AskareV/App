package com.askarev.misfinanzas;

import android.content.Context;
import android.os.Build;
import android.os.Process;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Si la app se cierra por un error, guarda qué pasó para mostrarlo la próxima vez que se abra
 * (y poder mandárselo a quien la arregla). Queda solo en el teléfono; no se envía a ningún lado.
 */
final class CrashLog {

    private static final String FILE = "ultimo_cierre.txt";
    private static final int MAX_CHARS = 20000;

    private CrashLog() {}

    /** Se llama al arrancar la app (MisFinanzasApp). */
    static void install(Context context) {
        Context app = context.getApplicationContext();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StringWriter trace = new StringWriter();
                error.printStackTrace(new PrintWriter(trace));
                save(app, "Error en el hilo «" + thread.getName() + "»:\n" + trace);
            } catch (Throwable ignored) {
                // Si no se puede guardar, que Android haga lo de siempre
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** Guarda un cierre que no es un error de Java (por ejemplo, el WebView que se cae una y otra vez). */
    static void save(Context context, String what) {
        StringBuilder s = new StringBuilder();
        s.append("Mis Finanzas · ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date())).append('\n');
        s.append("Compilación ").append(versionCode(context)).append(" · Android ").append(Build.VERSION.RELEASE)
            .append(" (API ").append(Build.VERSION.SDK_INT).append(") · ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append("\n\n");
        s.append(what).append("\n\n── Registro de la app ──\n").append(ownLog());
        String text = s.length() > MAX_CHARS ? s.substring(0, MAX_CHARS) : s.toString();
        try (FileOutputStream out = new FileOutputStream(file(context))) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // Nada más que hacer
        }
    }

    /** Lo guardado del último cierre, o null si no hay. */
    static String read(Context context) {
        File f = file(context);
        if (!f.isFile()) return null;
        StringBuilder s = new StringBuilder();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int n;
            while ((n = in.read(buf)) > 0 && s.length() < MAX_CHARS) s.append(buf, 0, n);
        } catch (Exception e) {
            return null;
        }
        return s.toString();
    }

    static void clear(Context context) {
        //noinspection ResultOfMethodCallIgnored
        file(context).delete();
    }

    private static File file(Context context) {
        return new File(context.getApplicationContext().getFilesDir(), FILE);
    }

    private static long versionCode(Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
        } catch (Exception e) {
            return -1;
        }
    }

    /** Las últimas líneas que escribió la propia app en el registro de Android (solo las suyas). */
    private static String ownLog() {
        java.lang.Process logcat = null;
        try {
            logcat = new ProcessBuilder("logcat", "-d", "-v", "time", "-t", "150", "--pid=" + Process.myPid())
                .redirectErrorStream(true)
                .start();
            StringBuilder s = new StringBuilder();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(logcat.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null && s.length() < MAX_CHARS / 2) s.append(line).append('\n');
            }
            return s.toString();
        } catch (Exception e) {
            return "(no se pudo leer)";
        } finally {
            if (logcat != null) logcat.destroy();
        }
    }
}

package com.askarev.misfinanzas;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.ArrayMap;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.SizeF;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Widget «Para gastar» de la pantalla de inicio: cuánto queda para gastar en el mes.
 *
 * Los datos están en la parte web, así que la app le manda un resumen cada vez que cambian
 * (BudgetWidgetPlugin). Cuando el banco avisa de un pago con la app cerrada, se descuenta en
 * el momento; y Android lo vuelve a dibujar cada hora para que «por día» siga al calendario.
 *
 * Si el widget queda bajo (o la letra del teléfono es grande) y no entra todo, se usa un
 * diseño compacto sin la línea de «por día».
 */
public class BudgetWidget extends AppWidgetProvider {

    private static final String TAG = "MisFinanzas";
    private static final String PREFS = "budget_widget";
    private static final String KEY_SNAPSHOT = "snapshot";
    static final int REQUEST_OPEN_ADD = 2001;
    static final int REQUEST_OPEN_REVIEW = 2002;
    /** Alto que se supone para el diseño completo si no se pudo medir (dp). */
    private static final float FALLBACK_FULL_HEIGHT_DP = 130;

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void saveSnapshot(Context c, String json) {
        prefs(c).edit().putString(KEY_SNAPSHOT, json).apply();
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context, manager, ids);
    }

    /** Cambió el tamaño del widget: puede tocar el otro diseño. */
    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        render(context, manager, new int[] { id });
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent == null ? null : intent.getAction();
        // Cambió la hora o la zona horaria, o se instaló una versión nueva de la app (también el anillo)
        if (
            Intent.ACTION_TIME_CHANGED.equals(action) ||
            Intent.ACTION_TIMEZONE_CHANGED.equals(action) ||
            Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
        ) {
            refreshAll(context);
        }
    }

    /** Vuelve a dibujar todos los widgets puestos, los dos tipos (si no hay ninguno, no hace nada). */
    static void refreshAll(Context context) {
        // Se mide el diseño con vistas de verdad: mejor en el hilo principal
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Context app = context.getApplicationContext();
            new Handler(Looper.getMainLooper()).post(() -> refreshAll(app));
            return;
        }
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return;
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, BudgetWidget.class));
            if (ids != null && ids.length > 0) render(context, manager, ids);
            else WidgetDiag.none(context, "budget");
        } catch (RuntimeException e) {
            Log.w(TAG, "No se pudo actualizar el widget", e);
        }
        RingWidget.refresh(context);
    }

    /** Cuántos widgets de un tipo hay puestos en la pantalla de inicio. */
    static int count(Context context, Class<?> provider) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return 0;
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, provider));
            return ids == null ? 0 : ids.length;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static void render(Context context, AppWidgetManager manager, int[] ids) {
        try {
            WidgetModel model = currentModel(context);
            RemoteViews full = views(context, model, R.layout.widget_budget, true);
            RemoteViews compact = views(context, model, R.layout.widget_budget_compact, false);
            float fullHeight = fullHeightDp(context, model);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12 o más elige solo según el tamaño del widget
                Map<SizeF, RemoteViews> sizes = new ArrayMap<>();
                sizes.put(new SizeF(0, 0), compact);
                sizes.put(new SizeF(0, fullHeight), full);
                manager.updateAppWidget(ids, new RemoteViews(sizes));
                WidgetDiag.ok(context, "budget", ids.length);
            } else {
                for (int id : ids) {
                    // En vertical, el alto del widget es el máximo que informa la pantalla de inicio
                    int height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                    manager.updateAppWidget(id, height > 0 && height < fullHeight ? compact : full);
                }
                WidgetDiag.ok(context, "budget", ids.length);
            }
        } catch (Throwable e) {
            // Nunca debe cerrar la app: a lo sumo el widget queda como estaba
            Log.w(TAG, "No se pudo dibujar el widget", e);
            WidgetDiag.error(context, "budget", e);
        }
    }

    static WidgetModel currentModel(Context context) {
        Calendar now = Calendar.getInstance();
        return WidgetModel.compute(
            WidgetModel.Snapshot.parse(prefs(context).getString(KEY_SNAPSHOT, null)),
            unsynced(context, now.getTimeZone()),
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH),
            now.getActualMaximum(Calendar.DAY_OF_MONTH)
        );
    }

    /**
     * Alto (dp) que necesita el diseño completo con la letra y el tamaño de letra de este
     * teléfono: se dibuja aquí mismo y se mide. Las líneas no se parten, así que el ancho no
     * cambia el alto.
     */
    private static float fullHeightDp(Context context, WidgetModel model) {
        try {
            // Sin acciones al tocar: solo hace falta el tamaño
            View view = views(context, model, R.layout.widget_budget, true, false).apply(context, new FrameLayout(context));
            DisplayMetrics metrics = context.getResources().getDisplayMetrics();
            view.measure(
                View.MeasureSpec.makeMeasureSpec(Math.round(250 * metrics.density), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            );
            return view.getMeasuredHeight() / metrics.density;
        } catch (RuntimeException e) {
            Log.w(TAG, "No se pudo medir el widget", e);
            return FALLBACK_FULL_HEIGHT_DP;
        }
    }

    private static RemoteViews views(Context context, WidgetModel model, int layout, boolean withFooter) {
        return views(context, model, layout, withFooter, true);
    }

    private static RemoteViews views(Context context, WidgetModel model, int layout, boolean withFooter, boolean clickable) {
        RemoteViews views = new RemoteViews(context.getPackageName(), layout);
        boolean info = model.state == WidgetModel.INFO;
        views.setTextViewText(R.id.widget_title, model.title);
        views.setViewVisibility(R.id.widget_amount, info ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.widget_message, info ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_bars, info ? View.GONE : View.VISIBLE);
        if (info) {
            views.setTextViewText(R.id.widget_message, model.main);
        } else {
            views.setTextViewText(R.id.widget_amount, model.main);
            views.setTextColor(R.id.widget_amount, ContextCompat.getColor(context, amountColor(model.state)));
            // Una barra por color: Android viejo no deja cambiar el color de una desde aquí
            showBar(views, R.id.widget_bar_ok, model.state == WidgetModel.OK, model.progress);
            showBar(views, R.id.widget_bar_warn, model.state == WidgetModel.WARN, model.progress);
            showBar(views, R.id.widget_bar_over, model.state == WidgetModel.OVER, model.progress);
        }
        if (withFooter) {
            views.setTextViewText(R.id.widget_footer, model.footer);
            views.setViewVisibility(R.id.widget_footer, model.footer.isEmpty() ? View.GONE : View.VISIBLE);
        }
        views.setTextViewText(R.id.widget_badge, "🔔 " + model.pending);
        views.setViewVisibility(R.id.widget_badge, model.pending > 0 ? View.VISIBLE : View.GONE);
        views.setContentDescription(android.R.id.background, model.description());

        if (clickable) {
            // Tocar el widget abre «+ Agregar» en Mis Gastos; tocar la campana, lo que hay por revisar
            views.setOnClickPendingIntent(
                android.R.id.background,
                openApp(context, REQUEST_OPEN_ADD, BudgetWidgetPlugin.ACTION_ADD, BudgetWidgetPlugin.EXTRA_OPEN_ADD)
            );
            views.setOnClickPendingIntent(
                R.id.widget_badge,
                openApp(context, REQUEST_OPEN_REVIEW, PaymentAlert.ACTION_REVIEW, PaymentAlert.EXTRA_OPEN_REVIEW)
            );
        }
        return views;
    }

    private static int amountColor(int state) {
        if (state == WidgetModel.OVER) return R.color.widget_over;
        if (state == WidgetModel.WARN) return R.color.widget_warn;
        return R.color.widget_ok;
    }

    private static void showBar(RemoteViews views, int id, boolean show, int progress) {
        views.setViewVisibility(id, show ? View.VISIBLE : View.GONE);
        if (show) views.setProgressBar(id, WidgetModel.PROGRESS_MAX, progress, false);
    }

    static PendingIntent openApp(Context c, int requestCode, String action, String extra) {
        Intent intent = new Intent(c, MainActivity.class)
            .setAction(action)
            .putExtra(extra, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Avisos del banco guardados que la app todavía no recogió. */
    private static List<WidgetModel.Notice> unsynced(Context context, TimeZone zone) {
        List<WidgetModel.Notice> notices = new ArrayList<>();
        JSONArray queue = CaptureStore.getQueue(context);
        for (int i = 0; i < queue.length(); i++) {
            JSONObject item = queue.optJSONObject(i);
            if (item == null) continue;
            NoticeAmount parsed = NoticeAmount.parse(item.optString("title"), item.optString("text"));
            // Sin monto en bolivianos la app tampoco lo anota
            if (parsed == null) continue;
            notices.add(new WidgetModel.Notice(WidgetModel.monthKey(item.optLong("when"), zone), parsed.amount, parsed.incoming));
        }
        return notices;
    }
}

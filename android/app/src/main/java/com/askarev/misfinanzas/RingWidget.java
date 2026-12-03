package com.askarev.misfinanzas;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;
import androidx.core.content.ContextCompat;
import java.util.HashMap;
import java.util.Map;

/**
 * Widget cuadrado (2 × 2) con un anillo, como el icono de la app: en amarillo lo gastado del
 * mes y en verde lo que queda para gastar; en el centro, lo que queda (en rojo si te pasaste).
 *
 * Usa los mismos datos que el widget «Para gastar» (BudgetWidget), que lo vuelve a dibujar
 * cada vez que se dibuja él. El anillo lo dibuja Android con formas (layout/widget_ring.xml):
 * antes era una imagen, y algunas pantallas de inicio no la aceptaban por pesada.
 */
public class RingWidget extends AppWidgetProvider {

    private static final String TAG = "MisFinanzas";
    private static final int PROGRESS_MAX = 1000;
    /** Lo último que se mandó a cada widget (id → contenido), para no repetirlo. */
    private static final Map<Integer, String> lastDrawn = new HashMap<>();

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context, manager, ids, true);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        render(context, manager, new int[] { id }, false);
    }

    /** Lo llama BudgetWidget.refreshAll(), ya en el hilo principal. */
    static void refresh(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return;
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, RingWidget.class));
            if (ids != null && ids.length > 0) render(context, manager, ids, true);
            else WidgetDiag.none(context, "ring");
        } catch (RuntimeException e) {
            Log.w(TAG, "No se pudo actualizar el widget del anillo", e);
        }
    }

    /**
     * Cuando la pantalla de inicio avisa de un «cambio de tamaño» solo se manda si cambió lo que
     * muestra: algunas lo avisan cada vez que reciben el widget, y no hace falta repetirlo.
     */
    /** always: mandarlo aunque no haya cambiado (si no, solo si cambió lo que muestra). */
    private static void render(Context context, AppWidgetManager manager, int[] ids, boolean always) {
        try {
            RingFace face = RingFace.of(BudgetWidget.currentModel(context));
            int sent = 0;
            for (int id : ids) {
                String key = face.state + "|" + face.label + "|" + face.amount + "|" + face.sub + "|" + face.spent + "|" + face.fixed + "|" + face.pending;
                synchronized (lastDrawn) {
                    if (!always && key.equals(lastDrawn.get(id))) continue;
                    lastDrawn.put(id, key);
                }
                manager.updateAppWidget(id, views(context, face));
                sent++;
            }
            if (sent > 0) WidgetDiag.ok(context, "ring", sent);
            else WidgetDiag.skipped(context, "ring");
        } catch (Throwable e) {
            // Nunca debe cerrar la app: a lo sumo el widget queda como estaba
            Log.w(TAG, "No se pudo dibujar el widget del anillo", e);
            WidgetDiag.error(context, "ring", e);
            synchronized (lastDrawn) {
                lastDrawn.clear();
            }
        }
    }

    @Override
    public void onDeleted(Context context, int[] ids) {
        synchronized (lastDrawn) {
            for (int id : ids) lastDrawn.remove(id);
        }
    }

    private static RemoteViews views(Context context, RingFace face) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_ring);
        boolean info = face.state == RingFace.INFO;
        views.setViewVisibility(R.id.widget_ring_ok, face.state == RingFace.OK ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_ring_over, face.state == RingFace.OVER ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_ring_info, info ? View.VISIBLE : View.GONE);
        if (face.state == RingFace.OK) {
            // Amarillo lo gastado; amarillo tenue hasta donde llegan los gastos fijos que faltan
            int spent = Math.round(face.spent * PROGRESS_MAX);
            int committed = Math.round((face.spent + face.fixed) * PROGRESS_MAX);
            views.setProgressBar(R.id.widget_ring_ok, PROGRESS_MAX, spent, false);
            views.setInt(R.id.widget_ring_ok, "setSecondaryProgress", committed);
        }
        views.setViewVisibility(R.id.widget_ring_label, info ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.widget_ring_amount, info ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.widget_ring_sub, info ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.widget_ring_message, info ? View.VISIBLE : View.GONE);
        if (info) {
            views.setTextViewText(R.id.widget_ring_message, face.amount);
        } else {
            views.setTextViewText(R.id.widget_ring_label, face.label);
            views.setTextViewText(R.id.widget_ring_amount, face.amount);
            views.setTextColor(
                R.id.widget_ring_amount,
                ContextCompat.getColor(context, face.state == RingFace.OVER ? R.color.widget_over : R.color.widget_ok)
            );
            views.setTextViewText(R.id.widget_ring_sub, face.sub);
        }
        views.setTextViewText(R.id.widget_badge, "🔔 " + face.pending);
        views.setViewVisibility(R.id.widget_badge, face.pending > 0 ? View.VISIBLE : View.GONE);
        views.setContentDescription(android.R.id.background, face.description);
        // Tocar el widget abre «+ Agregar» en Mis Gastos; tocar la campana, lo que hay por revisar
        views.setOnClickPendingIntent(
            android.R.id.background,
            BudgetWidget.openApp(context, BudgetWidget.REQUEST_OPEN_ADD, BudgetWidgetPlugin.ACTION_ADD, BudgetWidgetPlugin.EXTRA_OPEN_ADD)
        );
        views.setOnClickPendingIntent(
            R.id.widget_badge,
            BudgetWidget.openApp(context, BudgetWidget.REQUEST_OPEN_REVIEW, PaymentAlert.ACTION_REVIEW, PaymentAlert.EXTRA_OPEN_REVIEW)
        );
        return views;
    }
}

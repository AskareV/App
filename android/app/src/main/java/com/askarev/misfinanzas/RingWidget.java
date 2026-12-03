package com.askarev.misfinanzas;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;
import java.util.HashMap;
import java.util.Map;

/**
 * Widget cuadrado (2 × 2) con un anillo, como el icono de la app: en amarillo lo gastado del
 * mes y en verde lo que queda para gastar; en el centro, lo que queda (en rojo si te pasaste).
 *
 * Usa los mismos datos que el widget «Para gastar» (BudgetWidget), que lo vuelve a dibujar
 * cada vez que se dibuja él. El anillo es una imagen hecha al tamaño de cada widget.
 */
public class RingWidget extends AppWidgetProvider {

    private static final String TAG = "MisFinanzas";
    /** Tamaño que se supone si la pantalla de inicio no lo dice (dp). */
    private static final int DEFAULT_SIZE_DP = 150;
    /** Tope de la imagen, para no mandar imágenes enormes a la pantalla de inicio (px). */
    private static final int MAX_SIZE_PX = 400;
    /** Lo último que se dibujó en cada widget (id → contenido y tamaño), para no repetirlo. */
    private static final Map<Integer, String> lastDrawn = new HashMap<>();

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context, manager, ids);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        render(context, manager, new int[] { id });
    }

    /** Lo llama BudgetWidget.refreshAll(), ya en el hilo principal. */
    static void refresh(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return;
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, RingWidget.class));
            if (ids != null && ids.length > 0) render(context, manager, ids);
        } catch (RuntimeException e) {
            Log.w(TAG, "No se pudo actualizar el widget del anillo", e);
        }
    }

    /**
     * Solo se manda una imagen nueva si cambió lo que muestra o el tamaño: algunas pantallas de
     * inicio avisan de un «cambio de tamaño» cada vez que reciben el widget, y redibujarlo cada
     * vez dejaba a la app dando vueltas hasta que Android la cerraba.
     */
    private static void render(Context context, AppWidgetManager manager, int[] ids) {
        try {
            RingFace face = RingFace.of(BudgetWidget.currentModel(context));
            for (int id : ids) {
                int size = sizePx(context, manager.getAppWidgetOptions(id));
                String key = face.state + "|" + face.label + "|" + face.amount + "|" + face.sub + "|" + face.spent + "|" + face.fixed + "|" + face.pending + "|" + size;
                synchronized (lastDrawn) {
                    if (key.equals(lastDrawn.get(id))) continue;
                    lastDrawn.put(id, key);
                }
                manager.updateAppWidget(id, views(context, face, size));
            }
        } catch (Throwable e) {
            // Nunca debe cerrar la app: a lo sumo el widget queda como estaba
            Log.w(TAG, "No se pudo dibujar el widget del anillo", e);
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

    /** Lado de la imagen: lo que mide el widget en vertical, sin el margen de adentro. */
    private static int sizePx(Context context, Bundle options) {
        int width = options == null ? 0 : options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int height = options == null ? 0 : options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        int dp = width > 0 && height > 0 ? Math.min(width, height) : DEFAULT_SIZE_DP;
        float density = context.getResources().getDisplayMetrics().density;
        int px = Math.round((dp - 2 * 10) * density);
        return Math.max(64, Math.min(MAX_SIZE_PX, px));
    }

    private static RemoteViews views(Context context, RingFace face, int sizePx) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_ring);
        views.setImageViewBitmap(R.id.widget_ring, RingPainter.paint(face, sizePx));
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

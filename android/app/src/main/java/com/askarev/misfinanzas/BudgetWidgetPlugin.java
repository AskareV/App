package com.askarev.misfinanzas;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Puente entre la parte web y el widget «Para gastar»: recibe lo que debe mostrar,
 * pide ponerlo en la pantalla de inicio y avisa cuando la app se abrió tocándolo.
 */
@CapacitorPlugin(name = "BudgetWidget")
public class BudgetWidgetPlugin extends Plugin {

    static final String ACTION_ADD = "com.askarev.misfinanzas.ADD";
    static final String EXTRA_OPEN_ADD = "com.askarev.misfinanzas.OPEN_ADD";
    private static final String EVENT_OPEN_ADD = "openAdd";

    /** Se abrió la app tocando el widget: hay que mostrar «+ Agregar» en Mis Gastos. */
    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        if (intent == null || !intent.getBooleanExtra(EXTRA_OPEN_ADD, false)) return;
        intent.removeExtra(EXTRA_OPEN_ADD);
        // Se guarda hasta que la página esté lista para recibirlo
        notifyListeners(EVENT_OPEN_ADD, new JSObject(), true);
    }

    /** La app manda la cuenta del mes cada vez que cambian los datos (ver widgetSnapshot() en la web). */
    @PluginMethod
    public void update(PluginCall call) {
        JSObject snapshot = call.getObject("snapshot");
        if (snapshot == null) {
            call.reject("Falta la cuenta del mes");
            return;
        }
        BudgetWidget.saveSnapshot(getContext(), snapshot.toString());
        BudgetWidget.refreshAll(getContext());
        call.resolve();
    }

    @PluginMethod
    public void getStatus(PluginCall call) {
        call.resolve(status());
    }

    /**
     * Pide a Android que ponga un widget en la pantalla de inicio: {kind: "ring"} el del anillo,
     * si no el de «Para gastar». Android muestra su propia ventana para confirmarlo; requested es
     * false si el teléfono no lo permite (Android 7, o una pantalla de inicio que no lo admite),
     * y entonces hay que ponerlo a mano.
     */
    @PluginMethod
    public void requestPin(PluginCall call) {
        boolean requested = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                AppWidgetManager manager = AppWidgetManager.getInstance(getContext());
                if (manager != null && manager.isRequestPinAppWidgetSupported()) {
                    Class<?> provider = "ring".equals(call.getString("kind")) ? RingWidget.class : BudgetWidget.class;
                    requested = manager.requestPinAppWidget(new ComponentName(getContext(), provider), null, null);
                }
            } catch (RuntimeException e) {
                requested = false;
            }
        }
        JSObject result = status();
        result.put("requested", requested);
        call.resolve(result);
    }

    /**
     * {installed: cuántos «Para gastar» hay puestos, installedRing: cuántos del anillo,
     * canPin: si se puede pedir ponerlos desde la app}
     */
    private JSObject status() {
        Context context = getContext();
        JSObject result = new JSObject();
        result.put("installed", BudgetWidget.count(context, BudgetWidget.class));
        result.put("installedRing", BudgetWidget.count(context, RingWidget.class));
        // Detalle técnico: qué pasó la última vez que se dibujó cada uno (WidgetDiag)
        result.put("diagBudget", WidgetDiag.read(context, "budget"));
        result.put("diagRing", WidgetDiag.read(context, "ring"));
        boolean canPin = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                AppWidgetManager manager = AppWidgetManager.getInstance(context);
                canPin = manager != null && manager.isRequestPinAppWidgetSupported();
            } catch (RuntimeException e) {
                canPin = false;
            }
        }
        result.put("canPin", canPin);
        return result;
    }
}

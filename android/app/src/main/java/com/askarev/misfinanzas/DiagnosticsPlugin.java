package com.askarev.misfinanzas;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Para que la parte web muestre qué pasó si la app se cerró por un error (CrashLog). */
@CapacitorPlugin(name = "Diagnostics")
public class DiagnosticsPlugin extends Plugin {

    /** {text: lo guardado del último cierre, o nada si no hubo} */
    @PluginMethod
    public void getLastCrash(PluginCall call) {
        JSObject result = new JSObject();
        String text = CrashLog.read(getContext());
        if (text != null) result.put("text", text);
        call.resolve(result);
    }

    @PluginMethod
    public void clearLastCrash(PluginCall call) {
        CrashLog.clear(getContext());
        call.resolve();
    }
}

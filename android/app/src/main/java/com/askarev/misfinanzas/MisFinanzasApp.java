package com.askarev.misfinanzas;

import android.app.Application;

/** Arranque de la app: lo primero, preparar el registro de cierres por error (CrashLog). */
public class MisFinanzasApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
    }
}

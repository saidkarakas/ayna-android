package com.karakas.ayna

import android.app.Application
import android.content.Context
import android.util.Log
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration

class AynaApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val motor = BlackBoxCore.get()
        motor.closeCodeInit()
        motor.onBeforeMainApplicationAttach(this, base)
        motor.doAttachBaseContext(base, object : ClientConfiguration() {
            override fun getHostPackageName(): String = base.packageName
            override fun isEnableDaemonService(): Boolean = false
        })
        motor.onAfterMainApplicationAttach(this, base)
    }

    override fun onCreate() {
        super.onCreate()
        // Motor bu sınıfı klonların sanal süreçlerinde (:p0 … :p49) de başlatır.
        // Arayüz, DataStore, log ve lisans yalnızca ana süreçte çalışır.
        val anaSurec = BlackBoxCore.get().isMainProcess
        if (anaSurec) AynaLog.baslat(this)
        try {
            BlackBoxCore.get().doCreate()
        } catch (t: Throwable) {
            if (anaSurec) AynaLog.hata("Motor", "Motor başlatılamadı", t) else Log.e("Ayna", "Motor başlatılamadı", t)
        }
    }
}

package br.com.rodorush.chartpatterntracker

import android.app.Application
import br.com.rodorush.chartpatterntracker.di.appModule
import br.com.rodorush.customlogs.CrashlyticsTree
import br.com.rodorush.customlogs.DebugTree
import br.com.rodorush.customlogs.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class ChartPatternApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.plant(if (BuildConfig.DEBUG) DebugTree() else CrashlyticsTree())
        try {
            Log.d(TAG, "Inicializando Firebase App Check")
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(AppCheckProvider.factory())
            Log.d(TAG, "Firebase App Check configurado com provedor ${AppCheckProvider.NOME}")
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao configurar Firebase App Check: ${e.message}", e)
        }
        startKoin {
            androidContext(this@ChartPatternApplication)
            modules(appModule)
        }
    }

    private companion object {
        const val TAG = "ChartPatternApplication"
    }
}

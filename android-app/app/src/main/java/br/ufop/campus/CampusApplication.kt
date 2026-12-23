package br.ufop.campus

import android.app.Application
import br.ufop.campus.core.diagnostics.CrashDiagnosticsStore

/**
 * Ponto de entrada do processo Android responsável por instalar o coletor local e opt-in
 * de relatórios de crash antes da inicialização de qualquer Activity ou Work/Receiver.
 */
class CampusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashDiagnosticsStore.installUncaughtExceptionHandler(this)
        CrashDiagnosticsStore.recordBreadcrumb("lifecycle", "app_create")
    }
}

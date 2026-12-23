package br.ufop.campus.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import br.ufop.campus.MainActivity
import br.ufop.campus.core.notifications.CampusNotificationScheduler
import br.ufop.campus.widget.VidaAcademicaWidgetProvider

/**
 * Recebe o resultado da sessão de instalação do [PackageInstaller].
 */
class AppUpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != null && action != AppUpdateManager.ACTION_INSTALL_SESSION_RESULT) {
            return
        }

        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val confirmIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

        AppUpdateManager.onInstallStatusFromReceiver(
            context = context,
            status = status,
            statusMessage = message,
            confirmIntent = confirmIntent
        )

        if (status == PackageInstaller.STATUS_SUCCESS) {
            launchMainActivityCleanly(context)
        }
    }
}

/**
 * Executado automaticamente pelo Android após o app ser atualizado (`MY_PACKAGE_REPLACED`).
 * Limpa APKs temporários e estado pendente, mantendo 100% dos dados do aluno intactos.
 */
class AppPackageReplacedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val appContext = context.applicationContext ?: context
        val pendingResult = runCatching { goAsync() }.getOrNull()
        Thread(
            {
                try {
                    val shouldRelaunch = runCatching {
                        AppUpdateManager.consumePendingAutoRelaunch(appContext)
                    }.getOrDefault(false)
                    runCatching { AppUpdateManager.onPackageReplacedCleanup(appContext) }
                    runCatching { AppUpdateManager.purgeCachedApks(appContext) }
                    runCatching { CampusNotificationScheduler.rescheduleAll(appContext) }
                    runCatching { VidaAcademicaWidgetProvider.requestWidgetUpdate(appContext) }
                    if (shouldRelaunch) {
                        launchMainActivityCleanly(appContext)
                    }
                } catch (_: Throwable) {
                    // Evita crash em background após atualização por falha transitória de I/O.
                } finally {
                    pendingResult?.finish()
                }
            },
            "ufop-pkg-replaced"
        ).start()
    }
}

private fun launchMainActivityCleanly(context: Context) {
    val appContext = context.applicationContext
    val launchIntent = appContext.packageManager
        .getLaunchIntentForPackage(appContext.packageName)
        ?: Intent(appContext, MainActivity::class.java)
    launchIntent.addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    )
    runCatching {
        appContext.startActivity(launchIntent)
    }
}

package br.ufop.campus.ui.designsystem

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import br.ufop.campus.ui.theme.LocalCampusThemeController

private const val API_26_LIGHT_NAV_SCRIM_ARGB: Int = 0x80000000.toInt()

/**
 * Resolve o modo claro/escuro de ícones e cores das barras de sistema (API 26–35)
 * sem depender de `isSystemInDarkTheme()` do Material3 para janelas de diálogo.
 */
internal data class SystemBarAppearanceSpec(
    val lightStatusBars: Boolean,
    val lightNavigationBars: Boolean,
    val statusBarColorArgb: Int,
    val navigationBarColorArgb: Int,
    val disableContrastEnforcement: Boolean
)

internal fun resolveSystemBarAppearanceSpec(
    isDark: Boolean,
    sdkInt: Int
): SystemBarAppearanceSpec {
    val lightIcons = !isDark
    val navColor = if (sdkInt < Build.VERSION_CODES.O_MR1 && lightIcons) {
        // API 26 não suporta ícones escuros na barra de navegação (API 27+); usa scrim escuro legível.
        API_26_LIGHT_NAV_SCRIM_ARGB
    } else {
        AndroidColor.TRANSPARENT
    }
    return SystemBarAppearanceSpec(
        lightStatusBars = lightIcons,
        lightNavigationBars = lightIcons && sdkInt >= Build.VERSION_CODES.O_MR1,
        statusBarColorArgb = AndroidColor.TRANSPARENT,
        navigationBarColorArgb = navColor,
        disableContrastEnforcement = sdkInt >= Build.VERSION_CODES.Q
    )
}

internal fun applyCampusSystemBarAppearance(
    window: Window,
    isDark: Boolean
) {
    val spec = resolveSystemBarAppearanceSpec(
        isDark = isDark,
        sdkInt = Build.VERSION.SDK_INT
    )
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
    @Suppress("DEPRECATION")
    window.statusBarColor = spec.statusBarColorArgb
    @Suppress("DEPRECATION")
    window.navigationBarColor = spec.navigationBarColorArgb

    if (spec.disableContrastEnforcement && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        @Suppress("DEPRECATION")
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
    }

    val decorView = window.decorView
    val insetsController = WindowCompat.getInsetsController(window, decorView)
    insetsController.isAppearanceLightStatusBars = spec.lightStatusBars
    insetsController.isAppearanceLightNavigationBars = spec.lightNavigationBars

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        window.insetsController?.let { platformController ->
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            val appearance =
                (if (spec.lightStatusBars) WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS else 0) or
                    (if (spec.lightNavigationBars) WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS else 0)
            platformController.setSystemBarsAppearance(appearance, mask)
        }
    }
}

private fun findDialogWindow(view: View): Window? {
    var parent = view.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) {
            return parent.window
        }
        parent = (parent as? View)?.parent
    }
    return null
}

/**
 * Sincroniza status bar e navigation bar na `DialogWindow` de `ModalBottomSheet`s e diálogos
 * com o tema ativo do app (`isDark`), impedindo o Material3 de reverter para o tema claro
 * do sistema na API 29–35 (ícones pretos sobre fundo escuro / barra de 3 botões branca).
 */
@Composable
fun SyncDialogSystemBars(
    isDark: Boolean = LocalCampusThemeController.current.isDark
) {
    val view = LocalView.current
    if (view.isInEditMode) return

    SideEffect {
        findDialogWindow(view)?.let { dialogWindow ->
            applyCampusSystemBarAppearance(dialogWindow, isDark)
        }
    }

    DisposableEffect(view, isDark) {
        val applyNow = {
            findDialogWindow(view)?.let { dialogWindow ->
                applyCampusSystemBarAppearance(dialogWindow, isDark)
            }
        }
        applyNow()
        val postedRunnable = Runnable { applyNow() }
        view.post(postedRunnable)

        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                applyNow()
                v.post(postedRunnable)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        view.addOnAttachStateChangeListener(attachListener)

        onDispose {
            view.removeCallbacks(postedRunnable)
            view.removeOnAttachStateChangeListener(attachListener)
        }
    }
}

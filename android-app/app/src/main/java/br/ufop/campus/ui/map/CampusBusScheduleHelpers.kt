package br.ufop.campus.ui.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import br.ufop.campus.core.transit.BusDeparture
import br.ufop.campus.core.transit.UfopBusScheduleCatalog

internal fun formatDepartureDisplayTime(timeHHMM: String, offsetMinutes: Int): String =
    if (offsetMinutes > 0) {
        "~${UfopBusScheduleCatalog.applyStopOffset(timeHHMM, offsetMinutes)}"
    } else {
        timeHHMM
    }

internal fun buildDepartureNoteCallout(departure: BusDeparture): String? =
    buildList {
        departure.note?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (departure.inTransit) add("Horário em trânsito (sujeito a atrasos)")
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

internal fun formatCountdownPtBr(minutesUntil: Int): String {
    if (minutesUntil <= 0) return "agora"
    if (minutesUntil < 60) return "em $minutesUntil min"
    val hours = minutesUntil / 60
    val mins = minutesUntil % 60
    return if (mins == 0) "em ${hours}h" else "em ${hours}h ${mins}min"
}

internal fun formatCompactCountdownPtBr(minutesUntil: Int): String {
    if (minutesUntil <= 0) return "agora"
    if (minutesUntil < 60) return "em ${minutesUntil}min"
    val hours = minutesUntil / 60
    val mins = minutesUntil % 60
    return if (mins == 0) "em ${hours}h" else "em ${hours}h${mins.toString().padStart(2, '0')}"
}

internal fun openBusOfficialUrl(context: Context, rawUrl: String) {
    val cleanUrl = rawUrl.trim()
    if (cleanUrl.isEmpty()) return
    val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: return
    val scheme = parsed.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return
    val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

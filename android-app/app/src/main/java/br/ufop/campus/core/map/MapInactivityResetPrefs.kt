package br.ufop.campus.core.map

/**
 * Política configurável pelo estudante (em `Configurações -> Campus`) definindo quais elementos
 * do Mapa 2D retornam ao estado inicial após 5 minutos fixos de inatividade fora da aba ou em
 * segundo plano.
 */
data class MapInactivityResetPrefs(
    val resetSelectionAndFilters: Boolean = true,
    val resetCameraAndFloor: Boolean = true,
    val resetToDefaultCampus: Boolean = false
) {
    val hasAnyResetEnabled: Boolean
        get() = resetSelectionAndFilters || resetCameraAndFloor || resetToDefaultCampus
}

fun resolveMapCampusIdFromProfile(rawCampusText: String): String {
    val trimmed = rawCampusText.trim()
    val upper = trimmed.uppercase()
    if (upper == "OP_MC" || upper == "JM_ICEA" || upper == "MA_ICHS" || upper == "MA_ICSA") {
        return upper
    }
    val lower = trimmed.lowercase()
    return when {
        lower.contains("icea") || lower.contains("monlevade") -> "JM_ICEA"
        lower.contains("icsa") -> "MA_ICSA"
        lower.contains("ichs") || lower.contains("mariana") -> "MA_ICHS"
        else -> "OP_MC"
    }
}

/**
 * Buffer circular local em memória (zero PII, zero rede, zero I/O em disco) para rastreamento
 * diagnóstico determinístico de transições de sub-tela, trava de orientação e TTL do mapa.
 */
object CampusUiBreadcrumbs {
    private const val MAX_ENTRIES = 32
    private val lock = Any()
    private val entries = ArrayDeque<String>(MAX_ENTRIES)

    fun record(category: String, action: String) {
        val cleanCategory = category.trim().take(32)
        val cleanAction = action.trim().take(64)
        if (cleanCategory.isEmpty() || cleanAction.isEmpty()) return
        synchronized(lock) {
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast("$cleanCategory:$cleanAction")
        }
    }

    fun snapshot(): List<String> = synchronized(lock) { entries.toList() }

    fun clear() = synchronized(lock) { entries.clear() }
}

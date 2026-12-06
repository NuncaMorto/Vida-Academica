package br.ufop.campus.core.planner

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class SemesterPlannerPersistedState(
    val activeScenarioId: String,
    val scenarios: List<PlannerScenario>,
    val customOfferings: List<PlannerOffering> = emptyList()
)

object SemesterPlannerStore {

    const val STORE_FILE_NAME = "semester_planner_scenarios.json"
    private const val SCHEMA_VERSION = 1

    private val writeLock = Any()
    private val pendingLock = Any()
    private var pendingSave: Pair<File, SemesterPlannerPersistedState>? = null
    private var drainScheduled: Boolean = false
    private val saveExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ufop-planner-store").apply { isDaemon = true }
    }

    fun load(context: Context): SemesterPlannerPersistedState? {
        val appContext = context.applicationContext ?: context
        return loadFromFile(File(appContext.filesDir, STORE_FILE_NAME))
    }

    fun save(context: Context, state: SemesterPlannerPersistedState): Boolean {
        val appContext = context.applicationContext ?: context
        return saveToFile(File(appContext.filesDir, STORE_FILE_NAME), state)
    }

    /**
     * Enfileira gravação serializada e coalescida em background, evitando corrida no arquivo `.tmp`
     * e garantindo que apenas o snapshot mais recente prevaleça em toques rápidos.
     */
    fun saveAsync(context: Context, state: SemesterPlannerPersistedState) {
        val appContext = context.applicationContext ?: context
        val targetFile = File(appContext.filesDir, STORE_FILE_NAME)
        val shouldSchedule = synchronized(pendingLock) {
            pendingSave = targetFile to state
            if (drainScheduled) {
                false
            } else {
                drainScheduled = true
                true
            }
        }
        if (shouldSchedule) {
            saveExecutor.execute { drainPendingSaves() }
        }
    }

    private fun drainPendingSaves() {
        while (true) {
            val next = synchronized(pendingLock) {
                val current = pendingSave
                if (current == null) {
                    drainScheduled = false
                    null
                } else {
                    pendingSave = null
                    current
                }
            } ?: return
            saveToFile(next.first, next.second)
        }
    }

    internal fun loadFromFile(file: File): SemesterPlannerPersistedState? = synchronized(writeLock) {
        if (!file.isFile || file.length() <= 0L) return@synchronized null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@synchronized null
        parseStateFromJson(raw)
    }

    internal fun saveToFile(file: File, state: SemesterPlannerPersistedState): Boolean = synchronized(writeLock) {
        runCatching {
            file.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }
            val json = serializeStateToJson(state)
            val tmpFile = File(file.parentFile ?: file.absoluteFile.parentFile, "${file.name}.tmp")
            tmpFile.writeText(json, Charsets.UTF_8)
            if (!tmpFile.renameTo(file)) {
                file.writeText(json, Charsets.UTF_8)
                tmpFile.delete()
            }
            true
        }.getOrDefault(false)
    }

    internal fun serializeStateToJson(state: SemesterPlannerPersistedState): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("activeScenarioId", state.activeScenarioId)

        val scenariosArr = JSONArray()
        for (scenario in state.scenarios) {
            val sObj = JSONObject()
            sObj.put("id", scenario.id)
            sObj.put("name", scenario.name)
            sObj.put("maxHours", scenario.maxHours)

            val itemsArr = JSONArray()
            for (item in scenario.items) {
                val iObj = JSONObject()
                iObj.put("code", item.code)
                iObj.put("turmaId", item.turmaId)
                iObj.put("status", item.status.name)
                itemsArr.put(iObj)
            }
            sObj.put("items", itemsArr)

            val blockedArr = JSONArray()
            scenario.blockedSlots.sorted().forEach(blockedArr::put)
            sObj.put("blockedSlots", blockedArr)

            scenariosArr.put(sObj)
        }
        root.put("scenarios", scenariosArr)

        val customArr = JSONArray()
        for (offering in state.customOfferings) {
            customArr.put(UfopOfferingsCatalog.serializeOfferingToJsonObject(offering))
        }
        root.put("customOfferings", customArr)
        return root.toString()
    }

    internal fun parseStateFromJson(rawJson: String): SemesterPlannerPersistedState? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val root = JSONObject(trimmed)
            val scenariosArr = root.optJSONArray("scenarios") ?: return null
            val scenarios = ArrayList<PlannerScenario>(scenariosArr.length())
            for (i in 0 until scenariosArr.length()) {
                val sObj = scenariosArr.optJSONObject(i) ?: continue
                val id = sObj.optString("id", "").trim()
                if (id.isEmpty()) continue
                val name = sObj.optString("name", "").trim().ifEmpty { "Plano $id" }
                val maxHours = sObj.optInt("maxHours", 24).coerceIn(8, 48)

                val itemsArr = sObj.optJSONArray("items")
                val items = ArrayList<PlannerItem>(itemsArr?.length() ?: 0)
                if (itemsArr != null) {
                    for (j in 0 until itemsArr.length()) {
                        val iObj = itemsArr.optJSONObject(j) ?: continue
                        val code = iObj.optString("code", "").trim().uppercase()
                        val turmaId = iObj.optString("turmaId", "").trim()
                        if (code.isEmpty() || turmaId.isEmpty()) continue
                        val statusRaw = iObj.optString("status", PlannerItemStatus.PLANNED.name)
                        val status = if (statusRaw.equals(PlannerItemStatus.ENROLLED.name, ignoreCase = true)) {
                            PlannerItemStatus.ENROLLED
                        } else {
                            PlannerItemStatus.PLANNED
                        }
                        items.add(PlannerItem(code = code, turmaId = turmaId, status = status))
                    }
                }

                val blockedArr = sObj.optJSONArray("blockedSlots")
                val blocked = LinkedHashSet<String>()
                if (blockedArr != null) {
                    for (j in 0 until blockedArr.length()) {
                        val key = blockedArr.optString(j, "").trim()
                        if (key.isNotEmpty()) blocked.add(key)
                    }
                }

                scenarios.add(
                    PlannerScenario(
                        id = id,
                        name = name,
                        maxHours = maxHours,
                        items = items,
                        blockedSlots = blocked
                    )
                )
            }
            if (scenarios.isEmpty()) return null

            val activeId = root.optString("activeScenarioId", "").trim()
                .takeIf { candidate -> scenarios.any { it.id == candidate } }
                ?: scenarios.first().id

            val customArr = root.optJSONArray("customOfferings")
            val customOfferings = if (customArr != null && customArr.length() > 0) {
                val wrapper = JSONObject()
                wrapper.put("schemaVersion", UfopOfferingsCatalog.SUPPORTED_SCHEMA_VERSION)
                wrapper.put("semester", "2026/2")
                wrapper.put("offerings", customArr)
                UfopOfferingsCatalog.parseCatalogStrict(wrapper.toString())?.offerings.orEmpty()
            } else {
                emptyList()
            }

            SemesterPlannerPersistedState(
                activeScenarioId = activeId,
                scenarios = scenarios,
                customOfferings = customOfferings
            )
        }.getOrNull()
    }
}

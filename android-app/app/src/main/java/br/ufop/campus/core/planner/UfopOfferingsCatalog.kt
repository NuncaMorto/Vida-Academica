package br.ufop.campus.core.planner

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

data class PlannerDepartment(
    val code: String,
    val name: String,
    val rowIndex: Int = -1
)

data class PlannerSlot(
    val day: String,
    val time: String,
    val end: String,
    val turno: String,
    val kind: String = ""
) {
    val key: String
        get() = "${day}_${time}"
}

data class PlannerTurma(
    val id: String,
    val label: String,
    val type: String = "",
    val professors: List<String> = emptyList(),
    val building: String = "",
    val language: String = "",
    val reservation: String = "",
    val vacanciesTotal: Int = 0,
    val vacanciesRemaining: Int = 0,
    val enrolledCount: Int = 0,
    val rawSchedule: String = "",
    val slots: List<PlannerSlot> = emptyList()
) {
    val displayLabel: String
        get() = label.ifBlank { id }

    val professorSummary: String
        get() = professors
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")

    val shortBuilding: String
        get() {
            val clean = building.trim()
            if (clean.isEmpty()) return "UFOP"
            val beforeSlash = clean.substringBefore('/').substringBefore('-').trim()
            return if (beforeSlash.length <= 14) beforeSlash else beforeSlash.take(14).trimEnd()
        }
}

data class PlannerOffering(
    val code: String,
    val name: String,
    val department: String,
    val departmentName: String = "",
    val modality: String = "",
    val hoursWeek: Int = 4,
    val turmas: List<PlannerTurma> = emptyList()
) {
    val hoursTotal: Int
        get() = hoursWeek.coerceAtLeast(1) * 15
}

data class UfopOfferingsCatalogData(
    val schemaVersion: Int = 1,
    val semester: String = "2026/2",
    val sourceUrl: String = UfopOfferingsCatalog.ZEPPELIN_BASE_URL,
    val generatedAt: String = "",
    val departmentCount: Int = 0,
    val courseCount: Int = 0,
    val sectionCount: Int = 0,
    val departments: List<PlannerDepartment> = emptyList(),
    val offerings: List<PlannerOffering> = emptyList(),
    val isFromRemoteCache: Boolean = false
) {
    companion object {
        fun empty(semester: String = "2026/2"): UfopOfferingsCatalogData = UfopOfferingsCatalogData(
            schemaVersion = UfopOfferingsCatalog.SUPPORTED_SCHEMA_VERSION,
            semester = semester,
            sourceUrl = UfopOfferingsCatalog.ZEPPELIN_BASE_URL,
            generatedAt = "",
            departmentCount = 0,
            courseCount = 0,
            sectionCount = 0,
            departments = emptyList(),
            offerings = emptyList(),
            isFromRemoteCache = false
        )
    }
}

sealed interface OfferingsRefreshResult {
    data class Success(
        val catalog: UfopOfferingsCatalogData,
        val updatedFromNetwork: Boolean,
        val message: String
    ) : OfferingsRefreshResult

    data class Failure(
        val message: String
    ) : OfferingsRefreshResult
}

object UfopOfferingsCatalog {

    const val ASSET_FILE_NAME = "ufop_ofertas_2026_2.json"
    const val CACHE_FILE_NAME = "ufop_ofertas_cache.json"
    const val REMOTE_CATALOG_URL =
        "https://nuncamorto.github.io/Vida-Academica/data/ufop_ofertas_2026_2.json"
    const val ZEPPELIN_BASE_URL = "https://zeppelin10.ufop.br/HorarioAulas/"
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val MAX_REMOTE_PAYLOAD_BYTES = 12 * 1024 * 1024
    const val CONNECT_TIMEOUT_MS = 10_000
    const val READ_TIMEOUT_MS = 15_000
    private const val MAX_HTTPS_REDIRECTS = 3

    private val TRUSTED_REMOTE_HOSTS = setOf("nuncamorto.github.io")
    private val TRUSTED_ZEPPELIN_HOSTS = setOf("zeppelin10.ufop.br")

    private val loadLock = Any()

    @Volatile
    private var cachedCatalog: UfopOfferingsCatalogData? = null

    fun clearMemoryCache() {
        synchronized(loadLock) {
            cachedCatalog = null
        }
    }

    fun peekCachedCatalog(): UfopOfferingsCatalogData? = cachedCatalog

    fun loadCatalog(context: Context, forceReload: Boolean = false): UfopOfferingsCatalogData {
        if (!forceReload) {
            cachedCatalog?.let { return it }
        }
        return synchronized(loadLock) {
            if (!forceReload) {
                cachedCatalog?.let { return@synchronized it }
            }
            val bundledJson = runCatching {
                context.assets.open(ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrDefault("")
            val resolved = loadCatalogFromFiles(
                filesDir = context.filesDir,
                bundledJson = bundledJson
            )
            cachedCatalog = resolved
            resolved
        }
    }

    internal fun loadCatalogFromFiles(
        filesDir: File?,
        bundledJson: String
    ): UfopOfferingsCatalogData {
        val bundled = parseCatalogStrict(bundledJson, isFromRemoteCache = false)
        val cacheFile = filesDir?.let { File(it, CACHE_FILE_NAME) }
        val cached = if (cacheFile != null && cacheFile.isFile && cacheFile.length() in 1..MAX_REMOTE_PAYLOAD_BYTES) {
            runCatching { cacheFile.readText(Charsets.UTF_8) }
                .getOrNull()
                ?.let { parseCatalogStrict(it, isFromRemoteCache = true) }
        } else {
            null
        }
        return selectPreferredCatalog(bundled = bundled, cached = cached)
    }

    internal fun selectPreferredCatalog(
        bundled: UfopOfferingsCatalogData?,
        cached: UfopOfferingsCatalogData?
    ): UfopOfferingsCatalogData {
        if (cached != null && cached.offerings.isNotEmpty()) {
            if (bundled == null || bundled.offerings.isEmpty()) {
                return cached
            }
            val cachedInstant = parseInstantOrNull(cached.generatedAt)
            val bundledInstant = parseInstantOrNull(bundled.generatedAt)
            if (cachedInstant != null && (bundledInstant == null || cachedInstant.isAfter(bundledInstant))) {
                return cached
            }
        }
        return bundled ?: UfopOfferingsCatalogData.empty()
    }

    fun parseCatalogJson(
        jsonText: String,
        isFromRemoteCache: Boolean = false
    ): UfopOfferingsCatalogData =
        parseCatalogStrict(jsonText, isFromRemoteCache = isFromRemoteCache)
            ?: UfopOfferingsCatalogData.empty()

    internal fun parseCatalogStrict(
        jsonText: String,
        isFromRemoteCache: Boolean = false
    ): UfopOfferingsCatalogData? {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val root = JSONObject(trimmed)
            val schemaVersion = root.optInt("schemaVersion", SUPPORTED_SCHEMA_VERSION)
            if (schemaVersion != SUPPORTED_SCHEMA_VERSION) return null

            val semester = root.optNullableString("semester") ?: "2026/2"
            val sourceUrl = root.optNullableString("sourceUrl") ?: ZEPPELIN_BASE_URL
            val generatedAt = root.optNullableString("generatedAt") ?: ""

            val departments = parseDepartmentsArray(root.optJSONArray("departments"))
            val offeringsArr = root.optJSONArray("offerings") ?: return null
            val offerings = ArrayList<PlannerOffering>(offeringsArr.length())
            for (i in 0 until offeringsArr.length()) {
                val obj = offeringsArr.optJSONObject(i) ?: continue
                parseOfferingObject(obj)?.let(offerings::add)
            }

            val resolvedDepartments = if (departments.isNotEmpty()) {
                departments
            } else {
                offerings
                    .asSequence()
                    .filter { it.department.isNotBlank() }
                    .distinctBy { it.department }
                    .map {
                        PlannerDepartment(
                            code = it.department,
                            name = it.departmentName.ifBlank { it.department },
                            rowIndex = -1
                        )
                    }
                    .sortedBy { it.code }
                    .toList()
            }

            val sectionCount = root.optInt("sectionCount", offerings.sumOf { it.turmas.size })
            val courseCount = root.optInt("courseCount", offerings.size)
            val departmentCount = root.optInt("departmentCount", resolvedDepartments.size)

            UfopOfferingsCatalogData(
                schemaVersion = schemaVersion,
                semester = semester,
                sourceUrl = sourceUrl,
                generatedAt = generatedAt,
                departmentCount = departmentCount,
                courseCount = courseCount,
                sectionCount = sectionCount,
                departments = resolvedDepartments,
                offerings = offerings,
                isFromRemoteCache = isFromRemoteCache
            )
        }.getOrNull()
    }

    private fun parseDepartmentsArray(arr: JSONArray?): List<PlannerDepartment> {
        if (arr == null || arr.length() == 0) return emptyList()
        val list = ArrayList<PlannerDepartment>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val code = obj.optNullableString("code")?.uppercase(Locale.ROOT) ?: continue
            val name = obj.optNullableString("name") ?: code
            val rowIndex = obj.optInt("rowIndex", -1)
            list.add(PlannerDepartment(code = code, name = name, rowIndex = rowIndex))
        }
        return list
    }

    private fun parseOfferingObject(obj: JSONObject): PlannerOffering? {
        val code = obj.optNullableString("code")?.uppercase(Locale.ROOT) ?: return null
        val name = obj.optNullableString("name") ?: code
        val department = (obj.optNullableString("department") ?: deriveDepartmentFromCode(code))
            .uppercase(Locale.ROOT)
        val departmentName = obj.optNullableString("departmentName") ?: department
        val modality = obj.optNullableString("modality") ?: ""

        val turmasArr = obj.optJSONArray("turmas")
        val turmas = ArrayList<PlannerTurma>(turmasArr?.length() ?: 0)
        if (turmasArr != null) {
            for (i in 0 until turmasArr.length()) {
                val tObj = turmasArr.optJSONObject(i) ?: continue
                parseTurmaObject(tObj)?.let(turmas::add)
            }
        }
        if (turmas.isEmpty()) return null

        val rawHoursWeek = obj.optInt("hoursWeek", 0)
        val inferredHoursWeek = if (rawHoursWeek > 0) {
            rawHoursWeek
        } else {
            turmas.maxOfOrNull { it.slots.size }?.takeIf { it > 0 } ?: 4
        }

        return PlannerOffering(
            code = code,
            name = name,
            department = department,
            departmentName = departmentName,
            modality = modality,
            hoursWeek = inferredHoursWeek,
            turmas = turmas
        )
    }

    private fun parseTurmaObject(obj: JSONObject): PlannerTurma? {
        val id = obj.optNullableString("id") ?: obj.optNullableString("label") ?: return null
        val label = obj.optNullableString("label") ?: id
        val type = obj.optNullableString("type") ?: ""
        val building = obj.optNullableString("building") ?: ""
        val language = obj.optNullableString("language") ?: ""
        val reservation = obj.optNullableString("reservation") ?: ""
        val vacanciesTotal = obj.optInt("vacanciesTotal", 0).coerceAtLeast(0)
        val vacanciesRemaining = obj.optInt("vacanciesRemaining", 0).coerceAtLeast(0)
        val enrolledCount = obj.optInt("enrolledCount", 0).coerceAtLeast(0)
        val rawSchedule = obj.optNullableString("rawSchedule") ?: ""

        val professorsArr = obj.optJSONArray("professors")
        val professors = ArrayList<String>(professorsArr?.length() ?: 0)
        if (professorsArr != null) {
            for (i in 0 until professorsArr.length()) {
                val prof = professorsArr.optString(i, "").trim()
                if (prof.isNotEmpty() && !prof.equals("null", ignoreCase = true)) {
                    professors.add(prof)
                }
            }
        } else {
            obj.optNullableString("professor")?.let { singleProf ->
                singleProf.split(',', ';', '/')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach(professors::add)
            }
        }

        val slotsArr = obj.optJSONArray("slots")
        val parsedSlots = ArrayList<PlannerSlot>(slotsArr?.length() ?: 0)
        if (slotsArr != null) {
            for (i in 0 until slotsArr.length()) {
                val sObj = slotsArr.optJSONObject(i) ?: continue
                val day = normalizeDayKey(sObj.optNullableString("day") ?: continue) ?: continue
                val time = sObj.optNullableString("time") ?: continue
                val canonical = SemesterPlannerEngine.canonicalSlotByStart(time)
                val end = sObj.optNullableString("end") ?: canonical?.end ?: addMinutes(time, 50)
                val turno = sObj.optNullableString("turno")?.lowercase(Locale.ROOT)
                    ?: canonical?.turno
                    ?: inferTurno(time)
                val kind = sObj.optNullableString("kind") ?: ""
                parsedSlots.add(
                    PlannerSlot(
                        day = day,
                        time = time,
                        end = end,
                        turno = turno,
                        kind = kind
                    )
                )
            }
        }
        val finalSlots = if (parsedSlots.isNotEmpty()) {
            deduplicateAndSortSlots(parsedSlots)
        } else if (rawSchedule.isNotBlank()) {
            parseZeppelinScheduleString(rawSchedule)
        } else {
            emptyList()
        }

        return PlannerTurma(
            id = id,
            label = label,
            type = type,
            professors = professors,
            building = building,
            language = language,
            reservation = reservation,
            vacanciesTotal = vacanciesTotal,
            vacanciesRemaining = vacanciesRemaining,
            enrolledCount = enrolledCount,
            rawSchedule = rawSchedule,
            slots = finalSlots
        )
    }

    internal fun serializeCatalogToJson(catalog: UfopOfferingsCatalogData): String {
        val root = JSONObject()
        root.put("schemaVersion", catalog.schemaVersion)
        root.put("semester", catalog.semester)
        root.put("sourceUrl", catalog.sourceUrl)
        root.put("generatedAt", catalog.generatedAt)
        root.put("departmentCount", catalog.departments.size.takeIf { it > 0 } ?: catalog.departmentCount)
        root.put("courseCount", catalog.offerings.size)
        root.put("sectionCount", catalog.offerings.sumOf { it.turmas.size })

        val deptsArr = JSONArray()
        for (dept in catalog.departments) {
            val dObj = JSONObject()
            dObj.put("code", dept.code)
            dObj.put("name", dept.name)
            dObj.put("rowIndex", dept.rowIndex)
            deptsArr.put(dObj)
        }
        root.put("departments", deptsArr)

        val offeringsArr = JSONArray()
        for (offering in catalog.offerings) {
            offeringsArr.put(serializeOfferingToJsonObject(offering))
        }
        root.put("offerings", offeringsArr)
        return root.toString()
    }

    internal fun serializeOfferingToJsonObject(offering: PlannerOffering): JSONObject {
        val oObj = JSONObject()
        oObj.put("code", offering.code)
        oObj.put("name", offering.name)
        oObj.put("department", offering.department)
        oObj.put("departmentName", offering.departmentName)
        oObj.put("modality", offering.modality)
        oObj.put("hoursWeek", offering.hoursWeek)

        val turmasArr = JSONArray()
        for (turma in offering.turmas) {
            val tObj = JSONObject()
            tObj.put("id", turma.id)
            tObj.put("label", turma.label)
            tObj.put("type", turma.type)
            val profsArr = JSONArray()
            turma.professors.forEach(profsArr::put)
            tObj.put("professors", profsArr)
            tObj.put("building", turma.building)
            tObj.put("language", turma.language)
            tObj.put("reservation", turma.reservation)
            tObj.put("vacanciesTotal", turma.vacanciesTotal)
            tObj.put("vacanciesRemaining", turma.vacanciesRemaining)
            tObj.put("enrolledCount", turma.enrolledCount)
            tObj.put("rawSchedule", turma.rawSchedule)
            val slotsArr = JSONArray()
            for (slot in turma.slots) {
                val sObj = JSONObject()
                sObj.put("day", slot.day)
                sObj.put("time", slot.time)
                sObj.put("end", slot.end)
                sObj.put("turno", slot.turno)
                sObj.put("kind", slot.kind)
                slotsArr.put(sObj)
            }
            tObj.put("slots", slotsArr)
            turmasArr.put(tObj)
        }
        oObj.put("turmas", turmasArr)
        return oObj
    }

    /**
     * Importa ofertas a partir de JSON colado pelo usuário:
     * aceita tanto o contrato completo (`{ offerings: [...] }`) quanto o array simplificado
     * do script UFOP (`[{ codigo, disciplina, departamento_sigla, turma, horario, local, professor }]`).
     */
    fun parseCustomImportJson(rawJson: String): Result<List<PlannerOffering>> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Cole um conteúdo de ofertas válido antes de importar." }

        if (trimmed.startsWith("{")) {
            val parsed = parseCatalogStrict(trimmed, isFromRemoteCache = false)
                ?: throw IllegalArgumentException("Formato de catálogo não reconhecido.")
            require(parsed.offerings.isNotEmpty()) { "Nenhuma disciplina encontrada no conteúdo informado." }
            return@runCatching parsed.offerings
        }

        val arr = JSONArray(trimmed)
        require(arr.length() > 0) { "A lista de ofertas está vazia." }

        val grouped = LinkedHashMap<String, MutableList<Pair<JSONObject, PlannerTurma>>>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val code = (row.optNullableString("codigo")
                ?: row.optNullableString("Código")
                ?: row.optNullableString("code")
                ?: continue).uppercase(Locale.ROOT)
            val turmaRaw = row.optNullableString("turma")
                ?: row.optNullableString("Turma")
                ?: row.optNullableString("id")
                ?: "11"
            val horarioRaw = row.optNullableString("horario")
                ?: row.optNullableString("Horário")
                ?: row.optNullableString("rawSchedule")
                ?: ""
            val slots = parseZeppelinScheduleString(horarioRaw)
            val profRaw = row.optNullableString("professor")
                ?: row.optNullableString("professores")
                ?: row.optNullableString("Professores")
                ?: ""
            val profs = profRaw.split(',', ';')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val building = row.optNullableString("local")
                ?: row.optNullableString("predio")
                ?: row.optNullableString("Prédio")
                ?: row.optNullableString("building")
                ?: "UFOP"
            val turmaId = turmaRaw.trim().uppercase(Locale.ROOT)
            val turmaLabel = if (turmaId.any { it.isLetter() }) turmaId else "${turmaId}T"

            val turma = PlannerTurma(
                id = turmaId,
                label = turmaLabel,
                type = row.optNullableString("tipo") ?: "",
                professors = profs,
                building = building,
                rawSchedule = horarioRaw,
                slots = slots
            )
            grouped.getOrPut(code) { mutableListOf() }.add(row to turma)
        }

        require(grouped.isNotEmpty()) { "Nenhuma disciplina válida encontrada na lista." }

        grouped.entries.map { (code, entries) ->
            val firstRow = entries.first().first
            val name = firstRow.optNullableString("disciplina")
                ?: firstRow.optNullableString("Disciplina")
                ?: firstRow.optNullableString("name")
                ?: code
            val dept = (firstRow.optNullableString("departamento_sigla")
                ?: firstRow.optNullableString("departamento")
                ?: firstRow.optNullableString("department")
                ?: deriveDepartmentFromCode(code)).uppercase(Locale.ROOT)
            val deptName = firstRow.optNullableString("departamento_nome")
                ?: firstRow.optNullableString("departmentName")
                ?: dept
            val turmas = entries.map { it.second }.distinctBy { it.id }
            val explicitHours = firstRow.optInt("hoursWeek", 0)
            val hoursWeek = if (explicitHours > 0) {
                explicitHours
            } else {
                turmas.maxOfOrNull { it.slots.size }?.takeIf { it > 0 } ?: 4
            }
            PlannerOffering(
                code = code,
                name = name,
                department = dept,
                departmentName = deptName,
                modality = firstRow.optNullableString("modalidade") ?: "Presencial",
                hoursWeek = hoursWeek,
                turmas = turmas
            )
        }
    }

    /**
     * Camada 2: atualização consolidada via GitHub Pages (allowlist estrita `nuncamorto.github.io`),
     * salvando em `ufop_ofertas_cache.json`.
     */
    suspend fun refreshConsolidatedFromRemote(context: Context): OfferingsRefreshResult =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            val currentCatalog = loadCatalog(appContext)
            val downloadedJson = downloadRemoteText(
                initialUrl = REMOTE_CATALOG_URL,
                acceptHeader = "application/json",
                urlValidator = ::isTrustedRemoteCatalogUrl
            ).getOrElse { error ->
                return@withContext OfferingsRefreshResult.Failure(
                    error.message ?: "Não foi possível atualizar o catálogo de ofertas agora."
                )
            }

            val result = validateAndPersistRemoteJson(
                filesDir = appContext.filesDir,
                rawJson = downloadedJson,
                currentCatalog = currentCatalog
            )
            if (result is OfferingsRefreshResult.Success && result.updatedFromNetwork) {
                synchronized(loadLock) {
                    cachedCatalog = result.catalog
                }
            }
            result
        }

    internal fun validateAndPersistRemoteJson(
        filesDir: File,
        rawJson: String,
        currentCatalog: UfopOfferingsCatalogData?
    ): OfferingsRefreshResult {
        val remoteBytes = rawJson.toByteArray(Charsets.UTF_8)
        if (remoteBytes.size > MAX_REMOTE_PAYLOAD_BYTES) {
            return OfferingsRefreshResult.Failure("O arquivo de ofertas recebido excede o limite permitido.")
        }
        val parsedRemote = parseCatalogStrict(rawJson, isFromRemoteCache = true)
            ?: return OfferingsRefreshResult.Failure("As ofertas recebidas estão em formato inválido.")
        if (parsedRemote.offerings.isEmpty()) {
            return OfferingsRefreshResult.Failure("Nenhuma oferta disponível no catálogo online.")
        }

        val remoteInstant = parseInstantOrNull(parsedRemote.generatedAt)
        val currentInstant = currentCatalog?.generatedAt?.let(::parseInstantOrNull)
        if (currentCatalog != null &&
            currentCatalog.offerings.isNotEmpty() &&
            currentInstant != null &&
            remoteInstant != null &&
            !remoteInstant.isAfter(currentInstant)
        ) {
            return OfferingsRefreshResult.Success(
                catalog = currentCatalog,
                updatedFromNetwork = false,
                message = "As ofertas já estão na versão mais recente."
            )
        }

        val writeError = writeCacheAtomically(filesDir, rawJson)
        if (writeError != null) {
            return OfferingsRefreshResult.Failure("Não foi possível salvar as ofertas atualizadas no dispositivo.")
        }

        return OfferingsRefreshResult.Success(
            catalog = parsedRemote,
            updatedFromNetwork = true,
            message = "Catálogo atualizado: ${parsedRemote.courseCount} disciplinas e ${parsedRemote.sectionCount} turmas."
        )
    }

    /**
     * Atualização ao vivo por departamento direto do portal de horários da UFOP (`zeppelin10.ufop.br`),
     * mantendo sessão de cookies + token de formulário e mesclando no cache local.
     */
    suspend fun refreshDepartmentLiveFromZeppelin(
        context: Context,
        department: PlannerDepartment
    ): OfferingsRefreshResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val currentCatalog = loadCatalog(appContext)
        val targetSemester = currentCatalog.semester.ifBlank { "2026/2" }
        val fetched = fetchDepartmentOfferingsLive(department = department, semester = targetSemester)
            .getOrElse { error ->
                return@withContext OfferingsRefreshResult.Failure(
                    error.message ?: "Não foi possível consultar o departamento ${department.code} no portal da UFOP."
                )
            }

        val merged = mergeDepartmentOfferings(
            baseCatalog = currentCatalog,
            department = department,
            updatedOfferings = fetched,
            updatedAtIso = Instant.now().toString()
        )
        val serialized = serializeCatalogToJson(merged)
        val writeError = writeCacheAtomically(appContext.filesDir, serialized)
        if (writeError != null) {
            return@withContext OfferingsRefreshResult.Failure(
                "Ofertas obtidas, mas não foi possível salvar no armazenamento local."
            )
        }

        synchronized(loadLock) {
            cachedCatalog = merged
        }
        val sectionsCount = fetched.sumOf { it.turmas.size }
        OfferingsRefreshResult.Success(
            catalog = merged,
            updatedFromNetwork = true,
            message = "${department.code} atualizado ao vivo: ${fetched.size} disciplinas e $sectionsCount turmas."
        )
    }

    internal fun mergeDepartmentOfferings(
        baseCatalog: UfopOfferingsCatalogData,
        department: PlannerDepartment,
        updatedOfferings: List<PlannerOffering>,
        updatedAtIso: String
    ): UfopOfferingsCatalogData {
        val targetDept = department.code.trim().uppercase(Locale.ROOT)
        val remaining = baseCatalog.offerings.filterNot {
            it.department.equals(targetDept, ignoreCase = true)
        }
        val combined = (remaining + updatedOfferings)
            .sortedWith(compareBy<PlannerOffering> { it.department }.thenBy { it.code })

        val updatedDepartments = if (baseCatalog.departments.any { it.code.equals(targetDept, ignoreCase = true) }) {
            baseCatalog.departments
        } else {
            (baseCatalog.departments + department).sortedBy { it.code }
        }

        return baseCatalog.copy(
            generatedAt = updatedAtIso,
            departmentCount = updatedDepartments.size,
            courseCount = combined.size,
            sectionCount = combined.sumOf { it.turmas.size },
            departments = updatedDepartments,
            offerings = combined,
            isFromRemoteCache = true
        )
    }

    private fun fetchDepartmentOfferingsLive(
        department: PlannerDepartment,
        semester: String = "2026/2"
    ): Result<List<PlannerOffering>> =
        runCatching {
            val cookieJar = LinkedHashMap<String, String>()
            val initialResponse = executeZeppelinRequest(
                initialUrl = ZEPPELIN_BASE_URL,
                method = "GET",
                postBody = null,
                cookieJar = cookieJar
            )

            val viewState = extractJsfViewState(initialResponse.body)
                ?: throw IllegalStateException("Não foi possível iniciar a consulta no portal de horários da UFOP.")
            val formAction = resolveJsfFormAction(initialResponse.finalUrl, initialResponse.body)
            val trigger = resolveDepartmentTriggerId(initialResponse.body, department)
                ?: throw IllegalStateException("Departamento ${department.code} não encontrado na listagem atual da UFOP.")

            val formParams = LinkedHashMap<String, String>()
            formParams["formPrincipal"] = "formPrincipal"
            formParams["formPrincipal:anoSemestre"] = semester.ifBlank { "2026/2" }
            formParams[trigger] = trigger
            formParams["javax.faces.ViewState"] = viewState

            val encodedBody = formParams.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }

            val deptResponse = executeZeppelinRequest(
                initialUrl = formAction,
                method = "POST",
                postBody = encodedBody,
                cookieJar = cookieJar
            )

            val offerings = parseZeppelinDepartmentHtml(
                html = deptResponse.body,
                department = department
            )
            if (offerings.isEmpty()) {
                throw IllegalStateException("Nenhuma turma publicada encontrada para ${department.code} no momento.")
            }
            offerings
        }

    private data class HttpTextResponse(
        val finalUrl: String,
        val body: String
    )

    private fun executeZeppelinRequest(
        initialUrl: String,
        method: String,
        postBody: String?,
        cookieJar: MutableMap<String, String>
    ): HttpTextResponse {
        var currentUrl = initialUrl
        var currentMethod = method
        var currentBody = postBody
        var redirects = 0

        while (true) {
            if (!isTrustedZeppelinUrl(currentUrl)) {
                throw SecurityException("Endereço fora do domínio oficial da UFOP recusado.")
            }
            val parsedUrl = URL(currentUrl)
            val connection = (parsedUrl.openConnection() as? HttpsURLConnection)
                ?: throw IllegalStateException("Conexão segura indisponível.")
            try {
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.requestMethod = currentMethod
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
                connection.setRequestProperty("User-Agent", "VidaAcademicaUFOP-Android")
                if (cookieJar.isNotEmpty()) {
                    val cookieHeader = cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" }
                    connection.setRequestProperty("Cookie", cookieHeader)
                }

                if (currentMethod == "POST" && currentBody != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    val bytes = currentBody.toByteArray(Charsets.UTF_8)
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                }

                // Coleta cookies da resposta
                connection.headerFields.forEach { (headerName, values) ->
                    if (headerName.equals("Set-Cookie", ignoreCase = true) && values != null) {
                        for (rawCookie in values) {
                            val pair = rawCookie.substringBefore(';').trim()
                            val eqIdx = pair.indexOf('=')
                            if (eqIdx > 0) {
                                val k = pair.substring(0, eqIdx).trim()
                                val v = pair.substring(eqIdx + 1).trim()
                                if (k.isNotEmpty()) cookieJar[k] = v
                            }
                        }
                    }
                }

                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 ||
                    code == 308
                ) {
                    val location = connection.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isEmpty() || redirects >= MAX_HTTPS_REDIRECTS) {
                        throw IllegalStateException("Redirecionamento inválido ao consultar a UFOP.")
                    }
                    val nextUrl = URL(parsedUrl, location).toString()
                    if (!isTrustedZeppelinUrl(nextUrl)) {
                        throw SecurityException("Redirecionamento para endereço não confiável recusado.")
                    }
                    currentUrl = nextUrl
                    if (code == HttpURLConnection.HTTP_SEE_OTHER || code == HttpURLConnection.HTTP_MOVED_TEMP) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    redirects += 1
                    continue
                }

                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("O portal de horários da UFOP está temporariamente indisponível.")
                }

                val responseBody = readBoundedUtf8(connection)
                return HttpTextResponse(finalUrl = currentUrl, body = responseBody)
            } finally {
                connection.disconnect()
            }
        }
    }

    internal fun extractJsfViewState(html: String): String? {
        val m1 = VIEW_STATE_NAME_FIRST_REGEX.find(html)
        if (m1 != null) return decodeHtmlEntities(m1.groupValues[1])
        val m2 = VIEW_STATE_VALUE_FIRST_REGEX.find(html)
        if (m2 != null) return decodeHtmlEntities(m2.groupValues[1])
        return null
    }

    private fun resolveJsfFormAction(baseUrl: String, html: String): String {
        val actionMatch = FORM_ACTION_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim()
        if (actionMatch.isNullOrEmpty()) return baseUrl
        return runCatching {
            val resolved = URL(URL(baseUrl), decodeHtmlEntities(actionMatch)).toString()
            if (isTrustedZeppelinUrl(resolved)) resolved else baseUrl
        }.getOrDefault(baseUrl)
    }

    internal fun resolveDepartmentTriggerId(html: String, department: PlannerDepartment): String? {
        val targetCode = department.code.trim().uppercase(Locale.ROOT)
        val targetNormName = normalizeSearch(department.name)

        // Procura linha da tabela contendo sigla ou nome do departamento e extrai o id do botão/link JSF
        for (rowMatch in TR_REGEX.findAll(html)) {
            val rowHtml = rowMatch.value
            val plainRow = stripHtmlTags(rowHtml)
            val normRow = normalizeSearch(plainRow)
            val matchesCode = targetCode.isNotEmpty() &&
                Regex("""\b${Regex.escape(targetCode)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(plainRow)
            val matchesName = targetNormName.length >= 6 && normRow.contains(targetNormName)
            if (matchesCode || matchesName) {
                val triggerMatch = JSF_TRIGGER_ID_REGEX.find(rowHtml)
                if (triggerMatch != null) {
                    return triggerMatch.groupValues[1]
                }
            }
        }

        if (department.rowIndex >= 0) {
            return "formPrincipal:tabela:${department.rowIndex}:j_idt25"
        }
        return null
    }

    /**
     * Faz o parsing das linhas de ofertas de um departamento retornadas pelo HTML do Zeppelin10.
     * Suporta extração direta pelos spans `formPrincipal:tabela:{i}:<campo>` (Disciplina, Código,
     * Modalidade, Turma, Horário, Oferta, Vagas Restantes, Matriculados, Professores, Prédio,
     * Idioma, Reserva) com fallback posicional por `<td>`.
     */
    internal fun parseZeppelinDepartmentHtml(
        html: String,
        department: PlannerDepartment
    ): List<PlannerOffering> {
        val deptCode = department.code.trim().uppercase(Locale.ROOT)
        val deptName = department.name.ifBlank { deptCode }

        data class RawSection(
            val code: String,
            val name: String,
            val modality: String,
            val turma: PlannerTurma
        )

        val sections = mutableListOf<RawSection>()
        for (rowMatch in TR_REGEX.findAll(html)) {
            val rowHtml = rowMatch.value

            val fieldsBySpan = HashMap<String, String>()
            for (spanMatch in ZEPPELIN_SPAN_FIELD_REGEX.findAll(rowHtml)) {
                val fieldKey = spanMatch.groupValues[1].lowercase(Locale.ROOT)
                fieldsBySpan[fieldKey] = stripHtmlTags(spanMatch.groupValues[2]).trim()
            }

            val cells = if (fieldsBySpan.isEmpty()) {
                TD_REGEX.findAll(rowHtml)
                    .map { stripHtmlTags(it.groupValues[1]).trim() }
                    .toList()
            } else {
                emptyList()
            }

            val rawCode: String
            val name: String
            val ofertaModality: String
            val turmaRaw: String
            val rawSchedule: String
            val vacanciesRemaining: Int
            val enrolledCount: Int
            val professorsRaw: String
            val building: String
            val language: String
            val reservation: String

            if (fieldsBySpan.containsKey("codigo")) {
                rawCode = fieldsBySpan["codigo"].orEmpty().uppercase(Locale.ROOT)
                if (!COURSE_CODE_EXACT_REGEX.matches(rawCode)) continue
                name = fieldsBySpan["disciplina"].orEmpty().ifBlank { rawCode }
                val ofertaField = fieldsBySpan["oferta"].orEmpty()
                val modField = fieldsBySpan["modalidade"].orEmpty()
                ofertaModality = ofertaField.ifBlank { modField }
                turmaRaw = fieldsBySpan["turma"].orEmpty().ifBlank { "11" }
                rawSchedule = fieldsBySpan["horario"].orEmpty()
                vacanciesRemaining = fieldsBySpan["vagas"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                enrolledCount = fieldsBySpan["matriculados"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                professorsRaw = fieldsBySpan["professores"].orEmpty()
                building = fieldsBySpan["predio"].orEmpty()
                language = fieldsBySpan["idioma"].orEmpty()
                reservation = fieldsBySpan["reserva"].orEmpty()
            } else {
                if (cells.size < 5) continue
                val codeIdx = when {
                    cells.size >= 10 && COURSE_CODE_EXACT_REGEX.matches(cells[1].uppercase(Locale.ROOT)) -> 1
                    COURSE_CODE_EXACT_REGEX.matches(cells[0].uppercase(Locale.ROOT)) -> 0
                    else -> cells.indexOfFirst { COURSE_CODE_EXACT_REGEX.matches(it.uppercase(Locale.ROOT)) }
                }
                if (codeIdx < 0) continue

                rawCode = cells[codeIdx].uppercase(Locale.ROOT)
                name = if (codeIdx == 1) cells[0].ifBlank { rawCode } else cells.getOrNull(1).orEmpty().ifBlank { rawCode }
                val modCell = cells.getOrNull(codeIdx + 1).orEmpty()
                turmaRaw = cells.getOrNull(codeIdx + 2).orEmpty().ifBlank { "11" }
                rawSchedule = cells.getOrNull(codeIdx + 3).orEmpty()
                val ofertaCell = cells.getOrNull(codeIdx + 4).orEmpty()
                ofertaModality = ofertaCell.ifBlank { modCell }
                vacanciesRemaining = cells.getOrNull(codeIdx + 5)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                enrolledCount = cells.getOrNull(codeIdx + 6)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                professorsRaw = cells.getOrNull(codeIdx + 7).orEmpty()
                building = cells.getOrNull(codeIdx + 8).orEmpty()
                language = cells.getOrNull(codeIdx + 9).orEmpty()
                reservation = cells.getOrNull(codeIdx + 10).orEmpty()
            }

            val vacanciesTotal = (vacanciesRemaining + enrolledCount).coerceAtLeast(0)
            val slots = parseZeppelinScheduleString(rawSchedule)
            val professors = normalizeProfessorsList(
                professorsRaw.split(" / ", "/", ";", "\n")
            )

            val cleanTurma = turmaRaw.trim().uppercase(Locale.ROOT)
            val derivedType = resolveTurmaType(cleanTurma, slots)
            val turmaLabel = formatTurmaLabel(cleanTurma, derivedType)

            sections.add(
                RawSection(
                    code = rawCode,
                    name = name,
                    modality = ofertaModality,
                    turma = PlannerTurma(
                        id = cleanTurma,
                        label = turmaLabel,
                        type = derivedType,
                        professors = professors,
                        building = building,
                        language = language,
                        reservation = reservation,
                        vacanciesTotal = vacanciesTotal,
                        vacanciesRemaining = vacanciesRemaining,
                        enrolledCount = enrolledCount,
                        rawSchedule = rawSchedule,
                        slots = slots
                    )
                )
            )
        }

        return sections
            .groupBy { it.code }
            .entries
            .map { (code, group) ->
                val first = group.first()
                val mergedTurmas = LinkedHashMap<String, PlannerTurma>()
                for (sec in group) {
                    val existing = mergedTurmas[sec.turma.id]
                    mergedTurmas[sec.turma.id] = if (existing == null) {
                        sec.turma
                    } else {
                        mergeTurmaEntries(existing, sec.turma)
                    }
                }
                val turmas = mergedTurmas.values.toList()
                val hoursWeek = turmas.maxOfOrNull { it.slots.size }?.takeIf { it > 0 } ?: 4
                val modality = group.firstOrNull { it.modality.isNotBlank() }?.modality ?: ""
                PlannerOffering(
                    code = code,
                    name = first.name,
                    department = deptCode.ifBlank { deriveDepartmentFromCode(code) },
                    departmentName = deptName,
                    modality = modality,
                    hoursWeek = hoursWeek,
                    turmas = turmas
                )
            }
            .sortedBy { it.code }
    }

    private fun mergeTurmaEntries(base: PlannerTurma, incoming: PlannerTurma): PlannerTurma {
        val mergedSlots = deduplicateAndSortSlots(base.slots + incoming.slots)
        val mergedProfessors = normalizeProfessorsList(base.professors + incoming.professors)
        val mergedRawSchedule = mergeDistinctText(base.rawSchedule, incoming.rawSchedule, " / ")
        val mergedBuilding = mergeDistinctText(base.building, incoming.building, " / ")
        val mergedLanguage = mergeDistinctText(base.language, incoming.language, " / ")
        val mergedReservation = mergeDistinctText(base.reservation, incoming.reservation, " / ")
        val vacanciesRemaining = maxOf(base.vacanciesRemaining, incoming.vacanciesRemaining)
        val enrolledCount = maxOf(base.enrolledCount, incoming.enrolledCount)
        val vacanciesTotal = (vacanciesRemaining + enrolledCount).coerceAtLeast(0)
        val mergedType = resolveTurmaType(base.id, mergedSlots, fallbackType = base.type.ifBlank { incoming.type })
        val mergedLabel = formatTurmaLabel(base.id, mergedType)

        return base.copy(
            label = mergedLabel,
            type = mergedType,
            professors = mergedProfessors,
            building = mergedBuilding,
            language = mergedLanguage,
            reservation = mergedReservation,
            vacanciesTotal = vacanciesTotal,
            vacanciesRemaining = vacanciesRemaining,
            enrolledCount = enrolledCount,
            rawSchedule = mergedRawSchedule,
            slots = mergedSlots
        )
    }

    private fun mergeDistinctText(first: String, second: String, separator: String): String {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in listOf(first, second)) {
            for (part in raw.split(separator)) {
                val clean = part.trim()
                if (clean.isNotEmpty() && seen.add(clean.lowercase(Locale.ROOT))) {
                    result.add(clean)
                }
            }
        }
        return result.joinToString(separator)
    }

    internal fun normalizeProfessorsList(rawNames: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in rawNames) {
            val cleaned = PROFESSOR_ROLE_SUFFIX_REGEX.replace(raw.trim(), "").trim()
            if (cleaned.isNotEmpty() && !cleaned.equals("-", ignoreCase = true)) {
                if (seen.add(cleaned.lowercase(Locale.ROOT))) {
                    result.add(cleaned)
                }
            }
        }
        return result
    }

    private fun resolveTurmaType(
        cleanTurma: String,
        slots: List<PlannerSlot>,
        fallbackType: String = ""
    ): String {
        if (cleanTurma.any { it.isLetter() }) {
            return cleanTurma.filter { it.isLetter() || it == '+' }
        }
        val atomicKinds = LinkedHashSet<String>()
        for (slot in slots) {
            for (token in slot.kind.uppercase(Locale.ROOT).split('+')) {
                val trimmed = token.trim()
                if (trimmed.isNotEmpty()) atomicKinds.add(trimmed)
            }
        }
        return when {
            "T" in atomicKinds && "P" in atomicKinds -> "T+P"
            atomicKinds.size > 1 -> atomicKinds.joinToString("+")
            atomicKinds.size == 1 -> atomicKinds.first()
            else -> fallbackType
        }
    }

    private fun formatTurmaLabel(cleanTurma: String, derivedType: String): String =
        if (cleanTurma.any { it.isLetter() } || derivedType.isEmpty()) {
            cleanTurma
        } else {
            "$cleanTurma$derivedType"
        }

    /**
     * Normaliza strings de horário UFOP/Zeppelin10 para os 16 slots oficiais de 50 min.
     * Exemplos suportados:
     * - `SEG 15:20-17:00(T) / QUA 15:20-17:00(T)`
     * - `TER 08:20-10:10(T) / QUI 08:20-10:10(P)`
     * - `SEG 17:10 18:00, QUA 17:10 18:00`
     * - `2ª 19:00-20:40 / 4ª 19:00-20:40`
     */
    fun parseZeppelinScheduleString(rawSchedule: String): List<PlannerSlot> {
        val clean = rawSchedule.trim()
        if (clean.isEmpty()) return emptyList()

        val result = mutableListOf<PlannerSlot>()
        val segments = clean.split('/', ',', ';', '\n')
        var lastDay: String? = null

        for (rawSegment in segments) {
            val segment = rawSegment.trim()
            if (segment.isEmpty()) continue

            val dayMatch = DAY_TOKEN_REGEX.find(segment)
            val day = dayMatch?.let { normalizeDayKey(it.value) } ?: lastDay ?: continue
            lastDay = day

            // 1) Tenta intervalos no formato HH:MM-HH:MM com tipo opcional (T)/(P)/(E)
            val rangeMatches = TIME_RANGE_REGEX.findAll(segment).toList()
            if (rangeMatches.isNotEmpty()) {
                for (rm in rangeMatches) {
                    val startStr = normalizeHHMM(rm.groupValues[1])
                    val endStr = normalizeHHMM(rm.groupValues[2])
                    val kind = rm.groupValues.getOrNull(3)?.trim()?.uppercase(Locale.ROOT).orEmpty()
                    val startMin = parseMinutes(startStr) ?: continue
                    val endMin = parseMinutes(endStr) ?: continue
                    if (endMin <= startMin) continue

                    val matchedCanonical = SemesterPlannerEngine.TIME_SLOTS.filter { canonical ->
                        val cStart = parseMinutes(canonical.time) ?: return@filter false
                        val cEnd = parseMinutes(canonical.end) ?: return@filter false
                        val overlap = minOf(endMin, cEnd) - maxOf(startMin, cStart)
                        overlap >= 25
                    }
                    if (matchedCanonical.isNotEmpty()) {
                        for (c in matchedCanonical) {
                            result.add(
                                PlannerSlot(
                                    day = day,
                                    time = c.time,
                                    end = c.end,
                                    turno = c.turno,
                                    kind = kind
                                )
                            )
                        }
                    } else {
                        result.add(
                            PlannerSlot(
                                day = day,
                                time = startStr,
                                end = endStr,
                                turno = inferTurno(startStr),
                                kind = kind
                            )
                        )
                    }
                }
                continue
            }

            // 2) Fallback: lista de horários iniciais separados por espaço (ex.: `SEG 17:10 18:00`)
            val kindFallback = KIND_PAREN_REGEX.find(segment)?.groupValues?.getOrNull(1)
                ?.uppercase(Locale.ROOT).orEmpty()
            val singleTimes = SINGLE_TIME_REGEX.findAll(segment).map { normalizeHHMM(it.value) }.toList()
            for (t in singleTimes) {
                val canonical = SemesterPlannerEngine.canonicalSlotByStart(t)
                result.add(
                    PlannerSlot(
                        day = day,
                        time = canonical?.time ?: t,
                        end = canonical?.end ?: addMinutes(t, 50),
                        turno = canonical?.turno ?: inferTurno(t),
                        kind = kindFallback
                    )
                )
            }
        }

        return deduplicateAndSortSlots(result)
    }

    internal fun isTrustedRemoteCatalogUrl(rawUrl: String): Boolean =
        isTrustedHttpsUrl(rawUrl, TRUSTED_REMOTE_HOSTS)

    internal fun isTrustedZeppelinUrl(rawUrl: String): Boolean =
        isTrustedHttpsUrl(rawUrl, TRUSTED_ZEPPELIN_HOSTS)

    private fun isTrustedHttpsUrl(rawUrl: String, allowedHosts: Set<String>): Boolean {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return false
        val uri = try {
            URI(clean)
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        if (uri.port != -1 && uri.port != 443) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return host in allowedHosts
    }

    private fun downloadRemoteText(
        initialUrl: String,
        acceptHeader: String,
        urlValidator: (String) -> Boolean
    ): Result<String> = runCatching {
        var currentUrl = initialUrl
        var redirects = 0
        while (true) {
            if (!urlValidator(currentUrl)) {
                throw SecurityException("Endereço de atualização não confiável recusado.")
            }
            val parsedUrl = URL(currentUrl)
            val connection = (parsedUrl.openConnection() as? HttpsURLConnection)
                ?: throw IllegalStateException("Conexão segura indisponível.")
            try {
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", acceptHeader)
                connection.setRequestProperty("User-Agent", "VidaAcademicaUFOP-Android")

                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 ||
                    code == 308
                ) {
                    val location = connection.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isEmpty() || redirects >= MAX_HTTPS_REDIRECTS) {
                        throw IllegalStateException("Redirecionamento inválido ao atualizar ofertas.")
                    }
                    val nextUrl = URL(parsedUrl, location).toString()
                    if (!urlValidator(nextUrl)) {
                        throw SecurityException("Redirecionamento para endereço não confiável recusado.")
                    }
                    currentUrl = nextUrl
                    redirects += 1
                    continue
                }

                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("Serviço de ofertas indisponível no momento.")
                }

                return@runCatching readBoundedUtf8(connection)
            } finally {
                connection.disconnect()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("Unreachable")
    }

    private fun readBoundedUtf8(connection: HttpsURLConnection): String {
        val contentLength = connection.contentLengthLong
        if (contentLength > MAX_REMOTE_PAYLOAD_BYTES) {
            throw IllegalStateException("Arquivo de ofertas acima do limite permitido.")
        }
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var totalRead = 0
        connection.inputStream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                totalRead += read
                if (totalRead > MAX_REMOTE_PAYLOAD_BYTES) {
                    throw IllegalStateException("Arquivo de ofertas acima do limite permitido.")
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun writeCacheAtomically(filesDir: File, rawJson: String): Throwable? = runCatching {
        if (!filesDir.exists()) {
            filesDir.mkdirs()
        }
        val targetFile = File(filesDir, CACHE_FILE_NAME)
        val tempFile = File(filesDir, "$CACHE_FILE_NAME.tmp")
        tempFile.writeText(rawJson, Charsets.UTF_8)
        if (!tempFile.renameTo(targetFile)) {
            targetFile.writeText(rawJson, Charsets.UTF_8)
            tempFile.delete()
        }
    }.exceptionOrNull()

    fun formatUpdatedTimestampPtBr(generatedAt: String): String {
        val instant = parseInstantOrNull(generatedAt) ?: return "Base offline"
        val zoned = instant.atZone(ZoneId.systemDefault())
        return "Atualizado em ${UPDATED_FORMATTER.format(zoned)}"
    }

    internal fun parseInstantOrNull(raw: String): Instant? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        return runCatching { Instant.parse(clean) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(clean).toInstant() }.getOrNull()
    }

    internal fun normalizeDayKey(raw: String): String? {
        val norm = normalizeSearch(raw)
        return when {
            norm.startsWith("seg") || norm == "2" || norm.startsWith("2a") -> "SEG"
            norm.startsWith("ter") || norm == "3" || norm.startsWith("3a") -> "TER"
            norm.startsWith("qua") || norm == "4" || norm.startsWith("4a") -> "QUA"
            norm.startsWith("qui") || norm == "5" || norm.startsWith("5a") -> "QUI"
            norm.startsWith("sex") || norm == "6" || norm.startsWith("6a") -> "SEX"
            norm.startsWith("sab") || norm == "7" || norm.startsWith("7a") -> "SAB"
            else -> null
        }
    }

    internal fun normalizeSearch(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        return decomposed.replace(DIACRITICS_REGEX, "").lowercase(Locale.ROOT)
    }

    private fun deduplicateAndSortSlots(slots: List<PlannerSlot>): List<PlannerSlot> {
        val dayOrder = mapOf("SEG" to 1, "TER" to 2, "QUA" to 3, "QUI" to 4, "SEX" to 5, "SAB" to 6)
        return slots
            .distinctBy { "${it.day}_${it.time}" }
            .sortedWith(compareBy<PlannerSlot> { dayOrder[it.day] ?: 99 }.thenBy { parseMinutes(it.time) ?: Int.MAX_VALUE })
    }

    private fun deriveDepartmentFromCode(code: String): String {
        val prefix = code.takeWhile { it.isLetter() }.uppercase(Locale.ROOT)
        return when (prefix) {
            "BCC" -> "DECOM"
            "MTM" -> "DEMAT"
            "FIS" -> "DEFIS"
            "CAT" -> "DECAT"
            "QUI" -> "DEQUI"
            "EST" -> "DEEST"
            "CIV" -> "DECIV"
            "PRO" -> "DEPRO"
            "MIN" -> "DEMIN"
            "MET" -> "DEMET"
            "GEO" -> "DEGEO"
            "ARQ" -> "DEARQ"
            "DIR" -> "DEDIR"
            "ECO" -> "DEECO"
            "HIS" -> "DEHIS"
            "LET" -> "DELET"
            "MED" -> "DEMED"
            "FAR" -> "DEFAR"
            "NUT" -> "DENUT"
            "AMB" -> "DEAMB"
            "MEC" -> "DEMEC"
            "CSI" -> "DECSI"
            "ENP" -> "DEENP"
            "ELT" -> "DEELT"
            else -> if (prefix.length >= 3) "DE$prefix" else "UFOP"
        }
    }

    private fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(':')
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun normalizeHHMM(raw: String): String {
        val parts = raw.trim().split(':')
        if (parts.size != 2) return raw.trim()
        val h = parts[0].toIntOrNull() ?: return raw.trim()
        val m = parts[1].toIntOrNull() ?: return raw.trim()
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private fun addMinutes(hhmm: String, deltaMinutes: Int): String {
        val base = parseMinutes(hhmm) ?: return hhmm
        val total = (base + deltaMinutes).coerceIn(0, 23 * 60 + 59)
        return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    }

    private fun inferTurno(hhmm: String): String {
        val min = parseMinutes(hhmm) ?: return "manha"
        return when {
            min < 13 * 60 -> "manha"
            min < 19 * 60 -> "tarde"
            else -> "noite"
        }
    }

    private fun stripHtmlTags(raw: String): String {
        val withoutBreaks = raw.replace(BR_TAG_REGEX, ", ")
        val withoutTags = withoutBreaks.replace(HTML_TAG_REGEX, " ")
        return decodeHtmlEntities(withoutTags).replace(WHITESPACE_REGEX, " ").trim()
    }

    internal fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var text = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&aacute;", "á").replace("&Aacute;", "Á")
            .replace("&agrave;", "à").replace("&Agrave;", "À")
            .replace("&acirc;", "â").replace("&Acirc;", "Â")
            .replace("&atilde;", "ã").replace("&Atilde;", "Ã")
            .replace("&eacute;", "é").replace("&Eacute;", "É")
            .replace("&ecirc;", "ê").replace("&Ecirc;", "Ê")
            .replace("&iacute;", "í").replace("&Iacute;", "Í")
            .replace("&oacute;", "ó").replace("&Oacute;", "Ó")
            .replace("&ocirc;", "ô").replace("&Ocirc;", "Ô")
            .replace("&otilde;", "õ").replace("&Otilde;", "Õ")
            .replace("&uacute;", "ú").replace("&Uacute;", "Ú")
            .replace("&ccedil;", "ç").replace("&Ccedil;", "Ç")
            .replace("&ordm;", "º").replace("&ordf;", "ª")
            .replace("&ndash;", "–").replace("&mdash;", "—")
        text = NUMERIC_HEX_ENTITY_REGEX.replace(text) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
        text = NUMERIC_DEC_ENTITY_REGEX.replace(text) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        return text
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private val DIACRITICS_REGEX = "\\p{Mn}+".toRegex()
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val TR_REGEX = Regex("""<tr\b[^>]*>.*?</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TD_REGEX = Regex("""<td\b[^>]*>(.*?)</td>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val COURSE_CODE_EXACT_REGEX = Regex("""^[A-Z]{2,5}\d{3,4}[A-Z]?$""")
    private val VIEW_STATE_NAME_FIRST_REGEX = Regex(
        """name\s*=\s*["']javax\.faces\.ViewState["'][^>]*value\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val VIEW_STATE_VALUE_FIRST_REGEX = Regex(
        """value\s*=\s*["']([^"']+)["'][^>]*name\s*=\s*["']javax\.faces\.ViewState["']""",
        RegexOption.IGNORE_CASE
    )
    private val FORM_ACTION_REGEX = Regex(
        """<form\b[^>]*id\s*=\s*["']formPrincipal["'][^>]*action\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val JSF_TRIGGER_ID_REGEX = Regex(
        """(formPrincipal:tabela:\d+:j_idt\d+)"""
    )
    private val ZEPPELIN_SPAN_FIELD_REGEX = Regex(
        """<span\b[^>]*id\s*=\s*["']formPrincipal:tabela:\d+:(disciplina|codigo|modalidade|turma|horario|oferta|vagas|matriculados|professores|predio|idioma|reserva)["'][^>]*>(.*?)</span>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val DAY_TOKEN_REGEX = Regex(
        """\b(SEG(?:UNDA(?:-FEIRA)?)?|TER(?:[CÇ]A(?:-FEIRA)?)?|QUA(?:RTA(?:-FEIRA)?)?|QUI(?:NTA(?:-FEIRA)?)?|SEX(?:TA(?:-FEIRA)?)?|S[AÁ]B(?:ADO)?|[2-7][ªa])\b""",
        RegexOption.IGNORE_CASE
    )
    private val TIME_RANGE_REGEX = Regex(
        """(\d{1,2}:\d{2})\s*[-–]\s*(\d{1,2}:\d{2})(?:\s*\(\s*([A-Za-z+]+)\s*\))?"""
    )
    private val SINGLE_TIME_REGEX = Regex("""\b\d{1,2}:\d{2}\b""")
    private val KIND_PAREN_REGEX = Regex("""\(\s*([A-Za-z+]+)\s*\)""")
    private val PROFESSOR_ROLE_SUFFIX_REGEX = Regex("""\s*\((?:T\+P|T|P)\)\s*$""", RegexOption.IGNORE_CASE)
    private val NUMERIC_HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")
    private val NUMERIC_DEC_ENTITY_REGEX = Regex("""&#(\d+);""")
    private val UPDATED_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR"))
}

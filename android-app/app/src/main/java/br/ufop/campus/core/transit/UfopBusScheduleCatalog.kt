package br.ufop.campus.core.transit

import android.content.Context
import android.content.SharedPreferences
import br.ufop.campus.core.ffi.stripDiacriticsLower
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

enum class BusDayType(
    val jsonKey: String,
    val label: String
) {
    WEEKDAY("weekday", "Seg–Sex"),
    SATURDAY("saturday", "Sábado"),
    SUNDAY("sunday", "Domingo")
}

enum class BusCategoryFilter(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritas"),
    URBANA_OP("Urbano OP"),
    INTERMUNICIPAL("OP ↔ Mariana")
}

data class BusSourceInfo(
    val operatorId: String,
    val operatorName: String,
    val url: String
)

data class BusStopEstimate(
    val id: String,
    val name: String,
    val offsetMinutes: Int
)

data class BusDeparture(
    val time: String,
    val note: String? = null,
    val inTransit: Boolean = false
)

data class BusDirectionSchedule(
    val id: String,
    val origin: String,
    val destination: String,
    val label: String,
    val stops: List<BusStopEstimate>,
    val departures: List<BusDeparture>
)

data class BusDaySchedule(
    val available: Boolean,
    val unavailableNotice: String? = null,
    val directions: List<BusDirectionSchedule>
)

data class BusLine(
    val id: String,
    val code: String,
    val name: String,
    val operatorId: String,
    val operatorName: String,
    val category: String,
    val sourceUrl: String,
    val campusHighlight: Boolean,
    val notices: List<String>,
    val dayGroups: Map<BusDayType, BusDaySchedule>
) {
    fun daySchedule(dayType: BusDayType): BusDaySchedule =
        dayGroups[dayType] ?: BusDaySchedule(
            available = false,
            unavailableNotice = "Não há horários cadastrados para este dia.",
            directions = emptyList()
        )

    val allStops: List<BusStopEstimate>
        get() = dayGroups.values
            .asSequence()
            .flatMap { it.directions.asSequence() }
            .flatMap { it.stops.asSequence() }
            .toList()
}

data class BusScheduleCatalog(
    val schemaVersion: Int,
    val generatedAt: String,
    val sources: List<BusSourceInfo>,
    val lines: List<BusLine>,
    val isFromRemoteCache: Boolean = false
) {
    companion object {
        fun empty(): BusScheduleCatalog = BusScheduleCatalog(
            schemaVersion = 1,
            generatedAt = "",
            sources = emptyList(),
            lines = emptyList(),
            isFromRemoteCache = false
        )
    }
}

data class NextBusLookup(
    val departure: BusDeparture,
    val adjustedTime: String,
    val departureMinutes: Int,
    val minutesUntil: Int,
    val isTomorrow: Boolean,
    val offsetMinutes: Int
)

sealed interface BusRefreshResult {
    data class Success(
        val catalog: BusScheduleCatalog,
        val updatedFromNetwork: Boolean
    ) : BusRefreshResult

    data class Failure(
        val message: String
    ) : BusRefreshResult
}

object UfopBusScheduleCatalog {

    const val ASSET_FILE_NAME = "ufop_bus_schedules.json"
    const val CACHE_FILE_NAME = "ufop_bus_schedules_cache.json"
    const val REMOTE_SCHEDULE_URL =
        "https://nuncamorto.github.io/Vida-Academica/data/ufop_bus_schedules.json"
    const val PREFS_NAME = "ufop_bus_prefs"
    const val PREF_FAVORITES_KEY = "favorite_bus_line_ids"
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val MAX_REMOTE_PAYLOAD_BYTES = 512 * 1024
    const val CONNECT_TIMEOUT_MS = 8_000
    const val READ_TIMEOUT_MS = 8_000
    private const val MAX_HTTPS_REDIRECTS = 3
    private const val MINUTES_PER_DAY = 24 * 60
    private val TRUSTED_REMOTE_HOSTS = setOf("nuncamorto.github.io")

    private val loadLock = Any()

    @Volatile
    private var cachedCatalog: BusScheduleCatalog? = null

    fun clearMemoryCache() {
        synchronized(loadLock) {
            cachedCatalog = null
        }
    }

    fun loadCatalog(context: Context, forceReload: Boolean = false): BusScheduleCatalog {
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
    ): BusScheduleCatalog {
        val bundled = parseCatalogStrict(bundledJson, isFromRemoteCache = false)
            ?: loadFromJson(bundledJson, isFromRemoteCache = false).takeIf { it.lines.isNotEmpty() }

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
        bundled: BusScheduleCatalog?,
        cached: BusScheduleCatalog?
    ): BusScheduleCatalog {
        if (cached != null && cached.lines.isNotEmpty()) {
            if (bundled == null || bundled.lines.isEmpty()) {
                return cached
            }
            val cachedInstant = parseInstantOrNull(cached.generatedAt)
            val bundledInstant = parseInstantOrNull(bundled.generatedAt)
            if (cachedInstant != null && (bundledInstant == null || cachedInstant.isAfter(bundledInstant))) {
                return cached
            }
        }
        return bundled ?: BusScheduleCatalog.empty()
    }

    fun loadFromJson(
        jsonText: String,
        isFromRemoteCache: Boolean = false
    ): BusScheduleCatalog = parseCatalogStrict(jsonText, isFromRemoteCache = isFromRemoteCache)
        ?: BusScheduleCatalog.empty()

    internal fun parseCatalogStrict(
        jsonText: String,
        isFromRemoteCache: Boolean = false
    ): BusScheduleCatalog? {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val root = JSONObject(trimmed)
            val schemaVersion = root.optInt("schemaVersion", -1)
            if (schemaVersion != SUPPORTED_SCHEMA_VERSION) return null

            val generatedAt = root.optNullableString("generatedAt") ?: return null
            if (parseInstantOrNull(generatedAt) == null) return null

            val sources = parseSources(root.optJSONArray("sources"))
            val linesArr = root.optJSONArray("lines") ?: return null
            if (linesArr.length() == 0) return null

            val lines = ArrayList<BusLine>(linesArr.length())
            for (i in 0 until linesArr.length()) {
                val lineObj = linesArr.optJSONObject(i) ?: return null
                val parsedLine = parseLineStrict(lineObj) ?: return null
                lines.add(parsedLine)
            }

            BusScheduleCatalog(
                schemaVersion = schemaVersion,
                generatedAt = generatedAt,
                sources = sources,
                lines = lines,
                isFromRemoteCache = isFromRemoteCache
            )
        }.getOrNull()
    }

    private fun parseSources(sourcesArr: JSONArray?): List<BusSourceInfo> {
        if (sourcesArr == null || sourcesArr.length() == 0) return emptyList()
        val list = ArrayList<BusSourceInfo>(sourcesArr.length())
        for (i in 0 until sourcesArr.length()) {
            val obj = sourcesArr.optJSONObject(i) ?: continue
            val operatorId = obj.optNullableString("operatorId") ?: continue
            val operatorName = obj.optNullableString("operatorName") ?: continue
            val url = obj.optNullableString("url") ?: ""
            list.add(
                BusSourceInfo(
                    operatorId = operatorId,
                    operatorName = operatorName,
                    url = url
                )
            )
        }
        return list
    }

    private fun parseLineStrict(obj: JSONObject): BusLine? {
        val id = obj.optNullableString("id") ?: return null
        val code = obj.optNullableString("code") ?: return null
        val name = obj.optNullableString("name") ?: return null
        val operatorId = obj.optNullableString("operatorId") ?: return null
        val operatorName = obj.optNullableString("operatorName") ?: return null
        val category = obj.optNullableString("category") ?: return null
        val sourceUrl = obj.optNullableString("sourceUrl") ?: ""
        val campusHighlight = obj.optBoolean("campusHighlight", false)

        val noticesArr = obj.optJSONArray("notices")
        val notices = if (noticesArr != null && noticesArr.length() > 0) {
            ArrayList<String>(noticesArr.length()).apply {
                for (i in 0 until noticesArr.length()) {
                    val notice = noticesArr.optString(i, "").trim()
                    if (notice.isNotEmpty() && !notice.equals("null", ignoreCase = true)) {
                        add(notice)
                    }
                }
            }
        } else {
            emptyList()
        }

        val dayGroupsObj = obj.optJSONObject("dayGroups") ?: return null
        val dayGroups = LinkedHashMap<BusDayType, BusDaySchedule>(BusDayType.entries.size)
        for (dayType in BusDayType.entries) {
            val dayObj = dayGroupsObj.optJSONObject(dayType.jsonKey) ?: return null
            val daySchedule = parseDayScheduleStrict(dayObj) ?: return null
            dayGroups[dayType] = daySchedule
        }

        return BusLine(
            id = id,
            code = code,
            name = name,
            operatorId = operatorId,
            operatorName = operatorName,
            category = category,
            sourceUrl = sourceUrl,
            campusHighlight = campusHighlight,
            notices = notices,
            dayGroups = dayGroups
        )
    }

    private fun parseDayScheduleStrict(obj: JSONObject): BusDaySchedule? {
        val available = obj.optBoolean("available", false)
        val unavailableNotice = obj.optNullableString("unavailableNotice")
        val directionsArr = obj.optJSONArray("directions") ?: JSONArray()
        val directions = ArrayList<BusDirectionSchedule>(directionsArr.length())
        for (i in 0 until directionsArr.length()) {
            val dirObj = directionsArr.optJSONObject(i) ?: return null
            val dir = parseDirectionStrict(dirObj) ?: return null
            directions.add(dir)
        }
        return BusDaySchedule(
            available = available,
            unavailableNotice = unavailableNotice,
            directions = directions
        )
    }

    private fun parseDirectionStrict(obj: JSONObject): BusDirectionSchedule? {
        val id = obj.optNullableString("id") ?: return null
        val origin = obj.optNullableString("origin") ?: return null
        val destination = obj.optNullableString("destination") ?: return null
        val label = obj.optNullableString("label") ?: "$origin → $destination"

        val stopsArr = obj.optJSONArray("stops") ?: JSONArray()
        val stops = ArrayList<BusStopEstimate>(stopsArr.length())
        var previousOffset = -1
        for (i in 0 until stopsArr.length()) {
            val stopObj = stopsArr.optJSONObject(i) ?: return null
            val stopId = stopObj.optNullableString("id") ?: return null
            val stopName = stopObj.optNullableString("name") ?: return null
            if (!stopObj.has("offsetMinutes") || stopObj.isNull("offsetMinutes")) return null
            val offsetMinutes = stopObj.optInt("offsetMinutes", -1)
            if (offsetMinutes < 0) return null
            if (i == 0 && offsetMinutes != 0) return null
            if (offsetMinutes <= previousOffset) return null
            previousOffset = offsetMinutes
            stops.add(
                BusStopEstimate(
                    id = stopId,
                    name = stopName,
                    offsetMinutes = offsetMinutes
                )
            )
        }

        val departuresArr = obj.optJSONArray("departures") ?: JSONArray()
        val departures = ArrayList<BusDeparture>(departuresArr.length())
        for (i in 0 until departuresArr.length()) {
            val depObj = departuresArr.optJSONObject(i) ?: return null
            val time = depObj.optNullableString("time") ?: return null
            if (parseTimeMinutes(time) == null) return null
            val note = depObj.optNullableString("note")
            val inTransit = depObj.optBoolean("inTransit", false)
            departures.add(
                BusDeparture(
                    time = time,
                    note = note,
                    inTransit = inTransit
                )
            )
        }

        return BusDirectionSchedule(
            id = id,
            origin = origin,
            destination = destination,
            label = label,
            stops = stops,
            departures = departures
        )
    }

    suspend fun refreshFromRemote(context: Context): BusRefreshResult =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val currentCatalog = loadCatalog(appContext)
            val downloadedJson = downloadRemoteJson(REMOTE_SCHEDULE_URL)
                .getOrElse { error ->
                    return@withContext BusRefreshResult.Failure(
                        error.message ?: "Não foi possível atualizar os horários agora."
                    )
                }

            val result = validateAndPersistRemoteJson(
                filesDir = appContext.filesDir,
                rawJson = downloadedJson,
                currentCatalog = currentCatalog
            )
            if (result is BusRefreshResult.Success && result.updatedFromNetwork) {
                synchronized(loadLock) {
                    cachedCatalog = result.catalog
                }
            }
            result
        }

    internal fun validateAndPersistRemoteJson(
        filesDir: File,
        rawJson: String,
        currentCatalog: BusScheduleCatalog?
    ): BusRefreshResult {
        val remoteBytes = rawJson.toByteArray(Charsets.UTF_8)
        if (remoteBytes.size > MAX_REMOTE_PAYLOAD_BYTES) {
            return BusRefreshResult.Failure("Os horários recebidos excedem o tamanho máximo permitido.")
        }
        val parsedRemote = parseCatalogStrict(rawJson, isFromRemoteCache = true)
            ?: return BusRefreshResult.Failure("Os horários recebidos estão em formato inválido.")

        val remoteInstant = parseInstantOrNull(parsedRemote.generatedAt)
            ?: return BusRefreshResult.Failure("Data de atualização inválida nos horários recebidos.")
        val currentInstant = currentCatalog?.generatedAt?.let(::parseInstantOrNull)

        if (currentInstant != null && !remoteInstant.isAfter(currentInstant)) {
            return BusRefreshResult.Success(
                catalog = currentCatalog,
                updatedFromNetwork = false
            )
        }

        val writeError = runCatching {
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

        if (writeError != null) {
            return BusRefreshResult.Failure("Não foi possível salvar os horários atualizados no dispositivo.")
        }

        return BusRefreshResult.Success(
            catalog = parsedRemote,
            updatedFromNetwork = true
        )
    }

    internal fun isTrustedRemoteUrl(rawUrl: String): Boolean {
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
        return host in TRUSTED_REMOTE_HOSTS
    }

    private fun downloadRemoteJson(initialUrl: String): Result<String> = runCatching {
        var currentUrl = initialUrl
        var redirects = 0
        while (true) {
            if (!isTrustedRemoteUrl(currentUrl)) {
                throw SecurityException("Endereço de atualização não confiável recusado.")
            }
            val parsedUrl = URL(currentUrl)
            val connection = (parsedUrl.openConnection() as? HttpsURLConnection)
                ?: throw IllegalStateException("Conexão HTTPS indisponível.")
            try {
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "application/json")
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
                        throw IllegalStateException("Redirecionamento inválido ao atualizar horários.")
                    }
                    val nextUrl = URL(parsedUrl, location).toString()
                    if (!isTrustedRemoteUrl(nextUrl)) {
                        throw SecurityException("Redirecionamento para endereço não confiável recusado.")
                    }
                    currentUrl = nextUrl
                    redirects += 1
                    continue
                }

                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("Serviço indisponível no momento (código $code).")
                }

                val contentLength = connection.contentLengthLong
                if (contentLength > MAX_REMOTE_PAYLOAD_BYTES) {
                    throw IllegalStateException("Arquivo de horários acima do limite permitido.")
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
                            throw IllegalStateException("Arquivo de horários acima do limite permitido.")
                        }
                        out.write(buffer, 0, read)
                    }
                }
                return@runCatching out.toString(Charsets.UTF_8.name())
            } finally {
                connection.disconnect()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("Unreachable")
    }

    fun resolveDefaultDayType(date: LocalDate = LocalDate.now()): BusDayType =
        when (date.dayOfWeek) {
            DayOfWeek.SATURDAY -> BusDayType.SATURDAY
            DayOfWeek.SUNDAY -> BusDayType.SUNDAY
            else -> BusDayType.WEEKDAY
        }

    fun currentMinutesOfDay(now: LocalTime = LocalTime.now()): Int =
        now.hour * 60 + now.minute

    fun parseTimeMinutes(timeHHMM: String): Int? {
        val clean = timeHHMM.trim()
        val parts = clean.split(':')
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    fun applyStopOffset(timeHHMM: String, offsetMinutes: Int): String {
        val baseMinutes = parseTimeMinutes(timeHHMM) ?: return timeHHMM
        val total = Math.floorMod(baseMinutes + offsetMinutes, MINUTES_PER_DAY)
        val hours = total / 60
        val minutes = total % 60
        return String.format(Locale.US, "%02d:%02d", hours, minutes)
    }

    fun findNextDeparture(
        departures: List<BusDeparture>,
        nowMinutes: Int,
        offsetMinutes: Int = 0
    ): NextBusLookup? {
        if (departures.isEmpty()) return null
        val safeOffset = offsetMinutes.coerceAtLeast(0)
        val safeNow = Math.floorMod(nowMinutes, MINUTES_PER_DAY)

        val indexed = departures.mapNotNull { dep ->
            val base = parseTimeMinutes(dep.time) ?: return@mapNotNull null
            dep to (base + safeOffset)
        }.sortedBy { it.second }

        if (indexed.isEmpty()) return null

        val todayCandidate = indexed.firstOrNull { (_, adjustedAbsolute) ->
            adjustedAbsolute >= safeNow
        }

        return if (todayCandidate != null) {
            val (dep, adjustedAbsolute) = todayCandidate
            val wrappedMinutes = Math.floorMod(adjustedAbsolute, MINUTES_PER_DAY)
            NextBusLookup(
                departure = dep,
                adjustedTime = formatMinutes(wrappedMinutes),
                departureMinutes = wrappedMinutes,
                minutesUntil = adjustedAbsolute - safeNow,
                isTomorrow = false,
                offsetMinutes = safeOffset
            )
        } else {
            val (firstDep, firstAbsolute) = indexed.first()
            val wrappedMinutes = Math.floorMod(firstAbsolute, MINUTES_PER_DAY)
            val minutesUntilTomorrow = (MINUTES_PER_DAY - safeNow) + firstAbsolute
            NextBusLookup(
                departure = firstDep,
                adjustedTime = formatMinutes(wrappedMinutes),
                departureMinutes = wrappedMinutes,
                minutesUntil = minutesUntilTomorrow,
                isTomorrow = true,
                offsetMinutes = safeOffset
            )
        }
    }

    fun findLinePreviewNextDeparture(
        line: BusLine,
        dayType: BusDayType,
        nowMinutes: Int
    ): Pair<BusDirectionSchedule, NextBusLookup>? {
        val schedule = line.daySchedule(dayType)
        if (!schedule.available || schedule.directions.isEmpty()) return null
        var best: Pair<BusDirectionSchedule, NextBusLookup>? = null
        for (direction in schedule.directions) {
            val lookup = findNextDeparture(
                departures = direction.departures,
                nowMinutes = nowMinutes,
                offsetMinutes = 0
            ) ?: continue
            if (best == null) {
                best = direction to lookup
            } else {
                val currentBest = best.second
                val isBetter = when {
                    !lookup.isTomorrow && currentBest.isTomorrow -> true
                    lookup.isTomorrow && !currentBest.isTomorrow -> false
                    else -> lookup.minutesUntil < currentBest.minutesUntil
                }
                if (isBetter) {
                    best = direction to lookup
                }
            }
        }
        return best
    }

    fun filterLines(
        lines: List<BusLine>,
        query: String,
        categoryFilter: BusCategoryFilter,
        favoriteIds: Set<String>
    ): List<BusLine> {
        val byCategory = when (categoryFilter) {
            BusCategoryFilter.ALL -> lines
            BusCategoryFilter.FAVORITES -> lines.filter { it.id in favoriteIds }
            BusCategoryFilter.URBANA_OP -> lines.filter { it.category == "urbana_op" }
            BusCategoryFilter.INTERMUNICIPAL -> lines.filter { it.category == "intermunicipal" }
        }

        val normalizedQuery = normalizeForSearch(query)
        val matching = if (normalizedQuery.isEmpty()) {
            byCategory
        } else {
            byCategory.filter { line -> lineMatchesQuery(line, normalizedQuery) }
        }

        return matching.sortedWith(
            compareByDescending<BusLine> { it.id in favoriteIds }
                .thenBy { it.code.toIntOrNull() ?: Int.MAX_VALUE }
                .thenBy { it.code }
        )
    }

    private fun lineMatchesQuery(line: BusLine, normalizedQuery: String): Boolean {
        if (normalizeForSearch(line.code).contains(normalizedQuery)) return true
        if (normalizeForSearch(line.name).contains(normalizedQuery)) return true
        if (normalizeForSearch(line.operatorName).contains(normalizedQuery)) return true
        for (daySchedule in line.dayGroups.values) {
            for (direction in daySchedule.directions) {
                if (normalizeForSearch(direction.origin).contains(normalizedQuery)) return true
                if (normalizeForSearch(direction.destination).contains(normalizedQuery)) return true
                if (direction.stops.any { normalizeForSearch(it.name).contains(normalizedQuery) }) {
                    return true
                }
            }
        }
        return false
    }

    internal fun normalizeForSearch(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching { stripDiacriticsLower(trimmed) }.getOrElse {
            val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
            decomposed.replace(DIACRITICS_REGEX, "").lowercase(Locale.ROOT)
        }
    }

    fun loadFavoriteLineIds(context: Context): Set<String> =
        loadFavoriteLineIds(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    fun loadFavoriteLineIds(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(PREF_FAVORITES_KEY, emptySet())
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()

    fun toggleFavoriteLineId(context: Context, lineId: String): Set<String> =
        toggleFavoriteLineId(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
            lineId
        )

    fun toggleFavoriteLineId(prefs: SharedPreferences, lineId: String): Set<String> {
        val cleanId = lineId.trim()
        val current = loadFavoriteLineIds(prefs).toMutableSet()
        if (cleanId.isNotEmpty()) {
            if (!current.add(cleanId)) {
                current.remove(cleanId)
            }
            prefs.edit().putStringSet(PREF_FAVORITES_KEY, current.toSet()).apply()
        }
        return current.toSet()
    }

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

    private fun formatMinutes(minutesOfDay: Int): String {
        val safe = Math.floorMod(minutesOfDay, MINUTES_PER_DAY)
        return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private val DIACRITICS_REGEX = "\\p{Mn}+".toRegex()
    private val UPDATED_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR"))
}

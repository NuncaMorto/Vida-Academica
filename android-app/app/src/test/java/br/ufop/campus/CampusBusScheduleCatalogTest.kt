package br.ufop.campus

import android.content.SharedPreferences
import br.ufop.campus.core.transit.BusCategoryFilter
import br.ufop.campus.core.transit.BusDayType
import br.ufop.campus.core.transit.BusDeparture
import br.ufop.campus.core.transit.BusRefreshResult
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

class CampusBusScheduleCatalogTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun locateBusSchedulesJsonFile(): File {
        val userDir = System.getProperty("user.dir").orEmpty()
        val relativePaths = listOf(
            "src/main/assets/ufop_bus_schedules.json",
            "app/src/main/assets/ufop_bus_schedules.json",
            "android-app/app/src/main/assets/ufop_bus_schedules.json"
        )
        val candidates = buildList {
            relativePaths.forEach { add(File(it)) }
            if (userDir.isNotBlank()) {
                val baseDir = File(userDir)
                relativePaths.forEach { add(File(baseDir, it)) }
            }
        }
        return candidates.firstOrNull { it.isFile }
            ?: throw IllegalStateException(
                "Could not locate ufop_bus_schedules.json from user.dir='$userDir' / cwd='${File(".").absolutePath}'"
            )
    }

    private fun loadRealBundleJson(): String =
        locateBusSchedulesJsonFile().readText(Charsets.UTF_8)

    @Test
    fun realAssetCatalog_loads14LinesWithValidMonotonicStopsAndDepartures() {
        val rawJson = loadRealBundleJson()
        val catalog = UfopBusScheduleCatalog.loadFromJson(rawJson)

        assertEquals(1, catalog.schemaVersion)
        assertEquals(14, catalog.lines.size)

        val rotaRealUrban = catalog.lines.filter {
            it.operatorId == "rota_real" && it.category == "urbana_op"
        }
        val transcottaInter = catalog.lines.filter {
            it.operatorId == "transcotta" && it.category == "intermunicipal"
        }
        assertEquals(12, rotaRealUrban.size)
        assertEquals(2, transcottaInter.size)
        assertEquals(listOf("25", "26"), transcottaInter.map { it.code }.sorted())

        for (line in catalog.lines) {
            assertEquals(3, line.dayGroups.size)
            assertTrue(line.dayGroups.containsKey(BusDayType.WEEKDAY))
            assertTrue(line.dayGroups.containsKey(BusDayType.SATURDAY))
            assertTrue(line.dayGroups.containsKey(BusDayType.SUNDAY))

            for (daySchedule in line.dayGroups.values) {
                for (direction in daySchedule.directions) {
                    assertTrue(
                        "Expected stops on ${line.code} ${direction.id}",
                        direction.stops.isNotEmpty()
                    )
                    assertEquals(
                        "First stop must start at 0 on ${line.code} ${direction.id}",
                        0,
                        direction.stops.first().offsetMinutes
                    )
                    for (i in 1 until direction.stops.size) {
                        assertTrue(
                            "Stops must be strictly monotonic on ${line.code} ${direction.id}",
                            direction.stops[i].offsetMinutes > direction.stops[i - 1].offsetMinutes
                        )
                    }
                    for (dep in direction.departures) {
                        assertNotNull(
                            "Invalid time '${dep.time}' on ${line.code} ${direction.id}",
                            UfopBusScheduleCatalog.parseTimeMinutes(dep.time)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun applyStopOffset_handlesNormalHourRolloverAndMidnightWrap() {
        assertEquals("08:15", UfopBusScheduleCatalog.applyStopOffset("08:15", 0))
        assertEquals("08:25", UfopBusScheduleCatalog.applyStopOffset("08:15", 10))
        assertEquals("09:07", UfopBusScheduleCatalog.applyStopOffset("08:50", 17))
        assertEquals("18:15", UfopBusScheduleCatalog.applyStopOffset("17:45", 30))
        assertEquals("00:00", UfopBusScheduleCatalog.applyStopOffset("23:40", 20))
        assertEquals("00:15", UfopBusScheduleCatalog.applyStopOffset("23:50", 25))
    }

    @Test
    fun findNextDeparture_handlesBeforeFirstMiddleAfterLastAndOffsets() {
        val departures = listOf(
            BusDeparture("06:00"),
            BusDeparture("08:00"),
            BusDeparture("12:30"),
            BusDeparture("22:00")
        )

        // Sem offset: antes do primeiro (05:00)
        val beforeFirst = UfopBusScheduleCatalog.findNextDeparture(departures, nowMinutes = 5 * 60)
        assertNotNull(beforeFirst)
        assertEquals("06:00", beforeFirst!!.adjustedTime)
        assertEquals(60, beforeFirst.minutesUntil)
        assertFalse(beforeFirst.isTomorrow)

        // Sem offset: no meio (08:00 exato -> 0 min; 08:10 -> 12:30)
        val exact = UfopBusScheduleCatalog.findNextDeparture(departures, nowMinutes = 8 * 60)
        assertNotNull(exact)
        assertEquals("08:00", exact!!.adjustedTime)
        assertEquals(0, exact.minutesUntil)
        assertFalse(exact.isTomorrow)

        val middle = UfopBusScheduleCatalog.findNextDeparture(departures, nowMinutes = 8 * 60 + 10)
        assertNotNull(middle)
        assertEquals("12:30", middle!!.adjustedTime)
        assertEquals(4 * 60 + 20, middle.minutesUntil)
        assertFalse(middle.isTomorrow)

        // Sem offset: após o último (23:00 -> 06:00 amanhã)
        val afterLast = UfopBusScheduleCatalog.findNextDeparture(departures, nowMinutes = 23 * 60)
        assertNotNull(afterLast)
        assertEquals("06:00", afterLast!!.adjustedTime)
        assertEquals(7 * 60, afterLast.minutesUntil)
        assertTrue(afterLast.isTomorrow)

        // Com offset: partida 06:00 + 15 min = 06:15, agora 06:10 -> ainda alcança!
        val withOffsetBeforePass = UfopBusScheduleCatalog.findNextDeparture(
            departures = departures,
            nowMinutes = 6 * 60 + 10,
            offsetMinutes = 15
        )
        assertNotNull(withOffsetBeforePass)
        assertEquals("06:00", withOffsetBeforePass!!.departure.time)
        assertEquals("06:15", withOffsetBeforePass.adjustedTime)
        assertEquals(5, withOffsetBeforePass.minutesUntil)
        assertFalse(withOffsetBeforePass.isTomorrow)

        // Com offset após passagem (06:20 -> próximo é 08:15)
        val withOffsetAfterPass = UfopBusScheduleCatalog.findNextDeparture(
            departures = departures,
            nowMinutes = 6 * 60 + 20,
            offsetMinutes = 15
        )
        assertNotNull(withOffsetAfterPass)
        assertEquals("08:15", withOffsetAfterPass!!.adjustedTime)
        assertFalse(withOffsetAfterPass.isTomorrow)

        // Virada de meia-noite com offset: saída 23:50 + 20 min = 00:10; agora 23:55 -> em 15 min hoje
        val lateNight = UfopBusScheduleCatalog.findNextDeparture(
            departures = listOf(BusDeparture("06:00"), BusDeparture("23:50")),
            nowMinutes = 23 * 60 + 55,
            offsetMinutes = 20
        )
        assertNotNull(lateNight)
        assertEquals("00:10", lateNight!!.adjustedTime)
        assertEquals(15, lateNight.minutesUntil)
        assertFalse(lateNight.isTomorrow)

        assertNull(UfopBusScheduleCatalog.findNextDeparture(emptyList(), nowMinutes = 10 * 60))
    }

    @Test
    fun filterLines_matchesAccentInsensitiveStopsAndOrdersFavoritesFirst() {
        val catalog = UfopBusScheduleCatalog.loadFromJson(loadRealBundleJson())
        val favorites = setOf("tc-mariana-saramenha", "rr-09-rodoviaria-santa-cruz")

        // Busca sem acento por parada intermediária "campus"
        val campusMatches = UfopBusScheduleCatalog.filterLines(
            lines = catalog.lines,
            query = "campus",
            categoryFilter = BusCategoryFilter.ALL,
            favoriteIds = favorites
        )
        assertTrue(campusMatches.isNotEmpty())
        assertEquals("tc-mariana-saramenha", campusMatches.first().id)

        // Busca sem acento por "tiradentes" (Praça Tiradentes)
        val tiradentesMatches = UfopBusScheduleCatalog.filterLines(
            lines = catalog.lines,
            query = "tiradentes",
            categoryFilter = BusCategoryFilter.ALL,
            favoriteIds = emptySet()
        )
        assertTrue(tiradentesMatches.any { it.code == "01" })

        // Busca com acento/sem acento equivalente ("sao cristovao")
        val saoCristovao = UfopBusScheduleCatalog.filterLines(
            lines = catalog.lines,
            query = "sao cristovao",
            categoryFilter = BusCategoryFilter.URBANA_OP,
            favoriteIds = emptySet()
        )
        assertTrue(saoCristovao.any { it.code == "10" })
        assertTrue(saoCristovao.all { it.category == "urbana_op" })

        // Filtro de favoritas
        val favOnly = UfopBusScheduleCatalog.filterLines(
            lines = catalog.lines,
            query = "",
            categoryFilter = BusCategoryFilter.FAVORITES,
            favoriteIds = favorites
        )
        assertEquals(2, favOnly.size)
        assertEquals(listOf("09", "26"), favOnly.map { it.code })

        // Filtro intermunicipal
        val interOnly = UfopBusScheduleCatalog.filterLines(
            lines = catalog.lines,
            query = "",
            categoryFilter = BusCategoryFilter.INTERMUNICIPAL,
            favoriteIds = emptySet()
        )
        assertEquals(listOf("25", "26"), interOnly.map { it.code })
    }

    @Test
    fun resolveDefaultDayType_mapsWeekdaysSaturdayAndSunday() {
        val monday = LocalDate.of(2026, 11, 30)
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
        assertEquals(BusDayType.WEEKDAY, UfopBusScheduleCatalog.resolveDefaultDayType(monday))
        assertEquals(BusDayType.WEEKDAY, UfopBusScheduleCatalog.resolveDefaultDayType(monday.plusDays(4)))
        assertEquals(BusDayType.SATURDAY, UfopBusScheduleCatalog.resolveDefaultDayType(monday.plusDays(5)))
        assertEquals(BusDayType.SUNDAY, UfopBusScheduleCatalog.resolveDefaultDayType(monday.plusDays(6)))
    }

    @Test
    fun cachePrecedence_prefersNewerValidCacheAndFallsBackOnOlderOrCorruptCache() {
        val bundledRaw = loadRealBundleJson()
        val bundled = UfopBusScheduleCatalog.loadFromJson(bundledRaw, isFromRemoteCache = false)
        assertFalse(bundled.isFromRemoteCache)

        val newerRaw = bundledRaw.replace(
            "\"generatedAt\": \"${bundled.generatedAt}\"",
            "\"generatedAt\": \"2099-01-01T12:00:00Z\""
        )
        val olderRaw = bundledRaw.replace(
            "\"generatedAt\": \"${bundled.generatedAt}\"",
            "\"generatedAt\": \"2020-01-01T12:00:00Z\""
        )

        val dirNewer = tempFolder.newFolder("cache_newer")
        File(dirNewer, UfopBusScheduleCatalog.CACHE_FILE_NAME).writeText(newerRaw, Charsets.UTF_8)
        val loadedNewer = UfopBusScheduleCatalog.loadCatalogFromFiles(dirNewer, bundledRaw)
        assertTrue(loadedNewer.isFromRemoteCache)
        assertEquals("2099-01-01T12:00:00Z", loadedNewer.generatedAt)

        val dirOlder = tempFolder.newFolder("cache_older")
        File(dirOlder, UfopBusScheduleCatalog.CACHE_FILE_NAME).writeText(olderRaw, Charsets.UTF_8)
        val loadedOlder = UfopBusScheduleCatalog.loadCatalogFromFiles(dirOlder, bundledRaw)
        assertFalse(loadedOlder.isFromRemoteCache)
        assertEquals(bundled.generatedAt, loadedOlder.generatedAt)

        val dirCorrupt = tempFolder.newFolder("cache_corrupt")
        File(dirCorrupt, UfopBusScheduleCatalog.CACHE_FILE_NAME).writeText("{broken-json", Charsets.UTF_8)
        val loadedCorrupt = UfopBusScheduleCatalog.loadCatalogFromFiles(dirCorrupt, bundledRaw)
        assertFalse(loadedCorrupt.isFromRemoteCache)
        assertEquals(14, loadedCorrupt.lines.size)

        // validateAndPersistRemoteJson: rejeita inválido, aceita mais novo e grava em disco
        val dirRemote = tempFolder.newFolder("remote_persist")
        val invalidSchema = bundledRaw.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        val invalidResult = UfopBusScheduleCatalog.validateAndPersistRemoteJson(
            filesDir = dirRemote,
            rawJson = invalidSchema,
            currentCatalog = bundled
        )
        assertTrue(invalidResult is BusRefreshResult.Failure)
        assertFalse(File(dirRemote, UfopBusScheduleCatalog.CACHE_FILE_NAME).exists())

        val validResult = UfopBusScheduleCatalog.validateAndPersistRemoteJson(
            filesDir = dirRemote,
            rawJson = newerRaw,
            currentCatalog = bundled
        )
        assertTrue(validResult is BusRefreshResult.Success)
        assertTrue((validResult as BusRefreshResult.Success).updatedFromNetwork)
        assertTrue(File(dirRemote, UfopBusScheduleCatalog.CACHE_FILE_NAME).isFile)
    }

    @Test
    fun favoriteLinePersistence_togglesAndPersistsInSharedPreferences() {
        val prefs = InMemorySharedPreferences()
        assertEquals(emptySet<String>(), UfopBusScheduleCatalog.loadFavoriteLineIds(prefs))

        val afterAdd = UfopBusScheduleCatalog.toggleFavoriteLineId(prefs, "tc-mariana-saramenha")
        assertEquals(setOf("tc-mariana-saramenha"), afterAdd)
        assertEquals(setOf("tc-mariana-saramenha"), UfopBusScheduleCatalog.loadFavoriteLineIds(prefs))

        val afterSecond = UfopBusScheduleCatalog.toggleFavoriteLineId(prefs, "rr-01-bauxita-rodoviaria")
        assertEquals(
            setOf("tc-mariana-saramenha", "rr-01-bauxita-rodoviaria"),
            afterSecond
        )

        val afterRemove = UfopBusScheduleCatalog.toggleFavoriteLineId(prefs, "tc-mariana-saramenha")
        assertEquals(setOf("rr-01-bauxita-rodoviaria"), afterRemove)
    }

    @Test
    fun isTrustedRemoteUrl_allowsOnlyHttpsGitHubPagesHost() {
        assertTrue(UfopBusScheduleCatalog.isTrustedRemoteUrl(UfopBusScheduleCatalog.REMOTE_SCHEDULE_URL))
        assertTrue(
            UfopBusScheduleCatalog.isTrustedRemoteUrl(
                "https://NUNCAMORTO.GITHUB.IO:443/Vida-Academica/data/ufop_bus_schedules.json"
            )
        )
        assertFalse(
            UfopBusScheduleCatalog.isTrustedRemoteUrl(
                "http://nuncamorto.github.io/Vida-Academica/data/ufop_bus_schedules.json"
            )
        )
        assertFalse(
            UfopBusScheduleCatalog.isTrustedRemoteUrl(
                "https://evil.example/Vida-Academica/data/ufop_bus_schedules.json"
            )
        )
        assertFalse(
            UfopBusScheduleCatalog.isTrustedRemoteUrl(
                "https://nuncamorto.github.io.evil.example/data/ufop_bus_schedules.json"
            )
        )
        assertFalse(
            UfopBusScheduleCatalog.isTrustedRemoteUrl(
                "https://user@nuncamorto.github.io/Vida-Academica/data/ufop_bus_schedules.json"
            )
        )
        assertFalse(
            UfopBusScheduleCatalog.isTrustedRemoteUrl(
                "https://nuncamorto.github.io:8443/Vida-Academica/data/ufop_bus_schedules.json"
            )
        )
        assertFalse(UfopBusScheduleCatalog.isTrustedRemoteUrl(""))
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }

            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                pending.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }
}

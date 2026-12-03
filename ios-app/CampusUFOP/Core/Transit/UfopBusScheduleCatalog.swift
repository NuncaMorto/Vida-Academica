import Foundation

// MARK: - Modelos do Catálogo Offline-First de Ônibus (Ouro Preto & Mariana)

public enum BusDayType: String, CaseIterable, Codable, Hashable, Identifiable, Sendable {
    case weekday = "weekday"
    case saturday = "saturday"
    case sunday = "sunday"

    public var id: String { rawValue }

    public var shortTitle: String {
        switch self {
        case .weekday: return "Seg–Sex"
        case .saturday: return "Sábado"
        case .sunday: return "Domingo"
        }
    }

    public var fullTitle: String {
        switch self {
        case .weekday: return "Segunda a sexta"
        case .saturday: return "Sábado"
        case .sunday: return "Domingos e feriados"
        }
    }
}

public enum BusLineCategoryFilter: String, CaseIterable, Identifiable, Sendable {
    case all = "all"
    case favorites = "favorites"
    case urbanOuroPreto = "urbana_op"
    case intermunicipal = "intermunicipal"

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .all: return "Todas"
        case .favorites: return "Favoritas"
        case .urbanOuroPreto: return "Urbano OP"
        case .intermunicipal: return "OP ↔ Mariana"
        }
    }
}

public struct BusOperatorSource: Codable, Hashable, Sendable, Identifiable {
    public let operatorId: String
    public let operatorName: String
    public let url: String

    public var id: String { operatorId }

    enum CodingKeys: String, CodingKey {
        case operatorId
        case operatorName
        case url
    }

    public init(operatorId: String, operatorName: String, url: String) {
        self.operatorId = operatorId
        self.operatorName = operatorName
        self.url = url
    }
}

public struct BusStopEstimate: Codable, Hashable, Sendable, Identifiable {
    public let id: String
    public let name: String
    public let offsetMinutes: Int

    public init(id: String, name: String, offsetMinutes: Int) {
        self.id = id
        self.name = name
        self.offsetMinutes = offsetMinutes
    }
}

public struct BusDeparture: Codable, Hashable, Sendable, Identifiable {
    public let time: String
    public let note: String?
    public let inTransit: Bool

    public var id: String { "\(time)|\(note ?? "")|\(inTransit ? "1" : "0")" }

    enum CodingKeys: String, CodingKey {
        case time
        case note
        case inTransit
    }

    public init(time: String, note: String? = nil, inTransit: Bool = false) {
        self.time = time
        self.note = note
        self.inTransit = inTransit
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        self.time = try container.decode(String.self, forKey: .time)
        self.note = try container.decodeIfPresent(String.self, forKey: .note)
        self.inTransit = try container.decodeIfPresent(Bool.self, forKey: .inTransit) ?? false
    }
}

public struct BusDirectionSchedule: Codable, Hashable, Sendable, Identifiable {
    public let id: String
    public let origin: String
    public let destination: String
    public let label: String
    public let stops: [BusStopEstimate]
    public let departures: [BusDeparture]

    public init(
        id: String,
        origin: String,
        destination: String,
        label: String,
        stops: [BusStopEstimate],
        departures: [BusDeparture]
    ) {
        self.id = id
        self.origin = origin
        self.destination = destination
        self.label = label
        self.stops = stops
        self.departures = departures
    }
}

public struct BusDaySchedule: Codable, Hashable, Sendable {
    public let available: Bool
    public let unavailableNotice: String?
    public let directions: [BusDirectionSchedule]

    public init(
        available: Bool,
        unavailableNotice: String? = nil,
        directions: [BusDirectionSchedule] = []
    ) {
        self.available = available
        self.unavailableNotice = unavailableNotice
        self.directions = directions
    }
}

public struct BusDayGroups: Codable, Hashable, Sendable {
    public let weekday: BusDaySchedule
    public let saturday: BusDaySchedule
    public let sunday: BusDaySchedule

    public init(weekday: BusDaySchedule, saturday: BusDaySchedule, sunday: BusDaySchedule) {
        self.weekday = weekday
        self.saturday = saturday
        self.sunday = sunday
    }

    public func schedule(for dayType: BusDayType) -> BusDaySchedule {
        switch dayType {
        case .weekday: return weekday
        case .saturday: return saturday
        case .sunday: return sunday
        }
    }
}

public struct BusLine: Codable, Hashable, Sendable, Identifiable {
    public let id: String
    public let code: String
    public let name: String
    public let operatorId: String
    public let operatorName: String
    public let category: String
    public let sourceUrl: String
    public let campusHighlight: Bool
    public let notices: [String]
    public let dayGroups: BusDayGroups

    public var isIntermunicipal: Bool {
        category == "intermunicipal"
    }

    public var isUrbanOuroPreto: Bool {
        category == "urbana_op"
    }

    public init(
        id: String,
        code: String,
        name: String,
        operatorId: String,
        operatorName: String,
        category: String,
        sourceUrl: String,
        campusHighlight: Bool,
        notices: [String],
        dayGroups: BusDayGroups
    ) {
        self.id = id
        self.code = code
        self.name = name
        self.operatorId = operatorId
        self.operatorName = operatorName
        self.category = category
        self.sourceUrl = sourceUrl
        self.campusHighlight = campusHighlight
        self.notices = notices
        self.dayGroups = dayGroups
    }
}

public struct BusScheduleCatalog: Codable, Hashable, Sendable {
    public let schemaVersion: Int
    public let generatedAt: String
    public let sources: [BusOperatorSource]
    public let lines: [BusLine]

    public init(
        schemaVersion: Int,
        generatedAt: String,
        sources: [BusOperatorSource],
        lines: [BusLine]
    ) {
        self.schemaVersion = schemaVersion
        self.generatedAt = generatedAt
        self.sources = sources
        self.lines = lines
    }
}

public struct NextBusLookup: Hashable, Sendable {
    public let departure: BusDeparture
    public let adjustedTime: String
    public let minutesUntil: Int
    public let isTomorrow: Bool
    public let offsetMinutes: Int

    public init(
        departure: BusDeparture,
        adjustedTime: String,
        minutesUntil: Int,
        isTomorrow: Bool,
        offsetMinutes: Int
    ) {
        self.departure = departure
        self.adjustedTime = adjustedTime
        self.minutesUntil = minutesUntil
        self.isTomorrow = isTomorrow
        self.offsetMinutes = offsetMinutes
    }
}

public struct BusCatalogLoadResult: Sendable {
    public let catalog: BusScheduleCatalog
    public let isFromCache: Bool

    public init(catalog: BusScheduleCatalog, isFromCache: Bool) {
        self.catalog = catalog
        self.isFromCache = isFromCache
    }
}

public enum BusRefreshResult: Sendable {
    case updated(catalog: BusScheduleCatalog)
    case alreadyUpToDate(catalog: BusScheduleCatalog)
    case failed(message: String)
}

// MARK: - Catálogo Offline-First, Cache Local, Atualização Remota e Consultas

public enum UfopBusScheduleCatalog {
    public static let remoteCatalogURLString = "https://nuncamorto.github.io/Vida-Academica/data/ufop_bus_schedules.json"
    public static let bundleResourceName = "ufop_bus_schedules"
    public static let cacheFileName = "ufop_bus_schedules_cache.json"
    public static let favoritesDefaultsKey = "campus.ufop.bus.favoriteLineIds"
    public static let maxRemotePayloadBytes = 512 * 1024
    public static let requestTimeoutSeconds: TimeInterval = 8.0
    private static let maxHttpsRedirects = 3
    private static let trustedRemoteHosts: Set<String> = ["nuncamorto.github.io"]

    public static func isTrustedRemoteURL(_ url: URL) -> Bool {
        guard let scheme = url.scheme?.lowercased(), scheme == "https" else {
            return false
        }
        guard url.user == nil, url.password == nil else {
            return false
        }
        if let port = url.port, port != 443 {
            return false
        }
        guard let host = url.host?.lowercased() else {
            return false
        }
        return trustedRemoteHosts.contains(host)
    }

    private final class TrustedBusRedirectDelegate: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
        private let lock = NSLock()
        private var redirectCount = 0

        func urlSession(
            _ session: URLSession,
            task: URLSessionTask,
            willPerformHTTPRedirection response: HTTPURLResponse,
            newRequest request: URLRequest,
            completionHandler: @escaping (URLRequest?) -> Void
        ) {
            lock.lock()
            let allowedCount = redirectCount < maxHttpsRedirects
            if allowedCount {
                redirectCount += 1
            }
            lock.unlock()

            guard allowedCount,
                  let nextURL = request.url,
                  UfopBusScheduleCatalog.isTrustedRemoteURL(nextURL) else {
                completionHandler(nil)
                return
            }
            completionHandler(request)
        }
    }

    private static let isoFormatterWithFractional: ISO8601DateFormatter = {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return formatter
    }()

    private static let isoFormatterStandard: ISO8601DateFormatter = {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime]
        return formatter
    }()

    private static let displayDateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "pt_BR")
        formatter.dateFormat = "dd/MM/yyyy 'às' HH:mm"
        return formatter
    }()

    // MARK: - Carga e Cache Offline-First

    public static func cacheFileURL(fileManager: FileManager = .default) -> URL? {
        let baseDir = fileManager.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
        return baseDir?.appendingPathComponent(cacheFileName, isDirectory: false)
    }

    public static func loadCatalog(
        bundle: Bundle = .main,
        fileManager: FileManager = .default
    ) -> BusCatalogLoadResult? {
        let bundled = loadBundledCatalog(bundle: bundle)
        let cached = loadCachedCatalog(fileManager: fileManager)

        switch (cached, bundled) {
        case (.some(let cachedCatalog), .some(let bundledCatalog)):
            if isNewer(cachedCatalog.generatedAt, than: bundledCatalog.generatedAt) {
                return BusCatalogLoadResult(catalog: cachedCatalog, isFromCache: true)
            }
            return BusCatalogLoadResult(catalog: bundledCatalog, isFromCache: false)
        case (.some(let cachedCatalog), .none):
            return BusCatalogLoadResult(catalog: cachedCatalog, isFromCache: true)
        case (.none, .some(let bundledCatalog)):
            return BusCatalogLoadResult(catalog: bundledCatalog, isFromCache: false)
        case (.none, .none):
            return nil
        }
    }

    public static func loadBundledCatalog(bundle: Bundle = .main) -> BusScheduleCatalog? {
        let url = bundle.url(forResource: bundleResourceName, withExtension: "json", subdirectory: "Data")
            ?? bundle.url(forResource: bundleResourceName, withExtension: "json")
        guard let url,
              let data = try? Data(contentsOf: url) else {
            return nil
        }
        return decodeAndValidateCatalog(from: data)
    }

    public static func loadCachedCatalog(fileManager: FileManager = .default) -> BusScheduleCatalog? {
        guard let url = cacheFileURL(fileManager: fileManager),
              fileManager.fileExists(atPath: url.path),
              let data = try? Data(contentsOf: url) else {
            return nil
        }
        return decodeAndValidateCatalog(from: data)
    }

    public static func decodeAndValidateCatalog(from data: Data) -> BusScheduleCatalog? {
        guard !data.isEmpty, data.count <= maxRemotePayloadBytes else {
            return nil
        }
        guard let decoded = try? JSONDecoder().decode(BusScheduleCatalog.self, from: data),
              isValidCatalog(decoded) else {
            return nil
        }
        return decoded
    }

    public static func isValidCatalog(_ catalog: BusScheduleCatalog) -> Bool {
        guard catalog.schemaVersion == 1,
              !catalog.lines.isEmpty,
              !catalog.generatedAt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            return false
        }
        return catalog.lines.allSatisfy { line in
            !line.id.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                && !line.code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                && !line.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }
    }

    public static func refreshFromRemote(
        bundle: Bundle = .main,
        fileManager: FileManager = .default
    ) async -> BusRefreshResult {
        guard let url = URL(string: remoteCatalogURLString),
              isTrustedRemoteURL(url) else {
            return .failed(message: "Endereço de atualização inválido.")
        }

        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = requestTimeoutSeconds
        config.timeoutIntervalForResource = requestTimeoutSeconds
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        let redirectDelegate = TrustedBusRedirectDelegate()
        let session = URLSession(configuration: config, delegate: redirectDelegate, delegateQueue: nil)
        defer { session.finishTasksAndInvalidate() }

        var request = URLRequest(url: url)
        request.timeoutInterval = requestTimeoutSeconds
        request.cachePolicy = .reloadIgnoringLocalCacheData
        request.setValue("application/json", forHTTPHeaderField: "Accept")

        do {
            let (data, response) = try await session.data(for: request)
            guard let httpResponse = response as? HTTPURLResponse,
                  let finalURL = httpResponse.url,
                  isTrustedRemoteURL(finalURL),
                  (200...299).contains(httpResponse.statusCode) else {
                return .failed(message: "Não foi possível consultar novos horários agora. Mantendo dados salvos.")
            }

            guard data.count > 0, data.count <= maxRemotePayloadBytes else {
                return .failed(message: "Os dados recebidos excederam o tamanho esperado. Mantendo dados salvos.")
            }

            guard let remoteCatalog = decodeAndValidateCatalog(from: data) else {
                return .failed(message: "Não foi possível validar os horários recebidos. Mantendo dados salvos.")
            }

            let currentGeneratedAt = loadCatalog(bundle: bundle, fileManager: fileManager)?.catalog.generatedAt

            if let cacheURL = cacheFileURL(fileManager: fileManager) {
                let dirURL = cacheURL.deletingLastPathComponent()
                if !fileManager.fileExists(atPath: dirURL.path) {
                    try fileManager.createDirectory(at: dirURL, withIntermediateDirectories: true)
                }
                try data.write(to: cacheURL, options: .atomic)
            }

            if let currentGeneratedAt, !isNewer(remoteCatalog.generatedAt, than: currentGeneratedAt) {
                return .alreadyUpToDate(catalog: remoteCatalog)
            }
            return .updated(catalog: remoteCatalog)
        } catch {
            return .failed(message: "Sem conexão no momento. Usando horários salvos no dispositivo.")
        }
    }

    // MARK: - Favoritas (UserDefaults)

    public static func loadFavoriteLineIds(defaults: UserDefaults = .standard) -> Set<String> {
        let saved = defaults.stringArray(forKey: favoritesDefaultsKey) ?? []
        return Set(saved.filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty })
    }

    public static func saveFavoriteLineIds(_ ids: Set<String>, defaults: UserDefaults = .standard) {
        defaults.set(Array(ids).sorted(), forKey: favoritesDefaultsKey)
    }

    @discardableResult
    public static func toggleFavorite(lineId: String, defaults: UserDefaults = .standard) -> Set<String> {
        var current = loadFavoriteLineIds(defaults: defaults)
        if current.contains(lineId) {
            current.remove(lineId)
        } else {
            current.insert(lineId)
        }
        saveFavoriteLineIds(current, defaults: defaults)
        return current
    }

    // MARK: - Datas, Horários e Busca

    public static func resolveDefaultDayType(
        date: Date = Date(),
        calendar: Calendar = .current
    ) -> BusDayType {
        let weekday = calendar.component(.weekday, from: date)
        switch weekday {
        case 1: return .sunday
        case 7: return .saturday
        default: return .weekday
        }
    }

    public static func parseMinutes(from timeHHMM: String) -> Int? {
        let trimmed = timeHHMM.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = trimmed.split(separator: ":", omittingEmptySubsequences: false)
        guard parts.count == 2,
              let hour = Int(parts[0]),
              let minute = Int(parts[1]),
              (0...23).contains(hour),
              (0...59).contains(minute) else {
            return nil
        }
        return hour * 60 + minute
    }

    public static func formatMinutes(_ totalMinutes: Int) -> String {
        let wrapped = ((totalMinutes % 1440) + 1440) % 1440
        let hour = wrapped / 60
        let minute = wrapped % 60
        return String(format: "%02d:%02d", hour, minute)
    }

    public static func applyStopOffset(timeHHMM: String, offsetMinutes: Int) -> String {
        guard let baseMinutes = parseMinutes(from: timeHHMM) else {
            return timeHHMM
        }
        return formatMinutes(baseMinutes + offsetMinutes)
    }

    public static func currentMinutesOfDay(
        date: Date = Date(),
        calendar: Calendar = .current
    ) -> Int {
        let comps = calendar.dateComponents([.hour, .minute], from: date)
        return (comps.hour ?? 0) * 60 + (comps.minute ?? 0)
    }

    public static func findNextDeparture(
        departures: [BusDeparture],
        nowMinutes: Int,
        offsetMinutes: Int = 0
    ) -> NextBusLookup? {
        struct Candidate {
            let departure: BusDeparture
            let rawAdjusted: Int
            let wrappedAdjusted: Int
        }

        let candidates: [Candidate] = departures.compactMap { departure in
            guard let base = parseMinutes(from: departure.time) else { return nil }
            let raw = base + offsetMinutes
            let wrapped = ((raw % 1440) + 1440) % 1440
            return Candidate(departure: departure, rawAdjusted: raw, wrappedAdjusted: wrapped)
        }

        guard !candidates.isEmpty else { return nil }

        let normalizedNow = ((nowMinutes % 1440) + 1440) % 1440
        let orderedToday = candidates.sorted { $0.rawAdjusted < $1.rawAdjusted }

        if let nextToday = orderedToday.first(where: { $0.rawAdjusted >= normalizedNow }) {
            return NextBusLookup(
                departure: nextToday.departure,
                adjustedTime: formatMinutes(nextToday.rawAdjusted),
                minutesUntil: max(0, nextToday.rawAdjusted - normalizedNow),
                isTomorrow: false,
                offsetMinutes: offsetMinutes
            )
        }

        let orderedWrapped = candidates.sorted { $0.wrappedAdjusted < $1.wrappedAdjusted }
        if let firstTomorrow = orderedWrapped.first {
            let minutesUntil = max(0, (1440 - normalizedNow) + firstTomorrow.wrappedAdjusted)
            return NextBusLookup(
                departure: firstTomorrow.departure,
                adjustedTime: formatMinutes(firstTomorrow.wrappedAdjusted),
                minutesUntil: minutesUntil,
                isTomorrow: true,
                offsetMinutes: offsetMinutes
            )
        }

        return nil
    }

    public static func filterLines(
        lines: [BusLine],
        query: String,
        categoryFilter: BusLineCategoryFilter,
        favoriteIds: Set<String>
    ) -> [BusLine] {
        let categoryFiltered = lines.filter { line in
            switch categoryFilter {
            case .all:
                return true
            case .favorites:
                return favoriteIds.contains(line.id)
            case .urbanOuroPreto:
                return line.isUrbanOuroPreto
            case .intermunicipal:
                return line.isIntermunicipal
            }
        }

        let foldedQuery = foldSearchText(query)
        let tokens = foldedQuery
            .split(whereSeparator: { $0.isWhitespace })
            .map(String.init)

        let queryFiltered: [BusLine]
        if tokens.isEmpty {
            queryFiltered = categoryFiltered
        } else {
            queryFiltered = categoryFiltered.filter { line in
                let haystack = searchableText(for: line)
                return tokens.allSatisfy { haystack.contains($0) }
            }
        }

        return queryFiltered.enumerated().sorted { lhs, rhs in
            let lhsFav = favoriteIds.contains(lhs.element.id)
            let rhsFav = favoriteIds.contains(rhs.element.id)
            if lhsFav != rhsFav {
                return lhsFav && !rhsFav
            }
            return lhs.offset < rhs.offset
        }.map(\.element)
    }

    public static func previewNextDeparture(
        for line: BusLine,
        date: Date = Date(),
        calendar: Calendar = .current
    ) -> (directionLabel: String, lookup: NextBusLookup)? {
        let dayType = resolveDefaultDayType(date: date, calendar: calendar)
        let schedule = line.dayGroups.schedule(for: dayType)
        guard schedule.available, !schedule.directions.isEmpty else {
            return nil
        }

        let nowMins = currentMinutesOfDay(date: date, calendar: calendar)
        var bestMatch: (directionLabel: String, lookup: NextBusLookup)?
        for direction in schedule.directions {
            guard let lookup = findNextDeparture(
                departures: direction.departures,
                nowMinutes: nowMins,
                offsetMinutes: 0
            ) else {
                continue
            }
            if let currentBest = bestMatch {
                if !lookup.isTomorrow && currentBest.lookup.isTomorrow {
                    bestMatch = (direction.label, lookup)
                } else if lookup.isTomorrow == currentBest.lookup.isTomorrow
                    && lookup.minutesUntil < currentBest.lookup.minutesUntil {
                    bestMatch = (direction.label, lookup)
                }
            } else {
                bestMatch = (direction.label, lookup)
            }
        }
        return bestMatch
    }

    public static func formatGeneratedAt(_ raw: String) -> String {
        guard let date = parseISODate(raw) else {
            return raw
        }
        return displayDateFormatter.string(from: date)
    }

    public static func formatCountdown(minutes: Int, isTomorrow: Bool) -> String {
        if isTomorrow {
            return "Amanhã"
        }
        if minutes <= 0 {
            return "Agora"
        }
        if minutes < 60 {
            return "em \(minutes) min"
        }
        let hours = minutes / 60
        let remaining = minutes % 60
        if remaining == 0 {
            return "em \(hours)h"
        }
        return "em \(hours)h \(remaining)min"
    }

    // MARK: - Helpers Internos

    private static func foldSearchText(_ value: String) -> String {
        value
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .lowercased()
    }

    private static func searchableText(for line: BusLine) -> String {
        var parts: [String] = [
            line.code,
            line.name,
            line.operatorName,
            line.category
        ]
        parts.append(contentsOf: line.notices)
        for dayType in BusDayType.allCases {
            let schedule = line.dayGroups.schedule(for: dayType)
            for direction in schedule.directions {
                parts.append(direction.origin)
                parts.append(direction.destination)
                parts.append(direction.label)
                for stop in direction.stops {
                    parts.append(stop.name)
                }
            }
        }
        return foldSearchText(parts.joined(separator: " "))
    }

    private static func parseISODate(_ raw: String) -> Date? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        return isoFormatterWithFractional.date(from: trimmed) ?? isoFormatterStandard.date(from: trimmed)
    }

    private static func isNewer(_ lhsRaw: String, than rhsRaw: String) -> Bool {
        if let lhsDate = parseISODate(lhsRaw), let rhsDate = parseISODate(rhsRaw) {
            return lhsDate > rhsDate
        }
        return lhsRaw.trimmingCharacters(in: .whitespacesAndNewlines)
            > rhsRaw.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

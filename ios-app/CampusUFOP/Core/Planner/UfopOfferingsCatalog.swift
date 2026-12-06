import Foundation

// MARK: - Modelos do Catálogo de Ofertas UFOP (Zeppelin10 · Paridade Android ↔ iOS)

public struct UfopOfferingDepartment: Codable, Hashable, Sendable, Identifiable {
    public let code: String
    public let name: String
    public let rowIndex: Int

    public var id: String { code }

    public init(code: String, name: String, rowIndex: Int) {
        self.code = code
        self.name = name
        self.rowIndex = rowIndex
    }

    enum CodingKeys: String, CodingKey {
        case code
        case name
        case rowIndex
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        self.code = try container.decode(String.self, forKey: .code)
        self.name = try container.decodeIfPresent(String.self, forKey: .name) ?? self.code
        self.rowIndex = try container.decodeIfPresent(Int.self, forKey: .rowIndex) ?? 0
    }
}

public struct UfopOfferingSlot: Codable, Hashable, Sendable {
    public let day: String
    public let time: String
    public let end: String
    public let turno: String
    public let kind: String

    public var slotKey: String {
        "\(day.uppercased())_\(time)"
    }

    public init(
        day: String,
        time: String,
        end: String? = nil,
        turno: String? = nil,
        kind: String = ""
    ) {
        let normalizedDay = UfopOfferingsCatalog.normalizeDayCode(day)
        let normalizedTime = UfopOfferingsCatalog.normalizeHHMM(time)
        self.day = normalizedDay
        self.time = normalizedTime
        self.end = end ?? UfopOfferingsCatalog.defaultEndTime(forStart: normalizedTime)
        self.turno = turno ?? UfopOfferingsCatalog.resolveTurno(forStart: normalizedTime)
        self.kind = kind
    }

    enum CodingKeys: String, CodingKey {
        case day
        case time
        case end
        case turno
        case kind
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let rawDay = try container.decode(String.self, forKey: .day)
        let rawTime = try container.decode(String.self, forKey: .time)
        let normalizedDay = UfopOfferingsCatalog.normalizeDayCode(rawDay)
        let normalizedTime = UfopOfferingsCatalog.normalizeHHMM(rawTime)
        self.day = normalizedDay
        self.time = normalizedTime
        self.end = try container.decodeIfPresent(String.self, forKey: .end)
            ?? UfopOfferingsCatalog.defaultEndTime(forStart: normalizedTime)
        self.turno = try container.decodeIfPresent(String.self, forKey: .turno)
            ?? UfopOfferingsCatalog.resolveTurno(forStart: normalizedTime)
        self.kind = try container.decodeIfPresent(String.self, forKey: .kind) ?? ""
    }
}

public struct UfopOfferingTurma: Codable, Hashable, Sendable, Identifiable {
    public let id: String
    public let label: String
    public let type: String
    public let professors: [String]
    public let building: String
    public let language: String
    public let reservation: String
    public let vacanciesTotal: Int
    public let vacanciesRemaining: Int
    public let enrolledCount: Int
    public let rawSchedule: String
    public let slots: [UfopOfferingSlot]

    public var professorsDisplay: String {
        let cleaned = professors
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        return cleaned.isEmpty ? "Docente a definir" : cleaned.joined(separator: ", ")
    }

    public var compactLocation: String {
        let cleaned = building.trimmingCharacters(in: .whitespacesAndNewlines)
        if isEad {
            return "A distância (EAD)"
        }
        return cleaned.isEmpty ? "Campus UFOP" : cleaned
    }

    public var shortCampusLabel: String {
        if isEad { return "EAD" }
        let cleaned = building.trimmingCharacters(in: .whitespacesAndNewlines)
        if cleaned.isEmpty { return "UFOP" }
        let firstPart = cleaned.split(separator: "/").first.map(String.init) ?? cleaned
        return firstPart.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    public var isEad: Bool {
        let combined = "\(building) \(type) \(rawSchedule)"
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .lowercased()
        return combined.contains("ead")
            || combined.contains("a distancia")
            || combined.contains("ensino a distancia")
            || combined.contains("remoto")
    }

    public init(
        id: String,
        label: String,
        type: String = "",
        professors: [String] = [],
        building: String = "",
        language: String = "",
        reservation: String = "",
        vacanciesTotal: Int = 0,
        vacanciesRemaining: Int = 0,
        enrolledCount: Int = 0,
        rawSchedule: String = "",
        slots: [UfopOfferingSlot] = []
    ) {
        self.id = id
        self.label = label.isEmpty ? id : label
        self.type = type
        self.professors = professors
        self.building = building
        self.language = language
        self.reservation = reservation
        self.vacanciesTotal = vacanciesTotal
        self.vacanciesRemaining = vacanciesRemaining
        self.enrolledCount = enrolledCount
        self.rawSchedule = rawSchedule
        self.slots = slots
    }

    enum CodingKeys: String, CodingKey {
        case id
        case label
        case type
        case professors
        case building
        case language
        case reservation
        case vacanciesTotal
        case vacanciesRemaining
        case enrolledCount
        case rawSchedule
        case slots
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let decodedId = try container.decode(String.self, forKey: .id)
        self.id = decodedId
        self.label = try container.decodeIfPresent(String.self, forKey: .label) ?? decodedId
        self.type = try container.decodeIfPresent(String.self, forKey: .type) ?? ""
        self.professors = try container.decodeIfPresent([String].self, forKey: .professors) ?? []
        self.building = try container.decodeIfPresent(String.self, forKey: .building) ?? ""
        self.language = try container.decodeIfPresent(String.self, forKey: .language) ?? ""
        self.reservation = try container.decodeIfPresent(String.self, forKey: .reservation) ?? ""
        self.vacanciesTotal = try container.decodeIfPresent(Int.self, forKey: .vacanciesTotal) ?? 0
        self.vacanciesRemaining = try container.decodeIfPresent(Int.self, forKey: .vacanciesRemaining) ?? 0
        self.enrolledCount = try container.decodeIfPresent(Int.self, forKey: .enrolledCount) ?? 0
        self.rawSchedule = try container.decodeIfPresent(String.self, forKey: .rawSchedule) ?? ""
        let decodedSlots = try container.decodeIfPresent([UfopOfferingSlot].self, forKey: .slots) ?? []
        if decodedSlots.isEmpty && !self.rawSchedule.isEmpty {
            self.slots = UfopOfferingsCatalog.parseUfopScheduleString(self.rawSchedule)
        } else {
            self.slots = decodedSlots
        }
    }
}

public struct UfopOfferingCourse: Codable, Hashable, Sendable, Identifiable {
    public let code: String
    public let name: String
    public let department: String
    public let departmentName: String
    public let modality: String
    public let hoursWeek: Int
    public let turmas: [UfopOfferingTurma]

    public var id: String { code }

    public var estimatedWorkloadHours: Int {
        max(30, hoursWeek * 15)
    }

    public init(
        code: String,
        name: String,
        department: String,
        departmentName: String = "",
        modality: String = "Presencial",
        hoursWeek: Int = 4,
        turmas: [UfopOfferingTurma] = []
    ) {
        self.code = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        self.name = name.trimmingCharacters(in: .whitespacesAndNewlines)
        self.department = department.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        self.departmentName = departmentName.trimmingCharacters(in: .whitespacesAndNewlines)
        self.modality = modality.trimmingCharacters(in: .whitespacesAndNewlines)
        self.hoursWeek = max(1, hoursWeek)
        self.turmas = turmas
    }

    enum CodingKeys: String, CodingKey {
        case code
        case name
        case department
        case departmentName
        case modality
        case hoursWeek
        case turmas
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let rawCode = try container.decode(String.self, forKey: .code)
        self.code = rawCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        self.name = try container.decode(String.self, forKey: .name).trimmingCharacters(in: .whitespacesAndNewlines)
        self.department = (try container.decodeIfPresent(String.self, forKey: .department) ?? "UFOP")
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .uppercased()
        self.departmentName = try container.decodeIfPresent(String.self, forKey: .departmentName) ?? ""
        self.modality = try container.decodeIfPresent(String.self, forKey: .modality) ?? "Presencial"
        let decodedTurmas = try container.decodeIfPresent([UfopOfferingTurma].self, forKey: .turmas) ?? []
        self.turmas = decodedTurmas
        let fallbackHours = max(2, decodedTurmas.map { $0.slots.count }.max() ?? 4)
        self.hoursWeek = max(1, try container.decodeIfPresent(Int.self, forKey: .hoursWeek) ?? fallbackHours)
    }
}

public struct UfopOfferingsCatalogData: Codable, Hashable, Sendable {
    public let schemaVersion: Int
    public let semester: String
    public let sourceUrl: String
    public let generatedAt: String
    public let departmentCount: Int
    public let courseCount: Int
    public let sectionCount: Int
    public let departments: [UfopOfferingDepartment]
    public let offerings: [UfopOfferingCourse]

    public init(
        schemaVersion: Int = 1,
        semester: String = "2026/2",
        sourceUrl: String = UfopOfferingsCatalog.zeppelinBaseURLString,
        generatedAt: String = "",
        departmentCount: Int = 0,
        courseCount: Int = 0,
        sectionCount: Int = 0,
        departments: [UfopOfferingDepartment] = [],
        offerings: [UfopOfferingCourse] = []
    ) {
        self.schemaVersion = schemaVersion
        self.semester = semester
        self.sourceUrl = sourceUrl
        self.generatedAt = generatedAt
        self.departmentCount = departmentCount > 0 ? departmentCount : departments.count
        self.courseCount = courseCount > 0 ? courseCount : offerings.count
        self.sectionCount = sectionCount > 0 ? sectionCount : offerings.reduce(0) { $0 + $1.turmas.count }
        self.departments = departments
        self.offerings = offerings
    }

    enum CodingKeys: String, CodingKey {
        case schemaVersion
        case semester
        case sourceUrl
        case generatedAt
        case departmentCount
        case courseCount
        case sectionCount
        case departments
        case offerings
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        self.schemaVersion = try container.decodeIfPresent(Int.self, forKey: .schemaVersion) ?? 1
        self.semester = try container.decodeIfPresent(String.self, forKey: .semester) ?? "2026/2"
        self.sourceUrl = try container.decodeIfPresent(String.self, forKey: .sourceUrl) ?? UfopOfferingsCatalog.zeppelinBaseURLString
        self.generatedAt = try container.decodeIfPresent(String.self, forKey: .generatedAt) ?? ""
        let depts = try container.decodeIfPresent([UfopOfferingDepartment].self, forKey: .departments) ?? []
        let offs = try container.decodeIfPresent([UfopOfferingCourse].self, forKey: .offerings) ?? []
        self.departments = depts
        self.offerings = offs
        self.departmentCount = try container.decodeIfPresent(Int.self, forKey: .departmentCount) ?? depts.count
        self.courseCount = try container.decodeIfPresent(Int.self, forKey: .courseCount) ?? offs.count
        self.sectionCount = try container.decodeIfPresent(Int.self, forKey: .sectionCount) ?? offs.reduce(0) { $0 + $1.turmas.count }
    }
}

public struct OfferingsCatalogLoadResult: Sendable {
    public let catalog: UfopOfferingsCatalogData
    public let isFromCache: Bool
    public let isFallbackEmpty: Bool

    public init(catalog: UfopOfferingsCatalogData, isFromCache: Bool, isFallbackEmpty: Bool = false) {
        self.catalog = catalog
        self.isFromCache = isFromCache
        self.isFallbackEmpty = isFallbackEmpty
    }
}

public enum OfferingsRefreshResult: Sendable {
    case updated(catalog: UfopOfferingsCatalogData, message: String)
    case alreadyUpToDate(catalog: UfopOfferingsCatalogData, message: String)
    case failed(message: String)
}

public enum OfferingsImportError: LocalizedError, Sendable {
    case invalidJson(String)
    case emptyPayload

    public var errorDescription: String? {
        switch self {
        case .invalidJson(let detail):
            return "Não foi possível ler o arquivo informado: \(detail)"
        case .emptyPayload:
            return "Nenhuma disciplina válida foi encontrada nos dados informados."
        }
    }
}

// MARK: - Catálogo Offline-First (2 Camadas + Atualização Ao Vivo Zeppelin10)

public enum UfopOfferingsCatalog {
    public static let remoteCatalogURLString = "https://nuncamorto.github.io/Vida-Academica/data/ufop_ofertas_2026_2.json"
    public static let zeppelinBaseURLString = "https://zeppelin10.ufop.br/HorarioAulas/"
    public static let bundleResourceName = "ufop_ofertas_2026_2"
    public static let cacheFileName = "ufop_ofertas_cache.json"
    public static let maxRemotePayloadBytes = 10 * 1024 * 1024
    public static let maxLiveHtmlBytes = 4 * 1024 * 1024
    public static let requestTimeoutSeconds: TimeInterval = 15.0
    private static let maxHttpsRedirects = 3
    private static let trustedCatalogHosts: Set<String> = ["nuncamorto.github.io"]
    private static let trustedZeppelinHosts: Set<String> = ["zeppelin10.ufop.br"]

    /// 16 slots oficiais de 50 minutos da UFOP (07:30 até 22:40).
    public static let canonicalTimeSlots: [(time: String, end: String, turno: String, startMin: Int, endMin: Int)] = [
        ("07:30", "08:20", "manha", 450, 500),
        ("08:20", "09:10", "manha", 500, 550),
        ("09:20", "10:10", "manha", 560, 610),
        ("10:10", "11:00", "manha", 610, 660),
        ("11:10", "12:00", "manha", 670, 720),
        ("12:00", "12:50", "manha", 720, 770),
        ("13:30", "14:20", "tarde", 810, 860),
        ("14:20", "15:10", "tarde", 860, 910),
        ("15:20", "16:10", "tarde", 920, 970),
        ("16:10", "17:00", "tarde", 970, 1020),
        ("17:10", "18:00", "tarde", 1030, 1080),
        ("18:00", "18:50", "tarde", 1080, 1130),
        ("19:00", "19:50", "noite", 1140, 1190),
        ("19:50", "20:40", "noite", 1190, 1240),
        ("21:00", "21:50", "noite", 1260, 1310),
        ("21:50", "22:40", "noite", 1310, 1360)
    ]

    // MARK: - Allowlist de Segurança (HTTPS Estrito)

    public static func isTrustedCatalogURL(_ url: URL) -> Bool {
        isTrustedHTTPS(url, allowedHosts: trustedCatalogHosts)
    }

    public static func isTrustedZeppelinURL(_ url: URL) -> Bool {
        isTrustedHTTPS(url, allowedHosts: trustedZeppelinHosts)
    }

    private static func isTrustedHTTPS(_ url: URL, allowedHosts: Set<String>) -> Bool {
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
        return allowedHosts.contains(host)
    }

    private final class TrustedOfferingsRedirectDelegate: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
        private let allowedHosts: Set<String>
        private let lock = NSLock()
        private var redirectCount = 0

        init(allowedHosts: Set<String>) {
            self.allowedHosts = allowedHosts
        }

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
                  UfopOfferingsCatalog.isTrustedHTTPS(nextURL, allowedHosts: allowedHosts) else {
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
            ?? fileManager.urls(for: .documentDirectory, in: .userDomainMask).first
        return baseDir?.appendingPathComponent(cacheFileName, isDirectory: false)
    }

    public static func loadCatalog(
        bundle: Bundle = .main,
        fileManager: FileManager = .default
    ) -> OfferingsCatalogLoadResult {
        let bundled = loadBundledCatalog(bundle: bundle)
        let cached = loadCachedCatalog(fileManager: fileManager)

        switch (cached, bundled) {
        case (.some(let cachedCatalog), .some(let bundledCatalog)):
            if isNewer(cachedCatalog.generatedAt, than: bundledCatalog.generatedAt) {
                return OfferingsCatalogLoadResult(catalog: cachedCatalog, isFromCache: true)
            }
            return OfferingsCatalogLoadResult(catalog: bundledCatalog, isFromCache: false)
        case (.some(let cachedCatalog), .none):
            return OfferingsCatalogLoadResult(catalog: cachedCatalog, isFromCache: true)
        case (.none, .some(let bundledCatalog)):
            return OfferingsCatalogLoadResult(catalog: bundledCatalog, isFromCache: false)
        case (.none, .none):
            return OfferingsCatalogLoadResult(
                catalog: UfopOfferingsCatalogData(),
                isFromCache: false,
                isFallbackEmpty: true
            )
        }
    }

    public static func loadBundledCatalog(bundle: Bundle = .main) -> UfopOfferingsCatalogData? {
        let url = bundle.url(forResource: bundleResourceName, withExtension: "json", subdirectory: "Data")
            ?? bundle.url(forResource: bundleResourceName, withExtension: "json")
        guard let url,
              let data = try? Data(contentsOf: url) else {
            return nil
        }
        return decodeAndValidateCatalog(from: data)
    }

    public static func loadCachedCatalog(fileManager: FileManager = .default) -> UfopOfferingsCatalogData? {
        guard let url = cacheFileURL(fileManager: fileManager),
              fileManager.fileExists(atPath: url.path),
              let data = try? Data(contentsOf: url) else {
            return nil
        }
        return decodeAndValidateCatalog(from: data)
    }

    public static func decodeAndValidateCatalog(from data: Data) -> UfopOfferingsCatalogData? {
        guard !data.isEmpty, data.count <= maxRemotePayloadBytes else {
            return nil
        }
        guard let decoded = try? JSONDecoder().decode(UfopOfferingsCatalogData.self, from: data),
              isValidCatalog(decoded) else {
            return nil
        }
        return decoded
    }

    public static func isValidCatalog(_ catalog: UfopOfferingsCatalogData) -> Bool {
        guard catalog.schemaVersion >= 1, !catalog.offerings.isEmpty else {
            return false
        }
        return catalog.offerings.allSatisfy { course in
            !course.code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                && !course.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }
    }

    @discardableResult
    public static func saveCachedCatalog(
        _ catalog: UfopOfferingsCatalogData,
        fileManager: FileManager = .default
    ) -> Bool {
        guard let cacheURL = cacheFileURL(fileManager: fileManager) else { return false }
        do {
            let dirURL = cacheURL.deletingLastPathComponent()
            if !fileManager.fileExists(atPath: dirURL.path) {
                try fileManager.createDirectory(at: dirURL, withIntermediateDirectories: true)
            }
            let encoder = JSONEncoder()
            encoder.outputFormatting = [.withoutEscapingSlashes]
            let data = try encoder.encode(catalog)
            try data.write(to: cacheURL, options: .atomic)
            return true
        } catch {
            return false
        }
    }

    // MARK: - Camada 1: Atualização Consolidada (GitHub Pages)

    public static func refreshConsolidatedFromRemote(
        bundle: Bundle = .main,
        fileManager: FileManager = .default
    ) async -> OfferingsRefreshResult {
        guard let url = URL(string: remoteCatalogURLString),
              isTrustedCatalogURL(url) else {
            return .failed(message: "Endereço de atualização inválido.")
        }

        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = requestTimeoutSeconds
        config.timeoutIntervalForResource = requestTimeoutSeconds
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        let redirectDelegate = TrustedOfferingsRedirectDelegate(allowedHosts: trustedCatalogHosts)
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
                  isTrustedCatalogURL(finalURL),
                  (200...299).contains(httpResponse.statusCode) else {
                return .failed(message: "Não foi possível consultar o catálogo consolidado agora. Mantendo os dados salvos.")
            }

            guard !data.isEmpty, data.count <= maxRemotePayloadBytes else {
                return .failed(message: "Os dados recebidos excederam o tamanho esperado. Mantendo os dados salvos.")
            }

            guard let remoteCatalog = decodeAndValidateCatalog(from: data) else {
                return .failed(message: "Não foi possível validar o catálogo recebido. Mantendo os dados salvos.")
            }

            let current = loadCatalog(bundle: bundle, fileManager: fileManager)
            if let cacheURL = cacheFileURL(fileManager: fileManager) {
                let dirURL = cacheURL.deletingLastPathComponent()
                if !fileManager.fileExists(atPath: dirURL.path) {
                    try fileManager.createDirectory(at: dirURL, withIntermediateDirectories: true)
                }
                try data.write(to: cacheURL, options: .atomic)
            }

            if !current.isFallbackEmpty,
               !current.catalog.generatedAt.isEmpty,
               !isNewer(remoteCatalog.generatedAt, than: current.catalog.generatedAt) {
                return .alreadyUpToDate(
                    catalog: remoteCatalog,
                    message: "Catálogo já estava atualizado (\(remoteCatalog.courseCount) disciplinas · \(remoteCatalog.sectionCount) turmas)."
                )
            }

            return .updated(
                catalog: remoteCatalog,
                message: "Catálogo atualizado: \(remoteCatalog.courseCount) disciplinas e \(remoteCatalog.sectionCount) turmas."
            )
        } catch {
            return .failed(message: "Sem conexão no momento. Usando as ofertas salvas no dispositivo.")
        }
    }

    // MARK: - Camada 2: Atualização Ao Vivo por Departamento (Zeppelin10 UFOP)

    public static func refreshDepartmentLive(
        departmentCode: String,
        currentCatalog: UfopOfferingsCatalogData,
        fileManager: FileManager = .default
    ) async -> OfferingsRefreshResult {
        let targetCode = departmentCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !targetCode.isEmpty else {
            return .failed(message: "Selecione um departamento para atualizar.")
        }
        guard let baseURL = URL(string: zeppelinBaseURLString),
              isTrustedZeppelinURL(baseURL) else {
            return .failed(message: "Endereço oficial da UFOP inválido.")
        }

        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = requestTimeoutSeconds
        config.timeoutIntervalForResource = requestTimeoutSeconds * 2
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        config.httpCookieAcceptPolicy = .always
        config.httpShouldSetCookies = true
        config.httpCookieStorage = HTTPCookieStorage()

        let redirectDelegate = TrustedOfferingsRedirectDelegate(allowedHosts: trustedZeppelinHosts)
        let session = URLSession(configuration: config, delegate: redirectDelegate, delegateQueue: nil)
        defer { session.finishTasksAndInvalidate() }

        var initialReq = URLRequest(url: baseURL)
        initialReq.timeoutInterval = requestTimeoutSeconds
        initialReq.setValue("text/html,application/xhtml+xml;q=0.9,*/*;q=0.8", forHTTPHeaderField: "Accept")
        initialReq.setValue("pt-BR,pt;q=0.9", forHTTPHeaderField: "Accept-Language")

        do {
            let (homeData, homeResp) = try await session.data(for: initialReq)
            guard let homeHttp = homeResp as? HTTPURLResponse,
                  let homeFinalURL = homeHttp.url,
                  isTrustedZeppelinURL(homeFinalURL),
                  (200...299).contains(homeHttp.statusCode),
                  !homeData.isEmpty,
                  homeData.count <= maxLiveHtmlBytes else {
                return .failed(message: "O sistema de horários da UFOP não respondeu agora. Tente novamente em instantes.")
            }

            let homeHtml = decodeHtmlData(homeData)
            guard let viewState = extractJsfViewState(from: homeHtml), !viewState.isEmpty else {
                return .failed(message: "Não foi possível iniciar a consulta no sistema de horários da UFOP.")
            }

            let matchedDept = currentCatalog.departments.first { $0.code.uppercased() == targetCode }
            let formInfo = extractJsfFormInfo(from: homeHtml, fallbackBaseURL: homeFinalURL)
            guard isTrustedZeppelinURL(formInfo.actionURL) else {
                return .failed(message: "Endereço de envio do formulário fora do domínio oficial da UFOP.")
            }

            let triggerParam = extractDepartmentTriggerParam(
                from: homeHtml,
                departmentCode: targetCode,
                fallbackRowIndex: matchedDept?.rowIndex,
                formId: formInfo.formId
            )
            guard let triggerParam, !triggerParam.isEmpty else {
                return .failed(message: "Departamento \(targetCode) não localizado na página oficial de horários.")
            }

            var formFields: [(String, String)] = []
            var seenKeys: Set<String> = []
            for (k, v) in formInfo.hiddenInputs {
                if k == "javax.faces.ViewState" { continue }
                formFields.append((k, v))
                seenKeys.insert(k)
            }
            if !seenKeys.contains(formInfo.formId) {
                formFields.append((formInfo.formId, formInfo.formId))
            }
            let semesterFieldKey = "\(formInfo.formId):anoSemestre"
            if !seenKeys.contains(semesterFieldKey) {
                let targetSemester = formInfo.selectedSemester
                    ?? (currentCatalog.semester.isEmpty ? "2026/2" : currentCatalog.semester)
                formFields.append((semesterFieldKey, targetSemester))
            }
            formFields.append(("javax.faces.ViewState", viewState))
            formFields.append((triggerParam, triggerParam))

            let bodyString = formFields
                .map { "\(percentEncodeFormField($0.0))=\(percentEncodeFormField($0.1))" }
                .joined(separator: "&")

            var postReq = URLRequest(url: formInfo.actionURL)
            postReq.httpMethod = "POST"
            postReq.timeoutInterval = requestTimeoutSeconds
            postReq.setValue("application/x-www-form-urlencoded; charset=UTF-8", forHTTPHeaderField: "Content-Type")
            postReq.setValue("text/html,application/xhtml+xml;q=0.9,*/*;q=0.8", forHTTPHeaderField: "Accept")
            postReq.setValue(homeFinalURL.absoluteString, forHTTPHeaderField: "Referer")
            postReq.httpBody = bodyString.data(using: .utf8)

            let (postData, postResp) = try await session.data(for: postReq)
            guard let postHttp = postResp as? HTTPURLResponse,
                  let postFinalURL = postHttp.url,
                  isTrustedZeppelinURL(postFinalURL),
                  (200...299).contains(postHttp.statusCode),
                  !postData.isEmpty,
                  postData.count <= maxLiveHtmlBytes else {
                return .failed(message: "Não foi possível carregar as turmas de \(targetCode) agora.")
            }

            let postHtml = decodeHtmlData(postData)
            let parsedCourses = parseZeppelinDepartmentHtml(
                postHtml,
                departmentCode: targetCode,
                departmentName: matchedDept?.name ?? targetCode
            )

            guard !parsedCourses.isEmpty else {
                return .failed(message: "Nenhuma turma foi retornada para \(targetCode) no momento. Mantendo os dados salvos.")
            }

            let merged = mergeDepartmentOfferings(
                departmentCode: targetCode,
                departmentName: matchedDept?.name ?? targetCode,
                newCourses: parsedCourses,
                into: currentCatalog
            )
            _ = saveCachedCatalog(merged, fileManager: fileManager)

            let sectionCount = parsedCourses.reduce(0) { $0 + $1.turmas.count }
            return .updated(
                catalog: merged,
                message: "\(targetCode) atualizado ao vivo: \(parsedCourses.count) disciplinas e \(sectionCount) turmas."
            )
        } catch {
            return .failed(message: "Não foi possível conectar ao sistema de horários da UFOP agora. Mantendo os dados salvos.")
        }
    }

    public static func mergeDepartmentOfferings(
        departmentCode: String,
        departmentName: String,
        newCourses: [UfopOfferingCourse],
        into baseCatalog: UfopOfferingsCatalogData
    ) -> UfopOfferingsCatalogData {
        let targetUpper = departmentCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        var preserved = baseCatalog.offerings.filter { $0.department.uppercased() != targetUpper }
        preserved.append(contentsOf: newCourses)
        preserved.sort { lhs, rhs in
            if lhs.department != rhs.department { return lhs.department < rhs.department }
            return lhs.code < rhs.code
        }

        var updatedDepartments = baseCatalog.departments
        if !updatedDepartments.contains(where: { $0.code.uppercased() == targetUpper }) {
            updatedDepartments.append(
                UfopOfferingDepartment(
                    code: targetUpper,
                    name: departmentName.isEmpty ? targetUpper : departmentName,
                    rowIndex: updatedDepartments.count
                )
            )
        }

        let nowIso = isoFormatterStandard.string(from: Date())
        let totalSections = preserved.reduce(0) { $0 + $1.turmas.count }

        return UfopOfferingsCatalogData(
            schemaVersion: max(1, baseCatalog.schemaVersion),
            semester: baseCatalog.semester.isEmpty ? "2026/2" : baseCatalog.semester,
            sourceUrl: zeppelinBaseURLString,
            generatedAt: nowIso,
            departmentCount: updatedDepartments.count,
            courseCount: preserved.count,
            sectionCount: totalSections,
            departments: updatedDepartments,
            offerings: preserved
        )
    }

    // MARK: - Parser de Horários UFOP (Zeppelin10 & Formato Customizado)

    public static func parseUfopScheduleString(_ raw: String) -> [UfopOfferingSlot] {
        let cleaned = raw
            .replacingOccurrences(of: "\u{00A0}", with: " ")
            .replacingOccurrences(of: "–", with: "-")
            .replacingOccurrences(of: "—", with: "-")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return [] }

        // Divide por "/", ";", "," ou quebras de linha mantendo cada segmento de dia
        let segments = cleaned
            .components(separatedBy: CharacterSet(charactersIn: "/;,\n"))
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }

        var result: [UfopOfferingSlot] = []
        var seen: Set<String> = []
        var lastDay: String? = nil

        let rangeRegex = try? NSRegularExpression(
            pattern: #"(\d{1,2}:\d{2})\s*-\s*(\d{1,2}:\d{2})(?:\s*\(([A-Za-z+]+)\))?"#
        )
        let singleTimeRegex = try? NSRegularExpression(pattern: #"\b(\d{1,2}:\d{2})\b"#)
        let dayRegex = try? NSRegularExpression(
            pattern: #"\b(SEG|TER|QUA|QUI|SEX|SAB|SÁB)\b"#,
            options: .caseInsensitive
        )

        for seg in segments {
            let nsRange = NSRange(seg.startIndex..., in: seg)
            let dayCode: String
            if let dayMatch = dayRegex?.firstMatch(in: seg, range: nsRange),
               let r = Range(dayMatch.range(at: 1), in: seg) {
                dayCode = normalizeDayCode(String(seg[r]))
                lastDay = dayCode
            } else if let carried = lastDay {
                dayCode = carried
            } else {
                continue
            }

            let rangeMatches = rangeRegex?.matches(in: seg, range: nsRange) ?? []
            if !rangeMatches.isEmpty {
                for m in rangeMatches {
                    guard let startR = Range(m.range(at: 1), in: seg),
                          let endR = Range(m.range(at: 2), in: seg) else {
                        continue
                    }
                    let startStr = normalizeHHMM(String(seg[startR]))
                    let endStr = normalizeHHMM(String(seg[endR]))
                    let kindStr: String = {
                        if m.numberOfRanges > 3,
                           m.range(at: 3).location != NSNotFound,
                           let kr = Range(m.range(at: 3), in: seg) {
                            return String(seg[kr]).uppercased()
                        }
                        return ""
                    }()
                    let expanded = expandRangeToCanonicalSlots(
                        day: dayCode,
                        startTime: startStr,
                        endTime: endStr,
                        kind: kindStr
                    )
                    for slot in expanded where seen.insert(slot.slotKey).inserted {
                        result.append(slot)
                    }
                }
            } else {
                // Formato lista de horários discretos (ex.: "SEG 17:10 18:00")
                let timeMatches = singleTimeRegex?.matches(in: seg, range: nsRange) ?? []
                for m in timeMatches {
                    guard let r = Range(m.range(at: 1), in: seg) else { continue }
                    let timeStr = normalizeHHMM(String(seg[r]))
                    let snapped = snapStartTimeToCanonical(timeStr)
                    let slot = UfopOfferingSlot(
                        day: dayCode,
                        time: snapped.time,
                        end: snapped.end,
                        turno: snapped.turno,
                        kind: ""
                    )
                    if seen.insert(slot.slotKey).inserted {
                        result.append(slot)
                    }
                }
            }
        }

        return sortSlotsChronologically(result)
    }

    private static func expandRangeToCanonicalSlots(
        day: String,
        startTime: String,
        endTime: String,
        kind: String
    ) -> [UfopOfferingSlot] {
        guard let startMin = parseMinutes(startTime),
              let endMin = parseMinutes(endTime),
              endMin > startMin else {
            let snapped = snapStartTimeToCanonical(startTime)
            return [UfopOfferingSlot(day: day, time: snapped.time, end: snapped.end, turno: snapped.turno, kind: kind)]
        }

        var matched: [UfopOfferingSlot] = []
        for slot in canonicalTimeSlots {
            // Sobreposição significativa (>= 20 minutos dentro do bloco)
            let overlapStart = max(startMin, slot.startMin)
            let overlapEnd = min(endMin, slot.endMin)
            if overlapEnd - overlapStart >= 20 {
                matched.append(
                    UfopOfferingSlot(
                        day: day,
                        time: slot.time,
                        end: slot.end,
                        turno: slot.turno,
                        kind: kind
                    )
                )
            }
        }

        if matched.isEmpty {
            let snapped = snapStartTimeToCanonical(startTime)
            matched.append(
                UfopOfferingSlot(
                    day: day,
                    time: snapped.time,
                    end: snapped.end,
                    turno: snapped.turno,
                    kind: kind
                )
            )
        }
        return matched
    }

    private static func snapStartTimeToCanonical(_ hhmm: String) -> (time: String, end: String, turno: String) {
        if let exact = canonicalTimeSlots.first(where: { $0.time == hhmm }) {
            return (exact.time, exact.end, exact.turno)
        }
        guard let mins = parseMinutes(hhmm) else {
            return (hhmm, defaultEndTime(forStart: hhmm), resolveTurno(forStart: hhmm))
        }
        if let closest = canonicalTimeSlots.min(by: { abs($0.startMin - mins) < abs($1.startMin - mins) }),
           abs(closest.startMin - mins) <= 30 {
            return (closest.time, closest.end, closest.turno)
        }
        return (hhmm, defaultEndTime(forStart: hhmm), resolveTurno(forStart: hhmm))
    }

    private static func sortSlotsChronologically(_ slots: [UfopOfferingSlot]) -> [UfopOfferingSlot] {
        let dayRank: [String: Int] = ["SEG": 1, "TER": 2, "QUA": 3, "QUI": 4, "SEX": 5, "SAB": 6]
        return slots.sorted { lhs, rhs in
            let ld = dayRank[lhs.day] ?? 9
            let rd = dayRank[rhs.day] ?? 9
            if ld != rd { return ld < rd }
            return lhs.time < rhs.time
        }
    }

    // MARK: - Parser de Importação JSON Customizada

    public static func parseCustomImportJson(_ rawJson: String) throws -> [UfopOfferingCourse] {
        let trimmed = rawJson.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let data = trimmed.data(using: .utf8) else {
            throw OfferingsImportError.emptyPayload
        }

        // 1. Tenta decodificar catálogo oficial completo { "offerings": [...] }
        if let fullCatalog = try? JSONDecoder().decode(UfopOfferingsCatalogData.self, from: data),
           !fullCatalog.offerings.isEmpty {
            return fullCatalog.offerings
        }

        // 2. Tenta decodificar array direto de UfopOfferingCourse
        if let directCourses = try? JSONDecoder().decode([UfopOfferingCourse].self, from: data),
           !directCourses.isEmpty {
            return directCourses
        }

        // 3. Tenta formato plano do protótipo [{ codigo, disciplina, departamento_sigla, turma, horario, local, professor }]
        let rawObj: Any
        do {
            rawObj = try JSONSerialization.jsonObject(with: data, options: [])
        } catch {
            throw OfferingsImportError.invalidJson(error.localizedDescription)
        }

        guard let rows = rawObj as? [[String: Any]], !rows.isEmpty else {
            throw OfferingsImportError.invalidJson("Envie uma lista JSON válida com ao menos uma disciplina.")
        }

        var groupedByCode: [String: (name: String, dept: String, deptName: String, modality: String, turmas: [UfopOfferingTurma])] = [:]
        var orderedCodes: [String] = []

        for row in rows {
            let code = firstStringValue(in: row, keys: ["codigo", "Código", "code", "COD"])?
                .trimmingCharacters(in: .whitespacesAndNewlines)
                .uppercased() ?? ""
            guard !code.isEmpty else { continue }

            let name = firstStringValue(in: row, keys: ["disciplina", "Disciplina", "name", "nome"]) ?? code
            let dept = (firstStringValue(in: row, keys: ["departamento_sigla", "departamento", "department", "dept"]) ?? inferDepartmentCode(from: code))
                .uppercased()
            let deptName = firstStringValue(in: row, keys: ["departamento_nome", "departmentName"]) ?? ""
            let modality = firstStringValue(in: row, keys: ["modalidade", "Modalidade", "modality"]) ?? "Presencial"
            let rawTurma = firstStringValue(in: row, keys: ["turma", "Turma", "turmaId"]) ?? "11"
            let turmaId = rawTurma.trimmingCharacters(in: .whitespacesAndNewlines)
            let horario = firstStringValue(in: row, keys: ["horario", "Horário", "rawSchedule", "schedule"]) ?? ""
            let local = firstStringValue(in: row, keys: ["local", "predio", "Prédio", "building", "campus"]) ?? "UFOP"
            let prof = firstStringValue(in: row, keys: ["professor", "professores", "Professores", "prof"]) ?? ""
            let slots = parseUfopScheduleString(horario)
            let label = turmaId.uppercased().hasSuffix("T") || turmaId.uppercased().hasSuffix("P")
                ? turmaId.uppercased()
                : "\(turmaId)T"
            let profList = prof
                .components(separatedBy: CharacterSet(charactersIn: "/;,\n"))
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }

            let turma = UfopOfferingTurma(
                id: turmaId,
                label: label,
                type: modality,
                professors: profList,
                building: local,
                rawSchedule: horario,
                slots: slots
            )

            if var existing = groupedByCode[code] {
                if !existing.turmas.contains(where: { $0.id == turma.id }) {
                    existing.turmas.append(turma)
                    groupedByCode[code] = existing
                }
            } else {
                orderedCodes.append(code)
                groupedByCode[code] = (name: name, dept: dept, deptName: deptName, modality: modality, turmas: [turma])
            }
        }

        let built: [UfopOfferingCourse] = orderedCodes.compactMap { code in
            guard let item = groupedByCode[code] else { return nil }
            let hours = max(2, item.turmas.map { $0.slots.count }.max() ?? 4)
            return UfopOfferingCourse(
                code: code,
                name: item.name,
                department: item.dept,
                departmentName: item.deptName,
                modality: item.modality,
                hoursWeek: hours,
                turmas: item.turmas
            )
        }

        guard !built.isEmpty else {
            throw OfferingsImportError.emptyPayload
        }
        return built
    }

    // MARK: - Helpers de Formatação e Normalização

    public static func normalizeDayCode(_ raw: String) -> String {
        let folded = raw
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .uppercased()
        if folded.hasPrefix("SEG") { return "SEG" }
        if folded.hasPrefix("TER") { return "TER" }
        if folded.hasPrefix("QUA") { return "QUA" }
        if folded.hasPrefix("QUI") { return "QUI" }
        if folded.hasPrefix("SEX") { return "SEX" }
        if folded.hasPrefix("SAB") { return "SAB" }
        return folded
    }

    public static func normalizeHHMM(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = trimmed.split(separator: ":")
        guard parts.count == 2,
              let h = Int(parts[0]),
              let m = Int(parts[1]),
              (0...23).contains(h),
              (0...59).contains(m) else {
            return trimmed
        }
        return String(format: "%02d:%02d", h, m)
    }

    public static func defaultEndTime(forStart time: String) -> String {
        if let hit = canonicalTimeSlots.first(where: { $0.time == time }) {
            return hit.end
        }
        guard let mins = parseMinutes(time) else { return time }
        let end = min(23 * 60 + 50, mins + 50)
        return String(format: "%02d:%02d", end / 60, end % 60)
    }

    public static func resolveTurno(forStart time: String) -> String {
        if let hit = canonicalTimeSlots.first(where: { $0.time == time }) {
            return hit.turno
        }
        guard let mins = parseMinutes(time) else { return "manha" }
        if mins < 13 * 60 { return "manha" }
        if mins < 19 * 60 { return "tarde" }
        return "noite"
    }

    public static func formatGeneratedAt(_ raw: String) -> String {
        guard let date = parseISODate(raw) else {
            return raw.isEmpty ? "Catálogo embutido" : raw
        }
        return displayDateFormatter.string(from: date)
    }

    private static func parseMinutes(_ hhmm: String) -> Int? {
        let parts = hhmm.split(separator: ":")
        guard parts.count == 2,
              let h = Int(parts[0]),
              let m = Int(parts[1]),
              (0...23).contains(h),
              (0...59).contains(m) else {
            return nil
        }
        return h * 60 + m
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

    private static func firstStringValue(in dict: [String: Any], keys: [String]) -> String? {
        for key in keys {
            if let val = dict[key] as? String {
                let trimmed = val.trimmingCharacters(in: .whitespacesAndNewlines)
                if !trimmed.isEmpty { return trimmed }
            } else if let num = dict[key] as? NSNumber {
                return num.stringValue
            }
        }
        return nil
    }

    private static func inferDepartmentCode(from courseCode: String) -> String {
        let prefix = String(courseCode.uppercased().prefix(while: \.isLetter))
        switch prefix {
        case "BCC": return "DECOM"
        case "CSI": return "DECSI"
        case "CAT": return "DECAT"
        case "MTM": return "DEMAT"
        case "FIS": return "DEFIS"
        case "QUI": return "DEQUI"
        case "CIV": return "DECIV"
        case "PRO": return "DEPRO"
        case "ELT": return "DEELT"
        default: return prefix.isEmpty ? "UFOP" : "DE\(prefix)"
        }
    }

    // MARK: - Helpers de Sessão JSF / Parser HTML Zeppelin10

    private static func decodeHtmlData(_ data: Data) -> String {
        if let utf8 = String(data: data, encoding: .utf8) {
            return utf8
        }
        if let latin1 = String(data: data, encoding: .isoLatin1) {
            return latin1
        }
        return String(decoding: data, as: UTF8.self)
    }

    private static func extractJsfViewState(from html: String) -> String? {
        let patterns = [
            #"name\s*=\s*["']javax\.faces\.ViewState["'][^>]*value\s*=\s*["']([^"']+)["']"#,
            #"value\s*=\s*["']([^"']+)["'][^>]*name\s*=\s*["']javax\.faces\.ViewState["']"#
        ]
        for pattern in patterns {
            if let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
               let match = regex.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
               let range = Range(match.range(at: 1), in: html) {
                return decodeHtmlEntities(String(html[range]))
            }
        }
        return nil
    }

    private static func extractJsfFormInfo(
        from html: String,
        fallbackBaseURL: URL
    ) -> (formId: String, actionURL: URL, hiddenInputs: [(String, String)], selectedSemester: String?) {
        var formId = "formPrincipal"
        var actionURL = fallbackBaseURL

        if let formRegex = try? NSRegularExpression(pattern: #"<form\b([^>]*)>"#, options: .caseInsensitive),
           let formMatch = formRegex.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
           let attrsRange = Range(formMatch.range(at: 1), in: html) {
            let attrs = String(html[attrsRange])
            if let idVal = extractHtmlAttr("id", from: attrs) ?? extractHtmlAttr("name", from: attrs),
               !idVal.isEmpty {
                formId = idVal
            }
            if let actionVal = extractHtmlAttr("action", from: attrs),
               !actionVal.isEmpty,
               let resolved = URL(string: decodeHtmlEntities(actionVal), relativeTo: fallbackBaseURL)?.absoluteURL {
                actionURL = resolved
            }
        }

        var hiddenInputs: [(String, String)] = []
        if let inputRegex = try? NSRegularExpression(pattern: #"<input\b([^>]*)>"#, options: .caseInsensitive) {
            let matches = inputRegex.matches(in: html, range: NSRange(html.startIndex..., in: html))
            for m in matches {
                guard let r = Range(m.range(at: 1), in: html) else { continue }
                let attrs = String(html[r])
                let typeVal = (extractHtmlAttr("type", from: attrs) ?? "").lowercased()
                guard typeVal == "hidden" else { continue }
                if let nameVal = extractHtmlAttr("name", from: attrs), !nameVal.isEmpty {
                    let valueVal = decodeHtmlEntities(extractHtmlAttr("value", from: attrs) ?? "")
                    hiddenInputs.append((nameVal, valueVal))
                }
            }
        }

        var selectedSemester: String? = nil
        let semPatterns = [
            #"<select\b[^>]*name\s*=\s*["'][^"']*anoSemestre["'][^>]*>([\s\S]*?)</select>"#,
            #"<select\b[^>]*id\s*=\s*["'][^"']*anoSemestre["'][^>]*>([\s\S]*?)</select>"#
        ]
        for pattern in semPatterns {
            if let selectRegex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
               let selectMatch = selectRegex.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
               let optionsRange = Range(selectMatch.range(at: 1), in: html) {
                let optionsHtml = String(html[optionsRange])
                if let optRegex = try? NSRegularExpression(
                    pattern: #"<option\b[^>]*selected[^>]*value\s*=\s*["']([^"']+)["']|<option\b[^>]*value\s*=\s*["']([^"']+)["'][^>]*selected"#,
                    options: .caseInsensitive
                ),
                   let optMatch = optRegex.firstMatch(in: optionsHtml, range: NSRange(optionsHtml.startIndex..., in: optionsHtml)) {
                    for g in 1...2 {
                        let nr = optMatch.range(at: g)
                        if nr.location != NSNotFound, let r = Range(nr, in: optionsHtml) {
                            selectedSemester = decodeHtmlEntities(String(optionsHtml[r]))
                            break
                        }
                    }
                }
                if selectedSemester != nil { break }
            }
        }

        return (formId, actionURL, hiddenInputs, selectedSemester)
    }

    private static func extractDepartmentTriggerParam(
        from html: String,
        departmentCode: String,
        fallbackRowIndex: Int?,
        formId: String
    ) -> String? {
        let upperTarget = departmentCode.uppercased()
        if let rowRegex = try? NSRegularExpression(pattern: #"<tr\b[^>]*>([\s\S]*?)</tr>"#, options: .caseInsensitive) {
            let rowMatches = rowRegex.matches(in: html, range: NSRange(html.startIndex..., in: html))
            for m in rowMatches {
                guard let r = Range(m.range(at: 1), in: html) else { continue }
                let rowHtml = String(html[r])
                let rowSpans = extractRowSpanFields(from: rowHtml)
                let matchedSpanCode = rowSpans["codigodepartamento"]?.uppercased() == upperTarget
                let plainText = stripHtmlTags(rowHtml).uppercased()
                let matchedPlain = plainText.range(
                    of: #"\b"# + NSRegularExpression.escapedPattern(for: upperTarget) + #"\b"#,
                    options: .regularExpression
                ) != nil
                guard matchedSpanCode || (rowSpans["codigodepartamento"] == nil && matchedPlain) else {
                    continue
                }
                // Prioriza botão JSF `formPrincipal:tabela:{i}:j_idtNN` no onclick/id/name
                let paramPatterns = [
                    #"['"]([A-Za-z0-9_]+:tabela:\d+:j_idt\d+)['"]"#,
                    #"(?:id|name)\s*=\s*["']([A-Za-z0-9_]+:tabela:\d+:j_idt\d+)["']"#,
                    #"['"]([A-Za-z0-9_]+:[A-Za-z0-9_]+:\d+:[A-Za-z0-9_]+)['"]"#
                ]
                for pattern in paramPatterns {
                    if let pRegex = try? NSRegularExpression(pattern: pattern),
                       let pm = pRegex.firstMatch(in: rowHtml, range: NSRange(rowHtml.startIndex..., in: rowHtml)),
                       let pr = Range(pm.range(at: 1), in: rowHtml) {
                        return String(rowHtml[pr])
                    }
                }
            }
        }

        if let fallbackRowIndex {
            return "\(formId):tabela:\(fallbackRowIndex):j_idt25"
        }
        return nil
    }

    private static func extractRowSpanFields(from rowHtml: String) -> [String: String] {
        guard let spanRegex = try? NSRegularExpression(
            pattern: #"<span\b[^>]*id\s*=\s*["'][^"']*:(\w+)["'][^>]*>([\s\S]*?)</span>"#,
            options: .caseInsensitive
        ) else {
            return [:]
        }
        var fields: [String: String] = [:]
        let matches = spanRegex.matches(in: rowHtml, range: NSRange(rowHtml.startIndex..., in: rowHtml))
        for m in matches {
            guard let keyR = Range(m.range(at: 1), in: rowHtml),
                  let valR = Range(m.range(at: 2), in: rowHtml) else { continue }
            let key = String(rowHtml[keyR]).lowercased()
            let val = stripHtmlTags(String(rowHtml[valR]))
            fields[key] = val
        }
        return fields
    }

    private static func parseZeppelinDepartmentHtml(
        _ html: String,
        departmentCode: String,
        departmentName: String
    ) -> [UfopOfferingCourse] {
        guard let trRegex = try? NSRegularExpression(pattern: #"<tr\b[^>]*>([\s\S]*?)</tr>"#, options: .caseInsensitive),
              let cellRegex = try? NSRegularExpression(pattern: #"<t[dh]\b[^>]*>([\s\S]*?)</t[dh]>"#, options: .caseInsensitive) else {
            return []
        }

        // Mapeamento de colunas fallback (ordem padrão Zeppelin10: Disciplina, Código, Modalidade, Turma, Horário, Oferta, Vagas, Matriculados, Professores, Prédio, Idioma, Reserva)
        var colDisc = 0
        var colCode = 1
        var colModality = 2
        var colTurma = 3
        var colSchedule = 4
        var colOffer = 5
        var colRemVac = 6
        var colEnrolled = 7
        var colProf = 8
        var colBuilding = 9
        var colLanguage = 10
        var colReservation = 11

        var groupedByCode: [String: (name: String, modality: String, turmas: [UfopOfferingTurma])] = [:]
        var orderedCodes: [String] = []

        let rowMatches = trRegex.matches(in: html, range: NSRange(html.startIndex..., in: html))
        for rm in rowMatches {
            guard let rowRange = Range(rm.range(at: 1), in: html) else { continue }
            let rowHtml = String(html[rowRange])
            let spanFields = extractRowSpanFields(from: rowHtml)

            let cellMatches = cellRegex.matches(in: rowHtml, range: NSRange(rowHtml.startIndex..., in: rowHtml))
            let cells: [String] = cellMatches.compactMap { cm in
                guard let cr = Range(cm.range(at: 1), in: rowHtml) else { return nil }
                return stripHtmlTags(String(rowHtml[cr]))
            }

            if spanFields.isEmpty {
                guard cells.count >= 5 else { continue }
                let joinedHeaderCheck = cells.joined(separator: " ")
                    .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
                    .lowercased()
                if joinedHeaderCheck.contains("disciplina") && (joinedHeaderCheck.contains("codigo") || joinedHeaderCheck.contains("turma")) {
                    for (idx, h) in cells.enumerated() {
                        let norm = h.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current).lowercased()
                        if norm.contains("disciplina") { colDisc = idx }
                        else if norm.contains("codigo") || norm == "cod" { colCode = idx }
                        else if norm.contains("modalidade") { colModality = idx }
                        else if norm.contains("turma") { colTurma = idx }
                        else if norm.contains("horario") { colSchedule = idx }
                        else if norm.contains("oferta") { colOffer = idx }
                        else if norm.contains("vaga") || norm.contains("restante") { colRemVac = idx }
                        else if norm.contains("matricul") { colEnrolled = idx }
                        else if norm.contains("professor") || norm.contains("docente") { colProf = idx }
                        else if norm.contains("predio") || norm.contains("local") { colBuilding = idx }
                        else if norm.contains("idioma") { colLanguage = idx }
                        else if norm.contains("reserva") { colReservation = idx }
                    }
                    continue
                }
            }

            func cellAt(_ idx: Int) -> String {
                idx >= 0 && idx < cells.count ? cells[idx] : ""
            }

            func field(_ spanKey: String, fallbackCol: Int) -> String {
                if let hit = spanFields[spanKey] {
                    return hit
                }
                return cellAt(fallbackCol)
            }

            let rawCode = field("codigo", fallbackCol: colCode).trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            let rawName = field("disciplina", fallbackCol: colDisc).trimmingCharacters(in: .whitespacesAndNewlines)
            guard rawCode.range(of: #"^[A-Z]{2,5}\d{2,4}[A-Z]?$"#, options: .regularExpression) != nil,
                  !rawName.isEmpty else {
                continue
            }

            let offerField = field("oferta", fallbackCol: colOffer).trimmingCharacters(in: .whitespacesAndNewlines)
            let sportModality = field("modalidade", fallbackCol: colModality).trimmingCharacters(in: .whitespacesAndNewlines)
            let modality: String = {
                let rawMod = !offerField.isEmpty ? offerField : (!sportModality.isEmpty ? sportModality : "PRESENCIAL")
                let norm = rawMod.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current).lowercased()
                if norm.contains("distancia") || norm.contains("ead") { return "Ensino à Distância" }
                if norm.contains("semi") { return "Semipresencial" }
                if norm == "presencial" { return "Presencial" }
                return rawMod
            }()

            let rawTurma = field("turma", fallbackCol: colTurma).trimmingCharacters(in: .whitespacesAndNewlines)
            let turmaId = rawTurma.isEmpty ? "11" : rawTurma
            let rawSchedule = field("horario", fallbackCol: colSchedule).trimmingCharacters(in: .whitespacesAndNewlines)
            let slots = parseUfopScheduleString(rawSchedule)

            // No Zeppelin10: `vagas` = vagas restantes, `matriculados` = matriculados, total = vagas + matriculados
            let vacRem = Int(field("vagas", fallbackCol: colRemVac).filter(\.isNumber)) ?? 0
            let enrolled = Int(field("matriculados", fallbackCol: colEnrolled).filter(\.isNumber)) ?? 0
            let vacTotal = vacRem + enrolled

            let profRaw = field("professores", fallbackCol: colProf)
            let rawProfessors = profRaw
                .components(separatedBy: CharacterSet(charactersIn: "/;\n"))
            let professors = normalizeProfessorsList(rawProfessors)
            let building = field("predio", fallbackCol: colBuilding)
            let language = field("idioma", fallbackCol: colLanguage)
            let reservation = field("reserva", fallbackCol: colReservation)

            let kindSuffix = resolveTurmaType(from: slots)
            let label = formatTurmaLabel(turmaId: turmaId, type: kindSuffix)

            let turma = UfopOfferingTurma(
                id: turmaId,
                label: label,
                type: kindSuffix,
                professors: professors,
                building: building,
                language: language,
                reservation: reservation,
                vacanciesTotal: vacTotal,
                vacanciesRemaining: vacRem,
                enrolledCount: enrolled,
                rawSchedule: rawSchedule,
                slots: slots
            )

            if var entry = groupedByCode[rawCode] {
                if let existingIdx = entry.turmas.firstIndex(where: { $0.id == turma.id }) {
                    entry.turmas[existingIdx] = mergeTurmaEntries(entry.turmas[existingIdx], with: turma)
                } else {
                    entry.turmas.append(turma)
                }
                groupedByCode[rawCode] = entry
            } else {
                orderedCodes.append(rawCode)
                groupedByCode[rawCode] = (name: rawName, modality: modality, turmas: [turma])
            }
        }

        return orderedCodes.compactMap { code in
            guard let item = groupedByCode[code] else { return nil }
            let hours = max(2, item.turmas.map { $0.slots.count }.max() ?? 4)
            return UfopOfferingCourse(
                code: code,
                name: item.name,
                department: departmentCode.uppercased(),
                departmentName: departmentName,
                modality: item.modality,
                hoursWeek: hours,
                turmas: item.turmas
            )
        }
    }

    private static func normalizeProfessorsList(_ rawItems: [String]) -> [String] {
        var result: [String] = []
        var seenLower: Set<String> = []
        for raw in rawItems {
            let stripped = raw
                .replacingOccurrences(
                    of: #"\s*\((?:T\+P|T|P)\)\s*$"#,
                    with: "",
                    options: [.regularExpression, .caseInsensitive]
                )
                .trimmingCharacters(in: .whitespacesAndNewlines)
            guard !stripped.isEmpty, stripped != "-" else { continue }
            let key = stripped
                .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
                .lowercased()
            if seenLower.insert(key).inserted {
                result.append(stripped)
            }
        }
        return result
    }

    private static func resolveTurmaType(from slots: [UfopOfferingSlot]) -> String {
        let kinds = Set(slots.map { $0.kind.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }.filter { !$0.isEmpty })
        if kinds.contains("T+P") || (kinds.contains("T") && kinds.contains("P")) {
            return "T+P"
        }
        if let firstKind = slots.first(where: { !$0.kind.isEmpty })?.kind.uppercased() {
            return firstKind
        }
        return "T"
    }

    private static func formatTurmaLabel(turmaId: String, type: String) -> String {
        let upperId = turmaId.uppercased()
        if upperId.hasSuffix("T") || upperId.hasSuffix("P") {
            return upperId
        }
        return type.isEmpty ? turmaId : "\(turmaId)\(type)"
    }

    private static func mergeTurmaEntries(
        _ existing: UfopOfferingTurma,
        with incoming: UfopOfferingTurma
    ) -> UfopOfferingTurma {
        var seenSlotKeys: Set<String> = []
        var combinedSlots: [UfopOfferingSlot] = []
        for slot in existing.slots + incoming.slots {
            if seenSlotKeys.insert(slot.slotKey).inserted {
                combinedSlots.append(slot)
            }
        }
        let sortedSlots = sortSlotsChronologically(combinedSlots)
        let mergedProfs = normalizeProfessorsList(existing.professors + incoming.professors)

        let scheduleParts = [existing.rawSchedule, incoming.rawSchedule]
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        var uniqueScheduleParts: [String] = []
        for part in scheduleParts where !uniqueScheduleParts.contains(part) {
            uniqueScheduleParts.append(part)
        }
        let mergedSchedule = uniqueScheduleParts.joined(separator: " / ")

        let mergedBuilding: String = {
            let a = existing.building.trimmingCharacters(in: .whitespacesAndNewlines)
            let b = incoming.building.trimmingCharacters(in: .whitespacesAndNewlines)
            if a.isEmpty { return b }
            if b.isEmpty || a.caseInsensitiveCompare(b) == .orderedSame { return a }
            return "\(a) / \(b)"
        }()
        let mergedLanguage = existing.language.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? incoming.language
            : existing.language
        let mergedReservation: String = {
            let a = existing.reservation.trimmingCharacters(in: .whitespacesAndNewlines)
            let b = incoming.reservation.trimmingCharacters(in: .whitespacesAndNewlines)
            if a.isEmpty { return b }
            if b.isEmpty || a.caseInsensitiveCompare(b) == .orderedSame { return a }
            return "\(a) / \(b)"
        }()

        let mergedVacRem = max(existing.vacanciesRemaining, incoming.vacanciesRemaining)
        let mergedEnrolled = max(existing.enrolledCount, incoming.enrolledCount)
        let mergedVacTotal = mergedVacRem + mergedEnrolled
        let mergedType = resolveTurmaType(from: sortedSlots)
        let mergedLabel = formatTurmaLabel(turmaId: existing.id, type: mergedType)

        return UfopOfferingTurma(
            id: existing.id,
            label: mergedLabel,
            type: mergedType,
            professors: mergedProfs,
            building: mergedBuilding,
            language: mergedLanguage,
            reservation: mergedReservation,
            vacanciesTotal: mergedVacTotal,
            vacanciesRemaining: mergedVacRem,
            enrolledCount: mergedEnrolled,
            rawSchedule: mergedSchedule,
            slots: sortedSlots
        )
    }

    private static func extractHtmlAttr(_ name: String, from attrs: String) -> String? {
        let pattern = #"(?:^|\s)"# + NSRegularExpression.escapedPattern(for: name) + #"\s*=\s*["']([^"']*)["']"#
        guard let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
              let match = regex.firstMatch(in: attrs, range: NSRange(attrs.startIndex..., in: attrs)),
              let range = Range(match.range(at: 1), in: attrs) else {
            return nil
        }
        return String(attrs[range])
    }

    private static func stripHtmlTags(_ html: String) -> String {
        let withBreaks = html
            .replacingOccurrences(of: #"<br\s*/?>"#, with: " / ", options: [.regularExpression, .caseInsensitive])
        let withoutTags = withBreaks
            .replacingOccurrences(of: #"<[^>]+>"#, with: " ", options: .regularExpression)
        let decoded = decodeHtmlEntities(withoutTags)
        return decoded
            .replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func decodeHtmlEntities(_ text: String) -> String {
        var result = text
        let namedEntities: [(String, String)] = [
            ("&nbsp;", " "),
            ("&amp;", "&"),
            ("&lt;", "<"),
            ("&gt;", ">"),
            ("&quot;", "\""),
            ("&#39;", "'"),
            ("&apos;", "'"),
            ("&aacute;", "á"), ("&Aacute;", "Á"),
            ("&agrave;", "à"), ("&Agrave;", "À"),
            ("&acirc;", "â"), ("&Acirc;", "Â"),
            ("&atilde;", "ã"), ("&Atilde;", "Ã"),
            ("&eacute;", "é"), ("&Eacute;", "É"),
            ("&ecirc;", "ê"), ("&Ecirc;", "Ê"),
            ("&iacute;", "í"), ("&Iacute;", "Í"),
            ("&oacute;", "ó"), ("&Oacute;", "Ó"),
            ("&ocirc;", "ô"), ("&Ocirc;", "Ô"),
            ("&otilde;", "õ"), ("&Otilde;", "Õ"),
            ("&uacute;", "ú"), ("&Uacute;", "Ú"),
            ("&ccedil;", "ç"), ("&Ccedil;", "Ç"),
            ("&ordm;", "º"), ("&ordf;", "ª")
        ]
        for (entity, replacement) in namedEntities {
            if result.contains(entity) {
                result = result.replacingOccurrences(of: entity, with: replacement)
            }
        }
        if result.contains("&#"),
           let numRegex = try? NSRegularExpression(pattern: #"&#(x?[0-9A-Fa-f]+);"#) {
            let matches = numRegex.matches(in: result, range: NSRange(result.startIndex..., in: result))
            for m in matches.reversed() {
                guard let fullR = Range(m.range, in: result),
                      let valR = Range(m.range(at: 1), in: result) else { continue }
                let token = String(result[valR])
                let scalarVal: UInt32?
                if token.lowercased().hasPrefix("x") {
                    scalarVal = UInt32(token.dropFirst(), radix: 16)
                } else {
                    scalarVal = UInt32(token, radix: 10)
                }
                if let scalarVal, let scalar = UnicodeScalar(scalarVal) {
                    result.replaceSubrange(fullR, with: String(scalar))
                }
            }
        }
        return result
    }

    private static func percentEncodeFormField(_ raw: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._*")
        return (raw.addingPercentEncoding(withAllowedCharacters: allowed) ?? raw)
            .replacingOccurrences(of: "%20", with: "+")
    }
}

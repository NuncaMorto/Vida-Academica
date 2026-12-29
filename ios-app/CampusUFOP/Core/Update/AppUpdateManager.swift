import Foundation
import Observation

public enum AppUpdateUiState: Equatable, Sendable {
    case idle
    case checking
    case upToDate(checkedAtEpochMs: Int64, isManualCheck: Bool)
    case available(info: AppUpdateReleaseInfo, bannerDismissed: Bool)
    case error(message: String)

    public var hasActionableUpdate: Bool {
        if case .available = self { return true }
        return false
    }

    public var availableInfo: AppUpdateReleaseInfo? {
        if case .available(let info, _) = self { return info }
        return nil
    }

    public var isTopBannerVisible: Bool {
        if case .available(_, let dismissed) = self {
            return !dismissed
        }
        return false
    }
}

public typealias AppUpdateHttpFetch = @Sendable (_ urlString: String) async throws -> String

/// Gerenciador de verificação de atualizações iOS via GitHub Releases.
///
/// - Checa automaticamente na abertura e ao retornar para primeiro plano (respeitando janela de 30 min).
/// - Persiste a tag dispensada no topo para não incomodar, mantendo badge persistente em Perfil -> Atualizações.
@MainActor
@Observable
public final class AppUpdateManager {
    public static let shared = AppUpdateManager()

    private static let keyLastCheckMs = "campus_ios_updater_last_check_ms"
    private static let keyDismissedTag = "campus_ios_updater_dismissed_tag"
    private static let keyBetaChannel = "campus_ios_updater_include_beta"
    private static let keyCachedReleaseJson = "campus_ios_updater_cached_release_json"
    private static let autoCheckIntervalMs: Int64 = 30 * 60 * 1000 // 30 minutos

    private let defaults: UserDefaults
    private let currentVersionNameProvider: @Sendable () -> String
    private let currentVersionCodeProvider: @Sendable () -> Int
    private let fetcher: AppUpdateHttpFetch

    public private(set) var state: AppUpdateUiState = .idle
    public var isDetailsSheetPresented: Bool = false

    public var hasActionableUpdate: Bool {
        state.hasActionableUpdate
    }

    public var availableTagName: String? {
        state.availableInfo?.tagName
    }

    public init(
        defaults: UserDefaults = .standard,
        currentVersionNameProvider: @escaping @Sendable () -> String = { AppUpdateManager.bundleVersionName() },
        currentVersionCodeProvider: @escaping @Sendable () -> Int = { AppUpdateManager.bundleVersionCode() },
        fetcher: @escaping AppUpdateHttpFetch = AppUpdateManager.defaultFetchTrustedHttpsText
    ) {
        self.defaults = defaults
        self.currentVersionNameProvider = currentVersionNameProvider
        self.currentVersionCodeProvider = currentVersionCodeProvider
        self.fetcher = fetcher
        restoreCachedAvailableReleaseIfStillNewer()
    }

    public var includeBetaChannel: Bool {
        get {
            if defaults.object(forKey: Self.keyBetaChannel) == nil { return true }
            return defaults.bool(forKey: Self.keyBetaChannel)
        }
        set {
            defaults.set(newValue, forKey: Self.keyBetaChannel)
        }
    }

    public func openUpdateDetails() {
        isDetailsSheetPresented = true
    }

    public func closeUpdateDetails() {
        isDetailsSheetPresented = false
    }

    public func dismissBannerForCurrentRelease() {
        if case .available(let info, _) = state {
            defaults.set(info.tagName, forKey: Self.keyDismissedTag)
            state = .available(info: info, bannerDismissed: true)
        }
        isDetailsSheetPresented = false
    }

    public func checkForUpdates(force: Bool = false) async {
        let now = Self.nowEpochMs()
        let lastCheck = Int64(defaults.double(forKey: Self.keyLastCheckMs))
        let withinCooldown = !force && lastCheck > 0 && (now - lastCheck) < Self.autoCheckIntervalMs

        if withinCooldown {
            if case .idle = state {
                restoreCachedAvailableReleaseIfStillNewer()
            }
            return
        }

        if case .checking = state, !force {
            return
        }

        if force {
            state = .checking
        }

        do {
            let body = try await fetcher(GitHubReleaseParser.releasesApiUrl)
            let nowAfterFetch = Self.nowEpochMs()
            defaults.set(Double(nowAfterFetch), forKey: Self.keyLastCheckMs)

            let available = GitHubReleaseParser.parseLatestApplicableRelease(
                releasesJson: body,
                currentVersionName: currentVersionNameProvider(),
                currentVersionCode: currentVersionCodeProvider(),
                includePrereleases: includeBetaChannel
            )

            if let available {
                cacheAvailableRelease(available)
                let dismissedTag = defaults.string(forKey: Self.keyDismissedTag)
                let bannerDismissed = !force && dismissedTag == available.tagName
                state = .available(info: available, bannerDismissed: bannerDismissed)
                if force {
                    isDetailsSheetPresented = true
                }
            } else {
                clearCachedRelease()
                defaults.removeObject(forKey: Self.keyDismissedTag)
                state = .upToDate(checkedAtEpochMs: nowAfterFetch, isManualCheck: force)
            }
        } catch {
            if force {
                state = .error(message: "Não foi possível consultar o GitHub Releases agora. Verifique sua conexão e tente novamente.")
            } else if case .checking = state {
                state = .idle
            }
        }
    }

    private func restoreCachedAvailableReleaseIfStillNewer() {
        guard let data = defaults.data(forKey: Self.keyCachedReleaseJson),
              let cached = try? JSONDecoder().decode(AppUpdateReleaseInfo.self, from: data) else {
            return
        }
        let stillNewer = GitHubReleaseParser.isNewerRelease(
            candidateVersionName: cached.versionName,
            candidateVersionCode: cached.versionCode,
            currentVersionName: currentVersionNameProvider(),
            currentVersionCode: currentVersionCodeProvider()
        )
        if stillNewer && (includeBetaChannel || !cached.isPrerelease) {
            let dismissedTag = defaults.string(forKey: Self.keyDismissedTag)
            state = .available(info: cached, bannerDismissed: dismissedTag == cached.tagName)
        } else {
            clearCachedRelease()
            defaults.removeObject(forKey: Self.keyDismissedTag)
        }
    }

    private func cacheAvailableRelease(_ info: AppUpdateReleaseInfo) {
        if let encoded = try? JSONEncoder().encode(info) {
            defaults.set(encoded, forKey: Self.keyCachedReleaseJson)
        }
    }

    private func clearCachedRelease() {
        defaults.removeObject(forKey: Self.keyCachedReleaseJson)
    }

    private static func nowEpochMs() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000.0)
    }

    public nonisolated static func bundleVersionName() -> String {
        if let raw = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String,
           !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return raw.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return CampusReleaseNotesData.currentVersionString
    }

    public nonisolated static func bundleVersionCode() -> Int {
        if let raw = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String,
           let parsed = Int(raw.trimmingCharacters(in: .whitespacesAndNewlines)) {
            return parsed
        }
        return 1
    }

    public nonisolated static let defaultFetchTrustedHttpsText: AppUpdateHttpFetch = { urlString in
        guard GitHubReleaseParser.isTrustedGitHubUrl(urlString),
              let url = URL(string: urlString) else {
            throw URLError(.unsupportedURL)
        }
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.timeoutInterval = 12
        request.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        request.setValue("VidaAcademica-iOS/\(bundleVersionName())", forHTTPHeaderField: "User-Agent")

        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 12
        config.timeoutIntervalForResource = 20
        let session = URLSession(configuration: config)
        defer { session.finishTasksAndInvalidate() }

        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              let text = String(data: data, encoding: .utf8) else {
            throw URLError(.badServerResponse)
        }
        return text
    }
}

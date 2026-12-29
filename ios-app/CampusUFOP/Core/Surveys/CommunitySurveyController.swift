import Foundation
import Observation

// MARK: - Local Cache & State Controller (Paridade com Android SurveyLocalStore.kt)

internal final class SurveyLocalStore {
    private let defaults: UserDefaults

    private static let keyFeedJson = "campus_surveys_v1_cached_feed_json"
    private static let keyFeedFetchedAt = "campus_surveys_v1_cached_feed_fetched_at"
    private static let keyDismissedBanners = "campus_surveys_v1_dismissed_banner_ids"

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    func readCachedFeed() -> (surveys: [CommunitySurvey], fetchedAtMs: Int64)? {
        guard let raw = defaults.string(forKey: Self.keyFeedJson), !raw.isEmpty else {
            return nil
        }
        let fetchedAt = Int64(defaults.double(forKey: Self.keyFeedFetchedAt))
        guard fetchedAt > 0 else { return nil }
        let parsed = SurveyApiClient.parseFeedResponse(raw)
        return (parsed, fetchedAt)
    }

    func writeCachedFeed(_ surveys: [CommunitySurvey], fetchedAtMs: Int64 = SurveyLocalStore.nowEpochMs()) {
        let serialized = SurveyApiClient.serializeFeedForCache(surveys)
        defaults.set(serialized, forKey: Self.keyFeedJson)
        defaults.set(Double(fetchedAtMs), forKey: Self.keyFeedFetchedAt)
    }

    func getVotedSurveyIds(raHash: String?) -> Set<String> {
        guard let raHash, !raHash.isEmpty else { return [] }
        let arr = defaults.stringArray(forKey: Self.votedKey(for: raHash)) ?? []
        return Set(arr)
    }

    func markVoted(raHash: String?, surveyId: String) {
        guard let raHash, !raHash.isEmpty else { return }
        var next = getVotedSurveyIds(raHash: raHash)
        next.insert(surveyId)
        defaults.set(Array(next), forKey: Self.votedKey(for: raHash))
    }

    func getDismissedBannerIds() -> Set<String> {
        Set(defaults.stringArray(forKey: Self.keyDismissedBanners) ?? [])
    }

    func dismissBanner(surveyId: String) {
        var next = getDismissedBannerIds()
        next.insert(surveyId)
        defaults.set(Array(next), forKey: Self.keyDismissedBanners)
    }

    static func nowEpochMs() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000.0)
    }

    private static func votedKey(for raHash: String) -> String {
        "campus_surveys_v1_voted_ids_\(String(raHash.prefix(16)))"
    }
}

/// Controlador compartilhado em memória entre o pop-up heads-up no topo e Perfil -> Pesquisas da Comunidade.
@MainActor
@Observable
public final class CommunitySurveyController {
    public static let shared = CommunitySurveyController()

    private static let cacheTtlMs: Int64 = 6 * 60 * 60 * 1000

    private let apiClient: SurveyApiClient
    private let store: SurveyLocalStore

    public private(set) var isConfigured: Bool
    public private(set) var isLoading: Bool = false
    public private(set) var surveys: [CommunitySurvey] = []
    public private(set) var dismissedBannerIds: Set<String> = []
    public private(set) var errorMessage: String? = nil
    public private(set) var lastSyncedEpochMs: Int64? = nil

    public var activeUnansweredSurveys: [CommunitySurvey] {
        surveys.filter { $0.isActive && !$0.hasVoted }
    }

    public var homeBannerSurvey: CommunitySurvey? {
        activeUnansweredSurveys.first { !dismissedBannerIds.contains($0.id) }
    }

    public init(
        apiClient: SurveyApiClient = SurveyApiClient(),
        defaults: UserDefaults = .standard
    ) {
        self.apiClient = apiClient
        self.store = SurveyLocalStore(defaults: defaults)
        self.isConfigured = apiClient.isConfigured()
        self.dismissedBannerIds = self.store.getDismissedBannerIds()
    }

    public func refreshIfNeeded(
        profile: StudentProfile,
        force: Bool = false
    ) async {
        let configured = apiClient.isConfigured()
        let raHash = SurveyRaIdentity.computeClientRaHash(profile.registrationNumber)
        let dismissed = store.getDismissedBannerIds()
        let localVoted = store.getVotedSurveyIds(raHash: raHash)

        if !configured {
            isConfigured = false
            isLoading = false
            surveys = []
            dismissedBannerIds = dismissed
            errorMessage = nil
            return
        }

        let now = SurveyLocalStore.nowEpochMs()
        if let cached = store.readCachedFeed() {
            let mergedCached = applyLocalVotes(cached.surveys, localVotedIds: localVoted)
            isConfigured = true
            surveys = mergedCached
            dismissedBannerIds = dismissed
            lastSyncedEpochMs = cached.fetchedAtMs
            if !force && (now - cached.fetchedAtMs) < Self.cacheTtlMs {
                return
            }
        }

        isConfigured = true
        isLoading = true
        errorMessage = nil
        dismissedBannerIds = dismissed

        let result = await apiClient.fetchFeed(
            raHash: raHash,
            campus: profile.campusName,
            includeClosed: true
        )

        switch result {
        case .success(let fetched, _):
            let merged = applyLocalVotes(fetched, localVotedIds: localVoted)
            store.writeCachedFeed(merged, fetchedAtMs: now)
            for item in merged where item.hasVoted {
                store.markVoted(raHash: raHash, surveyId: item.id)
            }
            isConfigured = true
            isLoading = false
            surveys = merged
            dismissedBannerIds = dismissed
            errorMessage = nil
            lastSyncedEpochMs = now

        case .notConfigured:
            isConfigured = false
            isLoading = false

        case .error(let message, _):
            isConfigured = true
            isLoading = false
            errorMessage = message
        }
    }

    public func submitVote(
        profile: StudentProfile,
        surveyId: String,
        answers: [String: SurveyAnswerDraft],
        includeCampusAndCourseMetadata: Bool
    ) async -> SurveyVoteOutcome {
        guard let raHash = SurveyRaIdentity.computeClientRaHash(profile.registrationNumber) else {
            return .validationFailed(
                message: "Informe um RA UFOP válido (ex.: 26.1.4018) no seu Perfil para participar."
            )
        }

        let campusTrimmed = profile.campusName.trimmingCharacters(in: .whitespacesAndNewlines)
        let courseTrimmed = profile.courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        let metadata = SurveyVoteMetadata(
            campus: includeCampusAndCourseMetadata && !campusTrimmed.isEmpty ? campusTrimmed : nil,
            courseName: includeCampusAndCourseMetadata && !courseTrimmed.isEmpty ? courseTrimmed : nil,
            platform: "ios",
            appVersion: SurveyApiClient.defaultAppVersionFromBundle()
        )

        let outcome = await apiClient.submitVote(
            surveyId: surveyId,
            raHash: raHash,
            answers: answers,
            metadata: metadata
        )

        switch outcome {
        case .recorded(_, let results):
            store.markVoted(raHash: raHash, surveyId: surveyId)
            updateSurveyVotedState(surveyId: surveyId, results: results)
        case .alreadyVoted(_, let results, _):
            store.markVoted(raHash: raHash, surveyId: surveyId)
            updateSurveyVotedState(surveyId: surveyId, results: results)
        case .surveyClosed, .validationFailed, .networkError:
            break
        }

        return outcome
    }

    public func dismissHomeBanner(surveyId: String) {
        store.dismissBanner(surveyId: surveyId)
        dismissedBannerIds.insert(surveyId)
    }

    private func updateSurveyVotedState(surveyId: String, results: SurveyResultsSummary?) {
        let updatedList: [CommunitySurvey] = surveys.map { survey in
            if survey.id == surveyId {
                var copy = survey
                copy.hasVoted = true
                copy.totalVotes = results?.totalVotes ?? (survey.totalVotes + 1)
                copy.results = results ?? survey.results
                return copy
            }
            return survey
        }
        surveys = updatedList
        store.writeCachedFeed(updatedList)
    }

    private func applyLocalVotes(
        _ list: [CommunitySurvey],
        localVotedIds: Set<String>
    ) -> [CommunitySurvey] {
        guard !localVotedIds.isEmpty else { return list }
        return list.map { survey in
            if localVotedIds.contains(survey.id) && !survey.hasVoted {
                var copy = survey
                copy.hasVoted = true
                return copy
            }
            return survey
        }
    }
}

package br.ufop.campus.core.surveys

import android.content.Context
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.ffi.StudentProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal class SurveyLocalStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readCachedFeed(): Pair<List<CommunitySurvey>, Long>? {
        val raw = prefs.getString(KEY_FEED_JSON, null) ?: return null
        val fetchedAt = prefs.getLong(KEY_FEED_FETCHED_AT, 0L)
        if (fetchedAt <= 0L) return null
        val parsed = runCatching { SurveyApiClient.parseFeedResponse(raw) }.getOrNull() ?: return null
        return parsed to fetchedAt
    }

    fun writeCachedFeed(surveys: List<CommunitySurvey>, fetchedAtMs: Long = System.currentTimeMillis()) {
        val serialized = SurveyApiClient.serializeFeedForCache(surveys)
        prefs.edit()
            .putString(KEY_FEED_JSON, serialized)
            .putLong(KEY_FEED_FETCHED_AT, fetchedAtMs)
            .apply()
    }

    fun getVotedSurveyIds(raHash: String?): Set<String> {
        if (raHash.isNullOrBlank()) return emptySet()
        return prefs.getStringSet(votedKey(raHash), emptySet()).orEmpty().toSet()
    }

    fun markVoted(raHash: String?, surveyId: String) {
        if (raHash.isNullOrBlank()) return
        val next = getVotedSurveyIds(raHash) + surveyId
        prefs.edit().putStringSet(votedKey(raHash), next).apply()
    }

    fun getDismissedBannerIds(): Set<String> =
        prefs.getStringSet(KEY_DISMISSED_BANNERS, emptySet()).orEmpty().toSet()

    fun dismissBanner(surveyId: String) {
        val next = getDismissedBannerIds() + surveyId
        prefs.edit().putStringSet(KEY_DISMISSED_BANNERS, next).apply()
    }

    companion object {
        private const val PREFS_NAME = "campus_community_surveys_v1"
        private const val KEY_FEED_JSON = "cached_feed_json"
        private const val KEY_FEED_FETCHED_AT = "cached_feed_fetched_at"
        private const val KEY_DISMISSED_BANNERS = "dismissed_banner_ids"

        private fun votedKey(raHash: String): String = "voted_ids_${raHash.take(16)}"
    }
}

data class CommunitySurveyUiState(
    val isConfigured: Boolean = false,
    val isLoading: Boolean = false,
    val surveys: List<CommunitySurvey> = emptyList(),
    val dismissedBannerIds: Set<String> = emptySet(),
    val sessionDismissedBannerIds: Set<String> = emptySet(),
    val errorMessage: String? = null,
    val lastSyncedEpochMs: Long? = null
) {
    val activeUnansweredSurveys: List<CommunitySurvey>
        get() = surveys.filter { it.isActive && !it.hasVoted }

    val homeBannerSurvey: CommunitySurvey?
        get() = activeUnansweredSurveys.firstOrNull {
            it.id !in dismissedBannerIds && it.id !in sessionDismissedBannerIds
        }
}

/**
 * Controlador compartilhado em memória entre a aba Hoje (banner) e Perfil (Pesquisas da Comunidade).
 */
object CommunitySurveyController {
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L

    private val apiClient = SurveyApiClient()
    private val _uiState = MutableStateFlow(
        CommunitySurveyUiState(isConfigured = apiClient.isConfigured())
    )
    val uiState: StateFlow<CommunitySurveyUiState> = _uiState.asStateFlow()

    fun isConfigured(): Boolean = apiClient.isConfigured()

    suspend fun refreshIfNeeded(
        context: Context,
        profile: StudentProfile,
        force: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val configured = apiClient.isConfigured()
        val store = SurveyLocalStore(context)
        val raHash = SurveyRaIdentity.computeClientRaHash(profile.registrationNumber)
        val dismissed = store.getDismissedBannerIds()
        val localVoted = store.getVotedSurveyIds(raHash)

        if (!configured) {
            _uiState.value = CommunitySurveyUiState(
                isConfigured = false,
                dismissedBannerIds = dismissed
            )
            return@withContext
        }

        val cached = store.readCachedFeed()
        val now = System.currentTimeMillis()
        if (cached != null) {
            val mergedCached = applyLocalVotes(cached.first, localVoted)
            _uiState.update {
                it.copy(
                    isConfigured = true,
                    surveys = mergedCached,
                    dismissedBannerIds = dismissed,
                    lastSyncedEpochMs = cached.second
                )
            }
            if (!force && (now - cached.second) < CACHE_TTL_MS) {
                return@withContext
            }
        }

        _uiState.update {
            it.copy(
                isConfigured = true,
                isLoading = true,
                errorMessage = null,
                dismissedBannerIds = dismissed
            )
        }

        when (val result = apiClient.fetchFeed(raHash = raHash, campus = profile.campusName)) {
            is SurveyFeedResult.Success -> {
                val merged = applyLocalVotes(result.surveys, localVoted)
                store.writeCachedFeed(merged, now)
                merged.filter { it.hasVoted }.forEach { store.markVoted(raHash, it.id) }
                _uiState.update {
                    it.copy(
                        isConfigured = true,
                        isLoading = false,
                        surveys = merged,
                        dismissedBannerIds = dismissed,
                        errorMessage = null,
                        lastSyncedEpochMs = now
                    )
                }
            }

            SurveyFeedResult.NotConfigured -> {
                _uiState.update {
                    it.copy(isConfigured = false, isLoading = false)
                }
            }

            is SurveyFeedResult.Error -> {
                _uiState.update {
                    it.copy(
                        isConfigured = true,
                        isLoading = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    suspend fun submitVote(
        context: Context,
        profile: StudentProfile,
        surveyId: String,
        answers: Map<String, SurveyAnswerDraft>,
        includeCampusAndCourseMetadata: Boolean
    ): SurveyVoteOutcome = withContext(Dispatchers.IO) {
        val raHash = SurveyRaIdentity.computeClientRaHash(profile.registrationNumber)
            ?: return@withContext SurveyVoteOutcome.ValidationFailed(
                "Informe um RA UFOP válido (ex.: 26.1.4018) no seu Perfil para participar."
            )

        val metadata = SurveyVoteMetadata(
            campus = if (includeCampusAndCourseMetadata) profile.campusName.takeIf { it.isNotBlank() } else null,
            courseName = if (includeCampusAndCourseMetadata) profile.courseName.takeIf { it.isNotBlank() } else null,
            platform = "android",
            appVersion = BuildConfig.VERSION_NAME
        )

        val outcome = apiClient.submitVote(
            surveyId = surveyId,
            raHash = raHash,
            answers = answers,
            metadata = metadata
        )

        val store = SurveyLocalStore(context)
        when (outcome) {
            is SurveyVoteOutcome.Recorded -> {
                store.markVoted(raHash, surveyId)
                updateSurveyVotedState(store, surveyId, outcome.results)
            }

            is SurveyVoteOutcome.AlreadyVoted -> {
                store.markVoted(raHash, surveyId)
                updateSurveyVotedState(store, surveyId, outcome.results)
            }

            else -> Unit
        }
        outcome
    }

    fun dismissHomeBanner(context: Context, surveyId: String) {
        val store = SurveyLocalStore(context)
        store.dismissBanner(surveyId)
        _uiState.update {
            it.copy(
                dismissedBannerIds = it.dismissedBannerIds + surveyId,
                sessionDismissedBannerIds = it.sessionDismissedBannerIds + surveyId
            )
        }
    }

    /**
     * Dispensa o pop-up flutuante apenas na sessão atual (auto-dismiss), preservando a pesquisa
     * sempre acessível em Perfil → Pesquisas da Comunidade.
     */
    fun dismissHomeBannerForSession(surveyId: String) {
        _uiState.update {
            it.copy(sessionDismissedBannerIds = it.sessionDismissedBannerIds + surveyId)
        }
    }

    private fun updateSurveyVotedState(
        store: SurveyLocalStore,
        surveyId: String,
        results: SurveyResultsSummary?
    ) {
        _uiState.update { current ->
            val updatedList = current.surveys.map { survey ->
                if (survey.id == surveyId) {
                    survey.copy(
                        hasVoted = true,
                        totalVotes = results?.totalVotes ?: (survey.totalVotes + 1),
                        results = results ?: survey.results
                    )
                } else {
                    survey
                }
            }
            store.writeCachedFeed(updatedList)
            current.copy(surveys = updatedList)
        }
    }

    private fun applyLocalVotes(
        surveys: List<CommunitySurvey>,
        localVotedIds: Set<String>
    ): List<CommunitySurvey> {
        if (localVotedIds.isEmpty()) return surveys
        return surveys.map { s ->
            if (s.id in localVotedIds && !s.hasVoted) s.copy(hasVoted = true) else s
        }
    }
}

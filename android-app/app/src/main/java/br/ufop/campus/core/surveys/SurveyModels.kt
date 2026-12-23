package br.ufop.campus.core.surveys

enum class SurveyStatus(val wireValue: String) {
    DRAFT("draft"),
    ACTIVE("active"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): SurveyStatus = when (raw?.trim()?.lowercase()) {
            "active" -> ACTIVE
            "closed" -> CLOSED
            else -> DRAFT
        }
    }
}

enum class SurveyQuestionKind(val wireValue: String) {
    SINGLE_CHOICE("single_choice"),
    MULTIPLE_CHOICE("multiple_choice"),
    RATING("rating"),
    OPEN_TEXT("open_text");

    companion object {
        fun fromWire(raw: String?): SurveyQuestionKind? = when (raw?.trim()?.lowercase()) {
            "single_choice" -> SINGLE_CHOICE
            "multiple_choice" -> MULTIPLE_CHOICE
            "rating" -> RATING
            "open_text" -> OPEN_TEXT
            else -> null
        }
    }
}

data class SurveyOption(
    val id: String,
    val label: String
)

data class SurveyRatingConfig(
    val min: Int = 1,
    val max: Int = 5,
    val minLabel: String? = null,
    val maxLabel: String? = null
)

data class SurveyQuestion(
    val id: String,
    val position: Int,
    val kind: SurveyQuestionKind,
    val prompt: String,
    val required: Boolean,
    val options: List<SurveyOption> = emptyList(),
    val rating: SurveyRatingConfig? = null,
    val maxLength: Int = 500
)

data class ChoiceOptionResult(
    val id: String,
    val label: String,
    val count: Int,
    val percentage: Double
)

data class QuestionResultSummary(
    val questionId: String,
    val kind: SurveyQuestionKind,
    val prompt: String,
    val count: Int,
    val options: List<ChoiceOptionResult> = emptyList(),
    val average: Double? = null,
    val distribution: Map<Int, Int> = emptyMap()
)

data class SurveyResultsSummary(
    val surveyId: String,
    val totalVotes: Int,
    val questions: List<QuestionResultSummary>
)

data class CommunitySurvey(
    val id: String,
    val title: String,
    val description: String,
    val status: SurveyStatus,
    val targetCampus: String?,
    val showResultsAfterVote: Boolean,
    val startsAt: String?,
    val endsAt: String?,
    val questions: List<SurveyQuestion>,
    val hasVoted: Boolean,
    val totalVotes: Int,
    val results: SurveyResultsSummary? = null
) {
    val isActive: Boolean get() = status == SurveyStatus.ACTIVE
    val isClosed: Boolean get() = status == SurveyStatus.CLOSED
}

sealed interface SurveyAnswerDraft {
    data class SingleChoice(val optionId: String) : SurveyAnswerDraft
    data class MultipleChoice(val optionIds: Set<String>) : SurveyAnswerDraft
    data class Rating(val value: Int) : SurveyAnswerDraft
    data class OpenText(val text: String) : SurveyAnswerDraft
}

data class SurveyVoteMetadata(
    val campus: String?,
    val courseName: String?,
    val platform: String = "android",
    val appVersion: String
)

sealed interface SurveyFeedResult {
    data class Success(
        val surveys: List<CommunitySurvey>,
        val fromCache: Boolean = false
    ) : SurveyFeedResult

    data object NotConfigured : SurveyFeedResult

    data class Error(
        val message: String,
        val cachedSurveys: List<CommunitySurvey> = emptyList()
    ) : SurveyFeedResult
}

sealed interface SurveyVoteOutcome {
    data class Recorded(
        val surveyId: String,
        val results: SurveyResultsSummary?
    ) : SurveyVoteOutcome

    data class AlreadyVoted(
        val surveyId: String,
        val results: SurveyResultsSummary?,
        val message: String
    ) : SurveyVoteOutcome

    data class SurveyClosed(val message: String) : SurveyVoteOutcome
    data class ValidationFailed(val message: String) : SurveyVoteOutcome
    data class NetworkError(val message: String) : SurveyVoteOutcome
}

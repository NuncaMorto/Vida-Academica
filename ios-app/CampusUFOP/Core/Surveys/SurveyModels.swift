import Foundation

// MARK: - Community Surveys Domain Models (Paridade com Android SurveyModels.kt e Worker types.ts)

public enum SurveyStatus: String, Equatable, Codable, Sendable {
    case draft = "draft"
    case active = "active"
    case closed = "closed"

    public static func fromWire(_ raw: String?) -> SurveyStatus {
        switch raw?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "active":
            return .active
        case "closed":
            return .closed
        default:
            return .draft
        }
    }
}

public enum SurveyQuestionKind: String, Equatable, Codable, Sendable {
    case singleChoice = "single_choice"
    case multipleChoice = "multiple_choice"
    case rating = "rating"
    case openText = "open_text"

    public static func fromWire(_ raw: String?) -> SurveyQuestionKind? {
        switch raw?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "single_choice":
            return .singleChoice
        case "multiple_choice":
            return .multipleChoice
        case "rating":
            return .rating
        case "open_text":
            return .openText
        default:
            return nil
        }
    }
}

public struct SurveyOption: Identifiable, Equatable, Codable, Sendable {
    public let id: String
    public let label: String

    public init(id: String, label: String) {
        self.id = id
        self.label = label
    }
}

public struct SurveyRatingConfig: Equatable, Codable, Sendable {
    public let min: Int
    public let max: Int
    public let minLabel: String?
    public let maxLabel: String?

    public init(
        min: Int = 1,
        max: Int = 5,
        minLabel: String? = nil,
        maxLabel: String? = nil
    ) {
        self.min = min
        self.max = max
        self.minLabel = minLabel
        self.maxLabel = maxLabel
    }
}

public struct SurveyQuestion: Identifiable, Equatable, Codable, Sendable {
    public let id: String
    public let position: Int
    public let kind: SurveyQuestionKind
    public let prompt: String
    public let required: Bool
    public let options: [SurveyOption]
    public let rating: SurveyRatingConfig?
    public let maxLength: Int

    public init(
        id: String,
        position: Int,
        kind: SurveyQuestionKind,
        prompt: String,
        required: Bool,
        options: [SurveyOption] = [],
        rating: SurveyRatingConfig? = nil,
        maxLength: Int = 500
    ) {
        self.id = id
        self.position = position
        self.kind = kind
        self.prompt = prompt
        self.required = required
        self.options = options
        self.rating = rating
        self.maxLength = maxLength
    }
}

public struct ChoiceOptionResult: Identifiable, Equatable, Codable, Sendable {
    public let id: String
    public let label: String
    public let count: Int
    public let percentage: Double

    public init(id: String, label: String, count: Int, percentage: Double) {
        self.id = id
        self.label = label
        self.count = count
        self.percentage = percentage
    }
}

public struct QuestionResultSummary: Identifiable, Equatable, Codable, Sendable {
    public let questionId: String
    public let kind: SurveyQuestionKind
    public let prompt: String
    public let count: Int
    public let options: [ChoiceOptionResult]
    public let average: Double?
    public let distribution: [Int: Int]

    public var id: String { questionId }

    public init(
        questionId: String,
        kind: SurveyQuestionKind,
        prompt: String,
        count: Int,
        options: [ChoiceOptionResult] = [],
        average: Double? = nil,
        distribution: [Int: Int] = [:]
    ) {
        self.questionId = questionId
        self.kind = kind
        self.prompt = prompt
        self.count = count
        self.options = options
        self.average = average
        self.distribution = distribution
    }
}

public struct SurveyResultsSummary: Equatable, Codable, Sendable {
    public let surveyId: String
    public let totalVotes: Int
    public let questions: [QuestionResultSummary]

    public init(
        surveyId: String,
        totalVotes: Int,
        questions: [QuestionResultSummary]
    ) {
        self.surveyId = surveyId
        self.totalVotes = totalVotes
        self.questions = questions
    }
}

public struct CommunitySurvey: Identifiable, Equatable, Codable, Sendable {
    public let id: String
    public let title: String
    public let description: String
    public let status: SurveyStatus
    public let targetCampus: String?
    public let showResultsAfterVote: Bool
    public let startsAt: String?
    public let endsAt: String?
    public let questions: [SurveyQuestion]
    public var hasVoted: Bool
    public var totalVotes: Int
    public var results: SurveyResultsSummary?

    public var isActive: Bool { status == .active }
    public var isClosed: Bool { status == .closed }

    public init(
        id: String,
        title: String,
        description: String,
        status: SurveyStatus,
        targetCampus: String?,
        showResultsAfterVote: Bool,
        startsAt: String?,
        endsAt: String?,
        questions: [SurveyQuestion],
        hasVoted: Bool,
        totalVotes: Int,
        results: SurveyResultsSummary? = nil
    ) {
        self.id = id
        self.title = title
        self.description = description
        self.status = status
        self.targetCampus = targetCampus
        self.showResultsAfterVote = showResultsAfterVote
        self.startsAt = startsAt
        self.endsAt = endsAt
        self.questions = questions
        self.hasVoted = hasVoted
        self.totalVotes = totalVotes
        self.results = results
    }
}

public enum SurveyAnswerDraft: Equatable, Sendable {
    case singleChoice(String)
    case multipleChoice(Set<String>)
    case rating(Int)
    case openText(String)
}

public struct SurveyVoteMetadata: Equatable, Sendable {
    public let campus: String?
    public let courseName: String?
    public let platform: String
    public let appVersion: String

    public init(
        campus: String?,
        courseName: String?,
        platform: String = "ios",
        appVersion: String
    ) {
        self.campus = campus
        self.courseName = courseName
        self.platform = platform
        self.appVersion = appVersion
    }
}

public enum SurveyFeedResult: Equatable, Sendable {
    case success(surveys: [CommunitySurvey], fromCache: Bool)
    case notConfigured
    case error(message: String, cachedSurveys: [CommunitySurvey])
}

public enum SurveyVoteOutcome: Equatable, Sendable {
    case recorded(surveyId: String, results: SurveyResultsSummary?)
    case alreadyVoted(surveyId: String, results: SurveyResultsSummary?, message: String)
    case surveyClosed(message: String)
    case validationFailed(message: String)
    case networkError(message: String)
}

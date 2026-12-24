import Foundation

public struct SurveyHttpResponse: Equatable, Sendable {
    public let statusCode: Int
    public let body: String

    public init(statusCode: Int, body: String) {
        self.statusCode = statusCode
        self.body = body
    }
}

public typealias SurveyHttpTransport = @Sendable (
    _ method: String,
    _ url: String,
    _ bodyJson: String?,
    _ userAgent: String
) async throws -> SurveyHttpResponse

/// Cliente HTTPS nativo (`URLSession` + `JSONSerialization`) para a API de Pesquisas da Comunidade.
///
/// - Exige estritamente `https://` (sem cleartext).
/// - Lê o endpoint de `Info.plist` (`SURVEYS_ENDPOINT`, injetado em build/CI).
/// - Envia `ra_hash` apenas no corpo JSON (nunca em URL/query string).
public final class SurveyApiClient: Sendable {
    private let baseUrlProvider: @Sendable () -> String
    private let appVersionProvider: @Sendable () -> String
    private let transport: SurveyHttpTransport

    private static let connectTimeoutSeconds: TimeInterval = 10
    private static let resourceTimeoutSeconds: TimeInterval = 15

    public init(
        baseUrlProvider: @escaping @Sendable () -> String = { SurveyApiClient.defaultBaseUrlFromBundle() },
        appVersionProvider: @escaping @Sendable () -> String = { SurveyApiClient.defaultAppVersionFromBundle() },
        transport: @escaping SurveyHttpTransport = SurveyApiClient.defaultHttpsTransport
    ) {
        self.baseUrlProvider = baseUrlProvider
        self.appVersionProvider = appVersionProvider
        self.transport = transport
    }

    public func isConfigured() -> Bool {
        validatedBaseUrl() != nil
    }

    public func validatedBaseUrl() -> String? {
        let trimmed = baseUrlProvider()
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if trimmed.isEmpty { return nil }
        if trimmed.contains("$(") { return nil }
        guard trimmed.lowercased().hasPrefix("https://") else { return nil }
        guard let url = URL(string: trimmed),
              let scheme = url.scheme?.lowercased(),
              scheme == "https",
              let host = url.host,
              !host.isEmpty else {
            return nil
        }
        return trimmed
    }

    public func fetchFeed(
        raHash: String?,
        campus: String?,
        includeClosed: Bool = true
    ) async -> SurveyFeedResult {
        guard let baseUrl = validatedBaseUrl() else {
            return .notConfigured
        }
        let requestJson = Self.buildFeedRequestJson(
            raHash: raHash,
            campus: campus,
            includeClosed: includeClosed
        )
        do {
            let response = try await transport(
                "POST",
                "\(baseUrl)/v1/surveys/feed",
                requestJson,
                userAgent()
            )
            if (200...299).contains(response.statusCode) {
                let parsed = Self.parseFeedResponse(response.body)
                return .success(surveys: parsed, fromCache: false)
            } else {
                let msg = Self.parseErrorMessage(response.body)
                    ?? "Não foi possível carregar pesquisas agora (HTTP \(response.statusCode))."
                return .error(message: msg, cachedSurveys: [])
            }
        } catch {
            return .error(
                message: "Sem conexão com o servidor de pesquisas no momento.",
                cachedSurveys: []
            )
        }
    }

    public func submitVote(
        surveyId: String,
        raHash: String,
        answers: [String: SurveyAnswerDraft],
        metadata: SurveyVoteMetadata?
    ) async -> SurveyVoteOutcome {
        guard let baseUrl = validatedBaseUrl() else {
            return .networkError(message: "Serviço de pesquisas não configurado nesta compilação.")
        }
        let requestJson = Self.buildVoteRequestJson(
            raHash: raHash,
            answers: answers,
            metadata: metadata
        )
        do {
            let response = try await transport(
                "POST",
                "\(baseUrl)/v1/surveys/\(surveyId)/vote",
                requestJson,
                userAgent()
            )
            return Self.parseVoteResponse(
                surveyId: surveyId,
                statusCode: response.statusCode,
                bodyText: response.body
            )
        } catch {
            return .networkError(
                message: "Não foi possível enviar sua resposta. Verifique sua conexão e tente novamente."
            )
        }
    }

    public func fetchResults(surveyId: String) async -> SurveyResultsSummary? {
        guard let baseUrl = validatedBaseUrl() else { return nil }
        do {
            let response = try await transport(
                "GET",
                "\(baseUrl)/v1/surveys/\(surveyId)/results",
                nil,
                userAgent()
            )
            guard (200...299).contains(response.statusCode),
                  let data = response.body.data(using: .utf8),
                  let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let resultsDict = root["results"] as? [String: Any] else {
                return nil
            }
            return Self.parseResultsSummary(resultsDict)
        } catch {
            return nil
        }
    }

    private func userAgent() -> String {
        "VidaAcademica-iOS/\(appVersionProvider())"
    }

    // MARK: - Default Bundle Providers & Transport

    public static func defaultBaseUrlFromBundle() -> String {
        if let raw = Bundle.main.object(forInfoDictionaryKey: "SURVEYS_ENDPOINT") as? String {
            return raw.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return ""
    }

    public static func defaultAppVersionFromBundle() -> String {
        if let shortVer = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String,
           !shortVer.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return shortVer.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return CampusReleaseNotesData.currentVersionString
    }

    public static let defaultHttpsTransport: SurveyHttpTransport = { method, urlString, bodyJson, userAgent in
        guard urlString.lowercased().hasPrefix("https://"),
              let url = URL(string: urlString) else {
            throw URLError(.unsupportedURL)
        }

        var request = URLRequest(url: url)
        request.httpMethod = method
        request.timeoutInterval = connectTimeoutSeconds
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")

        if let bodyJson {
            request.httpBody = Data(bodyJson.utf8)
            request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        }

        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = connectTimeoutSeconds
        config.timeoutIntervalForResource = resourceTimeoutSeconds
        config.waitsForConnectivity = false

        let session = URLSession(configuration: config, delegate: NoRedirectSessionDelegate(), delegateQueue: nil)
        defer { session.finishTasksAndInvalidate() }

        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else {
            throw URLError(.badServerResponse)
        }
        let body = String(data: data, encoding: .utf8) ?? ""
        return SurveyHttpResponse(statusCode: http.statusCode, body: body)
    }

    // MARK: - JSON Builders & Parsers

    public static func buildFeedRequestJson(
        raHash: String?,
        campus: String?,
        includeClosed: Bool
    ) -> String {
        var obj: [String: Any] = ["include_closed": includeClosed]
        if let raHash = raHash?.trimmingCharacters(in: .whitespacesAndNewlines), !raHash.isEmpty {
            obj["ra_hash"] = raHash.lowercased()
        }
        if let campus = campus?.trimmingCharacters(in: .whitespacesAndNewlines), !campus.isEmpty {
            obj["campus"] = campus
        }
        return serializeJsonObject(obj)
    }

    public static func buildVoteRequestJson(
        raHash: String,
        answers: [String: SurveyAnswerDraft],
        metadata: SurveyVoteMetadata?
    ) -> String {
        var answersArr: [[String: Any]] = []
        for questionId in answers.keys.sorted() {
            guard let draft = answers[questionId] else { continue }
            switch draft {
            case .singleChoice(let optionId):
                if !optionId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    answersArr.append([
                        "question_id": questionId,
                        "option_id": optionId
                    ])
                }
            case .multipleChoice(let optionIds):
                if !optionIds.isEmpty {
                    answersArr.append([
                        "question_id": questionId,
                        "option_ids": optionIds.sorted()
                    ])
                }
            case .rating(let value):
                answersArr.append([
                    "question_id": questionId,
                    "rating_value": value
                ])
            case .openText(let text):
                let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                if !trimmed.isEmpty {
                    answersArr.append([
                        "question_id": questionId,
                        "text_value": trimmed
                    ])
                }
            }
        }

        var root: [String: Any] = [
            "ra_hash": raHash.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
            "answers": answersArr
        ]

        if let metadata {
            var metaObj: [String: Any] = [
                "platform": metadata.platform,
                "app_version": metadata.appVersion
            ]
            if let campus = metadata.campus?.trimmingCharacters(in: .whitespacesAndNewlines), !campus.isEmpty {
                metaObj["campus"] = campus
            }
            if let courseName = metadata.courseName?.trimmingCharacters(in: .whitespacesAndNewlines), !courseName.isEmpty {
                metaObj["course_name"] = courseName
            }
            root["metadata"] = metaObj
        }

        return serializeJsonObject(root)
    }

    public static func parseFeedResponse(_ jsonText: String) -> [CommunitySurvey] {
        guard let data = jsonText.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let arr = root["surveys"] as? [[String: Any]] else {
            return []
        }
        return arr.compactMap { parseSurveyObject($0) }
    }

    public static func serializeFeedForCache(_ surveys: [CommunitySurvey]) -> String {
        let surveyObjects: [[String: Any]] = surveys.map { survey in
            let questionObjects: [[String: Any]] = survey.questions.map { q in
                var qObj: [String: Any] = [
                    "id": q.id,
                    "position": q.position,
                    "kind": q.kind.rawValue,
                    "prompt": q.prompt,
                    "required": q.required,
                    "max_length": q.maxLength
                ]
                if !q.options.isEmpty {
                    qObj["options"] = q.options.map { ["id": $0.id, "label": $0.label] }
                }
                if let rating = q.rating {
                    var rObj: [String: Any] = [
                        "min": rating.min,
                        "max": rating.max
                    ]
                    if let minLabel = rating.minLabel { rObj["min_label"] = minLabel }
                    if let maxLabel = rating.maxLabel { rObj["max_label"] = maxLabel }
                    qObj["rating"] = rObj
                }
                return qObj
            }

            var sObj: [String: Any] = [
                "id": survey.id,
                "title": survey.title,
                "description": survey.description,
                "status": survey.status.rawValue,
                "show_results_after_vote": survey.showResultsAfterVote,
                "has_voted": survey.hasVoted,
                "total_votes": survey.totalVotes,
                "questions": questionObjects
            ]
            if let targetCampus = survey.targetCampus { sObj["target_campus"] = targetCampus }
            if let startsAt = survey.startsAt { sObj["starts_at"] = startsAt }
            if let endsAt = survey.endsAt { sObj["ends_at"] = endsAt }
            if let results = survey.results { sObj["results"] = serializeResultsSummary(results) }
            return sObj
        }
        return serializeJsonObject(["surveys": surveyObjects])
    }

    public static func parseVoteResponse(
        surveyId: String,
        statusCode: Int,
        bodyText: String
    ) -> SurveyVoteOutcome {
        let dict: [String: Any]? = {
            guard let data = bodyText.data(using: .utf8) else { return nil }
            return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        }()
        let results = (dict?["results"] as? [String: Any]).map { parseResultsSummary($0) }
        let message = (dict?["message"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        let nonEmptyMessage = (message?.isEmpty == false) ? message : nil

        switch statusCode {
        case 200, 201:
            return .recorded(surveyId: surveyId, results: results)
        case 409:
            return .alreadyVoted(
                surveyId: surveyId,
                results: results,
                message: nonEmptyMessage ?? "Seu RA já registrou um voto nesta pesquisa."
            )
        case 410:
            return .surveyClosed(
                message: nonEmptyMessage ?? "Esta pesquisa foi encerrada e não aceita novas respostas."
            )
        case 400, 413:
            return .validationFailed(
                message: nonEmptyMessage ?? "Revise suas respostas obrigatórias antes de enviar."
            )
        default:
            return .networkError(
                message: nonEmptyMessage ?? "Erro ao enviar resposta (HTTP \(statusCode))."
            )
        }
    }

    private static func parseErrorMessage(_ bodyText: String) -> String? {
        guard let data = bodyText.data(using: .utf8),
              let dict = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let msg = dict["message"] as? String else {
            return nil
        }
        let trimmed = msg.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    private static func parseSurveyObject(_ obj: [String: Any]) -> CommunitySurvey? {
        guard let rawId = obj["id"] as? String,
              let rawTitle = obj["title"] as? String else {
            return nil
        }
        let id = rawId.trimmingCharacters(in: .whitespacesAndNewlines)
        let title = rawTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        if id.isEmpty || title.isEmpty { return nil }

        let qArr = obj["questions"] as? [[String: Any]] ?? []
        var questions: [SurveyQuestion] = []
        for (idx, qObj) in qArr.enumerated() {
            guard let rawQId = qObj["id"] as? String,
                  let kind = SurveyQuestionKind.fromWire(qObj["kind"] as? String),
                  let rawPrompt = qObj["prompt"] as? String else {
                continue
            }
            let qId = rawQId.trimmingCharacters(in: .whitespacesAndNewlines)
            let prompt = rawPrompt.trimmingCharacters(in: .whitespacesAndNewlines)
            if qId.isEmpty || prompt.isEmpty { continue }

            var options: [SurveyOption] = []
            if let optArr = qObj["options"] as? [[String: Any]] {
                for oObj in optArr {
                    if let oId = (oObj["id"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                       let oLabel = (oObj["label"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                       !oId.isEmpty, !oLabel.isEmpty {
                        options.append(SurveyOption(id: oId, label: oLabel))
                    }
                }
            }

            let rating: SurveyRatingConfig?
            if kind == .rating {
                let rObj = qObj["rating"] as? [String: Any]
                let minVal = intValue(rObj?["min"]) ?? 1
                let maxVal = intValue(rObj?["max"]) ?? 5
                let minLabel = nonEmptyString(rObj?["min_label"])
                let maxLabel = nonEmptyString(rObj?["max_label"])
                rating = SurveyRatingConfig(min: minVal, max: maxVal, minLabel: minLabel, maxLabel: maxLabel)
            } else {
                rating = nil
            }

            questions.append(
                SurveyQuestion(
                    id: qId,
                    position: intValue(qObj["position"]) ?? idx,
                    kind: kind,
                    prompt: prompt,
                    required: boolValue(qObj["required"]) ?? true,
                    options: options,
                    rating: rating,
                    maxLength: intValue(qObj["max_length"]) ?? 500
                )
            )
        }

        let results = (obj["results"] as? [String: Any]).map { parseResultsSummary($0) }

        return CommunitySurvey(
            id: id,
            title: title,
            description: (obj["description"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "",
            status: SurveyStatus.fromWire(obj["status"] as? String),
            targetCampus: nonEmptyString(obj["target_campus"]),
            showResultsAfterVote: boolValue(obj["show_results_after_vote"]) ?? true,
            startsAt: nonEmptyString(obj["starts_at"]),
            endsAt: nonEmptyString(obj["ends_at"]),
            questions: questions.sorted { $0.position < $1.position },
            hasVoted: boolValue(obj["has_voted"]) ?? false,
            totalVotes: intValue(obj["total_votes"]) ?? results?.totalVotes ?? 0,
            results: results
        )
    }

    public static func parseResultsSummary(_ obj: [String: Any]) -> SurveyResultsSummary {
        let surveyId = (obj["survey_id"] as? String) ?? ""
        let totalVotes = intValue(obj["total_votes"]) ?? 0
        let qArr = obj["questions"] as? [[String: Any]] ?? []

        var questions: [QuestionResultSummary] = []
        for qObj in qArr {
            guard let kind = SurveyQuestionKind.fromWire(qObj["kind"] as? String) else {
                continue
            }
            var options: [ChoiceOptionResult] = []
            if let oArr = qObj["options"] as? [[String: Any]] {
                for oObj in oArr {
                    options.append(
                        ChoiceOptionResult(
                            id: (oObj["id"] as? String) ?? "",
                            label: (oObj["label"] as? String) ?? "",
                            count: intValue(oObj["count"]) ?? 0,
                            percentage: doubleValue(oObj["percentage"]) ?? 0.0
                        )
                    )
                }
            }
            var distribution: [Int: Int] = [:]
            if let dObj = qObj["distribution"] as? [String: Any] {
                for (k, v) in dObj {
                    if let score = Int(k), let count = intValue(v) {
                        distribution[score] = count
                    }
                }
            }
            let average = doubleValue(qObj["average"])

            questions.append(
                QuestionResultSummary(
                    questionId: (qObj["question_id"] as? String) ?? "",
                    kind: kind,
                    prompt: (qObj["prompt"] as? String) ?? "",
                    count: intValue(qObj["count"]) ?? 0,
                    options: options,
                    average: average,
                    distribution: distribution
                )
            )
        }

        return SurveyResultsSummary(
            surveyId: surveyId,
            totalVotes: totalVotes,
            questions: questions
        )
    }

    private static func serializeResultsSummary(_ summary: SurveyResultsSummary) -> [String: Any] {
        let qArr: [[String: Any]] = summary.questions.map { q in
            var qObj: [String: Any] = [
                "question_id": q.questionId,
                "kind": q.kind.rawValue,
                "prompt": q.prompt,
                "count": q.count
            ]
            if !q.options.isEmpty {
                qObj["options"] = q.options.map { opt in
                    [
                        "id": opt.id,
                        "label": opt.label,
                        "count": opt.count,
                        "percentage": opt.percentage
                    ] as [String: Any]
                }
            }
            if let average = q.average {
                qObj["average"] = average
            }
            if !q.distribution.isEmpty {
                var dObj: [String: Int] = [:]
                for (k, v) in q.distribution {
                    dObj[String(k)] = v
                }
                qObj["distribution"] = dObj
            }
            return qObj
        }
        return [
            "survey_id": summary.surveyId,
            "total_votes": summary.totalVotes,
            "questions": qArr
        ]
    }

    private static func serializeJsonObject(_ obj: [String: Any]) -> String {
        guard let data = try? JSONSerialization.data(withJSONObject: obj, options: [.sortedKeys]),
              let text = String(data: data, encoding: .utf8) else {
            return "{}"
        }
        return text
    }

    private static func nonEmptyString(_ value: Any?) -> String? {
        guard let str = value as? String else { return nil }
        let trimmed = str.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    private static func intValue(_ value: Any?) -> Int? {
        if let v = value as? Int { return v }
        if let v = value as? NSNumber { return v.intValue }
        if let s = value as? String { return Int(s) }
        return nil
    }

    private static func doubleValue(_ value: Any?) -> Double? {
        if value is NSNull || value == nil { return nil }
        if let v = value as? Double { return v }
        if let v = value as? NSNumber { return v.doubleValue }
        if let s = value as? String { return Double(s) }
        return nil
    }

    private static func boolValue(_ value: Any?) -> Bool? {
        if let v = value as? Bool { return v }
        if let v = value as? NSNumber { return v.boolValue }
        return nil
    }
}

private final class NoRedirectSessionDelegate: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) {
        completionHandler(nil)
    }
}

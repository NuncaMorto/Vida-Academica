package br.ufop.campus.core.surveys

import br.ufop.campus.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal data class SurveyHttpResponse(
    val statusCode: Int,
    val body: String
)

internal fun interface SurveyHttpTransport {
    fun execute(
        method: String,
        url: String,
        bodyJson: String?,
        userAgent: String
    ): SurveyHttpResponse
}

/**
 * Cliente HTTPS nativo (`HttpsURLConnection` + `org.json`) para a API de Pesquisas da Comunidade.
 *
 * - Exige estritamente `https://` (sem cleartext).
 * - Lê o endpoint de `BuildConfig.SURVEYS_ENDPOINT` (injetado via `local.properties` / CI).
 * - Envia `ra_hash` apenas no corpo JSON (nunca em URL/query string).
 */
class SurveyApiClient internal constructor(
    private val baseUrlProvider: () -> String = { BuildConfig.SURVEYS_ENDPOINT.trim().trimEnd('/') },
    private val appVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val transport: SurveyHttpTransport = defaultHttpsTransport()
) {
    fun isConfigured(): Boolean = validatedBaseUrl() != null

    internal fun validatedBaseUrl(): String? {
        val raw = baseUrlProvider().trim().trimEnd('/')
        if (raw.isBlank()) return null
        if (!raw.startsWith("https://", ignoreCase = true)) return null
        return raw
    }

    fun fetchFeed(
        raHash: String?,
        campus: String?,
        includeClosed: Boolean = true
    ): SurveyFeedResult {
        val baseUrl = validatedBaseUrl() ?: return SurveyFeedResult.NotConfigured
        val requestJson = buildFeedRequestJson(raHash, campus, includeClosed)
        return try {
            val response = transport.execute(
                method = "POST",
                url = "$baseUrl/v1/surveys/feed",
                bodyJson = requestJson,
                userAgent = userAgent()
            )
            if (response.statusCode !in 200..299) {
                SurveyFeedResult.Error(
                    parseErrorMessage(response.body)
                        ?: "Não foi possível carregar pesquisas agora (HTTP ${response.statusCode})."
                )
            } else {
                SurveyFeedResult.Success(parseFeedResponse(response.body), fromCache = false)
            }
        } catch (_: Throwable) {
            SurveyFeedResult.Error("Sem conexão com o servidor de pesquisas no momento.")
        }
    }

    fun submitVote(
        surveyId: String,
        raHash: String,
        answers: Map<String, SurveyAnswerDraft>,
        metadata: SurveyVoteMetadata?
    ): SurveyVoteOutcome {
        val baseUrl = validatedBaseUrl()
            ?: return SurveyVoteOutcome.NetworkError("Serviço de pesquisas não configurado nesta compilação.")
        val requestJson = buildVoteRequestJson(raHash, answers, metadata)
        return try {
            val response = transport.execute(
                method = "POST",
                url = "$baseUrl/v1/surveys/$surveyId/vote",
                bodyJson = requestJson,
                userAgent = userAgent()
            )
            parseVoteResponse(surveyId, response.statusCode, response.body)
        } catch (_: Throwable) {
            SurveyVoteOutcome.NetworkError(
                "Não foi possível enviar sua resposta. Verifique sua conexão e tente novamente."
            )
        }
    }

    fun fetchResults(surveyId: String): SurveyResultsSummary? {
        val baseUrl = validatedBaseUrl() ?: return null
        return try {
            val response = transport.execute(
                method = "GET",
                url = "$baseUrl/v1/surveys/$surveyId/results",
                bodyJson = null,
                userAgent = userAgent()
            )
            if (response.statusCode !in 200..299) return null
            val root = JSONObject(response.body)
            val resultsObj = root.optJSONObject("results") ?: return null
            parseResultsSummary(resultsObj)
        } catch (_: Throwable) {
            null
        }
    }

    private fun userAgent(): String = "VidaAcademica-Android/${appVersionProvider()}"

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000

        private fun defaultHttpsTransport(): SurveyHttpTransport =
            SurveyHttpTransport { method, url, bodyJson, userAgent ->
                if (!url.startsWith("https://", ignoreCase = true)) {
                    throw IOException("URL de pesquisas precisa usar HTTPS.")
                }
                val connection = (URL(url).openConnection() as? HttpsURLConnection)
                    ?: throw IOException("Conexão HTTPS indisponível.")
                try {
                    connection.requestMethod = method
                    connection.connectTimeout = CONNECT_TIMEOUT_MS
                    connection.readTimeout = READ_TIMEOUT_MS
                    connection.instanceFollowRedirects = false
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("User-Agent", userAgent)
                    if (bodyJson != null) {
                        val payloadBytes = bodyJson.toByteArray(Charsets.UTF_8)
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        connection.setFixedLengthStreamingMode(payloadBytes.size)
                        connection.outputStream.use { it.write(payloadBytes) }
                    }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val responseBody = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                    SurveyHttpResponse(statusCode = status, body = responseBody)
                } finally {
                    connection.disconnect()
                }
            }

        internal fun buildFeedRequestJson(
            raHash: String?,
            campus: String?,
            includeClosed: Boolean
        ): String {
            val obj = JSONObject()
            if (!raHash.isNullOrBlank()) obj.put("ra_hash", raHash.trim().lowercase())
            if (!campus.isNullOrBlank()) obj.put("campus", campus.trim())
            obj.put("include_closed", includeClosed)
            return obj.toString()
        }

        internal fun buildVoteRequestJson(
            raHash: String,
            answers: Map<String, SurveyAnswerDraft>,
            metadata: SurveyVoteMetadata?
        ): String {
            val answersArr = JSONArray()
            answers.forEach { (questionId, draft) ->
                when (draft) {
                    is SurveyAnswerDraft.SingleChoice -> {
                        if (draft.optionId.isNotBlank()) {
                            answersArr.put(
                                JSONObject()
                                    .put("question_id", questionId)
                                    .put("option_id", draft.optionId)
                            )
                        }
                    }

                    is SurveyAnswerDraft.MultipleChoice -> {
                        if (draft.optionIds.isNotEmpty()) {
                            val ids = JSONArray()
                            draft.optionIds.forEach { ids.put(it) }
                            answersArr.put(
                                JSONObject()
                                    .put("question_id", questionId)
                                    .put("option_ids", ids)
                            )
                        }
                    }

                    is SurveyAnswerDraft.Rating -> {
                        answersArr.put(
                            JSONObject()
                                .put("question_id", questionId)
                                .put("rating_value", draft.value)
                        )
                    }

                    is SurveyAnswerDraft.OpenText -> {
                        val trimmed = draft.text.trim()
                        if (trimmed.isNotEmpty()) {
                            answersArr.put(
                                JSONObject()
                                    .put("question_id", questionId)
                                    .put("text_value", trimmed)
                            )
                        }
                    }
                }
            }

            val root = JSONObject()
                .put("ra_hash", raHash.trim().lowercase())
                .put("answers", answersArr)

            if (metadata != null) {
                val metaObj = JSONObject()
                    .put("platform", metadata.platform)
                    .put("app_version", metadata.appVersion)
                if (!metadata.campus.isNullOrBlank()) {
                    metaObj.put("campus", metadata.campus.trim())
                }
                if (!metadata.courseName.isNullOrBlank()) {
                    metaObj.put("course_name", metadata.courseName.trim())
                }
                root.put("metadata", metaObj)
            }
            return root.toString()
        }

        internal fun parseFeedResponse(jsonText: String): List<CommunitySurvey> {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("surveys") ?: return emptyList()
            val out = mutableListOf<CommunitySurvey>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseSurveyObject(obj)?.let(out::add)
            }
            return out
        }

        internal fun serializeFeedForCache(surveys: List<CommunitySurvey>): String {
            val arr = JSONArray()
            surveys.forEach { s ->
                val qArr = JSONArray()
                s.questions.forEach { q ->
                    val qObj = JSONObject()
                        .put("id", q.id)
                        .put("position", q.position)
                        .put("kind", q.kind.wireValue)
                        .put("prompt", q.prompt)
                        .put("required", q.required)
                        .put("max_length", q.maxLength)
                    if (q.options.isNotEmpty()) {
                        val oArr = JSONArray()
                        q.options.forEach { o ->
                            oArr.put(JSONObject().put("id", o.id).put("label", o.label))
                        }
                        qObj.put("options", oArr)
                    }
                    q.rating?.let { r ->
                        val rObj = JSONObject()
                            .put("min", r.min)
                            .put("max", r.max)
                        r.minLabel?.let { rObj.put("min_label", it) }
                        r.maxLabel?.let { rObj.put("max_label", it) }
                        qObj.put("rating", rObj)
                    }
                    qArr.put(qObj)
                }
                val sObj = JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("description", s.description)
                    .put("status", s.status.wireValue)
                    .put("show_results_after_vote", s.showResultsAfterVote)
                    .put("has_voted", s.hasVoted)
                    .put("total_votes", s.totalVotes)
                    .put("questions", qArr)
                s.targetCampus?.let { sObj.put("target_campus", it) }
                s.startsAt?.let { sObj.put("starts_at", it) }
                s.endsAt?.let { sObj.put("ends_at", it) }
                s.results?.let { sObj.put("results", serializeResultsSummary(it)) }
                arr.put(sObj)
            }
            return JSONObject().put("surveys", arr).toString()
        }

        private fun serializeResultsSummary(summary: SurveyResultsSummary): JSONObject {
            val qArr = JSONArray()
            summary.questions.forEach { q ->
                val qObj = JSONObject()
                    .put("question_id", q.questionId)
                    .put("kind", q.kind.wireValue)
                    .put("prompt", q.prompt)
                    .put("count", q.count)
                if (q.options.isNotEmpty()) {
                    val oArr = JSONArray()
                    q.options.forEach { o ->
                        oArr.put(
                            JSONObject()
                                .put("id", o.id)
                                .put("label", o.label)
                                .put("count", o.count)
                                .put("percentage", o.percentage)
                        )
                    }
                    qObj.put("options", oArr)
                }
                q.average?.let { qObj.put("average", it) }
                if (q.distribution.isNotEmpty()) {
                    val dObj = JSONObject()
                    q.distribution.forEach { (k, v) -> dObj.put(k.toString(), v) }
                    qObj.put("distribution", dObj)
                }
                qArr.put(qObj)
            }
            return JSONObject()
                .put("survey_id", summary.surveyId)
                .put("total_votes", summary.totalVotes)
                .put("questions", qArr)
        }

        internal fun parseVoteResponse(
            surveyId: String,
            statusCode: Int,
            bodyText: String
        ): SurveyVoteOutcome {
            val obj = runCatching { JSONObject(bodyText) }.getOrNull()
            val results = obj?.optJSONObject("results")?.let(::parseResultsSummary)
            val message = obj?.optString("message")?.takeIf { it.isNotBlank() }

            return when (statusCode) {
                200, 201 -> SurveyVoteOutcome.Recorded(surveyId = surveyId, results = results)
                409 -> SurveyVoteOutcome.AlreadyVoted(
                    surveyId = surveyId,
                    results = results,
                    message = message ?: "Seu RA já registrou um voto nesta pesquisa."
                )
                410 -> SurveyVoteOutcome.SurveyClosed(
                    message = message ?: "Esta pesquisa foi encerrada e não aceita novas respostas."
                )
                400, 413 -> SurveyVoteOutcome.ValidationFailed(
                    message = message ?: "Revise suas respostas obrigatórias antes de enviar."
                )
                else -> SurveyVoteOutcome.NetworkError(
                    message = message ?: "Erro ao enviar resposta (HTTP $statusCode)."
                )
            }
        }

        private fun parseErrorMessage(bodyText: String): String? =
            runCatching { JSONObject(bodyText).optString("message").takeIf { it.isNotBlank() } }
                .getOrNull()

        private fun parseSurveyObject(obj: JSONObject): CommunitySurvey? {
            val id = obj.optString("id").trim()
            val title = obj.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) return null

            val qArr = obj.optJSONArray("questions") ?: JSONArray()
            val questions = mutableListOf<SurveyQuestion>()
            for (i in 0 until qArr.length()) {
                val qObj = qArr.optJSONObject(i) ?: continue
                val qId = qObj.optString("id").trim()
                val kind = SurveyQuestionKind.fromWire(qObj.optString("kind")) ?: continue
                val prompt = qObj.optString("prompt").trim()
                if (qId.isEmpty() || prompt.isEmpty()) continue

                val options = mutableListOf<SurveyOption>()
                val optArr = qObj.optJSONArray("options")
                if (optArr != null) {
                    for (j in 0 until optArr.length()) {
                        val oObj = optArr.optJSONObject(j) ?: continue
                        val oId = oObj.optString("id").trim()
                        val oLabel = oObj.optString("label").trim()
                        if (oId.isNotEmpty() && oLabel.isNotEmpty()) {
                            options.add(SurveyOption(id = oId, label = oLabel))
                        }
                    }
                }

                val ratingObj = qObj.optJSONObject("rating")
                val rating = if (kind == SurveyQuestionKind.RATING) {
                    SurveyRatingConfig(
                        min = ratingObj?.optInt("min", 1) ?: 1,
                        max = ratingObj?.optInt("max", 5) ?: 5,
                        minLabel = ratingObj?.optString("min_label")?.takeIf { it.isNotBlank() },
                        maxLabel = ratingObj?.optString("max_label")?.takeIf { it.isNotBlank() }
                    )
                } else {
                    null
                }

                questions.add(
                    SurveyQuestion(
                        id = qId,
                        position = qObj.optInt("position", i),
                        kind = kind,
                        prompt = prompt,
                        required = qObj.optBoolean("required", true),
                        options = options,
                        rating = rating,
                        maxLength = qObj.optInt("max_length", 500)
                    )
                )
            }

            val results = obj.optJSONObject("results")?.let(::parseResultsSummary)

            return CommunitySurvey(
                id = id,
                title = title,
                description = obj.optString("description", "").trim(),
                status = SurveyStatus.fromWire(obj.optString("status")),
                targetCampus = obj.optString("target_campus", "").takeIf {
                    it.isNotBlank() && !obj.isNull("target_campus")
                },
                showResultsAfterVote = obj.optBoolean("show_results_after_vote", true),
                startsAt = obj.optString("starts_at", "").takeIf {
                    it.isNotBlank() && !obj.isNull("starts_at")
                },
                endsAt = obj.optString("ends_at", "").takeIf {
                    it.isNotBlank() && !obj.isNull("ends_at")
                },
                questions = questions.sortedBy { it.position },
                hasVoted = obj.optBoolean("has_voted", false),
                totalVotes = obj.optInt("total_votes", results?.totalVotes ?: 0),
                results = results
            )
        }

        internal fun parseResultsSummary(obj: JSONObject): SurveyResultsSummary {
            val surveyId = obj.optString("survey_id", "")
            val totalVotes = obj.optInt("total_votes", 0)
            val qArr = obj.optJSONArray("questions") ?: JSONArray()
            val questions = mutableListOf<QuestionResultSummary>()
            for (i in 0 until qArr.length()) {
                val qObj = qArr.optJSONObject(i) ?: continue
                val kind = SurveyQuestionKind.fromWire(qObj.optString("kind")) ?: continue
                val opts = mutableListOf<ChoiceOptionResult>()
                val oArr = qObj.optJSONArray("options")
                if (oArr != null) {
                    for (j in 0 until oArr.length()) {
                        val oObj = oArr.optJSONObject(j) ?: continue
                        opts.add(
                            ChoiceOptionResult(
                                id = oObj.optString("id"),
                                label = oObj.optString("label"),
                                count = oObj.optInt("count", 0),
                                percentage = oObj.optDouble("percentage", 0.0)
                            )
                        )
                    }
                }
                val dist = linkedMapOf<Int, Int>()
                val dObj = qObj.optJSONObject("distribution")
                if (dObj != null) {
                    val keys = dObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        k.toIntOrNull()?.let { score ->
                            dist[score] = dObj.optInt(k, 0)
                        }
                    }
                }
                val average = if (qObj.has("average") && !qObj.isNull("average")) {
                    qObj.optDouble("average")
                } else {
                    null
                }
                questions.add(
                    QuestionResultSummary(
                        questionId = qObj.optString("question_id"),
                        kind = kind,
                        prompt = qObj.optString("prompt"),
                        count = qObj.optInt("count", 0),
                        options = opts,
                        average = average,
                        distribution = dist.toSortedMap()
                    )
                )
            }
            return SurveyResultsSummary(
                surveyId = surveyId,
                totalVotes = totalVotes,
                questions = questions
            )
        }
    }
}

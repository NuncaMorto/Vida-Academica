package br.ufop.campus.core.surveys

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyApiClientTest {

    private val sampleRaHash = SurveyRaIdentity.computeClientRaHash("26.1.4018")!!

    private val sampleFeedJson = """
        {
          "generated_at": "2026-12-23T12:00:00.000Z",
          "surveys": [
            {
              "id": "prioridades-2026-2",
              "title": "Prioridades 2026.2",
              "description": "Ajude a priorizar recursos.",
              "status": "active",
              "target_campus": null,
              "show_results_after_vote": true,
              "starts_at": null,
              "ends_at": null,
              "has_voted": false,
              "total_votes": 12,
              "questions": [
                {
                  "id": "q_feature",
                  "position": 0,
                  "kind": "single_choice",
                  "prompt": "Qual melhoria você prefere?",
                  "required": true,
                  "options": [
                    { "id": "ru", "label": "Cardápio do RU" },
                    { "id": "bus", "label": "Ônibus" }
                  ]
                },
                {
                  "id": "q_used",
                  "position": 1,
                  "kind": "multiple_choice",
                  "prompt": "O que você usa?",
                  "required": true,
                  "options": [
                    { "id": "agenda", "label": "Agenda" },
                    { "id": "mapa", "label": "Mapa" }
                  ]
                },
                {
                  "id": "q_rating",
                  "position": 2,
                  "kind": "rating",
                  "prompt": "Nota geral",
                  "required": true,
                  "rating": { "min": 1, "max": 5, "min_label": "Ruim", "max_label": "Ótimo" }
                },
                {
                  "id": "q_text",
                  "position": 3,
                  "kind": "open_text",
                  "prompt": "Sugestão",
                  "required": false,
                  "max_length": 400
                }
              ]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun rejectsUnconfiguredOrNonHttpsEndpoints() {
        val unconfigured = SurveyApiClient(baseUrlProvider = { "" })
        assertFalse(unconfigured.isConfigured())
        assertTrue(unconfigured.fetchFeed(sampleRaHash, "Ouro Preto") is SurveyFeedResult.NotConfigured)

        val cleartextScheme = "ht" + "tp://surveys.example.com"
        val nonHttps = SurveyApiClient(baseUrlProvider = { cleartextScheme })
        assertFalse(nonHttps.isConfigured())
        assertNull(nonHttps.validatedBaseUrl())
    }

    @Test
    fun parsesAllFourQuestionTypesAndRoundTripsCacheSerialization() {
        val surveys = SurveyApiClient.parseFeedResponse(sampleFeedJson)
        assertEquals(1, surveys.size)
        val survey = surveys.first()
        assertEquals("prioridades-2026-2", survey.id)
        assertEquals(SurveyStatus.ACTIVE, survey.status)
        assertEquals(4, survey.questions.size)
        assertEquals(SurveyQuestionKind.SINGLE_CHOICE, survey.questions[0].kind)
        assertEquals(2, survey.questions[0].options.size)
        assertEquals(SurveyQuestionKind.MULTIPLE_CHOICE, survey.questions[1].kind)
        assertEquals(SurveyQuestionKind.RATING, survey.questions[2].kind)
        assertEquals(1, survey.questions[2].rating?.min)
        assertEquals(5, survey.questions[2].rating?.max)
        assertEquals("Ótimo", survey.questions[2].rating?.maxLabel)
        assertEquals(SurveyQuestionKind.OPEN_TEXT, survey.questions[3].kind)
        assertEquals(400, survey.questions[3].maxLength)

        val reserialized = SurveyApiClient.serializeFeedForCache(surveys)
        val reparsed = SurveyApiClient.parseFeedResponse(reserialized)
        assertEquals(surveys, reparsed)
    }

    @Test
    fun buildsVotePayloadWithOptionalMetadataOptOutAndHandles409Conflict() {
        var capturedUrl = ""
        var capturedBody = ""
        val client = SurveyApiClient(
            baseUrlProvider = { "https://surveys.example.com/" },
            appVersionProvider = { "1.9.36" },
            transport = SurveyHttpTransport { method, url, bodyJson, _ ->
                assertEquals("POST", method)
                capturedUrl = url
                capturedBody = bodyJson.orEmpty()
                SurveyHttpResponse(
                    statusCode = 409,
                    body = """
                        {
                          "error": "already_voted",
                          "message": "Este RA já registrou um voto nesta pesquisa.",
                          "results": {
                            "survey_id": "prioridades-2026-2",
                            "total_votes": 13,
                            "questions": [
                              {
                                "question_id": "q_feature",
                                "kind": "single_choice",
                                "prompt": "Qual melhoria você prefere?",
                                "count": 13,
                                "options": [
                                  { "id": "ru", "label": "Cardápio do RU", "count": 9, "percentage": 69.2 },
                                  { "id": "bus", "label": "Ônibus", "count": 4, "percentage": 30.8 }
                                ]
                              }
                            ]
                          }
                        }
                    """.trimIndent()
                )
            }
        )

        val outcome = client.submitVote(
            surveyId = "prioridades-2026-2",
            raHash = sampleRaHash,
            answers = mapOf(
                "q_feature" to SurveyAnswerDraft.SingleChoice("ru"),
                "q_used" to SurveyAnswerDraft.MultipleChoice(setOf("agenda", "mapa")),
                "q_rating" to SurveyAnswerDraft.Rating(5),
                "q_text" to SurveyAnswerDraft.OpenText("  Ótimo app!  ")
            ),
            metadata = SurveyVoteMetadata(
                campus = null,
                courseName = null,
                platform = "android",
                appVersion = "1.9.36"
            )
        )

        assertEquals("https://surveys.example.com/v1/surveys/prioridades-2026-2/vote", capturedUrl)
        assertFalse("ra_hash must never be placed in URL", capturedUrl.contains(sampleRaHash))
        assertFalse("Raw RA must never appear in request body", capturedBody.contains("26.1.4018"))

        val parsedBody = JSONObject(capturedBody)
        assertEquals(sampleRaHash, parsedBody.getString("ra_hash"))
        val meta = parsedBody.getJSONObject("metadata")
        assertEquals("android", meta.getString("platform"))
        assertFalse("Opted-out campus must not be sent", meta.has("campus"))
        assertFalse("Opted-out course_name must not be sent", meta.has("course_name"))

        assertTrue(outcome is SurveyVoteOutcome.AlreadyVoted)
        val alreadyVoted = outcome as SurveyVoteOutcome.AlreadyVoted
        assertNotNull(alreadyVoted.results)
        assertEquals(13, alreadyVoted.results!!.totalVotes)
        assertEquals(69.2, alreadyVoted.results!!.questions.first().options.first().percentage, 0.01)
    }

    @Test
    fun fetchFeedParsesServerPayloadOverHttps() {
        var capturedMethod = ""
        var capturedUrl = ""
        val client = SurveyApiClient(
            baseUrlProvider = { "https://surveys.example.com" },
            appVersionProvider = { "1.9.36" },
            transport = SurveyHttpTransport { method, url, _, _ ->
                capturedMethod = method
                capturedUrl = url
                SurveyHttpResponse(statusCode = 200, body = sampleFeedJson)
            }
        )

        val result = client.fetchFeed(raHash = sampleRaHash, campus = "Ouro Preto")
        assertEquals("POST", capturedMethod)
        assertEquals("https://surveys.example.com/v1/surveys/feed", capturedUrl)
        assertTrue(result is SurveyFeedResult.Success)
        assertEquals(1, (result as SurveyFeedResult.Success).surveys.size)
    }
}

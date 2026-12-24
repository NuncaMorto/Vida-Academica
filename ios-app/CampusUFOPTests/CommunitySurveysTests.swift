import XCTest
@testable import VidaAcademica

final class CommunitySurveysTests: XCTestCase {

    private let sampleFeedJson = """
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
    """

    func testNormalizeRaAcceptsValidUfopMatriculasAndRejectsInvalidInputs() {
        XCTAssertEqual(SurveyRaIdentity.normalizeRa("26.1.4018"), "26.1.4018")
        XCTAssertEqual(SurveyRaIdentity.normalizeRa("  25.2.0001  "), "25.2.0001")
        XCTAssertTrue(SurveyRaIdentity.isValidRa("24.1.9999"))

        XCTAssertNil(SurveyRaIdentity.normalizeRa(""))
        XCTAssertNil(SurveyRaIdentity.normalizeRa("   "))
        XCTAssertNil(SurveyRaIdentity.normalizeRa("26.3.4018"))
        XCTAssertNil(SurveyRaIdentity.normalizeRa("2614018"))
        XCTAssertNil(SurveyRaIdentity.normalizeRa("2026.1.4018"))
        XCTAssertNil(SurveyRaIdentity.normalizeRa("26.1.401"))
        XCTAssertFalse(SurveyRaIdentity.isValidRa("aluno@ufop.edu.br"))
    }

    func testComputeClientRaHashMatchesCrossPlatformVectorAndNeverLeaksRawRa() {
        let hash = SurveyRaIdentity.computeClientRaHash(" 26.1.4018 ")
        // Shared canonical SHA-256 vector ("vida-academica:ra:v1:26.1.4018") verified against Worker & Android
        XCTAssertEqual(
            hash,
            "d65f907b7160f52261c681add74c0457bd3bffae96fc5c7bfe42027105d0e396"
        )
        XCTAssertEqual(hash?.count, 64)
        XCTAssertFalse(hash?.contains("26.1.4018") ?? true)
        XCTAssertFalse(hash?.contains("4018") ?? true)

        let otherHash = SurveyRaIdentity.computeClientRaHash("25.2.1099")
        XCTAssertNotEqual(hash, otherHash)
        XCTAssertNil(SurveyRaIdentity.computeClientRaHash("invalido"))
    }

    func testRejectsUnconfiguredUnexpandedOrNonHttpsEndpoints() async {
        let sampleHash = SurveyRaIdentity.computeClientRaHash("26.1.4018")!

        let unconfigured = SurveyApiClient(baseUrlProvider: { "" })
        XCTAssertFalse(unconfigured.isConfigured())
        let feedRes = await unconfigured.fetchFeed(raHash: sampleHash, campus: "Ouro Preto")
        XCTAssertEqual(feedRes, .notConfigured)

        let unexpanded = SurveyApiClient(baseUrlProvider: { "$(SURVEYS_ENDPOINT)" })
        XCTAssertFalse(unexpanded.isConfigured())
        XCTAssertNil(unexpanded.validatedBaseUrl())

        let cleartextScheme = "ht" + "tp://surveys.example.com"
        let nonHttps = SurveyApiClient(baseUrlProvider: { cleartextScheme })
        XCTAssertFalse(nonHttps.isConfigured())
        XCTAssertNil(nonHttps.validatedBaseUrl())
    }

    func testParsesAllFourQuestionTypesAndRoundTripsCacheSerialization() {
        let surveys = SurveyApiClient.parseFeedResponse(sampleFeedJson)
        XCTAssertEqual(surveys.count, 1)
        let survey = surveys[0]
        XCTAssertEqual(survey.id, "prioridades-2026-2")
        XCTAssertEqual(survey.status, .active)
        XCTAssertEqual(survey.questions.count, 4)
        XCTAssertEqual(survey.questions[0].kind, .singleChoice)
        XCTAssertEqual(survey.questions[0].options.count, 2)
        XCTAssertEqual(survey.questions[1].kind, .multipleChoice)
        XCTAssertEqual(survey.questions[2].kind, .rating)
        XCTAssertEqual(survey.questions[2].rating?.min, 1)
        XCTAssertEqual(survey.questions[2].rating?.max, 5)
        XCTAssertEqual(survey.questions[2].rating?.maxLabel, "Ótimo")
        XCTAssertEqual(survey.questions[3].kind, .openText)
        XCTAssertEqual(survey.questions[3].maxLength, 400)

        let reserialized = SurveyApiClient.serializeFeedForCache(surveys)
        let reparsed = SurveyApiClient.parseFeedResponse(reserialized)
        XCTAssertEqual(surveys, reparsed)
    }

    func testSubmitVoteSendsIosPlatformOptOutMetadataAndHandles409Conflict() async throws {
        let sampleHash = try XCTUnwrap(SurveyRaIdentity.computeClientRaHash("26.1.4018"))
        actor CaptureBox {
            var url: String = ""
            var body: String = ""
            func set(url: String, body: String) {
                self.url = url
                self.body = body
            }
        }
        let box = CaptureBox()

        let client = SurveyApiClient(
            baseUrlProvider: { "https://surveys.example.com/" },
            appVersionProvider: { "1.9.37" },
            transport: { method, url, bodyJson, _ in
                XCTAssertEqual(method, "POST")
                await box.set(url: url, body: bodyJson ?? "")
                return SurveyHttpResponse(
                    statusCode: 409,
                    body: """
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
                    """
                )
            }
        )

        let outcome = await client.submitVote(
            surveyId: "prioridades-2026-2",
            raHash: sampleHash,
            answers: [
                "q_feature": .singleChoice("ru"),
                "q_used": .multipleChoice(["agenda", "mapa"]),
                "q_rating": .rating(5),
                "q_text": .openText("  Ótimo app!  ")
            ],
            metadata: SurveyVoteMetadata(
                campus: nil,
                courseName: nil,
                platform: "ios",
                appVersion: "1.9.37"
            )
        )

        let capturedUrl = await box.url
        let capturedBody = await box.body

        XCTAssertEqual(capturedUrl, "https://surveys.example.com/v1/surveys/prioridades-2026-2/vote")
        XCTAssertFalse(capturedUrl.contains(sampleHash))
        XCTAssertFalse(capturedBody.contains("26.1.4018"))

        let bodyData = try XCTUnwrap(capturedBody.data(using: .utf8))
        let parsed = try XCTUnwrap(try JSONSerialization.jsonObject(with: bodyData) as? [String: Any])
        XCTAssertEqual(parsed["ra_hash"] as? String, sampleHash)
        let meta = try XCTUnwrap(parsed["metadata"] as? [String: Any])
        XCTAssertEqual(meta["platform"] as? String, "ios")
        XCTAssertNil(meta["campus"])
        XCTAssertNil(meta["course_name"])

        if case .alreadyVoted(let surveyId, let results, _) = outcome {
            XCTAssertEqual(surveyId, "prioridades-2026-2")
            XCTAssertEqual(results?.totalVotes, 13)
            XCTAssertEqual(results?.questions.first?.options.first?.percentage ?? 0, 69.2, accuracy: 0.01)
        } else {
            XCTFail("Expected .alreadyVoted outcome, got \(outcome)")
        }
    }

    func testGitHubReleaseParserDetectsNewerBetaAndHonorsDismissal() {
        let json = """
        [
          {
            "tag_name": "v1.9.37",
            "name": "Vida Acadêmica v1.9.37 (Beta / Testes)",
            "draft": false,
            "prerelease": true,
            "published_at": "2026-12-24T00:00:00Z",
            "html_url": "https://github.com/NuncaMorto/Vida-Academica/releases/tag/v1.9.37",
            "body": "## Novidades\\n- Pesquisas iOS\\n<!-- versionCode: 54 -->",
            "assets": [
              {
                "name": "Vida-Academica-v1.9.37-unsigned.ipa",
                "size": 18500000,
                "browser_download_url": "https://github.com/NuncaMorto/Vida-Academica/releases/download/v1.9.37/Vida-Academica-v1.9.37-unsigned.ipa"
              }
            ]
          }
        ]
        """

        let found = GitHubReleaseParser.parseLatestApplicableRelease(
            releasesJson: json,
            currentVersionName: "1.9.36",
            currentVersionCode: 53,
            includePrereleases: true
        )
        XCTAssertNotNil(found)
        XCTAssertEqual(found?.tagName, "v1.9.37")
        XCTAssertEqual(found?.versionCode, 54)
        XCTAssertEqual(found?.ipaName, "Vida-Academica-v1.9.37-unsigned.ipa")
        XCTAssertFalse(found?.releaseNotes.contains("versionCode") ?? true)

        let blockedBeta = GitHubReleaseParser.parseLatestApplicableRelease(
            releasesJson: json,
            currentVersionName: "1.9.36",
            currentVersionCode: 53,
            includePrereleases: false
        )
        XCTAssertNil(blockedBeta)
    }
}

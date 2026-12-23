import { applyD1Migrations, reset } from "cloudflare:test";
import { env, exports } from "cloudflare:workers";
import { afterEach, beforeEach, describe, expect, it } from "vite-plus/test";
import type { CreateSurveyInput, FeedSurveyItem, SurveyResultsSummary } from "../src/types.ts";

const ADMIN_AUTH_HEADER = "Bearer test-only-admin-bearer-token-value";
const encoder = new TextEncoder();

async function clientRaHash(normalizedRa: string): Promise<string> {
	const digest = await crypto.subtle.digest(
		"SHA-256",
		encoder.encode(`vida-academica:ra:v1:${normalizedRa}`),
	);
	return Array.from(new Uint8Array(digest))
		.map((b) => b.toString(16).padStart(2, "0"))
		.join("");
}

function makeSampleSurvey(overrides: Partial<CreateSurveyInput> = {}): CreateSurveyInput {
	return {
		id: "pesquisa-ufop-2026-2",
		title: "Prioridades 2026.2",
		description: "Ajude a escolher os próximos recursos do Vida Acadêmica.",
		status: "active",
		target_campus: null,
		show_results_after_vote: true,
		questions: [
			{
				id: "q_feature",
				kind: "single_choice",
				prompt: "Qual recurso você mais quer?",
				required: true,
				options: [
					{ id: "ru", label: "Cardápio do RU" },
					{ id: "bus", label: "Alertas de ônibus" },
				],
			},
			{
				id: "q_used",
				kind: "multiple_choice",
				prompt: "O que você já usa?",
				required: true,
				options: [
					{ id: "agenda", label: "Agenda" },
					{ id: "mapa", label: "Mapa 2D" },
					{ id: "grade", label: "Grade dinâmica" },
				],
			},
			{
				id: "q_rating",
				kind: "rating",
				prompt: "Nota geral (1 a 5)",
				required: true,
				rating: { min: 1, max: 5, min_label: "Ruim", max_label: "Ótimo" },
			},
			{
				id: "q_text",
				kind: "open_text",
				prompt: "Sugestões adicionais",
				required: false,
				max_length: 300,
			},
		],
		...overrides,
	};
}

async function postJson(
	path: string,
	body: unknown,
	headers: Record<string, string> = {},
): Promise<Response> {
	return exports.default.fetch(`https://surveys.example.com${path}`, {
		method: "POST",
		headers: {
			"Content-Type": "application/json",
			...headers,
		},
		body: JSON.stringify(body),
	});
}

describe("Vida Acadêmica Surveys Worker + D1", () => {
	beforeEach(async () => {
		await applyD1Migrations(env.DB, env.TEST_MIGRATIONS);
	});

	afterEach(async () => {
		await reset();
	});

	it("returns health metadata on GET /v1/health", async () => {
		const res = await exports.default.fetch("https://surveys.example.com/v1/health");
		expect(res.status).toBe(200);
		const body = await res.json<{ ok: boolean; service: string; version: string }>();
		expect(body).toEqual({
			ok: true,
			service: "vida-academica-surveys",
			version: "1",
		});
	});

	it("rejects unauthorized admin requests and allows valid Bearer token", async () => {
		const unauth = await postJson("/v1/admin/surveys", makeSampleSurvey());
		expect(unauth.status).toBe(401);

		const wrongToken = await postJson("/v1/admin/surveys", makeSampleSurvey(), {
			Authorization: "Bearer wrong-token",
		});
		expect(wrongToken.status).toBe(401);

		const created = await postJson("/v1/admin/surveys", makeSampleSurvey(), {
			Authorization: ADMIN_AUTH_HEADER,
		});
		expect(created.status).toBe(201);

		const duplicate = await postJson("/v1/admin/surveys", makeSampleSurvey(), {
			Authorization: ADMIN_AUTH_HEADER,
		});
		expect(duplicate.status).toBe(409);
	});

	it("enforces 1 vote per RA per survey, keeps voter hashes unlinkable across surveys, and computes aggregates", async () => {
		const create1 = await postJson("/v1/admin/surveys", makeSampleSurvey(), {
			Authorization: ADMIN_AUTH_HEADER,
		});
		expect(create1.status).toBe(201);

		const create2 = await postJson(
			"/v1/admin/surveys",
			makeSampleSurvey({ id: "segunda-pesquisa", title: "Segunda Pesquisa" }),
			{ Authorization: ADMIN_AUTH_HEADER },
		);
		expect(create2.status).toBe(201);

		const raStudent1 = await clientRaHash("26.1.4018");
		const raStudent2 = await clientRaHash("25.2.1099");

		// Feed before voting
		const feedBeforeRes = await postJson("/v1/surveys/feed", {
			ra_hash: raStudent1,
			campus: "Ouro Preto",
		});
		expect(feedBeforeRes.status).toBe(200);
		const feedBefore = await feedBeforeRes.json<{ surveys: Array<FeedSurveyItem> }>();
		expect(feedBefore.surveys).toHaveLength(2);
		expect(feedBefore.surveys[0]?.has_voted).toBe(false);
		expect(feedBefore.surveys[0]?.results).toBeUndefined();

		// Student 1 votes on survey 1
		const vote1Res = await postJson("/v1/surveys/pesquisa-ufop-2026-2/vote", {
			ra_hash: raStudent1,
			answers: [
				{ question_id: "q_feature", option_id: "ru" },
				{ question_id: "q_used", option_ids: ["agenda", "mapa"] },
				{ question_id: "q_rating", rating_value: 5 },
				{ question_id: "q_text", text_value: '=HYPERLINK("bad") Mais horários no RU!' },
			],
			metadata: {
				campus: "Ouro Preto",
				course_name: "Ciência da Computação",
				platform: "android",
				app_version: "1.9.36",
			},
		});
		expect(vote1Res.status).toBe(201);
		const vote1Body = await vote1Res.json<{
			status: string;
			results: SurveyResultsSummary;
		}>();
		expect(vote1Body.status).toBe("recorded");
		expect(vote1Body.results.total_votes).toBe(1);

		// Duplicate vote from same RA on survey 1 must fail with 409
		const dupVoteRes = await postJson("/v1/surveys/pesquisa-ufop-2026-2/vote", {
			ra_hash: raStudent1,
			answers: [
				{ question_id: "q_feature", option_id: "bus" },
				{ question_id: "q_used", option_ids: ["grade"] },
				{ question_id: "q_rating", rating_value: 1 },
			],
		});
		expect(dupVoteRes.status).toBe(409);
		const dupBody = await dupVoteRes.json<{ error: string; results: SurveyResultsSummary }>();
		expect(dupBody.error).toBe("already_voted");
		expect(dupBody.results.total_votes).toBe(1);

		// Same RA voting on survey 2 must succeed and produce a distinct unlinkable voter_hash
		const voteSurvey2Res = await postJson("/v1/surveys/segunda-pesquisa/vote", {
			ra_hash: raStudent1,
			answers: [
				{ question_id: "q_feature", option_id: "bus" },
				{ question_id: "q_used", option_ids: ["mapa"] },
				{ question_id: "q_rating", rating_value: 4 },
			],
		});
		expect(voteSurvey2Res.status).toBe(201);

		const storedVotes = await env.DB.prepare(
			"SELECT survey_id, voter_hash FROM survey_votes ORDER BY survey_id ASC",
		).all<{ survey_id: string; voter_hash: string }>();
		expect(storedVotes.results).toHaveLength(2);
		const [v1, v2] = storedVotes.results;
		expect(v1.voter_hash).not.toBe(raStudent1);
		expect(v2.voter_hash).not.toBe(raStudent1);
		expect(v1.voter_hash).not.toBe(v2.voter_hash);

		// Student 2 votes on survey 1 (opting out of optional campus/course metadata)
		const vote2Res = await postJson("/v1/surveys/pesquisa-ufop-2026-2/vote", {
			ra_hash: raStudent2,
			answers: [
				{ question_id: "q_feature", option_id: "bus" },
				{ question_id: "q_used", option_ids: ["mapa", "grade"] },
				{ question_id: "q_rating", rating_value: 3 },
			],
			metadata: { platform: "ios", app_version: "1.9.36" },
		});
		expect(vote2Res.status).toBe(201);

		// Public results aggregate accurately and never expose open_text strings
		const publicResultsRes = await exports.default.fetch(
			"https://surveys.example.com/v1/surveys/pesquisa-ufop-2026-2/results",
		);
		expect(publicResultsRes.status).toBe(200);
		const publicText = await publicResultsRes.clone().text();
		expect(publicText).not.toContain("Mais horários no RU");
		const { results } = await publicResultsRes.json<{ results: SurveyResultsSummary }>();
		expect(results.total_votes).toBe(2);

		const featureQ = results.questions.find((q) => q.question_id === "q_feature");
		expect(featureQ?.options).toEqual([
			{ id: "ru", label: "Cardápio do RU", count: 1, percentage: 50 },
			{ id: "bus", label: "Alertas de ônibus", count: 1, percentage: 50 },
		]);

		const ratingQ = results.questions.find((q) => q.question_id === "q_rating");
		expect(ratingQ?.average).toBe(4);
		expect(ratingQ?.count).toBe(2);

		const textQ = results.questions.find((q) => q.question_id === "q_text");
		expect(textQ?.count).toBe(1);

		// Feed after voting reports has_voted = true and attaches results
		const feedAfterRes = await postJson("/v1/surveys/feed", { ra_hash: raStudent1 });
		const feedAfter = await feedAfterRes.json<{ surveys: Array<FeedSurveyItem> }>();
		const mainSurvey = feedAfter.surveys.find((s) => s.id === "pesquisa-ufop-2026-2");
		expect(mainSurvey?.has_voted).toBe(true);
		expect(mainSurvey?.results?.total_votes).toBe(2);

		// Admin CSV export includes open_text with formula-injection protection and omits voter_hash
		const csvRes = await exports.default.fetch(
			"https://surveys.example.com/v1/admin/surveys/pesquisa-ufop-2026-2/export?format=csv",
			{ headers: { Authorization: ADMIN_AUTH_HEADER } },
		);
		expect(csvRes.status).toBe(200);
		const csv = await csvRes.text();
		expect(csv).not.toContain(v1.voter_hash);
		expect(csv).not.toContain(raStudent1);
		expect(csv).toContain('\'=HYPERLINK(""bad"") Mais horários no RU!');
		expect(csv).toContain("Ouro Preto");
	});

	it("filters by target_campus, blocks voting on closed surveys, and validates payloads", async () => {
		await postJson(
			"/v1/admin/surveys",
			makeSampleSurvey({ id: "so-monlevade", target_campus: "João Monlevade" }),
			{ Authorization: ADMIN_AUTH_HEADER },
		);

		const ouroPretoFeed = await (
			await postJson("/v1/surveys/feed", { campus: "Ouro Preto" })
		).json<{ surveys: Array<FeedSurveyItem> }>();
		expect(ouroPretoFeed.surveys).toHaveLength(0);

		const monlevadeFeed = await (
			await postJson("/v1/surveys/feed", { campus: "Joao Monlevade" })
		).json<{ surveys: Array<FeedSurveyItem> }>();
		expect(monlevadeFeed.surveys).toHaveLength(1);

		// Invalid ra_hash rejected
		const badHashRes = await postJson("/v1/surveys/so-monlevade/vote", {
			ra_hash: "26.1.4018",
			answers: [],
		});
		expect(badHashRes.status).toBe(400);

		// Missing required answer rejected
		const raHash = await clientRaHash("26.1.4018");
		const missingAnswerRes = await postJson("/v1/surveys/so-monlevade/vote", {
			ra_hash: raHash,
			answers: [{ question_id: "q_feature", option_id: "ru" }],
		});
		expect(missingAnswerRes.status).toBe(400);

		// Close survey via PATCH -> blocks voting with 410
		const patchRes = await exports.default.fetch(
			"https://surveys.example.com/v1/admin/surveys/so-monlevade",
			{
				method: "PATCH",
				headers: {
					Authorization: ADMIN_AUTH_HEADER,
					"Content-Type": "application/json",
				},
				body: JSON.stringify({ status: "closed" }),
			},
		);
		expect(patchRes.status).toBe(200);

		const closedVoteRes = await postJson("/v1/surveys/so-monlevade/vote", {
			ra_hash: raHash,
			answers: [
				{ question_id: "q_feature", option_id: "ru" },
				{ question_id: "q_used", option_ids: ["agenda"] },
				{ question_id: "q_rating", rating_value: 5 },
			],
		});
		expect(closedVoteRes.status).toBe(410);
	});

	it("rejects oversized payloads with 413 and lists vote totals in admin endpoint", async () => {
		const createRes = await postJson("/v1/admin/surveys", makeSampleSurvey(), {
			Authorization: ADMIN_AUTH_HEADER,
		});
		expect(createRes.status).toBe(201);

		const hugePayload = {
			ra_hash: await clientRaHash("26.1.4018"),
			answers: [{ question_id: "q_text", text_value: "x".repeat(20_000) }],
		};
		const oversizedRes = await postJson("/v1/surveys/pesquisa-ufop-2026-2/vote", hugePayload);
		expect(oversizedRes.status).toBe(413);

		const listRes = await exports.default.fetch("https://surveys.example.com/v1/admin/surveys", {
			headers: { Authorization: ADMIN_AUTH_HEADER },
		});
		expect(listRes.status).toBe(200);
		const listBody = await listRes.json<{
			surveys: Array<{ id: string; total_votes: number; status: string }>;
		}>();
		expect(listBody.surveys).toHaveLength(1);
		expect(listBody.surveys[0]).toMatchObject({
			id: "pesquisa-ufop-2026-2",
			status: "active",
			total_votes: 0,
		});
	});
});

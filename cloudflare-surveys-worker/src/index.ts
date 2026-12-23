import { env } from "cloudflare:workers";
import { verifyBearerToken } from "./crypto.ts";
import {
	createSurvey,
	exportSurveyData,
	formatExportCsv,
	getSurveyById,
	getSurveyFeed,
	getSurveyResults,
	isSurveyOpenNow,
	listAdminSurveys,
	recordVote,
	updateSurvey,
} from "./db.ts";
import type { JsonObject, JsonValue } from "./types.ts";
import {
	ValidationError,
	validateCreateSurvey,
	validateFeedRequest,
	validateUpdateSurvey,
	validateVoteSubmission,
} from "./validation.ts";

const MAX_PUBLIC_BODY_BYTES = 16 * 1024;
const MAX_ADMIN_BODY_BYTES = 64 * 1024;
const API_VERSION = "1";

const BASE_SECURITY_HEADERS: Record<string, string> = {
	"X-Content-Type-Options": "nosniff",
	"Cache-Control": "no-store",
	"Referrer-Policy": "no-referrer",
};

function jsonResponse(
	body: unknown,
	status = 200,
	extraHeaders?: Record<string, string>,
): Response {
	return new Response(JSON.stringify(body), {
		status,
		headers: {
			"Content-Type": "application/json; charset=utf-8",
			...BASE_SECURITY_HEADERS,
			...extraHeaders,
		},
	});
}

function errorResponse(status: number, code: string, message: string): Response {
	return jsonResponse({ error: code, message }, status);
}

function toJsonValue(value: unknown, depth = 0): JsonValue {
	if (depth > 16) {
		throw new ValidationError("JSON excede profundidade máxima permitida.", "invalid_json", 400);
	}
	if (
		value === null ||
		typeof value === "string" ||
		typeof value === "number" ||
		typeof value === "boolean"
	) {
		return value;
	}
	if (Array.isArray(value)) {
		return value.map((item) => toJsonValue(item, depth + 1));
	}
	if (typeof value === "object") {
		const obj: JsonObject = {};
		for (const [k, v] of Object.entries(value)) {
			if (v !== undefined) {
				obj[k] = toJsonValue(v, depth + 1);
			}
		}
		return obj;
	}
	return null;
}

/**
 * Safely reads a bounded JSON request body using a stream reader and parses it at the
 * boundary via `parser`, rejecting oversized payloads before buffering into Worker memory.
 */
async function readBoundedJson<T>(
	request: Request,
	maxBytes: number,
	parser: (raw: JsonValue | undefined) => T,
): Promise<T> {
	const contentLengthHeader = request.headers.get("Content-Length");
	if (contentLengthHeader) {
		const declared = Number(contentLengthHeader);
		if (!Number.isNaN(declared) && declared > maxBytes) {
			throw new ValidationError(
				`Payload excede o limite máximo de ${maxBytes} bytes.`,
				"payload_too_large",
				413,
			);
		}
	}

	if (!request.body) {
		return parser(undefined);
	}

	const reader = request.body.getReader();
	const chunks: Array<Uint8Array> = [];
	let totalBytes = 0;

	try {
		while (true) {
			const step: ReadableStreamReadResult<unknown> = await reader.read();
			if (step.done) {
				break;
			}
			if (!ArrayBuffer.isView(step.value)) {
				continue;
			}
			const chunk = new Uint8Array(step.value.buffer, step.value.byteOffset, step.value.byteLength);
			totalBytes += chunk.byteLength;
			if (totalBytes > maxBytes) {
				await reader.cancel();
				throw new ValidationError(
					`Payload excede o limite máximo de ${maxBytes} bytes.`,
					"payload_too_large",
					413,
				);
			}
			chunks.push(chunk);
		}
	} finally {
		reader.releaseLock();
	}

	if (totalBytes === 0) {
		return parser(undefined);
	}

	const merged = new Uint8Array(totalBytes);
	let offset = 0;
	for (const chunk of chunks) {
		merged.set(chunk, offset);
		offset += chunk.byteLength;
	}
	const text = new TextDecoder("utf-8", { fatal: true }).decode(merged).trim();
	if (!text) {
		return parser(undefined);
	}

	let parsedRaw: unknown;
	try {
		parsedRaw = JSON.parse(text);
	} catch {
		throw new ValidationError("JSON malformado no corpo da requisição.", "invalid_json", 400);
	}
	return parser(toJsonValue(parsedRaw));
}

function requireSecret(value: string | undefined, secretName: string): string {
	if (!value || value.trim().length < 16) {
		throw new Error(`Worker secret '${secretName}' não configurado ou muito curto.`);
	}
	return value;
}

async function handleRequest(request: Request): Promise<Response> {
	const url = new URL(request.url);
	const { pathname } = url;
	const method = request.method.toUpperCase();

	if (method === "GET" && pathname === "/v1/health") {
		return jsonResponse({
			ok: true,
			service: "vida-academica-surveys",
			version: API_VERSION,
		});
	}

	if (method === "POST" && pathname === "/v1/surveys/feed") {
		const hmacSecret = requireSecret(env.RA_HMAC_SECRET, "RA_HMAC_SECRET");
		const feedInput = await readBoundedJson(request, MAX_PUBLIC_BODY_BYTES, validateFeedRequest);
		const surveys = await getSurveyFeed(env.DB, hmacSecret, {
			raHash: feedInput.ra_hash,
			campus: feedInput.campus,
			includeClosed: feedInput.include_closed,
			nowMs: Date.now(),
		});
		return jsonResponse({
			generated_at: new Date().toISOString(),
			surveys,
		});
	}

	const voteMatch = /^\/v1\/surveys\/([a-z0-9][a-z0-9_-]{1,63})\/vote$/.exec(pathname);
	if (method === "POST" && voteMatch) {
		const surveyId = voteMatch[1];
		const hmacSecret = requireSecret(env.RA_HMAC_SECRET, "RA_HMAC_SECRET");
		const survey = await getSurveyById(env.DB, surveyId);
		if (!survey) {
			return errorResponse(404, "survey_not_found", "Pesquisa não encontrada.");
		}
		if (!isSurveyOpenNow(survey, Date.now())) {
			return errorResponse(
				410,
				"survey_closed",
				"Esta pesquisa não está mais aceitando respostas.",
			);
		}
		const validated = await readBoundedJson(request, MAX_PUBLIC_BODY_BYTES, (raw) =>
			validateVoteSubmission(raw, survey),
		);
		const outcome = await recordVote(
			env.DB,
			hmacSecret,
			survey,
			validated,
			new Date().toISOString(),
		);
		const results = survey.show_results_after_vote
			? await getSurveyResults(env.DB, survey)
			: undefined;

		if (outcome.status === "already_voted") {
			return jsonResponse(
				{
					error: "already_voted",
					message: "Este RA já registrou um voto nesta pesquisa.",
					survey_id: survey.id,
					results,
				},
				409,
			);
		}

		console.log(
			JSON.stringify({
				event: "survey_vote_recorded",
				survey_id: survey.id,
				platform: validated.metadata.platform ?? "unknown",
			}),
		);

		return jsonResponse(
			{
				status: "recorded",
				survey_id: survey.id,
				results,
			},
			201,
		);
	}

	const resultsMatch = /^\/v1\/surveys\/([a-z0-9][a-z0-9_-]{1,63})\/results$/.exec(pathname);
	if (method === "GET" && resultsMatch) {
		const surveyId = resultsMatch[1];
		const survey = await getSurveyById(env.DB, surveyId);
		if (!survey || survey.status === "draft") {
			return errorResponse(404, "survey_not_found", "Pesquisa não encontrada.");
		}
		if (!survey.show_results_after_vote) {
			return errorResponse(
				403,
				"results_private",
				"Os resultados desta pesquisa não estão disponíveis publicamente.",
			);
		}
		const results = await getSurveyResults(env.DB, survey);
		return jsonResponse({ results });
	}

	// Admin routes — protected by constant-time Bearer token check
	if (pathname.startsWith("/v1/admin/")) {
		const adminToken = requireSecret(env.ADMIN_API_TOKEN, "ADMIN_API_TOKEN");
		const authorized = await verifyBearerToken(request.headers.get("Authorization"), adminToken);
		if (!authorized) {
			return errorResponse(401, "unauthorized", "Token administrativo ausente ou inválido.");
		}

		if (method === "GET" && pathname === "/v1/admin/surveys") {
			const surveys = await listAdminSurveys(env.DB);
			return jsonResponse({ surveys });
		}

		if (method === "POST" && pathname === "/v1/admin/surveys") {
			const validated = await readBoundedJson(request, MAX_ADMIN_BODY_BYTES, validateCreateSurvey);
			const existing = await getSurveyById(env.DB, validated.id);
			if (existing) {
				return errorResponse(
					409,
					"survey_already_exists",
					`Já existe uma pesquisa com o ID '${validated.id}'.`,
				);
			}
			const created = await createSurvey(env.DB, validated, new Date().toISOString());
			console.log(
				JSON.stringify({
					event: "admin_survey_created",
					survey_id: validated.id,
					status: validated.status,
				}),
			);
			return jsonResponse({ survey: created }, 201);
		}

		const adminSurveyMatch = /^\/v1\/admin\/surveys\/([a-z0-9][a-z0-9_-]{1,63})$/.exec(pathname);
		if (method === "PATCH" && adminSurveyMatch) {
			const surveyId = adminSurveyMatch[1];
			const patch = await readBoundedJson(request, MAX_ADMIN_BODY_BYTES, validateUpdateSurvey);
			const updated = await updateSurvey(env.DB, surveyId, patch, new Date().toISOString());
			if (!updated) {
				return errorResponse(404, "survey_not_found", "Pesquisa não encontrada.");
			}
			console.log(
				JSON.stringify({
					event: "admin_survey_updated",
					survey_id: surveyId,
					status: updated.status,
				}),
			);
			return jsonResponse({ survey: updated });
		}

		const exportMatch = /^\/v1\/admin\/surveys\/([a-z0-9][a-z0-9_-]{1,63})\/export$/.exec(pathname);
		if (method === "GET" && exportMatch) {
			const surveyId = exportMatch[1];
			const survey = await getSurveyById(env.DB, surveyId);
			if (!survey) {
				return errorResponse(404, "survey_not_found", "Pesquisa não encontrada.");
			}
			const data = await exportSurveyData(env.DB, survey);
			const format = (url.searchParams.get("format") ?? "json").toLowerCase();
			if (format === "csv") {
				const csv = formatExportCsv(data.survey, data.responses);
				return new Response(csv, {
					status: 200,
					headers: {
						"Content-Type": "text/csv; charset=utf-8",
						"Content-Disposition": `attachment; filename="${survey.id}-results.csv"`,
						...BASE_SECURITY_HEADERS,
					},
				});
			}
			return jsonResponse(data);
		}
	}

	return errorResponse(404, "not_found", "Rota não encontrada.");
}

export default {
	async fetch(request: Request): Promise<Response> {
		try {
			return await handleRequest(request);
		} catch (error) {
			if (error instanceof ValidationError) {
				return errorResponse(error.status, error.code, error.message);
			}
			const message = error instanceof Error ? error.message : String(error);
			console.error(
				JSON.stringify({
					event: "unhandled_worker_error",
					method: request.method,
					path: new URL(request.url).pathname,
					error: message,
				}),
			);
			return errorResponse(500, "internal_error", "Erro interno ao processar a requisição.");
		}
	},
} satisfies ExportedHandler;

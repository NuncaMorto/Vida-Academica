import type {
	CreateSurveyInput,
	JsonObject,
	JsonValue,
	SurveyDto,
	SurveyOption,
	SurveyQuestionKind,
	SurveyRatingConfig,
	SurveyStatus,
	UpdateSurveyInput,
	VoteMetadataInput,
} from "./types.ts";

const SHA256_HEX_REGEX = /^[0-9a-f]{64}$/;
const SLUG_ID_REGEX = /^[a-z0-9][a-z0-9_-]{1,63}$/;

export class ValidationError extends Error {
	readonly code: string;
	readonly status: number;

	constructor(message: string, code = "invalid_request", status = 400) {
		super(message);
		this.name = "ValidationError";
		this.code = code;
		this.status = status;
	}
}

export interface NormalizedAnswerRecord {
	question_id: string;
	option_id: string | null;
	rating_value: number | null;
	text_value: string | null;
}

export interface ValidatedVotePayload {
	ra_hash: string;
	answers: Array<NormalizedAnswerRecord>;
	metadata: {
		campus: string | null;
		course_name: string | null;
		platform: "android" | "ios" | null;
		app_version: string | null;
	};
}

export interface ValidatedFeedRequest {
	ra_hash: string | null;
	campus: string | null;
	include_closed: boolean;
}

export interface ValidatedCreateSurvey {
	id: string;
	title: string;
	description: string;
	status: SurveyStatus;
	target_campus: string | null;
	show_results_after_vote: boolean;
	starts_at: string | null;
	ends_at: string | null;
	questions: Array<{
		id: string;
		position: number;
		kind: SurveyQuestionKind;
		prompt: string;
		required: boolean;
		options_json: string;
		max_length: number;
	}>;
}

export function isJsonObject(value: JsonValue | undefined): value is JsonObject {
	return typeof value === "object" && value !== null && !Array.isArray(value);
}

function parseSurveyStatus(raw: string): SurveyStatus | null {
	switch (raw) {
		case "draft":
		case "active":
		case "closed":
			return raw;
		default:
			return null;
	}
}

function parseSurveyQuestionKind(raw: string): SurveyQuestionKind | null {
	switch (raw) {
		case "single_choice":
		case "multiple_choice":
		case "rating":
		case "open_text":
			return raw;
		default:
			return null;
	}
}

function stripControlChars(input: string): string {
	let out = "";
	for (let i = 0; i < input.length; i += 1) {
		const code = input.charCodeAt(i);
		const isDisallowedControl =
			(code >= 0x00 && code <= 0x08) ||
			code === 0x0b ||
			code === 0x0c ||
			(code >= 0x0e && code <= 0x1f) ||
			code === 0x7f;
		out += isDisallowedControl ? " " : input[i];
	}
	return out;
}

function sanitizeShortText(value: JsonValue | undefined, maxLen: number): string | null {
	if (typeof value !== "string") {
		return null;
	}
	const cleaned = stripControlChars(value).trim();
	if (!cleaned) {
		return null;
	}
	return cleaned.slice(0, maxLen);
}

function parseOptionalIsoDate(value: JsonValue | undefined, fieldName: string): string | null {
	if (value === undefined || value === null || value === "") {
		return null;
	}
	if (typeof value !== "string") {
		throw new ValidationError(`Campo '${fieldName}' deve ser uma data ISO-8601.`);
	}
	const parsed = Date.parse(value);
	if (Number.isNaN(parsed)) {
		throw new ValidationError(`Campo '${fieldName}' contém data ISO-8601 inválida.`);
	}
	return new Date(parsed).toISOString();
}

export function validateRaHash(raw: JsonValue | undefined): string {
	if (typeof raw !== "string") {
		throw new ValidationError("Campo 'ra_hash' é obrigatório.", "invalid_ra_hash");
	}
	const normalized = raw.trim().toLowerCase();
	if (!SHA256_HEX_REGEX.test(normalized)) {
		throw new ValidationError(
			"Campo 'ra_hash' deve ser um hash SHA-256 hexadecimal válido (64 caracteres).",
			"invalid_ra_hash",
		);
	}
	return normalized;
}

export function validateOptionalRaHash(raw: JsonValue | undefined): string | null {
	if (raw === undefined || raw === null || raw === "") {
		return null;
	}
	return validateRaHash(raw);
}

export function validateFeedRequest(raw: JsonValue | undefined): ValidatedFeedRequest {
	if (raw === undefined || raw === null) {
		return { ra_hash: null, campus: null, include_closed: true };
	}
	if (!isJsonObject(raw)) {
		throw new ValidationError("Corpo da requisição deve ser um objeto JSON.");
	}
	return {
		ra_hash: validateOptionalRaHash(raw.ra_hash),
		campus: sanitizeShortText(raw.campus, 80),
		include_closed: raw.include_closed !== false,
	};
}

export function validateVoteMetadata(raw: JsonValue | undefined): VoteMetadataInput {
	if (raw === undefined || raw === null) {
		return { campus: null, course_name: null, platform: null, app_version: null };
	}
	if (!isJsonObject(raw)) {
		throw new ValidationError("Campo 'metadata' deve ser um objeto JSON.");
	}
	const rawPlatform = typeof raw.platform === "string" ? raw.platform.trim().toLowerCase() : null;
	const platform = rawPlatform === "android" || rawPlatform === "ios" ? rawPlatform : null;
	return {
		campus: sanitizeShortText(raw.campus, 80),
		course_name: sanitizeShortText(raw.course_name, 120),
		platform,
		app_version: sanitizeShortText(raw.app_version, 32),
	};
}

export function validateVoteSubmission(
	raw: JsonValue | undefined,
	survey: SurveyDto,
): ValidatedVotePayload {
	if (!isJsonObject(raw)) {
		throw new ValidationError("Corpo da requisição deve ser um objeto JSON.");
	}
	const raHash = validateRaHash(raw.ra_hash);

	if (!Array.isArray(raw.answers)) {
		throw new ValidationError("Campo 'answers' deve ser uma lista.");
	}

	const answersByQuestion = new Map<string, JsonObject>();
	for (const item of raw.answers) {
		if (!isJsonObject(item) || typeof item.question_id !== "string") {
			throw new ValidationError("Cada item em 'answers' deve informar 'question_id'.");
		}
		if (answersByQuestion.has(item.question_id)) {
			throw new ValidationError(`Resposta duplicada para a pergunta '${item.question_id}'.`);
		}
		answersByQuestion.set(item.question_id, item);
	}

	const validQuestionIds = new Set(survey.questions.map((q) => q.id));
	for (const providedId of answersByQuestion.keys()) {
		if (!validQuestionIds.has(providedId)) {
			throw new ValidationError(`Pergunta desconhecida '${providedId}'.`);
		}
	}

	const normalizedAnswers: Array<NormalizedAnswerRecord> = [];

	for (const question of survey.questions) {
		const rawAnswer = answersByQuestion.get(question.id);

		switch (question.kind) {
			case "single_choice": {
				const optionId = typeof rawAnswer?.option_id === "string" ? rawAnswer.option_id.trim() : "";
				if (!optionId) {
					if (question.required) {
						throw new ValidationError(`Pergunta obrigatória não respondida: '${question.id}'.`);
					}
					break;
				}
				const allowed = new Set((question.options ?? []).map((o) => o.id));
				if (!allowed.has(optionId)) {
					throw new ValidationError(
						`Opção inválida '${optionId}' para a pergunta '${question.id}'.`,
					);
				}
				normalizedAnswers.push({
					question_id: question.id,
					option_id: optionId,
					rating_value: null,
					text_value: null,
				});
				break;
			}

			case "multiple_choice": {
				const rawIds = Array.isArray(rawAnswer?.option_ids) ? rawAnswer.option_ids : [];
				const uniqueIds = new Set<string>();
				const allowed = new Set((question.options ?? []).map((o) => o.id));
				for (const item of rawIds) {
					if (typeof item !== "string") {
						throw new ValidationError(`Opções da pergunta '${question.id}' devem ser strings.`);
					}
					const id = item.trim();
					if (!allowed.has(id)) {
						throw new ValidationError(`Opção inválida '${id}' para a pergunta '${question.id}'.`);
					}
					uniqueIds.add(id);
				}
				if (uniqueIds.size === 0) {
					if (question.required) {
						throw new ValidationError(`Pergunta obrigatória não respondida: '${question.id}'.`);
					}
					break;
				}
				for (const id of uniqueIds) {
					normalizedAnswers.push({
						question_id: question.id,
						option_id: id,
						rating_value: null,
						text_value: null,
					});
				}
				break;
			}

			case "rating": {
				const val = rawAnswer?.rating_value;
				if (val === undefined || val === null) {
					if (question.required) {
						throw new ValidationError(`Pergunta obrigatória não respondida: '${question.id}'.`);
					}
					break;
				}
				if (typeof val !== "number" || !Number.isInteger(val)) {
					throw new ValidationError(
						`Nota da pergunta '${question.id}' deve ser um número inteiro.`,
					);
				}
				const min = question.rating?.min ?? 1;
				const max = question.rating?.max ?? 5;
				if (val < min || val > max) {
					throw new ValidationError(
						`Nota da pergunta '${question.id}' deve estar entre ${min} e ${max}.`,
					);
				}
				normalizedAnswers.push({
					question_id: question.id,
					option_id: null,
					rating_value: val,
					text_value: null,
				});
				break;
			}

			case "open_text": {
				const maxLen = question.max_length ?? 500;
				const rawText = rawAnswer?.text_value;
				const cleaned = sanitizeShortText(rawText, maxLen);
				if (!cleaned) {
					if (question.required) {
						throw new ValidationError(`Pergunta obrigatória não respondida: '${question.id}'.`);
					}
					break;
				}
				normalizedAnswers.push({
					question_id: question.id,
					option_id: null,
					rating_value: null,
					text_value: cleaned,
				});
				break;
			}
		}
	}

	const metadata = validateVoteMetadata(raw.metadata);
	return {
		ra_hash: raHash,
		answers: normalizedAnswers,
		metadata: {
			campus: metadata.campus ?? null,
			course_name: metadata.course_name ?? null,
			platform: metadata.platform ?? null,
			app_version: metadata.app_version ?? null,
		},
	};
}

export function validateCreateSurvey(raw: JsonValue | undefined): ValidatedCreateSurvey {
	if (!isJsonObject(raw)) {
		throw new ValidationError("Corpo da requisição deve ser um objeto JSON.");
	}
	const id = typeof raw.id === "string" ? raw.id.trim().toLowerCase() : "";
	if (!SLUG_ID_REGEX.test(id)) {
		throw new ValidationError(
			"Campo 'id' deve ter 2–64 caracteres minúsculos (a-z, 0-9, '-' ou '_').",
		);
	}
	const title = sanitizeShortText(raw.title, 160);
	if (!title) {
		throw new ValidationError("Campo 'title' é obrigatório.");
	}
	const description = sanitizeShortText(raw.description, 1000) ?? "";
	const rawStatus = typeof raw.status === "string" ? raw.status.trim().toLowerCase() : "draft";
	const status = parseSurveyStatus(rawStatus);
	if (!status) {
		throw new ValidationError("Campo 'status' deve ser 'draft', 'active' ou 'closed'.");
	}
	const targetCampus = sanitizeShortText(raw.target_campus, 80);
	const showResultsAfterVote = raw.show_results_after_vote !== false;
	const startsAt = parseOptionalIsoDate(raw.starts_at, "starts_at");
	const endsAt = parseOptionalIsoDate(raw.ends_at, "ends_at");
	if (startsAt && endsAt && Date.parse(endsAt) <= Date.parse(startsAt)) {
		throw new ValidationError("Campo 'ends_at' deve ser posterior a 'starts_at'.");
	}

	if (!Array.isArray(raw.questions) || raw.questions.length === 0) {
		throw new ValidationError("Campo 'questions' deve conter ao menos 1 pergunta.");
	}
	if (raw.questions.length > 30) {
		throw new ValidationError("Máximo de 30 perguntas por pesquisa.");
	}

	const seenQuestionIds = new Set<string>();
	const questions = raw.questions.map((item, index) => {
		if (!isJsonObject(item)) {
			throw new ValidationError(`Pergunta #${index + 1} deve ser um objeto JSON.`);
		}
		const qId = typeof item.id === "string" ? item.id.trim().toLowerCase() : "";
		if (!SLUG_ID_REGEX.test(qId)) {
			throw new ValidationError(
				`ID inválido na pergunta #${index + 1}: use 2–64 caracteres (a-z, 0-9, '-' ou '_').`,
			);
		}
		if (seenQuestionIds.has(qId)) {
			throw new ValidationError(`ID de pergunta duplicado: '${qId}'.`);
		}
		seenQuestionIds.add(qId);

		const rawKind = typeof item.kind === "string" ? item.kind.trim().toLowerCase() : "";
		const kind = parseSurveyQuestionKind(rawKind);
		if (!kind) {
			throw new ValidationError(
				`Tipo inválido '${rawKind}' na pergunta '${qId}'. Use single_choice, multiple_choice, rating ou open_text.`,
			);
		}
		const prompt = sanitizeShortText(item.prompt, 300);
		if (!prompt) {
			throw new ValidationError(`Texto 'prompt' é obrigatório na pergunta '${qId}'.`);
		}
		const required = item.required !== false;

		let optionsJson = "[]";
		let maxLength = 500;

		if (kind === "single_choice" || kind === "multiple_choice") {
			if (!Array.isArray(item.options) || item.options.length < 2 || item.options.length > 20) {
				throw new ValidationError(`Pergunta '${qId}' (${kind}) deve ter entre 2 e 20 opções.`);
			}
			const seenOptIds = new Set<string>();
			const normalizedOptions: Array<SurveyOption> = item.options.map((opt, optIdx) => {
				if (!isJsonObject(opt)) {
					throw new ValidationError(`Opção #${optIdx + 1} da pergunta '${qId}' inválida.`);
				}
				const optId = typeof opt.id === "string" ? opt.id.trim().toLowerCase() : "";
				if (!SLUG_ID_REGEX.test(optId)) {
					throw new ValidationError(`ID inválido na opção #${optIdx + 1} da pergunta '${qId}'.`);
				}
				if (seenOptIds.has(optId)) {
					throw new ValidationError(`ID de opção duplicado '${optId}' em '${qId}'.`);
				}
				seenOptIds.add(optId);
				const label = sanitizeShortText(opt.label, 140);
				if (!label) {
					throw new ValidationError(`Rótulo vazio na opção '${optId}' de '${qId}'.`);
				}
				return { id: optId, label };
			});
			optionsJson = JSON.stringify(normalizedOptions);
		} else if (kind === "rating") {
			const ratingObj: JsonObject | null = isJsonObject(item.rating) ? item.rating : null;
			const rawMin = ratingObj?.min;
			const rawMax = ratingObj?.max;
			const min = typeof rawMin === "number" && Number.isInteger(rawMin) ? rawMin : 1;
			const max = typeof rawMax === "number" && Number.isInteger(rawMax) ? rawMax : 5;
			if (min < 0 || max > 10 || min >= max) {
				throw new ValidationError(
					`Faixa de avaliação inválida na pergunta '${qId}' (min=${min}, max=${max}).`,
				);
			}
			const config: SurveyRatingConfig = {
				min,
				max,
				min_label: sanitizeShortText(ratingObj?.min_label, 40) ?? undefined,
				max_label: sanitizeShortText(ratingObj?.max_label, 40) ?? undefined,
			};
			optionsJson = JSON.stringify(config);
		} else if (kind === "open_text") {
			if (item.max_length !== undefined) {
				if (
					typeof item.max_length !== "number" ||
					!Number.isInteger(item.max_length) ||
					item.max_length < 20 ||
					item.max_length > 2000
				) {
					throw new ValidationError(
						`Campo 'max_length' inválido na pergunta '${qId}' (use 20..2000).`,
					);
				}
				maxLength = item.max_length;
			}
		}

		return {
			id: qId,
			position: index,
			kind,
			prompt,
			required,
			options_json: optionsJson,
			max_length: maxLength,
		};
	});

	return {
		id,
		title,
		description,
		status,
		target_campus: targetCampus,
		show_results_after_vote: showResultsAfterVote,
		starts_at: startsAt,
		ends_at: endsAt,
		questions,
	};
}

export function validateUpdateSurvey(raw: JsonValue | undefined): UpdateSurveyInput {
	if (!isJsonObject(raw)) {
		throw new ValidationError("Corpo da requisição deve ser um objeto JSON.");
	}
	const out: UpdateSurveyInput = {};
	if ("title" in raw) {
		const title = sanitizeShortText(raw.title, 160);
		if (!title) {
			throw new ValidationError("Campo 'title' não pode ser vazio.");
		}
		out.title = title;
	}
	if ("description" in raw) {
		out.description = sanitizeShortText(raw.description, 1000) ?? "";
	}
	if ("status" in raw) {
		const rawStatus = typeof raw.status === "string" ? raw.status.trim().toLowerCase() : "";
		const parsedStatus = parseSurveyStatus(rawStatus);
		if (!parsedStatus) {
			throw new ValidationError("Campo 'status' deve ser 'draft', 'active' ou 'closed'.");
		}
		out.status = parsedStatus;
	}
	if ("target_campus" in raw) {
		out.target_campus = sanitizeShortText(raw.target_campus, 80);
	}
	if ("show_results_after_vote" in raw) {
		if (typeof raw.show_results_after_vote !== "boolean") {
			throw new ValidationError("Campo 'show_results_after_vote' deve ser booleano.");
		}
		out.show_results_after_vote = raw.show_results_after_vote;
	}
	if ("starts_at" in raw) {
		out.starts_at = parseOptionalIsoDate(raw.starts_at, "starts_at");
	}
	if ("ends_at" in raw) {
		out.ends_at = parseOptionalIsoDate(raw.ends_at, "ends_at");
	}
	if (Object.keys(out).length === 0) {
		throw new ValidationError("Informe ao menos um campo para atualizar.");
	}
	return out;
}

export type { CreateSurveyInput };

import { deriveVoterHash } from "./crypto.ts";
import type {
	AdminSurveyListItem,
	ChoiceOptionResult,
	ExportResponseRow,
	FeedSurveyItem,
	QuestionResultSummary,
	SurveyDto,
	SurveyOption,
	SurveyQuestionDto,
	SurveyQuestionKind,
	SurveyRatingConfig,
	SurveyResultsSummary,
	SurveyStatus,
	UpdateSurveyInput,
} from "./types.ts";
import type { ValidatedVotePayload } from "./validation.ts";

interface SurveyRow {
	id: string;
	title: string;
	description: string;
	status: SurveyStatus;
	target_campus: string | null;
	show_results_after_vote: number;
	starts_at: string | null;
	ends_at: string | null;
	created_at: string;
	updated_at: string;
}

interface QuestionRow {
	id: string;
	survey_id: string;
	position: number;
	kind: SurveyQuestionKind;
	prompt: string;
	required: number;
	options_json: string;
	max_length: number;
}

interface VoteRow {
	vote_id: string;
	campus: string | null;
	course_name: string | null;
	platform: string | null;
	app_version: string | null;
	submitted_at: string;
}

interface AnswerRow {
	vote_id: string;
	question_id: string;
	option_id: string | null;
	rating_value: number | null;
	text_value: string | null;
}

function isUnknownArray(value: unknown): value is Array<unknown> {
	return Array.isArray(value);
}

function parseStoredOptions(rawJson: string): Array<SurveyOption> {
	const parsed: unknown = JSON.parse(rawJson);
	if (!isUnknownArray(parsed)) {
		return [];
	}
	const options: Array<SurveyOption> = [];
	for (const entry of parsed) {
		if (
			typeof entry === "object" &&
			entry !== null &&
			"id" in entry &&
			"label" in entry &&
			typeof entry.id === "string" &&
			typeof entry.label === "string"
		) {
			options.push({ id: entry.id, label: entry.label });
		}
	}
	return options;
}

function parseStoredRatingConfig(rawJson: string): SurveyRatingConfig {
	const parsed: unknown = JSON.parse(rawJson);
	if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) {
		return { min: 1, max: 5 };
	}
	const min = "min" in parsed && typeof parsed.min === "number" ? parsed.min : 1;
	const max = "max" in parsed && typeof parsed.max === "number" ? parsed.max : 5;
	const minLabel =
		"min_label" in parsed && typeof parsed.min_label === "string" ? parsed.min_label : undefined;
	const maxLabel =
		"max_label" in parsed && typeof parsed.max_label === "string" ? parsed.max_label : undefined;
	return { min, max, min_label: minLabel, max_label: maxLabel };
}

function mapQuestionRow(row: QuestionRow): SurveyQuestionDto {
	const base: SurveyQuestionDto = {
		id: row.id,
		position: row.position,
		kind: row.kind,
		prompt: row.prompt,
		required: row.required === 1,
	};
	if (row.kind === "single_choice" || row.kind === "multiple_choice") {
		base.options = parseStoredOptions(row.options_json);
	} else if (row.kind === "rating") {
		base.rating = parseStoredRatingConfig(row.options_json);
	} else if (row.kind === "open_text") {
		base.max_length = row.max_length;
	}
	return base;
}

function mapSurveyRow(row: SurveyRow, questions: Array<SurveyQuestionDto>): SurveyDto {
	return {
		id: row.id,
		title: row.title,
		description: row.description,
		status: row.status,
		target_campus: row.target_campus,
		show_results_after_vote: row.show_results_after_vote === 1,
		starts_at: row.starts_at,
		ends_at: row.ends_at,
		created_at: row.created_at,
		updated_at: row.updated_at,
		questions,
	};
}

function normalizeCampusKey(campus: string): string {
	return campus
		.normalize("NFD")
		.replaceAll(/\p{Diacritic}/gu, "")
		.trim()
		.toLowerCase();
}

export function isSurveyOpenNow(survey: SurveyDto, nowMs: number): boolean {
	if (survey.status !== "active") {
		return false;
	}
	if (survey.starts_at && nowMs < Date.parse(survey.starts_at)) {
		return false;
	}
	if (survey.ends_at && nowMs > Date.parse(survey.ends_at)) {
		return false;
	}
	return true;
}

export async function getSurveyById(db: D1Database, surveyId: string): Promise<SurveyDto | null> {
	const surveyRow = await db
		.prepare(
			`SELECT id, title, description, status, target_campus, show_results_after_vote,
			        starts_at, ends_at, created_at, updated_at
			 FROM surveys
			 WHERE id = ?`,
		)
		.bind(surveyId)
		.first<SurveyRow>();

	if (!surveyRow) {
		return null;
	}

	const { results: questionRows } = await db
		.prepare(
			`SELECT id, survey_id, position, kind, prompt, required, options_json, max_length
			 FROM survey_questions
			 WHERE survey_id = ?
			 ORDER BY position ASC`,
		)
		.bind(surveyId)
		.all<QuestionRow>();

	return mapSurveyRow(surveyRow, questionRows.map(mapQuestionRow));
}

export async function getSurveyResults(
	db: D1Database,
	survey: SurveyDto,
): Promise<SurveyResultsSummary> {
	const totalRow = await db
		.prepare("SELECT COUNT(*) AS total FROM survey_votes WHERE survey_id = ?")
		.bind(survey.id)
		.first<{ total: number }>();
	const totalVotes = Number(totalRow?.total ?? 0);

	const { results: optionCounts } = await db
		.prepare(
			`SELECT question_id, option_id, COUNT(*) AS cnt
			 FROM survey_answers
			 WHERE survey_id = ? AND option_id IS NOT NULL
			 GROUP BY question_id, option_id`,
		)
		.bind(survey.id)
		.all<{ question_id: string; option_id: string; cnt: number }>();

	const { results: ratingCounts } = await db
		.prepare(
			`SELECT question_id, rating_value, COUNT(*) AS cnt
			 FROM survey_answers
			 WHERE survey_id = ? AND rating_value IS NOT NULL
			 GROUP BY question_id, rating_value`,
		)
		.bind(survey.id)
		.all<{ question_id: string; rating_value: number; cnt: number }>();

	const { results: textCounts } = await db
		.prepare(
			`SELECT question_id, COUNT(*) AS cnt
			 FROM survey_answers
			 WHERE survey_id = ? AND text_value IS NOT NULL AND TRIM(text_value) <> ''
			 GROUP BY question_id`,
		)
		.bind(survey.id)
		.all<{ question_id: string; cnt: number }>();

	const optionMap = new Map<string, Map<string, number>>();
	for (const row of optionCounts) {
		let qMap = optionMap.get(row.question_id);
		if (!qMap) {
			qMap = new Map<string, number>();
			optionMap.set(row.question_id, qMap);
		}
		qMap.set(row.option_id, Number(row.cnt));
	}

	const ratingMap = new Map<string, Map<number, number>>();
	for (const row of ratingCounts) {
		let qMap = ratingMap.get(row.question_id);
		if (!qMap) {
			qMap = new Map<number, number>();
			ratingMap.set(row.question_id, qMap);
		}
		qMap.set(Number(row.rating_value), Number(row.cnt));
	}

	const textMap = new Map<string, number>();
	for (const row of textCounts) {
		textMap.set(row.question_id, Number(row.cnt));
	}

	const questions: Array<QuestionResultSummary> = survey.questions.map((q) => {
		if (q.kind === "single_choice" || q.kind === "multiple_choice") {
			const counts = optionMap.get(q.id) ?? new Map<string, number>();
			const sumSelections = Array.from(counts.values()).reduce((acc, c) => acc + c, 0);
			const denominator = q.kind === "single_choice" ? sumSelections : totalVotes;
			const options: Array<ChoiceOptionResult> = (q.options ?? []).map((opt) => {
				const count = counts.get(opt.id) ?? 0;
				const percentage = denominator > 0 ? Math.round((count / denominator) * 1000) / 10 : 0;
				return { id: opt.id, label: opt.label, count, percentage };
			});
			return {
				question_id: q.id,
				kind: q.kind,
				prompt: q.prompt,
				count: q.kind === "single_choice" ? sumSelections : totalVotes,
				options,
			};
		}

		if (q.kind === "rating") {
			const counts = ratingMap.get(q.id) ?? new Map<number, number>();
			const min = q.rating?.min ?? 1;
			const max = q.rating?.max ?? 5;
			const distribution: Record<string, number> = {};
			let totalScore = 0;
			let totalRatings = 0;
			for (let score = min; score <= max; score += 1) {
				const c = counts.get(score) ?? 0;
				distribution[String(score)] = c;
				totalScore += score * c;
				totalRatings += c;
			}
			const average = totalRatings > 0 ? Math.round((totalScore / totalRatings) * 100) / 100 : null;
			return {
				question_id: q.id,
				kind: q.kind,
				prompt: q.prompt,
				count: totalRatings,
				average,
				distribution,
			};
		}

		// open_text: public results expose only response count, never raw text.
		return {
			question_id: q.id,
			kind: q.kind,
			prompt: q.prompt,
			count: textMap.get(q.id) ?? 0,
		};
	});

	return {
		survey_id: survey.id,
		total_votes: totalVotes,
		questions,
	};
}

export async function getSurveyFeed(
	db: D1Database,
	hmacSecret: string,
	options: {
		raHash: string | null;
		campus: string | null;
		includeClosed: boolean;
		nowMs: number;
	},
): Promise<Array<FeedSurveyItem>> {
	const statusFilter = options.includeClosed ? "('active', 'closed')" : "('active')";
	const { results: surveyRows } = await db
		.prepare(
			`SELECT id, title, description, status, target_campus, show_results_after_vote,
			        starts_at, ends_at, created_at, updated_at
			 FROM surveys
			 WHERE status IN ${statusFilter}
			 ORDER BY CASE status WHEN 'active' THEN 0 ELSE 1 END, created_at DESC
			 LIMIT 30`,
		)
		.all<SurveyRow>();

	if (surveyRows.length === 0) {
		return [];
	}

	const normalizedUserCampus = options.campus ? normalizeCampusKey(options.campus) : null;
	const visibleRows = surveyRows.filter((row) => {
		if (row.status === "active") {
			if (row.starts_at && options.nowMs < Date.parse(row.starts_at)) {
				return false;
			}
			if (row.ends_at && options.nowMs > Date.parse(row.ends_at)) {
				return false;
			}
		} else if (row.status === "closed" && row.show_results_after_vote !== 1) {
			return false;
		}
		if (row.target_campus && normalizedUserCampus) {
			return normalizeCampusKey(row.target_campus) === normalizedUserCampus;
		}
		return true;
	});

	if (visibleRows.length === 0) {
		return [];
	}

	const items: Array<FeedSurveyItem> = [];
	for (const row of visibleRows) {
		const { results: questionRows } = await db
			.prepare(
				`SELECT id, survey_id, position, kind, prompt, required, options_json, max_length
				 FROM survey_questions
				 WHERE survey_id = ?
				 ORDER BY position ASC`,
			)
			.bind(row.id)
			.all<QuestionRow>();

		const survey = mapSurveyRow(row, questionRows.map(mapQuestionRow));
		let hasVoted = false;
		if (options.raHash) {
			const voterHash = await deriveVoterHash(hmacSecret, survey.id, options.raHash);
			const existing = await db
				.prepare("SELECT 1 AS found FROM survey_votes WHERE survey_id = ? AND voter_hash = ?")
				.bind(survey.id, voterHash)
				.first<{ found: number }>();
			hasVoted = existing !== null;
		}

		const countRow = await db
			.prepare("SELECT COUNT(*) AS total FROM survey_votes WHERE survey_id = ?")
			.bind(survey.id)
			.first<{ total: number }>();
		const totalVotes = Number(countRow?.total ?? 0);

		const shouldAttachResults =
			survey.show_results_after_vote && (hasVoted || survey.status === "closed");
		const results = shouldAttachResults ? await getSurveyResults(db, survey) : undefined;

		items.push({
			...survey,
			has_voted: hasVoted,
			total_votes: totalVotes,
			results,
		});
	}

	return items;
}

export async function recordVote(
	db: D1Database,
	hmacSecret: string,
	survey: SurveyDto,
	payload: ValidatedVotePayload,
	submittedAtIso: string,
): Promise<{ status: "recorded" | "already_voted"; voteId?: string }> {
	const voterHash = await deriveVoterHash(hmacSecret, survey.id, payload.ra_hash);
	const voteId = crypto.randomUUID();

	const statements: Array<D1PreparedStatement> = [
		db
			.prepare(
				`INSERT INTO survey_votes
				 (vote_id, survey_id, voter_hash, campus, course_name, platform, app_version, submitted_at)
				 VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
			)
			.bind(
				voteId,
				survey.id,
				voterHash,
				payload.metadata.campus,
				payload.metadata.course_name,
				payload.metadata.platform,
				payload.metadata.app_version,
				submittedAtIso,
			),
	];

	for (const answer of payload.answers) {
		statements.push(
			db
				.prepare(
					`INSERT INTO survey_answers
					 (vote_id, survey_id, question_id, option_id, rating_value, text_value)
					 VALUES (?, ?, ?, ?, ?, ?)`,
				)
				.bind(
					voteId,
					survey.id,
					answer.question_id,
					answer.option_id,
					answer.rating_value,
					answer.text_value,
				),
		);
	}

	try {
		await db.batch(statements);
		return { status: "recorded", voteId };
	} catch (error) {
		const message = error instanceof Error ? error.message : String(error);
		if (message.includes("UNIQUE constraint failed") || message.includes("SQLITE_CONSTRAINT")) {
			return { status: "already_voted" };
		}
		throw error;
	}
}

export async function listAdminSurveys(db: D1Database): Promise<Array<AdminSurveyListItem>> {
	const { results } = await db
		.prepare(
			`SELECT s.id, s.title, s.description, s.status, s.target_campus,
			        s.show_results_after_vote, s.starts_at, s.ends_at, s.created_at, s.updated_at,
			        COUNT(v.vote_id) AS total_votes
			 FROM surveys s
			 LEFT JOIN survey_votes v ON v.survey_id = s.id
			 GROUP BY s.id
			 ORDER BY s.created_at DESC`,
		)
		.all<SurveyRow & { total_votes: number }>();

	return results.map((r) => ({
		id: r.id,
		title: r.title,
		description: r.description,
		status: r.status,
		target_campus: r.target_campus,
		show_results_after_vote: r.show_results_after_vote === 1,
		starts_at: r.starts_at,
		ends_at: r.ends_at,
		created_at: r.created_at,
		updated_at: r.updated_at,
		total_votes: Number(r.total_votes ?? 0),
	}));
}

export async function createSurvey(
	db: D1Database,
	input: {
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
	},
	nowIso: string,
): Promise<SurveyDto | null> {
	const statements: Array<D1PreparedStatement> = [
		db
			.prepare(
				`INSERT INTO surveys
				 (id, title, description, status, target_campus, show_results_after_vote,
				  starts_at, ends_at, created_at, updated_at)
				 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
			)
			.bind(
				input.id,
				input.title,
				input.description,
				input.status,
				input.target_campus,
				input.show_results_after_vote ? 1 : 0,
				input.starts_at,
				input.ends_at,
				nowIso,
				nowIso,
			),
	];

	for (const q of input.questions) {
		statements.push(
			db
				.prepare(
					`INSERT INTO survey_questions
					 (id, survey_id, position, kind, prompt, required, options_json, max_length)
					 VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
				)
				.bind(
					q.id,
					input.id,
					q.position,
					q.kind,
					q.prompt,
					q.required ? 1 : 0,
					q.options_json,
					q.max_length,
				),
		);
	}

	await db.batch(statements);
	return getSurveyById(db, input.id);
}

export async function updateSurvey(
	db: D1Database,
	surveyId: string,
	patch: UpdateSurveyInput,
	nowIso: string,
): Promise<SurveyDto | null> {
	const existing = await getSurveyById(db, surveyId);
	if (!existing) {
		return null;
	}

	const title = patch.title ?? existing.title;
	const description = patch.description ?? existing.description;
	const status = patch.status ?? existing.status;
	const targetCampus =
		"target_campus" in patch ? (patch.target_campus ?? null) : existing.target_campus;
	const showResults =
		patch.show_results_after_vote !== undefined
			? patch.show_results_after_vote
			: existing.show_results_after_vote;
	const startsAt = "starts_at" in patch ? (patch.starts_at ?? null) : existing.starts_at;
	const endsAt = "ends_at" in patch ? (patch.ends_at ?? null) : existing.ends_at;

	await db
		.prepare(
			`UPDATE surveys
			 SET title = ?, description = ?, status = ?, target_campus = ?,
			     show_results_after_vote = ?, starts_at = ?, ends_at = ?, updated_at = ?
			 WHERE id = ?`,
		)
		.bind(
			title,
			description,
			status,
			targetCampus,
			showResults ? 1 : 0,
			startsAt,
			endsAt,
			nowIso,
			surveyId,
		)
		.run();

	return getSurveyById(db, surveyId);
}

export async function exportSurveyData(
	db: D1Database,
	survey: SurveyDto,
): Promise<{
	survey: SurveyDto;
	results: SurveyResultsSummary;
	responses: Array<ExportResponseRow>;
}> {
	const results = await getSurveyResults(db, survey);

	const { results: votes } = await db
		.prepare(
			`SELECT vote_id, campus, course_name, platform, app_version, submitted_at
			 FROM survey_votes
			 WHERE survey_id = ?
			 ORDER BY submitted_at ASC`,
		)
		.bind(survey.id)
		.all<VoteRow>();

	const { results: answers } = await db
		.prepare(
			`SELECT vote_id, question_id, option_id, rating_value, text_value
			 FROM survey_answers
			 WHERE survey_id = ?
			 ORDER BY id ASC`,
		)
		.bind(survey.id)
		.all<AnswerRow>();

	const questionKindMap = new Map(survey.questions.map((q) => [q.id, q.kind]));
	const answersByVote = new Map<string, Record<string, string | Array<string> | number | null>>();

	for (const ans of answers) {
		let bucket = answersByVote.get(ans.vote_id);
		if (!bucket) {
			bucket = {};
			answersByVote.set(ans.vote_id, bucket);
		}
		const kind = questionKindMap.get(ans.question_id);
		if (kind === "multiple_choice") {
			const existing = bucket[ans.question_id];
			const current: Array<string> = Array.isArray(existing) ? existing : [];
			if (ans.option_id) {
				current.push(ans.option_id);
			}
			bucket[ans.question_id] = current;
		} else if (kind === "single_choice") {
			bucket[ans.question_id] = ans.option_id;
		} else if (kind === "rating") {
			bucket[ans.question_id] = ans.rating_value;
		} else {
			bucket[ans.question_id] = ans.text_value;
		}
	}

	const responses: Array<ExportResponseRow> = votes.map((v) => ({
		response_id: v.vote_id,
		submitted_at: v.submitted_at,
		campus: v.campus,
		course_name: v.course_name,
		platform: v.platform,
		app_version: v.app_version,
		answers: answersByVote.get(v.vote_id) ?? {},
	}));

	return { survey, results, responses };
}

function escapeCsvCell(value: unknown): string {
	if (value === null || value === undefined) {
		return "";
	}
	let str = Array.isArray(value) ? value.join("; ") : String(value);
	// Neutralize CSV formula injection (Excel/Sheets)
	if (/^[=+\-@\t\r]/.test(str)) {
		str = `'${str}`;
	}
	if (/[",\r\n]/.test(str)) {
		return `"${str.replaceAll('"', '""')}"`;
	}
	return str;
}

export function formatExportCsv(survey: SurveyDto, responses: Array<ExportResponseRow>): string {
	const header = [
		"response_id",
		"submitted_at",
		"campus",
		"course_name",
		"platform",
		"app_version",
		...survey.questions.map((q) => q.id),
	];
	const lines = [header.map(escapeCsvCell).join(",")];
	for (const row of responses) {
		const cells: Array<unknown> = [
			row.response_id,
			row.submitted_at,
			row.campus,
			row.course_name,
			row.platform,
			row.app_version,
			...survey.questions.map((q) => row.answers[q.id] ?? ""),
		];
		lines.push(cells.map(escapeCsvCell).join(","));
	}
	return `${lines.join("\n")}\n`;
}

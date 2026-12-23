export type JsonPrimitive = string | number | boolean | null;
export type JsonValue = JsonPrimitive | JsonObject | Array<JsonValue>;
export type JsonObject = { [key: string]: JsonValue | undefined };

export type SurveyStatus = "draft" | "active" | "closed";

export type SurveyQuestionKind = "single_choice" | "multiple_choice" | "rating" | "open_text";

export interface SurveyOption {
	id: string;
	label: string;
}

export interface SurveyRatingConfig {
	min: number;
	max: number;
	min_label?: string;
	max_label?: string;
}

export interface SurveyQuestionDto {
	id: string;
	position: number;
	kind: SurveyQuestionKind;
	prompt: string;
	required: boolean;
	options?: Array<SurveyOption>;
	rating?: SurveyRatingConfig;
	max_length?: number;
}

export interface SurveyDto {
	id: string;
	title: string;
	description: string;
	status: SurveyStatus;
	target_campus: string | null;
	show_results_after_vote: boolean;
	starts_at: string | null;
	ends_at: string | null;
	created_at: string;
	updated_at: string;
	questions: Array<SurveyQuestionDto>;
}

export interface ChoiceOptionResult {
	id: string;
	label: string;
	count: number;
	percentage: number;
}

export interface QuestionResultSummary {
	question_id: string;
	kind: SurveyQuestionKind;
	prompt: string;
	count: number;
	options?: Array<ChoiceOptionResult>;
	average?: number | null;
	distribution?: Record<string, number>;
}

export interface SurveyResultsSummary {
	survey_id: string;
	total_votes: number;
	questions: Array<QuestionResultSummary>;
}

export interface FeedSurveyItem extends SurveyDto {
	has_voted: boolean;
	total_votes: number;
	results?: SurveyResultsSummary;
}

export interface VoteAnswerInput {
	question_id: string;
	option_id?: string;
	option_ids?: Array<string>;
	rating_value?: number;
	text_value?: string;
}

export interface VoteMetadataInput {
	campus?: string | null;
	course_name?: string | null;
	platform?: "android" | "ios" | null;
	app_version?: string | null;
}

export interface VoteSubmissionInput {
	ra_hash: string;
	answers: Array<VoteAnswerInput>;
	metadata?: VoteMetadataInput;
}

export interface CreateSurveyQuestionInput {
	id: string;
	kind: SurveyQuestionKind;
	prompt: string;
	required?: boolean;
	options?: Array<SurveyOption>;
	rating?: SurveyRatingConfig;
	max_length?: number;
}

export interface CreateSurveyInput {
	id: string;
	title: string;
	description?: string;
	status?: SurveyStatus;
	target_campus?: string | null;
	show_results_after_vote?: boolean;
	starts_at?: string | null;
	ends_at?: string | null;
	questions: Array<CreateSurveyQuestionInput>;
}

export interface UpdateSurveyInput {
	title?: string;
	description?: string;
	status?: SurveyStatus;
	target_campus?: string | null;
	show_results_after_vote?: boolean;
	starts_at?: string | null;
	ends_at?: string | null;
}

export interface AdminSurveyListItem {
	id: string;
	title: string;
	description: string;
	status: SurveyStatus;
	target_campus: string | null;
	show_results_after_vote: boolean;
	starts_at: string | null;
	ends_at: string | null;
	created_at: string;
	updated_at: string;
	total_votes: number;
}

export interface ExportResponseRow {
	response_id: string;
	submitted_at: string;
	campus: string | null;
	course_name: string | null;
	platform: string | null;
	app_version: string | null;
	answers: Record<string, string | Array<string> | number | null>;
}

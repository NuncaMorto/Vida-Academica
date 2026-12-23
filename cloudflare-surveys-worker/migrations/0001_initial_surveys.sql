-- Vida Acadêmica UFOP — Pesquisas da Comunidade (Cloudflare D1)
-- Unicidade por RA garantida atomicamente via UNIQUE (survey_id, voter_hash),
-- onde voter_hash = HMAC-SHA256(RA_HMAC_SECRET, "survey:" || survey_id || ":" || ra_client_hash).
-- Nenhum RA legível ou nome de estudante é armazenado neste banco.

CREATE TABLE IF NOT EXISTS surveys (
  id TEXT PRIMARY KEY,
  title TEXT NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL CHECK (status IN ('draft', 'active', 'closed')),
  target_campus TEXT,
  show_results_after_vote INTEGER NOT NULL DEFAULT 1 CHECK (show_results_after_vote IN (0, 1)),
  starts_at TEXT,
  ends_at TEXT,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS survey_questions (
  id TEXT NOT NULL,
  survey_id TEXT NOT NULL REFERENCES surveys(id) ON DELETE CASCADE,
  position INTEGER NOT NULL,
  kind TEXT NOT NULL CHECK (kind IN ('single_choice', 'multiple_choice', 'rating', 'open_text')),
  prompt TEXT NOT NULL,
  required INTEGER NOT NULL DEFAULT 1 CHECK (required IN (0, 1)),
  options_json TEXT NOT NULL DEFAULT '[]',
  max_length INTEGER NOT NULL DEFAULT 500,
  PRIMARY KEY (survey_id, id)
);

CREATE TABLE IF NOT EXISTS survey_votes (
  vote_id TEXT PRIMARY KEY,
  survey_id TEXT NOT NULL REFERENCES surveys(id) ON DELETE CASCADE,
  voter_hash TEXT NOT NULL,
  campus TEXT,
  course_name TEXT,
  platform TEXT,
  app_version TEXT,
  submitted_at TEXT NOT NULL,
  UNIQUE (survey_id, voter_hash)
);

CREATE TABLE IF NOT EXISTS survey_answers (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  vote_id TEXT NOT NULL REFERENCES survey_votes(vote_id) ON DELETE CASCADE,
  survey_id TEXT NOT NULL,
  question_id TEXT NOT NULL,
  option_id TEXT,
  rating_value INTEGER,
  text_value TEXT
);

CREATE INDEX IF NOT EXISTS idx_surveys_status_dates
  ON surveys(status, starts_at, ends_at);

CREATE INDEX IF NOT EXISTS idx_survey_questions_order
  ON survey_questions(survey_id, position);

CREATE INDEX IF NOT EXISTS idx_survey_votes_survey
  ON survey_votes(survey_id);

CREATE INDEX IF NOT EXISTS idx_survey_answers_agg
  ON survey_answers(survey_id, question_id, option_id);

CREATE INDEX IF NOT EXISTS idx_survey_answers_vote
  ON survey_answers(vote_id);

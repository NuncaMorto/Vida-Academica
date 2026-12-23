#!/usr/bin/env node
/**
 * CLI administrativa local para o Vida Acadêmica UFOP — Pesquisas da Comunidade.
 *
 * Variáveis de ambiente obrigatórias:
 *   SURVEY_API_URL      URL base do Worker (ex.: https://vida-academica-surveys.<subdominio>.workers.dev)
 *   SURVEY_ADMIN_TOKEN  Bearer token configurado via secret ADMIN_API_TOKEN no Worker
 *
 * Uso:
 *   node scripts/survey-admin.mjs list
 *   node scripts/survey-admin.mjs create --file cloudflare-surveys-worker/examples/sample-survey.json
 *   node scripts/survey-admin.mjs activate <survey_id>
 *   node scripts/survey-admin.mjs close <survey_id>
 *   node scripts/survey-admin.mjs results <survey_id>
 *   node scripts/survey-admin.mjs export <survey_id> [--format json|csv] [--out caminho]
 */

import fs from "node:fs";
import path from "node:path";

function printUsage() {
  console.error(`Uso:
  node scripts/survey-admin.mjs list
  node scripts/survey-admin.mjs create --file <arquivo.json>
  node scripts/survey-admin.mjs activate <survey_id>
  node scripts/survey-admin.mjs close <survey_id>
  node scripts/survey-admin.mjs results <survey_id>
  node scripts/survey-admin.mjs export <survey_id> [--format json|csv] [--out <arquivo>]

Variáveis de ambiente:
  SURVEY_API_URL      URL base do Worker (HTTPS, ou http://127.0.0.1 / http://localhost para dev)
  SURVEY_ADMIN_TOKEN  Token secreto de administração (ADMIN_API_TOKEN)`);
}

function getConfig() {
  const rawUrl = (process.env.SURVEY_API_URL || "").trim().replace(/\/+$/, "");
  const token = (process.env.SURVEY_ADMIN_TOKEN || "").trim();
  if (!rawUrl) {
    throw new Error("Variável de ambiente SURVEY_API_URL não definida.");
  }
  const parsed = new URL(rawUrl);
  const isLocalDev =
    parsed.protocol === "http:" &&
    (parsed.hostname === "127.0.0.1" || parsed.hostname === "localhost");
  if (parsed.protocol !== "https:" && !isLocalDev) {
    throw new Error("SURVEY_API_URL deve usar HTTPS (ou localhost/127.0.0.1 em desenvolvimento local).");
  }
  if (!token) {
    throw new Error("Variável de ambiente SURVEY_ADMIN_TOKEN não definida.");
  }
  return { baseUrl: rawUrl, token };
}

function parseFlags(args) {
  const positionals = [];
  const flags = {};
  for (let i = 0; i < args.length; i += 1) {
    const arg = args[i];
    if (arg.startsWith("--")) {
      const key = arg.slice(2);
      const next = args[i + 1];
      if (!next || next.startsWith("--")) {
        flags[key] = "true";
      } else {
        flags[key] = next;
        i += 1;
      }
    } else {
      positionals.push(arg);
    }
  }
  return { positionals, flags };
}

async function apiRequest(config, method, pathname, body) {
  const headers = {
    Authorization: `Bearer ${config.token}`,
    Accept: "application/json, text/csv;q=0.9",
  };
  let payload;
  if (body !== undefined) {
    headers["Content-Type"] = "application/json; charset=utf-8";
    payload = JSON.stringify(body);
  }
  const response = await fetch(`${config.baseUrl}${pathname}`, {
    method,
    headers,
    body: payload,
  });
  const contentType = response.headers.get("content-type") || "";
  const text = await response.text();
  if (!response.ok) {
    throw new Error(`HTTP ${response.status} em ${method} ${pathname}: ${text}`);
  }
  if (contentType.includes("application/json")) {
    return { kind: "json", data: JSON.parse(text) };
  }
  return { kind: "text", data: text };
}

function formatSummary(exportPayload) {
  const { survey, results, responses } = exportPayload;
  console.log(`\n=== ${survey.title} (${survey.id}) ===`);
  console.log(
    `Status: ${survey.status} | Campus alvo: ${survey.target_campus ?? "Todos"} | Total de votos: ${results.total_votes}`
  );
  console.log("");

  for (const q of results.questions) {
    console.log(`• [${q.kind}] ${q.prompt}`);
    if (q.kind === "single_choice" || q.kind === "multiple_choice") {
      for (const opt of q.options ?? []) {
        const barLen = Math.round((opt.percentage / 100) * 20);
        const bar = "#".repeat(barLen).padEnd(20, ".");
        console.log(`    ${bar} ${opt.percentage.toFixed(1).padStart(5)}% (${opt.count}) - ${opt.label}`);
      }
    } else if (q.kind === "rating") {
      const avg = q.average !== null && q.average !== undefined ? q.average.toFixed(2) : "—";
      console.log(`    Média: ${avg} (${q.count} respostas)`);
      if (q.distribution) {
        const dist = Object.entries(q.distribution)
          .sort(([a], [b]) => Number(a) - Number(b))
          .map(([score, count]) => `${score}★:${count}`)
          .join("  ");
        console.log(`    Distribuição: ${dist}`);
      }
    } else if (q.kind === "open_text") {
      console.log(`    Respostas abertas recebidas: ${q.count}`);
    }
    console.log("");
  }

  if (Array.isArray(responses) && responses.length > 0) {
    const byCampus = new Map();
    const byPlatform = new Map();
    for (const row of responses) {
      const c = row.campus || "Não informado";
      const p = row.platform || "Não informada";
      byCampus.set(c, (byCampus.get(c) || 0) + 1);
      byPlatform.set(p, (byPlatform.get(p) || 0) + 1);
    }
    console.log(
      "Distribuição por campus:",
      Array.from(byCampus.entries())
        .map(([k, v]) => `${k}=${v}`)
        .join(", ")
    );
    console.log(
      "Distribuição por plataforma:",
      Array.from(byPlatform.entries())
        .map(([k, v]) => `${k}=${v}`)
        .join(", ")
    );
  }
}

async function main() {
  const [command, ...rest] = process.argv.slice(2);
  if (!command || command === "-h" || command === "--help") {
    printUsage();
    process.exit(command ? 0 : 1);
  }

  const config = getConfig();
  const { positionals, flags } = parseFlags(rest);

  switch (command) {
    case "list": {
      const res = await apiRequest(config, "GET", "/v1/admin/surveys");
      const surveys = res.data.surveys || [];
      if (surveys.length === 0) {
        console.log("Nenhuma pesquisa cadastrada.");
        return;
      }
      console.table(
        surveys.map((s) => ({
          id: s.id,
          status: s.status,
          votes: s.total_votes,
          campus: s.target_campus ?? "Todos",
          results_public: Boolean(s.show_results_after_vote),
          title: s.title,
        }))
      );
      return;
    }

    case "create": {
      const filePath = flags.file || positionals[0];
      if (!filePath) {
        throw new Error("Informe --file <caminho.json>.");
      }
      const resolved = path.resolve(filePath);
      const raw = fs.readFileSync(resolved, "utf8");
      const body = JSON.parse(raw);
      if (!body.id || !body.title || !Array.isArray(body.questions) || body.questions.length === 0) {
        throw new Error("JSON inválido: campos obrigatórios 'id', 'title' e 'questions' (não vazio).");
      }
      const res = await apiRequest(config, "POST", "/v1/admin/surveys", body);
      console.log(`Pesquisa criada com sucesso: ${res.data.survey.id} (status: ${res.data.survey.status})`);
      return;
    }

    case "activate":
    case "close": {
      const id = positionals[0];
      if (!id) {
        throw new Error(`Informe o <survey_id> para '${command}'.`);
      }
      const nextStatus = command === "activate" ? "active" : "closed";
      const res = await apiRequest(
        config,
        "PATCH",
        `/v1/admin/surveys/${encodeURIComponent(id)}`,
        { status: nextStatus }
      );
      console.log(`Pesquisa '${res.data.survey.id}' atualizada para status '${res.data.survey.status}'.`);
      return;
    }

    case "results": {
      const id = positionals[0];
      if (!id) {
        throw new Error("Informe o <survey_id>.");
      }
      const res = await apiRequest(
        config,
        "GET",
        `/v1/admin/surveys/${encodeURIComponent(id)}/export?format=json`
      );
      formatSummary(res.data);
      return;
    }

    case "export": {
      const id = positionals[0];
      if (!id) {
        throw new Error("Informe o <survey_id>.");
      }
      const format = (flags.format || "json").toLowerCase();
      if (format !== "json" && format !== "csv") {
        throw new Error("Formato inválido: use --format json ou --format csv.");
      }
      const res = await apiRequest(
        config,
        "GET",
        `/v1/admin/surveys/${encodeURIComponent(id)}/export?format=${format}`
      );
      const outputText =
        res.kind === "json" ? `${JSON.stringify(res.data, null, 2)}\n` : res.data;
      if (flags.out) {
        const outPath = path.resolve(flags.out);
        fs.writeFileSync(outPath, outputText, "utf8");
        console.log(`Exportação salva em: ${outPath}`);
      } else {
        process.stdout.write(outputText);
      }
      return;
    }

    default:
      throw new Error(`Comando desconhecido: '${command}'.`);
  }
}

main().catch((err) => {
  console.error(`[survey-admin] Erro: ${err instanceof Error ? err.message : String(err)}`);
  process.exit(1);
});

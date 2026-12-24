# Vida Acadêmica UFOP — Pesquisas da Comunidade (Cloudflare Workers + D1)

API serverless de pesquisas in-app com **unicidade estrita por RA (1 voto por estudante por pesquisa)** sem armazenar nem trafegar o RA em texto claro.

## Modelo de Privacidade (Hash em Duas Camadas)

1. **No aparelho (Android & iOS):**
   - Valida o RA no formato UFOP (`^\d{2}\.[12]\.\d{4}$`, ex.: `26.1.4018`).
   - Calcula `ra_hash = SHA-256("vida-academica:ra:v1:" + normalizedRa)` em hexadecimal minúsculo (64 chars).
   - O RA original **nunca sai do dispositivo**.
2. **No Cloudflare Worker:**
   - Recebe `ra_hash` no corpo JSON (nunca em query string).
   - Calcula `voter_hash = HMAC-SHA256(RA_HMAC_SECRET, "survey:" + survey_id + ":" + ra_hash)`.
   - Grava com `UNIQUE (survey_id, voter_hash)` no D1 — garantindo 1 voto por RA por pesquisa, não-correlacionável entre pesquisas distintas e resistente a força bruta sobre o espaço de RAs da UFOP.

## Pré-requisitos

- **Node.js `>= 22.19`**
- **Cloudflare CLI (`cf`):** `npm install --global cf`

## Desenvolvimento e Testes Locais

```powershell
Push-Location cloudflare-surveys-worker
npm install
npm run check
npm test
Pop-Location
```

Para rodar localmente com banco D1 emulado:

```powershell
Push-Location cloudflare-surveys-worker
# Crie um arquivo local .dev.vars (ignorado pelo git) com segredos de desenvolvimento:
# RA_HMAC_SECRET=dev-local-hmac-secret-trocar-em-prod
# ADMIN_API_TOKEN=dev-local-admin-token-trocar-em-prod
cf d1 migrations apply vida-academica-surveys --local
cf dev
Pop-Location
```

## Publicação na Cloudflare (Produção)

1. Autentique sua conta Cloudflare:
   ```powershell
   cf auth login
   cf auth whoami
   ```
2. Crie o banco D1 e aplique a migração inicial usando o UUID retornado:
   ```powershell
   Push-Location cloudflare-surveys-worker
   cf d1 create --name vida-academica-surveys
   # Copie o campo "uuid" retornado pelo comando acima:
   cf d1 migrations apply <UUID_DO_BANCO_D1>
   Pop-Location
   ```
3. Gere os dois segredos aleatórios em `.dev.vars` (ignorado pelo Git) e publique o Worker:
   ```powershell
   Push-Location cloudflare-surveys-worker
   node -e "const c=require('node:crypto'),fs=require('node:fs'); fs.writeFileSync('.dev.vars', 'RA_HMAC_SECRET='+c.randomBytes(32).toString('hex')+'\nADMIN_API_TOKEN='+c.randomBytes(32).toString('hex')+'\n', 'utf8');"
   cf deploy --secrets-file .dev.vars
   Pop-Location
   ```

## Gestão Diária com a CLI Local (`scripts/survey-admin.ps1`)

```powershell
$env:SURVEY_API_URL     = "https://vida-academica-surveys.<seu-subdominio>.workers.dev"
$env:SURVEY_ADMIN_TOKEN = "<seu-ADMIN_API_TOKEN>"

.\scripts\survey-admin.ps1 list
.\scripts\survey-admin.ps1 create --file .\cloudflare-surveys-worker\examples\sample-survey.json
.\scripts\survey-admin.ps1 activate prioridades-app-2026-2
.\scripts\survey-admin.ps1 results prioridades-app-2026-2
.\scripts\survey-admin.ps1 export prioridades-app-2026-2 --format csv --out .\resultados.csv
.\scripts\survey-admin.ps1 close prioridades-app-2026-2
```

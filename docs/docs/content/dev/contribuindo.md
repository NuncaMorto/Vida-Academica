# Guia de Contribuição

Este guia reúne o fluxo de branches, versionamento, sincronismo de notas de lançamento, regras de privacidade pré-commit, matriz de verificação automatizada e padrões para contribuir com o código e com a documentação do **Vida Acadêmica**.

---

## Fluxo de Branches e Releases

O repositório `NuncaMorto/Vida-Academica` opera com duas branches principais:

| Branch | Finalidade | Tipo de Release / CI |
| :--- | :--- | :--- |
| **`develop`** | Desenvolvimento contínuo, integração de funcionalidades e testes (Android + iOS sincronizados). | Releases publicadas a partir da `develop` saem como **Pre-release** (Beta) no GitHub. O CI executa os jobs correspondentes às áreas alteradas (`ci-quality.yml`). |
| **`main`** | Branch estável para lançamentos oficiais. | Recebe merge da `develop` somente após validação completa de Android e iOS. No CI (`ci-quality.yml`), executa a suíte integral de Rust, Android, iOS e higiene. |

Os workflows automatizados ficam em `.github/workflows/`:

- `ci-quality.yml`: detecta escopos alterados (`rust`, `android`, `ios`, `docs`, `version`) e executa `privacy-hygiene`, `rust-quality`, `android-quality`, `ios-quality` e `ci-gate`.
- `build-and-release.yml`: compilação e publicação manual (`workflow_dispatch`) para Android (`.apk`), iOS (`.ipa`) ou ambos, anexando binários e checksums à Release.
- `deploy-pages.yml`: valida `docs/` (`node --check docs/app.js`, referências locais em `docs/index.html` e tag `og:image`) e publica no GitHub Pages quando há alterações em `docs/**`.

---

## Versionamento e Notas de Release

As versões do projeto devem permanecer sincronizadas entre Android, iOS, página web e changelog.

### 1. Incremento Sincronizado (`bump-version.ps1`)

Use `.\scripts\bump-version.ps1` em vez de editar arquivos manualmente:

```powershell
# Definir versão e versionCode explícitos
.\scripts\bump-version.ps1 -Version X.Y.Z -Code N

# Ou incrementar automaticamente (patch / minor)
.\scripts\bump-version.ps1 -BumpPatch
```

O script mantém sincronizados:
- `android-app/app/build.gradle.kts` (`versionName` e `versionCode`)
- `ios-app/project.yml` (`MARKETING_VERSION` e `CURRENT_PROJECT_VERSION` nos 3 targets)
- `docs/app.js` (`FALLBACK_TAG`, `FALLBACK_URL`) e `docs/index.html` (`ver-badge`, links fallback)
- `CHANGELOG.md`
- `android-app/app/src/main/java/br/ufop/campus/ui/profile/ReleaseNotesDialog.kt` e `ios-app/CampusUFOP/Features/Profile/ReleaseNotesSheetView.swift` (com `-SyncAppNotes`)

### 2. Formato do `CHANGELOG.md` e Validação Estrita

Cada seção de versão em `CHANGELOG.md` deve conter o marcador de código numérico no rodapé para ser lido por `scripts/extract-release-notes.py` e `scripts/publish-release.ps1`:

```markdown
## vX.Y.Z — Título Curto da Versão

- **Android & iOS:**
  - Resumo das mudanças.

<!-- versionCode: N -->
```

Antes de fechar uma versão ou publicar uma release, valide o sincronismo completo:

```powershell
.\scripts\bump-version.ps1 -CheckOnly -Strict
python scripts/extract-release-notes.py --strict
```

Para publicar uma nova tag anotada e Pre-release Beta Android no GitHub:

```powershell
git tag -a vX.Y.Z -m "Vida Acadêmica vX.Y.Z"
git push origin develop --follow-tags
.\scripts\publish-release.ps1 -Tag vX.Y.Z -Prerelease -AndroidOnly
```

---

## Privacidade e Higiene Pré-Commit (Repositório Público)

> [!CAUTION]
> Este repositório é público. Nunca versione binários de distribuição, chaves, PDFs institucionais ou dados pessoais.

- **Arquivos bloqueados no Git:** `dist/`, `*.apk`, `*.aab`, `*.so`, `*.a`, `*.xcframework`, `android-app/app/src/main/jniLibs/`, `*.pdf`, `android-app/local.properties`, `.env*`, `*.jks`, `*.keystore`, `*.p12`, `*.pem` e `*.key`.
- **Sem dados pessoais ou caminhos locais:** nunca inclua e-mails pessoais, tokens/chaves ou caminhos absolutos com nome de usuário do sistema operacional em código, testes, scripts ou documentação.
  - Em `scripts/` Python, use variáveis de ambiente ou `Path.home()`.
  - No Android, o destinatário de feedback vem de `feedback.recipient` em `android-app/local.properties` ou `FEEDBACK_RECIPIENT`.
- **Auditoria obrigatória antes de `git commit`:**

```powershell
.\scripts\dev-context.ps1 -PreCommit
```

O utilitário `dev-context.ps1` também ajuda a economizar contexto durante o desenvolvimento:
- `.\scripts\dev-context.ps1 -Parity <termo>` — localiza arquivos equivalentes entre Android, iOS e Rust.
- `.\scripts\dev-context.ps1 -Outline <arquivo>` — exibe apenas assinaturas e símbolos principais sem ler arquivos grandes inteiros.

---

## Matriz de Verificação & `verify-all.ps1`

Nunca faça commit ou push sem executar a verificação correspondente à área modificada.

### Orquestrador Único (Pós-Alteração)

Para checagem rápida baseada nos arquivos modificados no Git:

```powershell
.\scripts\verify-all.ps1 -ChangedOnly -Compact
```

Antes de releases ou merges para `main`, execute a validação completa com checagem determinística do UniFFI:

```powershell
.\scripts\verify-all.ps1 -Full -VerifyUniffiBindings
```

### Matriz por Área Alterada

| Área Alterada | Verificações Obrigatórias |
| :--- | :--- |
| **Rust Core** (`rust-core/`, `Cargo.*`) | `.\scripts\verify-core.ps1` |
| **Mapa 2D / Assets** (`rust-core/assets/map_data/`, `domain/map/`) | `.\scripts\verify-core.ps1`; `.\scripts\check-map-assets.ps1` (`-StrictNative` p/ `.so`); `.\scripts\build-android-ffi.ps1` antes de gerar APK |
| **Contrato UniFFI** (`rust-core/src/ffi/`, `models.rs`, `uniffi.toml`) | `.\scripts\sync-uniffi-bindings.ps1` (Kotlin + Swift juntos) e `-CheckOnly`; `.\scripts\check-map-assets.ps1`; `.\scripts\build-android-ffi.ps1` + testes Android + Swift hygiene |
| **Android** (`android-app/`) | `.\gradlew.bat :app:testDebugUnitTest --no-daemon --offline` (com `JAVA_HOME` e `ANDROID_HOME`); `.\scripts\build-apk.ps1` para validar APK |
| **iOS** (`ios-app/`) | `.\scripts\check-swift-hygiene.ps1` e `bash -n scripts/build-ios-*.sh` (se `.sh` alterado) |
| **Download Page / Docs** (`docs/`) | `node --check docs/app.js` e `.\scripts\bump-version.ps1 -CheckOnly` |
| **Versão / Release** (`CHANGELOG.md`, `build.gradle.kts`, `project.yml`) | `.\scripts\bump-version.ps1 -CheckOnly -Strict`; `python scripts/extract-release-notes.py --strict` |

---

## Armadilha de Shell no Windows (PowerShell 5.1)

> [!WARNING]
> O Windows PowerShell 5.1 **não aceita `&&` nem `||`** para encadear comandos. Sempre separe comandos com `;` e verifique `$LASTEXITCODE` (ou `$?`).

Exemplo correto no PowerShell 5.1:

```powershell
.\scripts\verify-core.ps1 -Quiet; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }; .\scripts\dev-context.ps1 -PreCommit
```

---

## Contribuindo com o Portal de Documentação (`docs/docs/`)

A documentação técnica e de usuário fica organizada em `docs/docs/`:

- **Índice / Manifesto:** `docs/docs/manifest.json` registra as seções e os caminhos dos artigos exibidos no portal.
- **Conteúdo em Markdown:** `docs/docs/content/` concentra a introdução (`introducao.md`), o Guia do Usuário (`usuario/*.md`) e a Documentação Técnica (`dev/*.md`).
- **Boas práticas ao editar ou adicionar artigos:**
  - Escreva em PT-BR claro e fiel ao código real do repositório.
  - Use recursos GFM (tabelas, blocos de código `powershell`/`bash`/`rust` e callouts `> [!NOTE]`, `> [!TIP]`, `> [!IMPORTANT]`, `> [!WARNING]`, `> [!CAUTION]`).
  - Use **caminhos relativos** válidos entre os arquivos `.md` (por exemplo, `arquitetura.md` entre docs técnicas ou `../usuario/instalacao.md` para o guia do usuário).
  - Nunca insira versões fixas que fiquem obsoletas nem caminhos/e-mails pessoais.
  - Valide antes do push com `.\scripts\dev-context.ps1 -PreCommit` e `.\scripts\verify-all.ps1 -ChangedOnly -Compact`.

---

## Próximas Leituras

- [Arquitetura do Sistema](arquitetura.md) — Visão geral das camadas e paridade Android ↔ iOS.
- [Rust Core & UniFFI](rust-e-uniffi.md) — Núcleo Rust e geração de bindings.
- [Clientes Android & iOS](android-e-ios.md) — Builds nativos e armadilhas de plataforma.
- [Pipeline de Mapa & Dados](mapa-e-dados.md) — Assets do mapa 2D e scripts Python de extração.

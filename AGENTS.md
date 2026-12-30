# Regras do Projeto — Vida Acadêmica (`Vida-Academica`)

## 1. Git, Branches, Commits e Push Contínuo
- Fluxo em duas branches em `NuncaMorto/Vida-Academica`:
  - **`origin/develop`:** desenvolvimento contínuo e testes (Android + iOS sincronizados). Após alteração aprovada e verificada, commitar e enviar (`git push`) para `origin/develop`. Builds de teste saem como **Pre-release** no GitHub.
  - **`origin/main`:** estável para lançamentos oficiais (`v1.0.0+`), recebendo merge de `develop` apenas com Android e iOS validados.
- Ao incrementar `versionName`/`versionCode`, criar e enviar a tag anotada `vX.Y.Z`. Nunca commitar ou dar push sem rodar a verificação aplicável à área alterada.

## 2. Versionamento e Notas de Release
- Ajustes e correções incrementais usam patch `x.x.y` e incrementam `versionCode` em `android-app/app/build.gradle.kts`.
- **`BuildConfig.VERSION_NAME` é a fonte única de verdade em runtime no Android:** `CampusRepositoryHolder.CURRENT_APP_VERSION` e `FeedbackSender.kt` lêem `BuildConfig.VERSION_NAME` (não duplicar literais hardcoded em código ou testes).
- Atualizar versão sincronizadamente via `.\scripts\bump-version.ps1 -Version <X.Y.Z> -Code <N>` (ou `-BumpPatch`, `-BumpMinor`, `-Stable`) em `build.gradle.kts`, `ios-app/project.yml`, `docs/app.js`, `docs/index.html` e `ReleaseNotesSheetView.swift`.
- Antes de fechar release, manter sincronizadas as notas em `CHANGELOG.md` (com `<!-- versionCode: N -->` no rodapé de cada seção, lido por `extract-release-notes.py` / `publish-release.ps1` / `LIVE_VERSION_CODES`), `ReleaseNotesDialog.kt` e `ReleaseNotesSheetView.swift`, validando com `.\scripts\bump-version.ps1 -CheckOnly -Strict`.

## 3. Privacidade e Higiene Pré-Commit (Repo Público)
- Nunca commitar binários/artefatos (`dist/`, `*.apk`, `*.aab`, `*.so`, `*.a`, `*.xcframework`, `android-app/app/src/main/jniLibs/`), PDFs (`*.pdf`), arquivos locais (`android-app/local.properties`, `.env*`) ou chaves/keystores (`*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.key`).
- Nunca gravar e-mails pessoais, tokens ou caminhos absolutos com usuário local em código, testes ou scripts rastreados:
  - Destinatário de feedback via `feedback.recipient` em `android-app/local.properties` ou env `FEEDBACK_RECIPIENT` (`BuildConfig.FEEDBACK_ENDPOINT`).
  - Scripts Python (`scripts/`) devem usar variáveis de ambiente ou `Path.home()`.
- Antes de cada `git commit`, rodar `.\scripts\dev-context.ps1 -PreCommit` (ou auditar `git status --short` + `git grep --cached`) garantindo ausência de caminhos pessoais, segredos e arquivos bloqueados.

## 4. Armadilhas Conhecidas
- **PowerShell (Windows):** encadear comandos com `;` e checar `$LASTEXITCODE`, nunca `&&`.
- **Android JVM:** definir `JAVA_HOME` (`C:\Program Files\Android\Android Studio\jbr`) e `ANDROID_HOME` (`%LOCALAPPDATA%\Android\Sdk`); em testes unitários usar `java.util.Base64` (nunca `android.util.Base64`, que lança `RuntimeException` fora do emulador).
- **Compose / IHC:**
  - Não usar `LazyVerticalGrid` com spans dinâmicos alternando bloco/barra (causa travamento/sumiço de cards em `DisciplinesScreen.kt`); preferir `LazyColumn` com chaves distintas por modo.
  - Garantir alvo tátil `>= 48dp` com `minimumInteractiveComponentSize()` sem inflar a altura visual de pílulas/filtros compactos quando alvos grandes estiver desligado.
- **Assinatura de APK Beta (`debug.keystore`):**
  - **Nunca** disparar `build-and-release.yml` com `platform=both`/`android` + `android_build_type=debug` para publicar APK Beta: o runner Ubuntu efêmero do GitHub Actions gera um `debug.keystore` aleatório diferente do PC local, quebrando a atualização por cima dos testadores.
  - Para releases Beta, sempre gerar e publicar o APK **localmente** (`.\scripts\build-apk.ps1` + `.\scripts\publish-release.ps1 -Tag vX.Y.Z -Prerelease -AndroidOnly`) para manter a assinatura do `~/.android/debug.keystore` local, e disparar `build-and-release.yml` com **`platform=ios`** apenas para anexar o `.ipa` (ou usar `android_build_type=release` com keystore fixa nos Secrets).

## 5. Fluxo Pós-Prompt, Matriz de Verificação & Paridade Android ↔ iOS
- **Regra de Ouro Pós-Prompt:** rodar `.\scripts\verify-all.ps1 -ChangedOnly -Compact` antes de finalizar qualquer tarefa (ou `.\scripts\verify-all.ps1 -Full -VerifyUniffiBindings` antes de releases e merges para `main`).
- **Contexto Rápido:** usar `.\scripts\dev-context.ps1` (`-Parity <termo>`, `-Outline <arquivo>`, `-PreCommit`) para localizar pares Android/iOS/Rust, inspecionar assinaturas cirurgicamente e auditar pré-commit.
- **Matriz Objetiva (Área Alterada → Verificações Obrigatórias):**
  | Área Alterada | Verificações Obrigatórias |
  | :--- | :--- |
  | **Rust Core** (`rust-core/`, `Cargo.*`) | `.\scripts\verify-core.ps1` (`cargo fmt --check`, `clippy -D warnings`, `cargo test --workspace`) |
  | **Mapa 2D / Assets** (`rust-core/assets/map_data/`, `domain/map/`) | `.\scripts\verify-core.ps1`; `.\scripts\check-map-assets.ps1` (`-StrictNative` p/ `.so` atualizado); `.\scripts\build-android-ffi.ps1` antes de gerar APK |
  | **Contrato UniFFI** (`rust-core/src/ffi/`, `models.rs`, `uniffi.toml`) | `.\scripts\sync-uniffi-bindings.ps1` (Kotlin + Swift juntos) e `-CheckOnly`; `.\scripts\check-map-assets.ps1`; `.\scripts\build-android-ffi.ps1` + testes Android + Swift hygiene |
  | **Android** (`android-app/`) | `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"; $env:ANDROID_HOME=Join-Path $env:LOCALAPPDATA "Android\Sdk"; Push-Location android-app; .\gradlew.bat :app:testDebugUnitTest --no-daemon --offline; $ec=$LASTEXITCODE; Pop-Location; exit $ec`; APK: `.\scripts\build-apk.ps1` (`-Release`/`-RebuildFfi`, valida `.so`, `aapt2`, `apksigner`) |
  | **iOS** (`ios-app/`) | `.\scripts\check-swift-hygiene.ps1` + `bash -n scripts/build-ios-*.sh` (se `.sh` alterado) |
  | **Download Page** (`docs/`) | `node --check docs/app.js` + `.\scripts\bump-version.ps1 -CheckOnly` |
  | **Versão / Release** (`CHANGELOG.md`, `build.gradle.kts`, `project.yml`) | `.\scripts\bump-version.ps1 -CheckOnly -Strict`; `python scripts/extract-release-notes.py --strict`; release Beta: `.\scripts\build-apk.ps1` + `.\scripts\publish-release.ps1 -Tag vX.Y.Z -Prerelease -AndroidOnly` + `build-and-release.yml` (`platform=ios` para anexar `.ipa`) |
- **Paridade Android ↔ iOS:**
  - Contratos, estados e persistência equivalentes entre `core/ffi/` + `core/map/` (Android) e `CoreFFI/` + `Core/Map/` (iOS).
  - Strings em PT-BR sem vazar termos técnicos internos; acessibilidade consistente (`>= 48dp` no Compose, rótulos/hierarquia VoiceOver no SwiftUI).
  - Alterações em FFI/modelos compartilhados exigem regenerar **Kotlin e Swift juntos** via `.\scripts\sync-uniffi-bindings.ps1`.

## 6. Mapa Rápido (4 Pilares) & Higiene de Contexto
- **4 Pilares (Grades, Matriz e Mapa):**
  - **Grade Dinâmica (Progresso & Pré-requisitos):** Android `core/curriculum/DynamicCurriculumGrid.kt` + `ui/curriculum/DynamicCurriculumGridScreen.kt` | iOS `Core/Curriculum/DynamicCurriculumGrid.swift` + `Features/Curriculum/DynamicCurriculumGridView.swift`.
  - **Matriz Curricular (54 cursos UFOP):** JSON único `android-app/app/src/main/assets/ufop_matrizes_2026_2.json` (copiado no CI iOS via `scripts/build-ios-ipa.sh`); Android `core/curriculum/UfopCurriculumCatalog.kt` + `ui/curriculum/CurriculumMatrixScreen.kt` | iOS `Core/Curriculum/UfopCatalogs.swift` + `Features/Curriculum/CurriculumMatrixView.swift`.
  - **Grade Semanal (Turmas matriculadas):** Android `ui/timetable/TimetableModalScreen.kt` | iOS `Features/Timetable/TimetableGridView.swift`.
  - **Mapa 2D Offline:** Assets `rust-core/assets/map_data/`; Rust `rust-core/src/domain/map/` + `ffi/map_engine.rs`; Android `core/map/` + `ui/map/`; iOS `Core/Map/` + `Features/Map/`.
- **Disciplina de Contexto:** agrupar buscas e leituras independentes em paralelo; ler apenas os blocos necessários.
- **NÃO LER (volumosos/gerados — validar via `check-map-assets.ps1`, `sync-uniffi-bindings.ps1 -CheckOnly`, `verify-core.ps1` ou `git grep` pontual):**
  - `Cargo.lock`
  - `rust-core/assets/map_data/**` (exceto quando editando `maps/campus_manifest.json`)
  - `android-app/app/src/main/assets/*.json`
  - `android-app/app/src/main/java/br/ufop/campus/core/ffi/CampusOfficialSeeds.kt`
  - `ios-app/CampusUFOP/CoreFFI/CampusStoreSeeds.swift`
  - `ios-app/CampusUFOP/Core/Curriculum/UfopCatalogs.swift`
  - `android-app/app/src/main/java/br/ufop/campus/core/uniffi/campus_core.kt`
  - `ios-app/CampusUFOP/CoreFFI/Generated/*`
- **Leitura Cirúrgica Obrigatória (`git grep`, `dev-context.ps1 -Outline` ou `StartLine-EndLine`, nunca ler inteiro):**
  - `UfopCurriculumCatalog.kt`, `ReleaseNotesDialog.kt`, `ReleaseNotesSheetView.swift`, `CHANGELOG.md` e suítes de teste com mais de 1.000 linhas.
- **Higiene de Cota & Contexto (prevenir queima acelerada):**
  - **Teto de contexto (~150k tokens / ~25–30 turnos):** sugerir `/compact` antes de cruzar 200k tokens (faixa de *long context*) e **nunca** retomar um chat antigo >150k com `"pode continuar"` após pausa (risco de *cache miss* integral); abrir chat novo passando o resumo/artefato.
  - **1 Slice = 1 Chat novo:** dividir implementações multiplataforma (Android + iOS) por fatia (~10–15 arquivos por chat) em vez de chats monolíticos; agrupar edições no mesmo arquivo em uma única chamada (`Edits`).
  - **Subagentes econômicos por padrão:** ao usar skills multiagente (`/egm:*`, revisões paralelas, pesquisas), passar `Model: "flash"` ou `"flash_lite"` para leitores/auditores, evitando herdar `Carbon` ou `Neon High` em vários subagentes.
  - **Auditoria rápida:** rodar `.\scripts\audit-quota.ps1` para inspecionar consumo por modelo, picos de contexto (>200k) e *cache misses* nos últimos dias.

## 7. Seleção Automática de Execução e Recomendação de Chat, Modelo e Modo
- **Roteamento autônomo pela dificuldade (vale junto da recomendação abaixo):** ao receber uma tarefa, avaliar automaticamente a complexidade/escopo e **escolher e executar o melhor modo** sem exigir que o usuário troque manualmente de modelo ou nível de esforço (o usuário foca na tarefa, não em configuração):
  - **Sozinho (execução direta):** tarefas pontuais, rápidas ou de escopo único.
  - **Orquestrador (subagentes):** tarefas médias ou multietapa — delegar leitura/pesquisa/revisão com subagentes econômicos (`flash`/`flash_lite`) e reservar esforço maior apenas para decisões críticas.
  - **Swarm / workers paralelos:** tarefas grandes divisíveis em frentes independentes (ex.: Android + iOS + Rust), usando `/swarm` (quando ativo/disponível) ou workers paralelos (ex.: Orca).
  - **Fallback para Claude por cota:** se a cota/capacidade do Gemini acabar ou limitar a execução, encaminhar/continuar a tarefa no **Claude** (via worker/orquestração disponível ou handoff imediato com contexto pronto).
- **Sempre** incluir ao final de respostas (ao receber nova tarefa, planejar ou sugerir próximos passos) uma recomendação curta e objetiva (como orientação opcional, sem bloquear o início nem exigir troca manual):
  1. **Chat:** continuar no **chat atual** (mesmo escopo/contexto reaproveitável; usar `/compact` antes de 150k–200k tokens) **ou** abrir um **novo chat** (mudança de assunto/módulo, nova slice ou chat antigo pausado).
  2. **Modelo:** perfil recomendado — **rápido/leve** (`Hydrogen` / `flash`: ajustes pontuais, docs, leitura em subagentes), **intermediário** (`Neon Medium` / `Orchestrator`: execução de slices, features e bugs comuns com melhor eficiência de cota) ou **avançado / raciocínio alto** (`Neon High` / `Carbon`: arquitetura, FFI/concorrência ou bugs difíceis em chats curtos <150k).
  3. **Modo / Comando:**
     - **Orchestrator direto** (padrão): tarefas focadas ou sequenciais.
     - **`/swarm`** ou **`/teamwork`**: trabalho grande divisível em frentes/módulos paralelos independentes (ex.: Android + iOS + Rust em paralelo).
     - **`/boost`**: problemas complexos que exigem raciocínio profundo, múltiplas perspectivas e verificação rigorosa.
     - **`/plan`** ou **`/grill-me`**: antes de implementar mudanças grandes ou com decisões de design em aberto.
     - **`/goal`**: tarefas longas/iterativas para rodar até concluir tudo com verificação completa.

# Clientes Android & iOS

Este guia cobre a configuração de ambiente, compilação nativa FFI, testes, empacotamento e armadilhas conhecidas nos dois clientes nativos do **Vida Acadêmica**: `android-app/` (Kotlin + Jetpack Compose) e `ios-app/` (SwiftUI + XcodeGen).

---

## Cliente Android (`android-app/`)

### Stack e Configuração Base

Em `android-app/app/build.gradle.kts`:

- **Namespace / Package:** `br.ufop.campus` (`applicationId = "io.github.nuncamorto.vidaacademica"`).
- **SDKs e JVM:** `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26` (Android 8.0+), Java/Kotlin target `17`.
- **UI:** Jetpack Compose com Material 3, suporte a temas claro/escuro e paletas tonais dinâmicas (`ui/theme/`).
- **Versão em runtime:** `BuildConfig.VERSION_NAME` é a fonte única de verdade em runtime no Android — `CampusRepositoryHolder.CURRENT_APP_VERSION` e `FeedbackSender.kt` leem diretamente `BuildConfig.VERSION_NAME` (não duplique literais de versão em código ou testes).

> [!NOTE]
> Configurações locais opcionais (como `feedback.recipient` ou chaves de assinatura `release.storeFile`, `release.storePassword`, `release.keyAlias`, `release.keyPassword`) devem ficar apenas em `android-app/local.properties` (ignorado pelo Git) ou em variáveis de ambiente (`FEEDBACK_RECIPIENT`, `ANDROID_KEYSTORE_*`). Nunca grave e-mails ou segredos em arquivos rastreados.

### Variáveis de Ambiente no Windows (PowerShell)

Antes de invocar o Gradle manualmente no Windows, configure o JDK embutido do Android Studio e o SDK local:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA "Android\Sdk"
```

### Compilação da Biblioteca Nativa FFI (`build-android-ffi.ps1`)

Quando houver alterações em `rust-core/` ou em `rust-core/assets/map_data/`, compile os binários `.so` para as três ABIs suportadas (`arm64-v8a`, `armeabi-v7a`, `x86_64`) antes de gerar o APK:

```powershell
.\scripts\build-android-ffi.ps1
```

- **Pré-requisitos:** `cargo-ndk` instalado (`cargo install cargo-ndk --locked`) e Android NDK (`ANDROID_NDK_HOME`, detectado automaticamente sob `$env:LOCALAPPDATA\Android\Sdk\ndk` se não definido).
- **Saída:** `android-app/app/src/main/jniLibs/<abi>/libcampus_core.so` (não versionado no Git) e bindings sincronizados via `sync-uniffi-bindings.ps1` (aceita `-KotlinOnly` ou `-SkipBindgen` quando apropriado, embora o padrão regenere Kotlin e Swift juntos).

### Execução dos Testes Unitários JVM

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA "Android\Sdk"
Push-Location android-app
.\gradlew.bat :app:testDebugUnitTest --no-daemon --offline
$ec = $LASTEXITCODE
Pop-Location
exit $ec
```

> [!WARNING]
> **Armadilha em testes JVM:** sempre utilize `java.util.Base64` em testes unitários e código compartilhável na JVM. Nunca use `android.util.Base64` fora de testes instrumentados, pois ele lança `RuntimeException` ("Method ... not mocked") no ambiente JVM local.

### Geração e Validação do APK (`build-apk.ps1`)

Para gerar o APK em `dist/` com verificação automática de frescor das bibliotecas nativas, integridade do pacote e instalação opcional via `adb`:

```powershell
.\scripts\build-apk.ps1
```

Parâmetros úteis:

| Flag | Comportamento |
| :--- | :--- |
| `-Release` | Executa `:app:assembleRelease` e gera `dist\Vida-Academica-v<versao>.apk` (requer configuração de assinatura). |
| `-RebuildFfi` | Força a recompilação de `libcampus_core.so` via `build-android-ffi.ps1` antes do Gradle. |
| `-SkipFfiCheck` | Pula a verificação automática de data/existência dos `.so` em `jniLibs/`. |
| `-SkipVerify` | Pula a validação pós-build (conteúdo `.so`, `aapt2` e `apksigner`). |

Para instruções de instalação no celular pelo usuário final, consulte [Instalação](../usuario/instalacao.md).

### Armadilhas Conhecidas de Compose e IHC

- **Evite `LazyVerticalGrid` com spans dinâmicos alternando bloco e barra:** em `DisciplinesScreen.kt`, alternar spans dinâmicos em `LazyVerticalGrid` causava travamentos e desaparecimento de cards. Prefira `LazyColumn` com chaves distintas por modo de visualização.
- **Alvos táteis mínimos de `48dp`:** aplique `minimumInteractiveComponentSize()` para garantir área de toque acessível `>= 48dp` sem inflar a altura visual de pílulas ou chips compactos quando o ajuste de alvos grandes em Acessibilidade estiver desativado.

---

## Cliente iOS (`ios-app/`)

### Stack, XcodeGen e Isolamento SPM

Em `ios-app/project.yml` e `ios-app/Package.swift`:

- **Linguagem / Target:** Swift `5.9+`, SwiftUI com deployment target **iOS `17.0`**, Bundle ID `io.github.nuncamorto.vidaacademica`.
- **Targets definidos no `project.yml`:**
  1. `VidaAcademica` — aplicativo principal (`CampusUFOP/`).
  2. `CampusCoreFFI` — framework estático (`MACH_O_TYPE: staticlib`) que compila `CampusUFOP/CoreFFI/Generated/CampusCoreFFI.swift` contra `Frameworks/CampusCoreFFI.xcframework`.
  3. `VidaAcademicaWidgetExtension` — extensão `WidgetKit` / `ActivityKit` (`CampusUFOP/Widget/`).
- **Isolamento no Swift Package Manager (`Package.swift`):** define `exclude: ["CoreFFI/Generated"]` para evitar colisão de símbolos entre os bindings UniFFI pré-gerados e os tipos de fallback em `CoreFFI/CampusCoreBridge.swift`.

### Compilação do `CampusCoreFFI.xcframework` (`build-ios-xcframework.sh`)

Em ambiente macOS com Xcode instalado:

```bash
./scripts/build-ios-xcframework.sh
```

Modos suportados pelo script:

| Opção | Targets Compilados | Uso Recomendado |
| :--- | :--- | :--- |
| `--all` (padrão) | `aarch64-apple-ios`, `aarch64-apple-ios-sim`, `x86_64-apple-ios` | Builds completos locais com dispositivo + simulador. |
| `--simulator-only` | Apenas simulador da arquitetura host (`arm64` ou `x86_64`) | CI rápido para compilação e testes no Simulator (`ci-quality.yml`). |
| `--device-only` | Apenas `aarch64-apple-ios` | Geração de `.ipa` release para dispositivo físico. |

O script compila `campus_core` com `--no-default-features` (sem SQLite legado), gera `CampusCoreFFI.swift`, headers C e `modulemap` via `uniffi-bindgen`, e empacota `ios-app/Frameworks/CampusCoreFFI.xcframework` com `xcodebuild -create-xcframework`.

### Empacotamento `.ipa` e Sincronismo de Catálogos (`build-ios-ipa.sh`)

Para gerar `dist/Vida-Academica-v<versao>-unsigned.ipa` (e respectivo `.sha256`) em macOS/CI:

```bash
./scripts/build-ios-ipa.sh
```

> [!IMPORTANT]
> Os 4 catálogos JSON oficiais (`ufop_matrizes_2026_2.json`, `ufop_matrizes_antigas.json`, `ufop_room_allocations_2026_2.json` e `ufop_bus_schedules.json`) têm **fonte única** em `android-app/app/src/main/assets/`. Tanto `scripts/build-ios-ipa.sh` quanto o job `ios-quality` em `.github/workflows/ci-quality.yml` copiam esses arquivos para `ios-app/CampusUFOP/Resources/Data/` antes de rodar `xcodegen generate --spec ios-app/project.yml --project ios-app`.

### Higiene Swift e Validação Cross-Platform (`check-swift-hygiene.ps1`)

Mesmo no Windows (sem Xcode), é obrigatório validar a integridade estrutural dos arquivos Swift e dos scripts shell alterados:

```powershell
.\scripts\check-swift-hygiene.ps1
```

Caso altere `scripts/build-ios-xcframework.sh` ou `scripts/build-ios-ipa.sh`, valide também a sintaxe POSIX/Bash (ex.: via Git Bash):

```bash
bash -n scripts/build-ios-xcframework.sh scripts/build-ios-ipa.sh
```

---

## Próximas Leituras

- [Arquitetura do Sistema](arquitetura.md) — Fluxo geral entre clientes nativos, UniFFI e `rust-core`.
- [Rust Core & UniFFI](rust-e-uniffi.md) — Regeneração de bindings Kotlin/Swift e testes do núcleo Rust.
- [Pipeline de Mapa & Dados](mapa-e-dados.md) — Origem e atualização dos 4 catálogos JSON e assets GeoJSON.
- [Guia de Contribuição](contribuindo.md) — Matriz completa de verificação pré-commit e pré-release.

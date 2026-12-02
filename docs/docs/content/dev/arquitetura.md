# Arquitetura do Sistema

> [!NOTE]
> O **Vida Acadêmica** é um aplicativo independente e de código aberto (**GNU GPLv3**), sem vínculo oficial ou afiliação com a Universidade Federal de Ouro Preto (UFOP).

Esta página descreve a arquitetura geral do monorepo, a separação entre o núcleo compartilhado em Rust (`campus_core`), a ponte **UniFFI** e os clientes nativos Android e iOS, além do modelo *offline-first* e dos quatro pilares funcionais do aplicativo.

---

## Visão Geral e Fluxo de Camadas

O projeto concentra regras acadêmicas determinísticas, parsers de documentos institucionais, codec de compartilhamento de grade, motor da Grade Dinâmica e motor de mapa 2D indoor em uma única biblioteca Rust (`rust-core`). A camada **UniFFI** gera interfaces tipadas para Kotlin (Android) e Swift (iOS), permitindo que cada cliente entregue experiência nativa sem duplicar lógica de domínio.

```text
┌──────────────────────────────────────────────────────────────────────┐
│                            VIDA ACADÊMICA                            │
├──────────────────────────────────┬───────────────────────────────────┤
│   Android (Kotlin + Compose M3)  │    iOS (Swift 5.9+ + SwiftUI)     │
│   - CampusRepositoryHolder       │    - CampusStore (@Observable)    │
│   - InMemoryCampusRepository     │    - CampusCoreBridge.swift       │
│   - JNA + campus_core.kt         │    - CampusCoreFFI.xcframework    │
└────────────────┬─────────────────┴─────────────────┬─────────────────┘
                 │                                   │
                 └─────────────────┬─────────────────┘
                                   ▼
                 ┌───────────────────────────────────┐
                 │       Camada UniFFI (0.28)        │
                 │   campus_core.kt / CampusCoreFFI  │
                 └─────────────────┬─────────────────┘
                                   ▼
                 ┌───────────────────────────────────┐
                 │      rust-core (Rust 2024)        │
                 │  - CampusMapEngine (Mapa 2D)      │
                 │  - academic_tools (Parsers/Grid)  │
                 │  - attendance / agenda / timetable│
                 │  - legacy-sqlite (feature opc.)   │
                 └───────────────────────────────────┘
```

---

## Layout do Monorepo

| Diretório / Arquivo | Responsabilidade |
| :--- | :--- |
| `Cargo.toml` | Workspace Rust raiz (`members = ["rust-core"]`, perfil `release` otimizado para tamanho com `opt-level = "z"` e `lto = "thin"`). |
| `rust-core/` | Crate `campus_core`: lógica de domínio, parsers UFOP, Grade Dinâmica, motor de mapa 2D, bindings UniFFI e migrações SQLite legadas. |
| `android-app/` | Aplicativo Android em Kotlin + Jetpack Compose + Material 3 (`br.ufop.campus`), widgets e testes unitários JVM. |
| `ios-app/` | Aplicativo iOS em SwiftUI (`CampusUFOP`), configuração XcodeGen (`project.yml`), SPM (`Package.swift`) e extensão `VidaAcademicaWidgetExtension`. |
| `docs/` | Página de downloads (GitHub Pages), base sincronizada de horários de ônibus e portal de documentação (`docs/docs/`). |
| `scripts/` | Automação de build, verificação Rust/Android/iOS, sincronismo UniFFI, extração de dados UFOP e publicação de releases. |
| `.github/workflows/` | Pipelines de CI (`ci-quality.yml`), release multiplataforma (`build-and-release.yml`) e publicação do GitHub Pages (`deploy-pages.yml`). |
| `CHANGELOG.md` | Histórico oficial de notas de versão com marcadores `<!-- versionCode: N -->` lidos pela automação de releases. |

---

## Núcleo Compartilhado (`campus_core`) e UniFFI

A crate `rust-core` compila como `lib`, `cdylib` (`.so` para Android / `.dll` ou `.dylib` no host) e `staticlib` (`.a` empacotada no `.xcframework` do iOS). Em `rust-core/uniffi.toml`, ficam definidos os namespaces de destino:

- **Kotlin (`[bindings.kotlin]`):** pacote `br.ufop.campus.core.uniffi` e `cdylib_name = "campus_core"`, gerando `android-app/app/src/main/java/br/ufop/campus/core/uniffi/campus_core.kt`.
- **Swift (`[bindings.swift]`):** módulo `CampusCoreFFI`, gerando `CampusCoreFFI.swift`, `CampusCoreFFIFFI.h` e `CampusCoreFFIFFI.modulemap` em `ios-app/CampusUFOP/CoreFFI/Generated/`.

Os detalhes de cada módulo Rust, contrato FFI e regeneração de bindings estão documentados em [Rust Core & UniFFI](rust-e-uniffi.md).

---

## Design Offline-First e Persistência (SQLite vs Estado Local)

O **Vida Acadêmica** opera integralmente sem conexão à internet e sem credenciais do portal institucional (veja também [Privacidade e Backup](../usuario/privacidade-e-backup.md)). A persistência segue dois níveis complementares no código do repositório:

1. **Núcleo SQLite opcional (`legacy-sqlite`):**
   - Em `rust-core/Cargo.toml`, a feature padrão é vazia (`default = []`), enquanto `legacy-sqlite = ["dep:rusqlite"]` habilita `CampusEngine`, `db.rs`, `repository/*` e as migrações `001` a `005` com `rusqlite` (`bundled`).
   - O build mobile padrão compila sem SQLite embarcado para manter o binário enxuto e o armazenamento unificado entre plataformas.
2. **Persistência de produção nos clientes móveis:**
   - **Android:** `CampusEngineBridgeRepository` delega ao `InMemoryCampusRepository`, que grava o estado acadêmico em `campus_ufop_state.json` (no diretório interno privado `context.filesDir`) com fila de escrita coalescente e criptografia **AES-256-GCM**. Esse modelo também garante funcionamento autônomo em previews e testes JVM mesmo sem `.so` nativo carregado.
   - **iOS:** `CampusStore` (`@Observable` em `CoreFFI/CampusCoreBridge.swift`) mantém estado reativo, preferências e persistência local equivalente no sandbox do app, com fallback seguro quando o `CampusCoreFFI.xcframework` não está presente no ambiente de compilação SPM.
3. **Dados institucionais embarcados:**
   - Bases vetoriais e plantas do mapa 2D são embutidas diretamente no binário Rust via `include_str!` (`rust-core/src/domain/map/assets.rs`).
   - Catálogos de matrizes curriculares, alocação de salas e horários de ônibus ficam empacotados em `android-app/app/src/main/assets/` e são copiados para `ios-app/CampusUFOP/Resources/Data/` no build iOS.

> [!IMPORTANT]
> Qualquer alteração no estado persistido no Android notifica automaticamente os widgets de tela inicial por meio do `CampusRepositoryHolder`, garantindo atualização consistente fora do processo principal da UI.

---

## Os 4 Pilares Funcionais

A experiência acadêmica é estruturada em torno de quatro pilares sincronizados entre Android e iOS:

| Pilar | Núcleo / Asset Compartilhado | Android (`android-app`) | iOS (`ios-app`) |
| :--- | :--- | :--- | :--- |
| **Grade Dinâmica** (Progresso e pré-requisitos) | `rust-core/src/domain/curriculum_grid.rs` | `core/curriculum/DynamicCurriculumGrid.kt` + `ui/curriculum/DynamicCurriculumGridScreen.kt` | `Core/Curriculum/DynamicCurriculumGrid.swift` + `Features/Curriculum/DynamicCurriculumGridView.swift` |
| **Matriz Curricular** (54 cursos UFOP) | `android-app/app/src/main/assets/ufop_matrizes_2026_2.json` (+ `ufop_matrizes_antigas.json`) | `core/curriculum/UfopCurriculumCatalog.kt` + `ui/curriculum/CurriculumMatrixScreen.kt` | `Core/Curriculum/UfopCatalogs.swift` + `Features/Curriculum/CurriculumMatrixView.swift` |
| **Grade Semanal** (Turmas matriculadas) | `rust-core/src/domain/timetable.rs` + `grade_codec.rs` | `ui/timetable/TimetableModalScreen.kt` | `Features/Timetable/TimetableGridView.swift` |
| **Mapa 2D Offline** (Plantas e ocupação) | `rust-core/assets/map_data/` + `domain/map/` + `ffi/map_engine.rs` | `core/map/` + `ui/map/CampusMapScreen.kt` | `Core/Map/` + `Features/Map/CampusMapScreenView.swift` |

---

## Princípios de Paridade Android ↔ iOS

Para evitar divergência entre as duas plataformas nativas, o projeto adota regras rígidas de paridade:

- **Contratos e modelos alinhados:** Estruturas de domínio em `core/ffi/` (Android) e `CoreFFI/` (iOS) espelham os mesmos tipos, fluxos de check-in (`ATTENDING`, `ABSENT`, `CANCELLED`), formatos de exportação (`.ufopgrade`, `.ufopbackup`, QR `UFOPG1:`) e regras de cálculo.
- **Sincronia obrigatória do FFI:** Modificações em `rust-core/src/ffi/` ou `rust-core/src/models.rs` exigem regenerar os bindings Kotlin e Swift juntos por meio de `.\scripts\sync-uniffi-bindings.ps1`.
- **Catálogo único de dados UFOP:** Os JSONs oficiais residem em `android-app/app/src/main/assets/` e são consumidos pelo iOS durante a geração do projeto/IPA.
- **Idioma e acessibilidade consistentes:** Toda a interface é redigida em português brasileiro claro (sem expor identificadores internos) e respeita alvos táteis mínimos de `48dp` no Compose (`minimumInteractiveComponentSize()`) e rótulos/hierarquia VoiceOver equivalentes no SwiftUI.

> [!TIP]
> Para localizar rapidamente pares Android/iOS/Rust relacionados a uma funcionalidade sem ler arquivos extensos, utilize `.\scripts\dev-context.ps1 -Parity <termo>`.

---

## Próximas Leituras

- [Rust Core & UniFFI](rust-e-uniffi.md) — Módulos do núcleo, migrações SQLite `001`–`005` e sincronismo de bindings.
- [Clientes Android & iOS](android-e-ios.md) — Ambiente de build, testes, empacotamento e armadilhas de UI/IHC.
- [Pipeline de Mapa & Dados](mapa-e-dados.md) — GeoJSON, plantas internas, matrizes curriculares, salas e ônibus.
- [Guia de Contribuição](contribuindo.md) — Fluxo de branches, versionamento, privacidade e matriz de verificação.
- [Introdução ao Guia](../introducao.md) — Visão geral para estudantes e usuários finais.

# Rust Core & UniFFI

O diretório `rust-core/` abriga a crate `campus_core`, responsável pelas regras acadêmicas compartilhadas, parsers institucionais, codec de compartilhamento de grade, motor de mapa 2D offline e exposição via **UniFFI** para Kotlin e Swift.

---

## Configuração da Crate e Features (`rust-core/Cargo.toml`)

A crate é configurada no workspace raiz (`Cargo.toml`) e em `rust-core/Cargo.toml` com as seguintes características:

- **Edição:** Rust `2024`.
- **Tipos de alvo (`crate-type`):** `["lib", "cdylib", "staticlib"]` (atende testes de workspace, biblioteca dinâmica `.so`/`.dll` para Android/host e biblioteca estática `.a` para o XCFramework do iOS).
- **Binário auxiliar:** `uniffi-bindgen` (`src/bin/uniffi-bindgen.rs`), permitindo gerar bindings diretamente via Cargo sem depender de instalação global.
- **Features:**
  - `default = []`: build mobile padrão sem SQLite, expondo `CampusMapEngine`, `academic_tools` e `calculate_max_absences`.
  - `legacy-sqlite = ["dep:rusqlite"]`: habilita `rusqlite = "0.32"` (com `features = ["bundled"]`), o gerenciador `db.rs`, o módulo `repository/*` e o objeto UniFFI `CampusEngine`.
- **Principais dependências:** `uniffi = "0.28"`, `serde` / `serde_json`, `geojson`, `geo`, `rstar` (indexação espacial R-tree), `chrono` / `chrono-tz`, `flate2`, `base64`, `unicode-normalization`, `regex-lite` e `thiserror`.

---

## Migrações SQLite (`001` a `005`)

Quando compilado com `--features legacy-sqlite`, o módulo `rust-core/src/db.rs` executa de forma idempotente as cinco migrações embarcadas a partir de `rust-core/migrations/`:

| Arquivo | Escopo da Migração |
| :--- | :--- |
| `001_initial_schema.sql` | Schema relacional base: `departments`, `courses`, `schedule_slots`, `class_sessions`, `commitments` e `assessments`, com chaves estrangeiras e índices por data/semestre. |
| `002_seed_ufop_2026_2.sql` | Dados semente do semestre `2026.2` (disciplinas iniciais, slots semanais, sessões de aula, compromissos e avaliações). |
| `003_sprint2_ufop_scale.sql` | Tabelas `campuses` (Ouro Preto — Morro do Cruzeiro, Mariana — ICHS e João Monlevade — ICEA) e `academic_calendar_events`. |
| `004_sprint3_course_templates.sql` | Catálogo de templates curriculares pré-carregados (`tpl_bcc_decom`, `tpl_ec_decsi`, `tpl_eng_basico`). |
| `005_sprint13_official_calendars.sql` | Calendários acadêmicos oficiais da UFOP (`2026.2`, `2027.1` e `2027.2`). |

> [!NOTE]
> `Database` (`rust-core/src/db.rs`) oferece os construtores `open`, `open_empty`, `open_in_memory` e `open_in_memory_empty`, protegidos por `Mutex<Connection>`.

---

## Módulos de Domínio (`rust-core/src/domain/`)

| Módulo | Responsabilidade Principal |
| :--- | :--- |
| `attendance.rs` | Implementa o limite oficial de 25% de faltas da UFOP em horas-aula de 50 minutos (`calculate_max_absences`) e o somatório de ausências (`compute_current_absences`). |
| `agenda.rs` | Validação de datas ISO (`YYYY-MM-DD`), cálculo de dia da semana pelo algoritmo de Sakamoto (`1=SEG .. 7=DOM`), pílulas diárias e formatação por extenso em PT-BR (`format_pt_br_full_date`). |
| `timetable.rs` | Constantes da grade horária (`TIMETABLE_WEEKDAYS` de `SEG` a `SEX`, `DEFAULT_TIMETABLE_BANDS` `08:00–09:40`, `10:00–11:40`, `14:00–15:00`) e formatação de título semanal. |
| `curriculum_grid.rs` | Avaliação de status de disciplinas, desbloqueio por pré-requisitos/carga horária, conclusão em lote de períodos e resumo de progresso da Grade Dinâmica. |
| `grade_codec.rs` | Serialização compacta para QR Code (`UFOPG1:` com compressão `flate2` + `base64`) e arquivos `.ufopgrade`, além de sanitização de nomes de arquivo. |
| `parsers.rs` | Parsers puros para Atestado de Matrícula, Plano de Ensino (com detecção automática), Histórico Escolar (com cálculo de CRE) e Calendário Acadêmico. |
| `text_normalizer.rs` | Normalização PT-BR UFOP, remoção de diacríticos, formatação de títulos de avaliações, extração de sigla de departamento e fallback de códigos de disciplina. |
| `map/` | Motor vetorial 2D offline: `assets.rs`, `projection.rs`, `spatial.rs`, `render.rs`, `search.rs`, `occupancy.rs`, `resolver.rs`, `simplify.rs`, `overlay/`, `types.rs` e `tests.rs`. |

### Regra de Faltas de 25% (`attendance.rs`)

No padrão da UFOP, cada hora de carga horária equivale a $\frac{60}{50} = 1{,}2$ hora-aula, logo 25% dessa carga em horas-aula resulta na fórmula inteira implementada em `calculate_max_absences`:

```rust
pub const fn calculate_max_absences(workload_hours: u32) -> u32 {
    (workload_hours * 3) / 10
}
```

Exemplos de referência validados em testes unitários:

| Carga Horária | Limite de Faltas Permitidas |
| :--- | :--- |
| `30 h` | `9` faltas |
| `60 h` | `18` faltas |
| `90 h` | `27` faltas |

Na contabilização (`compute_current_absences`), apenas o acumulado manual somado aos pesos das sessões marcadas como `ABSENT` entra na conta; aulas marcadas como `CANCELLED` nunca acrescentam falta.

---

## API FFI (`CampusMapEngine`, `academic_tools` e `CampusEngine`)

A interface UniFFI está organizada em `rust-core/src/ffi/` e expõe tipos compartilhados definidos em `rust-core/src/models.rs`:

- **`CampusError` (`ffi/mod.rs`):** Enum com `#[uniffi(flat_error)]` contendo as variantes `Database(String)`, `NotFound(String)` e `InvalidInput(String)`.
- **`CampusMapEngine` (`ffi/map_engine.rs`):**
  - Construtores: `new_bundled()`, `load_with_overlays(base_geojson, overlays_geojson)` e `load_with_overlays_and_occupancy(...)`.
  - Consultas e interação: `list_campuses`, `get_active_campus_id`, `set_active_campus`, `get_feature`, `hit_test`, `get_camera_focus`, `search`, `resolve_meeting`, `get_room_occupancy`, `list_building_occupancy` e `get_render_batch`.
  - Função livre `validate_overlay(base_geojson, overlay_geojson)` para validar novos mapas internos sem carregá-los no motor principal.
- **Funções acadêmicas puras (`ffi/academic_tools.rs`):** Exportam via `#[uniffi::export]` os utilitários de `.ufopgrade`/QR, normalização PT-BR, avaliação da Grade Dinâmica e os parsers de documentos UFOP consumidos diretamente pelo Android e pelo iOS.
- **`CampusEngine` (`ffi/campus_engine.rs`, sob `legacy-sqlite`):** Expõe operações CRUD de agenda, check-in, disciplinas, grade semanal, busca e restauração apoiadas no SQLite.

---

## Sincronismo de Bindings UniFFI (`sync-uniffi-bindings.ps1`)

Sempre que `rust-core/src/ffi/`, `rust-core/src/models.rs` ou `rust-core/uniffi.toml` forem alterados, os bindings Kotlin e Swift **devem ser regenerados juntos** para manter paridade absoluta entre Android e iOS:

```powershell
.\scripts\sync-uniffi-bindings.ps1
```

O script:
1. Configura automaticamente o ambiente MSVC (`vcvars64.bat`) no Windows se `link.exe` não estiver no `PATH`.
2. Compila `campus_core` para o host (`cargo build -p campus_core`).
3. Executa `uniffi-bindgen` (ou `cargo run -p campus_core --bin uniffi-bindgen`) com `rust-core/uniffi.toml`.
4. Atualiza `android-app/app/src/main/java/br/ufop/campus/core/uniffi/campus_core.kt` e os arquivos em `ios-app/CampusUFOP/CoreFFI/Generated/` (`CampusCoreFFI.swift`, `CampusCoreFFIFFI.h`, `CampusCoreFFIFFI.modulemap`).

Para auditar em modo somente leitura se há *drift* entre o código Rust e os bindings versionados (comportamento executado também pelo CI):

```powershell
.\scripts\sync-uniffi-bindings.ps1 -CheckOnly
```

> [!WARNING]
> Nunca edite manualmente `campus_core.kt` ou os arquivos dentro de `ios-app/CampusUFOP/CoreFFI/Generated/`. Toda modificação deve ocorrer em `rust-core` e ser propagada via `sync-uniffi-bindings.ps1`.

---

## Verificação do Núcleo Rust (`verify-core.ps1`)

Para validar formatação, lint estrito e toda a suíte de testes do workspace Rust:

```powershell
.\scripts\verify-core.ps1
```

Ou em modo compacto (imprime apenas resumo ou os últimos erros em caso de falha):

```powershell
.\scripts\verify-core.ps1 -Quiet
```

O script executa em sequência:
1. `cargo fmt --all -- --check`
2. `cargo clippy --workspace --all-targets -- -D warnings`
3. `cargo test --workspace`

> [!TIP]
> Para compilar também o caminho opcional SQLite em verificações manuais, utilize `cargo test --workspace --features legacy-sqlite`. No CI Linux (`ci-quality.yml`), o job `rust-quality` executa os testes com e sem `--no-default-features` e valida os bindings Kotlin e Swift.

---

## Próximas Leituras

- [Arquitetura do Sistema](arquitetura.md) — Visão geral das camadas e design offline-first.
- [Clientes Android & iOS](android-e-ios.md) — Compilação nativa (`cargo-ndk`, XCFramework) e integração nos apps.
- [Pipeline de Mapa & Dados](mapa-e-dados.md) — Estrutura de `rust-core/assets/map_data/` e validação com `check-map-assets.ps1`.
- [Guia de Contribuição](contribuindo.md) — Matriz completa de verificação e fluxo de branches.

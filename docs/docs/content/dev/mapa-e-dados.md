# Pipeline de Mapa 2D & Dados Institucionais

O **Vida Acadêmica** embarca bases geográficas, plantas internas, matrizes curriculares, alocações de salas e horários de ônibus diretamente no aplicativo para funcionar 100% offline. Esta página documenta onde vivem os arquivos canônicos, como os pipelines Python/Rust os processam e como validá-los.

---

## Pipeline do Mapa 2D Offline (`rust-core/assets/map_data/`)

Toda a base cartográfica e de ocupação de salas do mapa 2D fica sob `rust-core/assets/map_data/` e é embutida em tempo de compilação pelo módulo `rust-core/src/domain/map/assets.rs` usando `include_str!`.

### Estrutura dos Assets de Mapa

| Caminho relativo em `rust-core/assets/map_data/` | Papel |
| :--- | :--- |
| `maps/campus_manifest.json` | Manifesto declarativo (`schema_version: "2.0.0"`) com os 4 campi (`OP_MC`, `JM_ICEA`, `MA_ICHS`, `MA_ICSA`), suas bases GeoJSON, arquivos de ocupação e overlays internos. |
| `maps/morro_do_cruzeiro.geojson` | Base vetorial do Campus Ouro Preto — Morro do Cruzeiro (`OP_MC`). |
| `maps/icea_joao_monlevade.geojson` | Base vetorial do Campus João Monlevade — ICEA (`JM_ICEA`). |
| `maps/ichs_mariana.geojson` | Base vetorial do Campus Mariana — ICHS (`MA_ICHS`). |
| `maps/icsa_mariana.geojson` | Base vetorial do Campus Mariana — ICSA (`MA_ICSA`). |
| `maps/indoor/EM.geojson` | Planta interna da Escola de Minas (`status: "partial_floorplan"`, andar `1` mapeado e `0` provisório). |
| `maps/indoor/ICEB.geojson` | Planta interna do ICEB (`status: "provisional"`, andares `0` e `1`). |
| `maps/indoor/BSA.geojson` | Planta interna do Bloco de Salas de Aula (`status: "provisional"`, andares `0` e `1`). |
| `maps/indoor/TEMPLATE_building_overlay.geojson` | Modelo de referência para criação de novos overlays indoor GeoJSON. |
| `schedule/occupancy_2026_2.json` | Ocupação semestral de salas usada para consulta por horário em Ouro Preto e João Monlevade. |
| `schema/map_schema_contract.json` | Contrato de schema e aliases oficiais reconhecidos pelo resolvedor de locais do Atestado UFOP. |
| `schema/test_schedule_resolutions_2026_2.json` | Casos de referência para testes de resolução de salas e horários. |

### Validação de Assets e Recompilação Nativa

Após editar qualquer arquivo em `rust-core/assets/map_data/` (ou `rust-core/src/domain/map/`):

1. Execute a suíte Rust e o validador de mapa:

```powershell
.\scripts\verify-core.ps1
.\scripts\check-map-assets.ps1
```

O script `check-map-assets.ps1` valida sintaxe JSON/GeoJSON estrita em todos os arquivos sob `map_data/`, confere paridade entre `campus_manifest.json` ↔ disco ↔ `assets.rs`, verifica higiene de privacidade e bindings UniFFI. Use `-StrictNative` quando quiser exigir que os binários `libcampus_core.so` em `jniLibs/` estejam mais recentes que os assets:

```powershell
.\scripts\check-map-assets.ps1 -StrictNative
```

2. Recompile as bibliotecas nativas Android antes de gerar um novo APK (pois os GeoJSONs são compilados dentro da `.so`):

```powershell
.\scripts\build-android-ffi.ps1
```

> [!TIP]
> Para testar novos overlays GeoJSON antes de integrá-los ao manifesto, o motor Rust expõe `validate_overlay(base_geojson, overlay_geojson)` em `CampusMapEngine` / `ffi/map_engine.rs`.

---

## Pipeline de Matrizes Curriculares (54 Cursos UFOP)

Os catálogos curriculares são mantidos em JSON compacto dentro de `android-app/app/src/main/assets/` e compartilhados com o cliente iOS no empacotamento (`ios-app/CampusUFOP/Resources/Data/`).

### 1. Matrizes Atuais (`ufop_matrizes_2026_2.json`)

- **Script gerador:** `scripts/build_ufop_curriculum_asset.py`
- **Entrada:** painel consolidado da PROGRAD e PDFs oficiais individuais das matrizes (configuráveis via variáveis de ambiente `UFOP_SUMMARY_PDF` e `UFOP_MATRICES_DIR`, usando `~/Downloads` por padrão).
- **Dependência:** `pdfplumber`.
- **Saída:** `android-app/app/src/main/assets/ufop_matrizes_2026_2.json`, consolidando os 54 cursos da UFOP com código, carga horária, período sugerido, pré-requisitos e mapeamento para os 48 departamentos da UFOP (`COURSE_PREFIX_TO_DEPT`).

```powershell
python scripts/build_ufop_curriculum_asset.py
```

### 2. Matrizes Históricas / Antigas (`ufop_matrizes_antigas.json`)

- **Script gerador:** `scripts/extract_legacy_matrices_from_xlsx.py`
- **Entrada:** planilha oficial `Matrizes Curriculares UFOP (2026_2).xlsx` (variável `UFOP_MATRICES_XLSX` ou argumento `--xlsx`).
- **Dependências:** nenhuma externa — utiliza apenas biblioteca padrão Python (`zipfile` e `xml.etree.ElementTree`).
- **Saída:** `android-app/app/src/main/assets/ufop_matrizes_antigas.json`, com faixas de vigência por ano/semestre de ingresso e links oficiais de PPCs e equivalências, sem alterar o contrato de `ufop_matrizes_2026_2.json`.

```powershell
python scripts/extract_legacy_matrices_from_xlsx.py --xlsx "caminho\para\planilha.xlsx"
```

---

## Alocação de Salas (`ufop_room_allocations_2026_2.json`)

- **Script gerador:** `scripts/extract-room-allocations.py`
- **Entrada:** 10 PDFs oficiais de alocação de segunda a sexta-feira para **ICEB** e **Bloco de Salas** (diretório configurável via `UFOP_ALLOCATIONS_DIR`, padrão `~/Downloads`).
- **Método:** extração posicional por coordenadas X/Y de *bounding box* com `pdfplumber`, cruzando faixas horárias na margem esquerda com colunas de salas no cabeçalho e códigos de disciplina (`[A-Z]{3}\d{3}[A-Z]?`).
- **Saída:** `android-app/app/src/main/assets/ufop_room_allocations_2026_2.json`, consumido pelo catálogo `UfopRoomAllocationCatalog` (Android) e pelo `CampusStore` (iOS) para exibir salas associadas às disciplinas e alimentar a consulta de salas livres.

```powershell
python scripts/extract-room-allocations.py
```

---

## Horários de Ônibus (`ufop_bus_schedules.json`)

- **Script gerador / validador:** `scripts/fetch-bus-schedules.py`
- **Fontes oficiais consultadas:**
  - **Consórcio Rota Real:** 12 linhas urbanas de Ouro Preto (linhas `01` a `12`).
  - **Transcotta:** 2 linhas intermunicipais (`25` Mariana ↔ Ouro Preto e `26` Mariana ↔ Saramenha).
- **Estimativa de passagem intermediária:** utiliza coordenadas reais WGS84 dos pontos de parada (`STOP_DEFINITIONS`) e tempos de percurso via OSRM (`router.project-osrm.org`), gerando horários estimados (`~HH:MM`) quando o estudante seleciona um ponto intermediário.
- **Saídas sincronizadas:** o script grava **dois arquivos idênticos** no repositório:
  - `android-app/app/src/main/assets/ufop_bus_schedules.json` (embarcado no app Android e copiado para o iOS no build).
  - `docs/data/ufop_bus_schedules.json` (servido no GitHub Pages para atualização opcional sob demanda no aplicativo).

```powershell
python scripts/fetch-bus-schedules.py
```

> [!IMPORTANT]
> Nunca edite manualmente apenas um dos dois arquivos `ufop_bus_schedules.json`. Sempre atualize ambos via `scripts/fetch-bus-schedules.py` e valide a sintaxe Python com `python -m py_compile scripts/*.py` (ou via `verify-all.ps1`).

---

## Próximas Leituras

- [Arquitetura do Sistema](arquitetura.md) — Como os 4 pilares consomem esses dados no Android e iOS.
- [Rust Core & UniFFI](rust-e-uniffi.md) — Detalhes internos de `domain/map/` e `CampusMapEngine`.
- [Recursos do App](../usuario/recursos.md) — Como Mapa 2D, Matriz, Grade Dinâmica e Ônibus aparecem para o estudante.
- [Guia de Contribuição](contribuindo.md) — Checklist de verificação e privacidade em scripts Python.

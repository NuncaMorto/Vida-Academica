# Diretrizes de Design & Arquitetura de UX/IA — Vida Acadêmica (`v1.0`)

Documento canônico de governança visual e de arquitetura de informação para evoluções do **Vida Acadêmica** em **Android (Jetpack Compose)** e **iOS (SwiftUI)**.

---

## 1. Arquitetura de Informação — 5 Pilares Canônicos (Opção A)

A navegação principal opera sobre **5 contextos estáveis por tarefa (*Jobs-to-be-Done*)** na barra flutuante (cápsula arrastável / ilha lateral em telas largas + atalhos `Ctrl+1..5` / `Cmd+1..5`):

| # | Pilar | Pergunta que responde | Conteúdo Canônico |
| :---: | :--- | :--- | :--- |
| **1** | **Hoje** | *"O que importa agora?"* | Timeline do dia, próxima aula / em andamento, compromissos, radar discreto de prazos urgentes (hoje/amanhã) e pílula de clima/campus. |
| **2** | **Estudos** | *"Como vai meu semestre atual?"* | Seletor segmentado limpo: **Matérias** (faltas, notas, detalhe), **Atividades** (provas e trabalhos) e **Grade** (grade semanal, comparação, QR Code e deep link `.ufopgrade`). |
| **3** | **Campus** | *"Como me localizar e circular na UFOP?"* | Mapa 2D offline + andares, Salas Livres agora, Ônibus (Ouro Preto & Mariana) e hub elástico para futuros utilitários de campus. |
| **4** | **Curso** | *"Quanto falta para me formar?"* | Progresso, CRE, importação de histórico PDF, **Grade Dinâmica** (pré-requisitos em tela cheia), **Matriz Curricular** (54 cursos UFOP) e **Calendário Acadêmico**. |
| **5** | **Perfil** | *"Como ajusto minha conta e o app?"* | Identidade estudantil, campus padrão e lista hierárquica agrupada (`CampusGroupedList`) para Ajustes/Aparência/Acessibilidade/Segurança, Backup, Atualizações, FAQ/Feedback e **Sair da conta** no rodapé. |

### Mapa de Endereço Canônico Único

| Funcionalidade | Endereço Canônico Único | Atalhos Contextuais Permitidos | Proibido Duplicar Em |
| :--- | :--- | :--- | :--- |
| **Aulas do dia & Check-in** | `Hoje` | — | Outras abas |
| **Matérias do semestre** | `Estudos → Matérias` | Toque na aula em `Hoje` abre detalhe | `Hoje`, `Curso` |
| **Provas e Trabalhos** | `Estudos → Atividades` | Radar discreto de hoje/amanhã em `Hoje` | Lista completa em `Hoje` |
| **Grade Semanal + QR Code** | `Estudos → Grade` | Deep link `.ufopgrade` abre `Estudos → Grade` | `Perfil`, `Curso` |
| **Mapa 2D, Salas Livres & Ônibus** | `Campus` | Botão *"Ver no mapa"* em aula/disciplina | `Hoje`, `Estudos` |
| **Progresso, CRE & Histórico PDF** | `Curso` | — | `Perfil` |
| **Grade Dinâmica (Pré-requisitos)** | `Curso → Grade Dinâmica` (modal full-screen Android e iOS) | — | `Perfil`, inline em scroll |
| **Matriz Curricular (54 cursos)** | `Curso → Matriz Curricular` | — | `Estudos`, `Perfil` |
| **Calendário Acadêmico** | `Curso → Calendário` | Eventos próximos contextuais | `Perfil`, card fixo na 1ª dobra de `Hoje` |
| **Ajustes, Backup, Atualizações, FAQ, Sair** | `Perfil` (navegação hierárquica + rodapé raiz para *Sair*) | — | Subtabs horizontais, dentro do `FAQ` |

---

## 2. Portão Anti-TikTok (Alocação de Novas Funções)

Toda função proposta deve passar pelas **2 etapas abaixo** antes de receber interface:

### Etapa 1 — Matriz Frequência × Urgência

| Quadrante | Critério | Onde a função DEVE morar | Exemplos |
| :--- | :--- | :--- | :--- |
| **Q1 · Alta Frequência + Alta Urgência** | Uso diário / decide o próximo passo | **Camada 1** (raiz da aba, 1 toque) | Aulas de hoje, Próxima aula, Prazos urgentes, Salas livres, Ônibus agora |
| **Q2 · Alta Frequência + Baixa Urgência** | Consultado várias vezes na semana | **Camada 1.5 / Sub-vista limpa** (1–2 toques) | Lista de matérias, Atividades, Grade semanal |
| **Q3 · Baixa Frequência + Alta Urgência** | Raro, mas crítico quando precisa | **Camada 2 (Sheet / Hub / Menu `⋯`)** (2 toques) | QR da grade, Importar PDF, Filtros avançados, Calendário acadêmico, Trancar app |
| **Q4 · Baixa Frequência + Baixa Urgência** | Consultas eventuais ou de nicho | **Camada 3 (Subtela em `Curso` ou `Perfil`)** (2–3 toques) | Matriz dos 54 cursos, Backup JSON, FAQ, Notas de versão, Tema/Acessibilidade |

### Etapa 2 — Checklist das 5 Regras de Densidade Visual
1. **Regra do Endereço Único:** Toda função tem exatamente *1* lar canônico. Não criar cards duplicados entre abas.
2. **Orçamento da Primeira Dobra (≤ 35–40%):** Cabeçalhos, filtros e controles nunca podem empurrar o conteúdo principal para baixo de 35–40% da altura visível (máximo 2 blocos acima do conteúdo em `Hoje`; busca + botão `Filtros (N)` compacto em `Estudos`).
3. **Máximo 1 Ação Primária por Tela:** Nunca colocar dois botões de destaque competindo na mesma dobra.
4. **Regra dos 3 Controles:** Barras de ferramentas e linhas de chips visíveis expõem no máximo **3 controles simultâneos** (ex.: `Salas livres`, `Ônibus`, `Filtros ▾` no Mapa; máx. 3 ações + `CampusOverflowMenu` `⋯` nas toolbars).
5. **Silêncio por Padrão:** Banners nunca empilham — `CampusBannerHost` exibe no máximo **1 banner simultâneo** priorizado (`ERROR > WARNING > INFO`).

---

## 3. Design System Modular & Tokens (SSOT)

### Contrato Único — `design-tokens/tokens.json`
- **Spacing:** `xs=4`, `sm=8`, `md=12`, `lg=16`, `xl=20`, `xxl=24`, `section=28` (dp/pt)
- **Radius:** `chip=999`, `control=16`, `card=24`, `grouped=26`, `sheet=30` (dp/pt)
- **Typography:** Família `Onest` (`tabularNums` / `tnum` obrigatório para horários, faltas, CRE e créditos); `.font(.system(...))` é **proibido** em `ios-app/CampusUFOP/Features/`.
- **Limits:** `maxSimultaneousBanners=1`, `maxVisibleToolbarActions=3`, `minTouchTarget=48`, `largeTouchTarget=56`, `compactControlHeight=36`, `maxPageHeaderTrailingActions=1`.
- **Semantic Status:** `success` (`#2E7D32` / `#81C784`), `warning` (`#EF6C00` / `#FFB74D`), `danger` (`#C62828` / `#EF9A9A`), `info` (`#1D4ED8` / `#60A5FA`).

### Catálogo Espelhado de Primitivos

| Módulo | Android (`br.ufop.campus.ui.designsystem`) | iOS (`ios-app/CampusUFOP/DesignSystem`) | Responsabilidade |
| :--- | :--- | :--- | :--- |
| **Tokens** | `CampusSpacing.kt` (`CampusSpacing`, `CampusRadius`, `CampusLimits`) | `CampusTokens.swift` (`CampusSpacing`, `CampusRadius`, `CampusLimits`, `CampusTypography`, `CampusSemanticColors`, `CampusMapPaletteTokens`) | Espaçamentos, raios, limites, ícones e paleta semântica |
| **Header** | `CampusPageHeader.kt` | `CampusPageHeader.swift` | Título editorial, subtítulo opcional, máx. 1 ação trailing |
| **Filtros** | `CampusFilterComponents.kt` (`CampusFilterBar`, `CampusFilterChip`) | `CampusFilterComponents.swift` (`CampusFilterBar`, `CampusFilterChip`) | Chips unificados com alvo tátil `>= 48dp` / `48pt` |
| **Banners** | `CampusBannerHost.kt` | `CampusBannerHost.swift` | Fila priorizada exibindo no máximo 1 banner simultâneo |
| **Superfícies** | `CampusSurfaceComponents.kt` (`CampusSurfaceCard`, `CampusGroupedList`, `CampusMetricTile`) | `CampusSurfaceComponents.swift` (`CampusSurfaceCard`, `CampusGroupedList`, `CampusMetricTile`) | Cartões tonais, listas agrupadas e KPIs tabulares |
| **Bottom Sheets** | `CampusSheetScaffold.kt` | `CampusSheetScaffold.swift` | Estrutura padronizada com handle, cabeçalho, botão fechar `>= 48dp` e rodapé |
| **Overflow** | `CampusOverflowMenu.kt` | `CampusOverflowMenu.swift` | Menu `⋯` e particionamento em até 3 ações visíveis |
| **Empty State** | `CampusEmptyState.kt` | `CampusEmptyState.swift` | Ícone tonal discreto, título calmo e ação única opcional |

### Guardrails Técnicos Obrigatórios
- **iOS Zero-Leak:** **0** ocorrências de `.font(.system(` e **0** ocorrências de `Color(hex:` em `ios-app/CampusUFOP/Features/`. Usar `CampusTheme.font`, `CampusTheme.tabularFont`, `CampusTheme.iconFont` e `CampusSemanticColors`.
- **Isolamento do Widget iOS:** `CampusTheme.swift` é compilado pelo `VidaAcademicaWidgetExtension` e **não pode** referenciar tipos de `DesignSystem/`.
- **Acessibilidade & Compose:** Alvos táteis `>= 48dp` (`minimumInteractiveComponentSize()` sem inflar altura visual fora do modo de alvos grandes); rótulos/traits VoiceOver no SwiftUI; suporte completo a Alto Contraste (WCAG AAA) e `reduceMotion`; **nunca** usar `LazyVerticalGrid` com spans dinâmicos alternando bloco/barra.
- **Modularidade (Anti-"God Views"):** Evitar novos arquivos de UI acima de **600–700 linhas**; separar estado/filtros, listas/cards e sheets/diálogos em submódulos coesos no mesmo pacote/pasta.

---

## 4. Template de Issue para Novas Funções Pré-`v1.0`

```markdown
### 1. Job-to-be-Done (Problema Real do Estudante)
Quando [situação no campus/semestre], quero [ação], para conseguir [resultado].

### 2. Classificação no Portão Anti-TikTok
- **Pilar Canônico:** [ ] Hoje | [ ] Estudos | [ ] Campus | [ ] Curso | [ ] Perfil
- **Quadrante (Frequência × Urgência):** [ ] Q1 (1 toque) | [ ] Q2 (Sub-vista) | [ ] Q3 (Sheet/Hub) | [ ] Q4 (Subtela/Ajustes)
- **Superfície de Entrada:** (ex.: Card no Hub `Campus`, item em `Curso`, ação no menu `⋯` de `Estudos`)

### 3. Guardrails de Design Calmo
- [ ] Não cria ponto de entrada duplicado em outra aba
- [ ] Mantém a primeira dobra abaixo de 35–40% de controles e no máx. 3 controles/ações visíveis
- [ ] Usa apenas tokens de `design-tokens/tokens.json` e primitivos de `ui/designsystem/` (Android) + `DesignSystem/` (iOS)
- [ ] Zero `.font(.system(` e zero `Color(hex:` em `ios-app/CampusUFOP/Features/`
- [ ] Paridade planejada para Android + iOS (incluindo alvo tátil `>= 48dp` e VoiceOver/TalkBack)
```

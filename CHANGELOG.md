# Changelog & Patch Notes — Vida Acadêmica

> **Aviso de Independência:** Aplicativo independente, desenvolvido por estudantes sob licença **GNU GPLv3** e sem qualquer vínculo oficial, endosso ou afiliação com a Universidade Federal de Ouro Preto (UFOP).

Todas as compilações instaláveis (Android `.apk` e iOS `.ipa` não assinado) ficam disponíveis na página de [Releases do repositório](https://github.com/NuncaMorto/Vida-Academica/releases).

> **Sobre os formatos distribuídos:**
> - **Android (`Vida-Academica-vX.Y.Z-debug.apk`):** APK direto para instalação no Android 8.0+.
> - **iOS (`Vida-Academica-vX.Y.Z-unsigned.ipa`):** IPA compilado sem assinatura paga da Apple; instalável via AltStore, SideStore, Sideloadly, TrollStore ou Xcode.

---

## v1.9.40 — Redesign Visual Rodada 3 (Opção A · Android & iOS) & Sistema de Movimento 120Hz

- **Android (`1.9.40` · Beta) & iOS (`1.9.40`):**
  - **Novo sistema visual Editorial Calibrado (Opção A · 100% do app):** superfícies limpas (`surface1`) com micro-tinta sutil nas 11 paletas oficiais (Claro e Escuro Warm Charcoal), raios concêntricos padronizados (`20/12/28`), listas agrupadas sem linhas divisórias `1px`, ícones leves soltos (sem quadradinhos coloridos de fundo) e eliminação do excesso de pílulas.
  - **Entrada, Hoje & Campus:** tela de Boas-vindas com o medalhão oficial do app, Tour Guiado enxuto em 4 etapas, aba **Hoje** mais calma (card de férias compacto e lista de calendário limpa) e **Mapa 2D / Ônibus** com horários tabulares e seção *Favoritas* destacada.
  - **Estudos, Grade Semanal & Compartilhamento QR:** lista agrupada de matérias limpa, correção de cor do CTA em *Editar/Adicionar horário* respeitando o tema ativo, Grade Semanal sem caixas cinzas em horários livres (com barra lateral de `3dp` por departamento) e novo sheet **Compartilhar grade** (`Enviar minha grade | Importar de amigo`) exibindo o **QR Code ao vivo** direto na tela.
  - **Curso, Métricas/CRE, Matriz, Grade Dinâmica & Planejador:** padronização PT-BR de decimais com vírgula (`5,46`) e períodos (`2026.2`), gráfico de evolução do CRE com coeficientes acima das bolinhas e eliminação de card-dentro-de-card em Matriz, Grade Dinâmica, Regras/Checklist e Planejador.
  - **Perfil, Subtelas, FAQ & Estabilidade:** **Configurações** com prévia da cor do tema ativo, **Personalização**, **Notificações**, **Segurança & Backup** (título sem truncamento e card *Proteção local ativa*), **Acessibilidade**, **Feedback & Suporte**, **Pesquisas da Comunidade**, **Atualizações** e **Ajuda & FAQ** com card *Projeto estudantil independente* limpo, além de sistema de movimento fluido 120 Hz respeitando `reduceMotion`.

<!-- versionCode: 57 -->

---

## v1.9.39 — Hotfix de Toques e Cliques nas Abas (Android 120Hz) & Blindagem de Compartilhamento

- **Android (`1.9.39` · Beta) & iOS (`1.9.39`):**
  - **Hotfix imediato de cliques ignorados nas abas (Android):** removido o consumo de eventos de ponteiro (`consume()`) no container pai das abas não-mapa em `CampusNavigation.kt` introduzido na `v1.9.38`, que cancelava toques com micro-movimento em telas físicas (especialmente 120 Hz) nas abas **Hoje**, **Estudos**, **Curso** e **Perfil**. Adicionado teste de regressão automático proibindo o retorno desse comportamento.
  - **Blindagem no diálogo de compartilhamento da Grade:** protegido o estado de carregamento (`isExportingGrade`) em `try/finally` para impedir travamento do diálogo em caso de erro de exportação.
  - **CI & iOS Xcode 26:** corrigido erro de compilação `Covariant Self` em `SurveyLocalStore` (iOS) e atualizado o workflow `CodeQL` para `v4` com compilação de variante única.

<!-- versionCode: 56 -->

---

## v1.9.38 — Requerimentos UFOP na Grade Dinâmica, Adaptação Curricular & Polimento Visual Rodada 2

- **Android (`1.9.38` · Beta) & iOS (`1.9.38`):**
  - **Quebra de pré-requisito e de carga horária mínima na Grade Dinâmica:** tocar em qualquer disciplina bloqueada (ou segurar em qualquer card) abre o novo painel de **Detalhes e Exceções** permitindo liberar a disciplina por quebra (inclusive bloqueios por carga horária mínima acumulada, como `1200h`/`1500h`), marcar como concluída sem ser removida em cascata e registrar **Quebra de período consecutivo (PC)** e pedidos de **Abertura de vaga ou turma** (com status *Planejado*, *Protocolado* ou *Deferido*).
  - **Adaptação de caráter curricular (reforma de matriz):** reclassifique individualmente disciplinas entre **Obrigatória**, **Eletiva**, **Facultativa** ou **Dispensada** (com opção de contar como pré-requisito) quando uma disciplina mudar de caráter em atualizações de currículo, recalculando o progresso da grade automaticamente.
  - **Regras do Semestre, Aumento de Hora-Aula por Curso & Planejador integrado:** limite regulamentar UFOP aplicado por curso (`32h/sem` padrão, `24h` em Engenharia de Controle e Automação e Engenharia de Produção OP, `34h` em Medicina) com suporte a **Aumento de carga horária semanal** isolado por curso, alerta configurável de **Períodos consecutivos** e **Checklist do 1º Ajuste (Minha UFOP)** agrupado por *Colegiado*, *Departamentos* e *Adaptações de matriz*, sincronizado com o **Planejador Semestral**.
  - **Visual Rodada 2, tela inicial editorial & estabilidade de gestos:** novo acabamento visual em **Hoje**, **Estudos**, **Grade Semanal** (mantendo 5 dias úteis quando não há sábado e enriquecendo salas em grades de amigos), **Mapa**, **Curso** e **Perfil**, onboarding e tour guiado mais fluidos e blindagem contra abertura espontânea ou travamento de modais e pop-ups.

<!-- versionCode: 55 -->

---

## v1.9.37 — Pesquisas da Comunidade (Android & iOS), Aviso de Atualização Aprimorado & Diagnóstico de Erros

- **Android (`1.9.37` · Beta) & iOS (`1.9.37`):**
  - **Pesquisas da Comunidade (Android & iOS):** novas enquetes e consultas anônimas da comunidade UFOP com 1 voto único por estudante (hash SHA-256 local do RA no aparelho — sua matrícula e nome nunca saem do celular), pop-up flutuante estilo notificação *heads-up* descendo do topo da tela com gesto de arrastar para cima e seção dedicada em **Perfil → Pesquisas da Comunidade**.
  - **Notificação de nova atualização muito mais visível e confiável (Android & iOS):** pop-up *heads-up* no topo com destaque de versão (`vAtual → vNova`) e gesto para dispensar sem incomodar novamente na mesma versão, badge persistente na aba **Perfil** e na linha **Atualizações** (inclusive após dispensar o pop-up), checagem automática confiável ao reabrir o app com cache local e suporte completo à detecção de novas versões do GitHub Releases também no iOS.
  - **Relatório sanitizado de falhas na reabertura (Android):** captura local opcional de erros inesperados sem dados acadêmicos ou pessoais, oferecendo envio voluntário ao reabrir o aplicativo para agilizar correções no Beta.

<!-- versionCode: 54 -->

---

## v1.9.36 — Estabilidade Geral, Desempenho na Grade Dinâmica, Modo Escuro & Acessibilidade

- **Android (`1.9.36` · Beta) & iOS (`1.9.36`):**
  - **Estabilidade de dados, persistência e notificações:** removidos fallbacks silenciosos em IDs ausentes, protegida a reimportação do Atestado de Matrícula (preservando faltas, anotações e avaliações), encadeados os lembretes do Cartão ao Vivo para evitar estouro do limite de alarmes do Android e movido o processamento de widgets e atualizações para segundo plano.
  - **Desempenho e fluidez na Grade Dinâmica e Planejador (Android & iOS):** avaliação em lote das disciplinas e processamento fora da tela principal eliminam os engasgos nos toques rápidos da **Grade Dinâmica**; busca de combinações do **Planejador de Semestre** otimizada com ordenação inteligente e limite de busca; leitura de PDFs, fotos de perfil, biometria e senha executadas sem travar a interface.
  - **Teclado, Modo Escuro e Acessibilidade (fonte 1.3×):** corrigidos os formulários em cartões inferiores no Android 10 para manter **Cancelar** e **Salvar** acessíveis acima do teclado; corrigido o contraste da barra de status e dos botões de navegação no **Modo Escuro** (Android 10 e Android 14+); corrigidos cortes visuais com fonte ampliada (`1.3×`) no calendário mensal, no avatar do perfil e em botões de ação.
  - **Alinhamento de dados, Mapa 2D e polimento UX:** **Grade Dinâmica** sincronizada com o histórico de disciplinas aprovadas, horários do **Planejador de Semestre** alinhados à **Grade Semanal** sem cortes de texto, preservação de siglas acadêmicas (como `QA` e `AB`), proteção numérica na câmera do **Mapa 2D** (Android & iOS), abertura no topo da etapa de **Acessibilidade** no onboarding e revisão de rótulos de leitor de tela e pluralização.

<!-- versionCode: 53 -->

---

## v1.9.35 — Gesto de Voltar Sem Piscadas & Predictive Back nos Overlays

- **Android (`1.9.35` · Beta) & iOS (`1.9.35`):**
  - **Fim da piscada ao voltar com gestos no Android:** reestruturada a transição do gesto preditivo (*Predictive Back*) em **Perfil** (`Configurações`, sub-seções, `Feedback`, `Atualizações` e `FAQ`) e em **Curso** (`Métricas & CRE`, `Calendário Acadêmico` e `Importar Documentos PDF`) com *handoff* atômico sincronizado ao `Transition`, eliminando o flash da tela anterior e a dupla animação ao soltar o dedo.
  - **Gesto preditivo contínuo nas telas sobrepostas:** adicionada animação contínua de arraste e retorno suave por gesto de voltar na **Grade Dinâmica**, **Planejador de Semestre** e **Matriz Curricular**.
  - **Transições mais limpas na navegação:** evitado o salto de rolagem ao sair de sub-telas do Perfil e eliminado o flash de 1 frame ao sair da aba **Campus** (Mapa) para outra aba.

<!-- versionCode: 52 -->

---

## v1.9.34 — Hotfix de Toques e Cliques (Atualização Direta pelo App)

- **Android (`1.9.34` · Beta) & iOS (`1.9.34`):**
  - **Atualização consolidada com correção de toques em todas as telas:** inclui integralmente a correção que restaura cliques e toques em botões, cartões e listas das abas **Hoje**, **Estudos**, **Curso**, **Perfil** e nas telas de **Grade Dinâmica**, **Planejador de Semestre** e **Matriz Curricular**, mantendo o isolamento contra vazamento de toque do Mapa 2D.
  - **Incremento de versão (`versionCode 51`):** garante detecção e atualização direta pelo atualizador interno mesmo sobre compilações locais anteriores da `v1.9.33`.

<!-- versionCode: 51 -->

---

## v1.9.33 — Correção de Toques e Cliques em Todas as Abas e Telas

- **Android (`1.9.33` · Beta) & iOS (`1.9.33`):**
  - **Correção imediata de cliques ignorados no Android:** corrigido o problema introduzido na `v1.9.32` que cancelava toques em botões, cards e itens das abas **Hoje**, **Estudos**, **Curso**, **Perfil** e nas telas de **Grade Dinâmica**, **Planejador de Semestre** e **Matriz Curricular** (especialmente perceptível em telas de alta sensibilidade e 120 Hz).
  - **Proteção contra vazamento do Mapa 2D mantida:** a troca entre a aba **Campus** e as demais abas continua isolando toques com segurança para o mapa ao fundo, sem interferir nos gestos dos componentes em primeiro plano.

<!-- versionCode: 50 -->

---

## v1.9.32 — Estabilidade no Mapa, Transições Suaves & Otimizações para Android 10

- **Android (`1.9.32` · Beta) & iOS (`1.9.32`):**
  - **Correção de toque entre Mapa e Estudos & transições suaves (Android):** eliminado o vazamento de toque do Mapa 2D sobre a aba Estudos ao alternar de aba, adicionadas animações fluidas de entrada e saída no Planejador de Semestre, na Grade Dinâmica e na Matriz Curricular, e estabilizada a rotação de tela na Grade Dinâmica.
  - **Aviso de férias integrado na aba Hoje & ícones no FAQ:** o cartão de encerramento do semestre e boas férias com a data de retorno das aulas agora aparece integrado diretamente na aba Hoje, e o FAQ passou a exibir os ícones das tecnologias do app (Android, Kotlin, Rust e Python).
  - **Correções visuais & desempenho em dispositivos mais antigos:** ajustes visuais gerais e otimizações de inicialização e consumo de memória para oferecer abertura mais rápida e navegação estável em aparelhos Android 10 com 4 GB de RAM.

<!-- versionCode: 49 -->

---

## v1.9.31 — Dia de Prova Unificado, Check-in Estável & Animações mais Fluidas

- **Android (`1.9.31` · Beta) & iOS (`1.9.31`):**
  - **Dia de Prova unificado & opção de Substitutiva (Android):** quando uma disciplina tem prova agendada na data, os blocos de horário daquela matéria na Agenda são unificados em um único cartão destacado (`Dia de prova`), com opção dedicada para escolher **Substitutiva** sem somar falta em Disciplinas.
  - **Correção do fechamento do check-in e estabilidade:** eliminada a condição de corrida que fazia o cartão de registro de presença/falta fechar e reabrir em loop ao tocar em **Concluído** ou no botão **X**, além de corrigir o contador de prazos pendentes ao alternar para Estudos → Atividades e proteger filtros/detalhes de Disciplinas contra sobrescrita concorrente.
  - **Animações mais fluidas e menos trabalho na tela principal:** fechamento suave deslizante em todos os cartões inferiores (`ModalBottomSheet`), animações de toque, rotação e pulso executadas na camada gráfica (`graphicsLayer`) sem recomposições por frame, curvas padronizadas na barra de navegação e calendário, itens animados na Agenda e coleta de estado sensível ao ciclo de vida (`collectAsStateWithLifecycle`).

<!-- versionCode: 48 -->

---

## v1.9.30 — Mapa 2D sem Travadas na Troca de Aba & Resposta Instantânea

- **Android (`1.9.30` · Beta) & iOS (`1.9.30`):**
  - **Troca de aba instantânea no Mapa 2D:** o mapa permanece pronto em memória após a primeira abertura (preservando posição, zoom e leitura dos rótulos sob demanda), eliminando travadas, flashes vazios e saltos visuais ao entrar ou sair da aba Campus.
  - **Toque e animações sem atraso:** resposta imediata ao tocar em prédios, salas, pontos de interesse ou no seletor de andares, curvas de animação mais ágeis e sincronizadas entre a barra superior e o cartão de detalhes, além de fechamento estável do cartão sem encolher durante a saída.
  - **Câmera mais obediente ao gesto:** deslizar ou dar zoom com os dedos durante uma aproximação automática interrompe a animação no mesmo instante, sem puxar a câmera de volta.

<!-- versionCode: 47 -->

---

## v1.9.29 — Performance do Mapa 2D, Estabilidade & Animações Fluidas

- **Android (`1.9.29` · Beta) & iOS (`1.9.29`):**
  - **Mapa 2D muito mais rápido e responsivo:** renderização vetorial otimizada com preparo de geometria fora da tela principal, zero alocações extras durante o movimento/zoom, busca instantânea pré-indexada (incluindo estacionamentos, quadras e áreas verdes), toque mais preciso em ícones no zoom geral e foco inteligente respeitando a barra de busca e o cartão inferior.
  - **Animações fluidas por todo o app (com suporte a Reduzir Movimento):** transições suaves entre abas e modos de visualização, entrada e saída macias nos cartões do mapa e banners, toque duplo com zoom suave e pulso breve de destaque no local selecionado, além de barras de progresso animadas, cascata visual na Grade Dinâmica e indicador discreto de aula em andamento.
  - **Estabilidade e fluidez geral:** ações rápidas nas notificações e gravações do Planejador de Semestre mais confiáveis sem travamentos, pré-requisitos do histórico contemplando todos os códigos de dispensa/aproveitamento, compartilhamento de grade/QR Code mais leve e atualização de Agenda e Disciplinas sem recálculos duplicados.

<!-- versionCode: 46 -->

---

## v1.9.28 — Refinamento Visual do Planejador de Semestre

- **Android (`1.9.28` · Beta) & iOS (`1.9.28`):**
  - **Seletores arredondados e aba deslizante no Planejador:** seletores de cenário, status e departamento padronizados em formato pílula, e seletor `Grade | Catálogo` atualizado com cor de destaque e animação elástica de deslize (com gesto de arraste e retorno háptico no Android).
  - **Filtro de turno em menu compacto & combinações alinhadas:** troca dos chips horizontais de turno por um seletor dropdown (`Turno: Todos ▾`) com a mesma altura e largura equilibrada do controle de combinações (`< 1/1 >`), evitando cortes na barra superior da grade.
  - **Catálogo mais limpo e com mais área útil:** barra de busca arredondada com o filtro de horário livre (ao tocar em célula vazia da grade) embutido dentro do próprio campo de busca, e quadros de turma simplificados com foco em nome da disciplina, horários e professor (removendo prédio e vagas por enquanto).

<!-- versionCode: 45 -->

---

## v1.9.27 — Planejador de Semestre (Zeppelin10), Novo Design & Tour em 10 Etapas

- **Android (`1.9.27` · Beta) & iOS (`1.9.27`):**
  - **Planejador de Semestre offline-first (`2026/2` · Zeppelin10):** catálogo oficial dos 48 departamentos (1.988 disciplinas e 3.460 turmas) acessível na aba **Curso**, com múltiplos cenários, grade semanal com mesclagem de blocos, bloqueios pessoais, gerador automático de combinações sem conflito, cruzamento de pré-requisitos com a Grade Dinâmica, botão **Atualizar ofertas** (catálogo consolidado ou consulta ao vivo por departamento) e ação **Aplicar inclusões nas minhas matérias** direto na aba Estudos.
  - **Novo Design System e arquitetura em 5 pilares:** navegação consolidada em *Hoje*, *Estudos*, *Campus*, *Curso* e *Perfil*, primeira dobra mais limpa, importação de Histórico Escolar e Atestado de Matrícula em subseção dedicada (**Importar Documentos (PDF)**) na aba Curso e **Feedback & Suporte** em destaque na raiz do Perfil (com Campus e Backup concentrados em Configurações).
  - **Seletor arrastável em Estudos & Tour Guiado em 10 etapas:** barra superior de Estudos (`Matérias | Atividades | Grade`) com pílula deslizante elástica, gesto contínuo de arraste e feedback háptico, além de Tour Guiado expandido percorrendo as 5 abas e subseções principais ao vivo.

<!-- versionCode: 44 -->

---

## v1.9.26 — Mapeamento Completo da Escola de Minas (EM)

- **Android (`1.9.26` · Beta) & iOS (`1.9.26`):**
  - **Planta completa dos 1º e 2º pavimentos da Escola de Minas (EM):** adição de todos os gabinetes docentes, secretarias de departamentos, laboratórios, Empresas Juniores (Projet Consultoria, Metal Jr, Civil Jr), Salão Principal, Lanchonete/Cantina, Centros Acadêmicos (CAs), BIBEM nos dois pavimentos, estrutura central de escada e rampa acessível, jardins internos com passarela coberta e torres de banheiros/escadas nos quatro cantos.
  - **Busca aprimorada no Mapa 2D Offline:** pesquise diretamente por nomes de professores, departamentos, laboratórios, rampa, escadas, empresas juniores, copa/cozinha, CAs e serviços da Escola de Minas.
  - **Salas livres mais precisas:** o indicador de ocupação e o filtro `Salas livres` agora consideram apenas salas de aula, auditórios e espaços agendáveis, evitando que gabinetes docentes, secretarias, lanchonete, escadas e biblioteca apareçam marcados como salas livres.

<!-- versionCode: 43 -->

---

## v1.9.25 — Mapa com Ícones de POIs, Pontos & Trajetos de Ônibus

- **Android (`1.9.25` · Beta) & iOS (`1.9.25`):**
  - **Ícones de POIs no mapa & `Salas livres` em destaque:** pontos de interesse do campus agora exibem ícones por categoria diretamente no mapa 2D (incluindo paradas de ônibus), com o filtro `Salas livres` posicionado no topo para acesso mais rápido.
  - **Pontos e trajetos de ônibus integrados ao mapa offline:** importação de pontos de ônibus e percursos nos campi a partir do OpenStreetMap, com camada dedicada para visualizar trajetos, busca por paradas e atalho direto no detalhe do ponto para abrir os horários de ônibus.
  - **Mais segurança na atualização de horários:** validação estrita de endereços confiáveis durante a sincronização opcional dos horários de ônibus, mantendo o funcionamento 100% offline como padrão.

<!-- versionCode: 42 -->

---

## v1.9.24 — Horários de Ônibus no Mapa (Ouro Preto & Mariana)

- **Android (`1.9.24` · Beta) & iOS (`1.9.24`):**
  - **Consulta offline-first de horários de ônibus na aba Mapa:** novo chip `Ônibus` logo após `Salas livres` reunindo 14 linhas oficiais — 12 linhas urbanas do Consórcio Rota Real em Ouro Preto e 2 linhas intermunicipais da Transcotta para Mariana, com destaque visual para linhas que entram no Campus UFOP.
  - **Seletor "Seu ponto" com recálculo automático:** escolha qualquer ponto intermediário da linha para recalcular em tempo real o próximo horário e toda a grade de partidas (`~HH:MM`), com aviso transparente quando o horário for estimado a partir do ponto inicial.
  - **Atualização opcional, busca e favoritos (paridade Android e iOS):** botão **Atualizar** para sincronização sob demanda com fallback 100% offline, busca sem acentos por número, nome da linha ou parada intermediária e linhas favoritas persistidas localmente no dispositivo.

<!-- versionCode: 41 -->

---

## v1.9.23 — Navegação com Arraste, QR Code Unificado & Grade Dinâmica Inteligente

- **Android (`1.9.23` · Beta) & iOS (`1.9.23`):**
  - **Mapa integrado na barra de abas & seletor arrastável (Android e iOS):** as 5 abas principais (*Agenda*, *Disciplinas*, *Atividades*, *Mapa*, *Perfil*) agora ficam unificadas em uma única cápsula flutuante (inclusive na ilha lateral em telas grandes), com atalhos `Ctrl+1..5` / `Cmd+1..5` alinhados e gesto contínuo de arrastar o dedo sobre a pílula seletora para trocar de aba com feedback háptico leve.
  - **Modal único de QR Code no Android (`Meu QR Code` ↔ `Ler QR Code`):** unificação dos sheets de exibição e leitura em um único modal com seletor de 2 abas (paridade com o iOS), inicializando o CameraX apenas na aba de leitura e liberando a câmera imediatamente ao voltar ou fechar.
  - **Concluir semestre inteiro na Grade Dinâmica:** cabeçalhos de período agora são clicáveis nas orientações horizontal e vertical para concluir em lote todas as disciplinas disponíveis do período (em ponto fixo, respeitando pré-requisitos e carga horária mínima), com diálogo de confirmação quando houver disciplinas desbloqueadas e aviso claro quando todo o período estiver bloqueado.
  - **Correção no botão Limpar da Grade Dinâmica:** limpeza atômica também das chaves legadas da matriz ativa no repositório (Android e iOS), evitando a restauração indevida de progresso antigo ao zerar a grade.

<!-- versionCode: 40 -->

---

## v1.9.22 — Widgets Corrigidos & Notificações Locais Offline

- **Android (`1.9.22` · Beta) & iOS (`1.9.22`):**
  - **Widgets de Tela Inicial `4×2` e `2×2` corrigidos:** correção definitiva no carregamento dos widgets Android (remoção de componentes incompatíveis no layout, pré-visualização real no seletor de widgets do Android 12–15 e atualização mais resiliente) e separação em extensão `WidgetKit` dedicada no iOS com leitura local compartilhada.
  - **Notificações 100% locais e offline:** novo motor local direto no aparelho (sem servidor, sem push externo e sem rastreamento), com persistência de preferências no dispositivo e restauração automática em backups `.ufopbackup`.
  - **5 tipos de lembretes inteligentes:** Cartão ao vivo na tela de bloqueio (Live Update no Android / Live Activity no iOS) com contagem regressiva e progresso da aula; Aviso antes da aula (`10`, `15` ou `30 min`) com ações rápidas (*Vou à aula*, *Vou faltar* e *Ver no mapa*); Provas e entregas (`3 dias` e `1 dia` antes às `09:00` com *Marcar concluída* e *Lembrar à noite* às `20:00`); Alerta inteligente de faltas ao cruzar `65%` ou `85%` (sem repetição); e Resumo matinal às `07:30` apenas em dias úteis com aulas ativas.
  - **Nova tela `Configurações → Notificações`:** controles granulares para lembretes de aula e prazos, seletor de antecedência (`10`, `15` e `30 min`), verificação de permissão do sistema e card informativo de funcionamento 100% offline.

<!-- versionCode: 39 -->

---

## v1.9.21 — Refinamento de UI/UX, Navegação Fluida, Persistência & Performance

- **Android (`1.9.21` · Beta) & iOS (`1.9.21`):**
  - **Cabeçalhos limpos e indicador de presença configurável na Agenda:** modais de aula, disciplina e avaliação agora exibem apenas a sigla do departamento (ex.: `● DECOM` e `● Circuitos Digitais · DECOM`) com botão circular de edição; nova opção em **Perfil → Configurações → Personalização** para escolher entre **Badge no card (padrão)** ou **Borda colorida no card** (`1.75dp`/`2dp` em Alto Contraste), com persistência local e em backups `.ufopbackup`, além de alinhamento da cor âmbar para aulas canceladas no iOS.
  - **Agenda, Grade Horária & Mapa 2D mais limpos:** remoção da pílula `SEMANA N` com atalho `Hoje` alinhado à direita e badge de clima tematizado pelas 9 paletas; Grade Horária com seletor truncado sem quebra, botão circular de compartilhar e controles de orientação/densidade somente ícone; seletor de campus no Mapa 2D reposicionado com rótulo claro `"Ouro Preto"`.
  - **Matriz Curricular, Perfil & FAQ unificado:** cabeçalho da Matriz sem pílula `CRE` e com botão circular chevron, seletor dropdown tonal de versão do currículo com capitalização normalizada (`2026/2 (Currículo 3)`) e **persistência definitiva por curso** (corrigindo o reset automático), botões tonais alinhados em `Matrizes anteriores e PPCs oficiais`; cartão externo de Perfil limpo (apenas matrícula tabular + botão circular de edição) e dropdown de campus no Editar Perfil; `Feedback & Suporte` em grade tonal 2×2 e card unificado de Independência & Código Aberto com ícone vetorial do GitHub no topo do FAQ.
  - **Barra de abas fluida & Otimização geral de performance:** ícones geométricos arredondados harmônicos com `Onest` (mantendo o avatar/iniciais do Perfil) e indicador tonal deslizante com física spring via `graphicsLayer` (Android) e `matchedGeometryEffect` refinado (iOS), respeitando Redução de Movimento; cache determinístico de contraste WCAG, pré-compilação de regex/formatadores, chaves estáveis em `LazyColumn`/`LazyVStack` e decodificação assíncrona cacheada de avatar fora da main thread.

<!-- versionCode: 38 -->

---

## v1.9.20 — Widgets Renovados, Novo Site, Mapa Refinado & Fluxos Inteligentes

- **Android (`1.9.20` · Beta), iOS (`1.9.20`) & Site (`docs/`):**
  - **Widgets de Tela Inicial `4×2` e `2×2` (Android AppWidget + iOS WidgetKit):** novo layout de leitura rápida em corredor com cabeçalho compacto em linha única (`DIA NUM`, contagem de aulas e contagem regressiva tabular), aula atual/próxima em bloco único elevado com pílula de sala em destaque, aula seguinte em linha aberta, rodapé inteligente com o próximo prazo pendente, estado `"Dia livre"`, toque contextual (Agenda / Atividades) e sincronismo automático com as 9 paletas tonais e Modo Claro/Escuro sem bordas de `1px`.
  - **Página de Download renovada (`docs/`):** tipografia `Onest` + `JetBrains Mono`, alternância ao vivo das 9 paletas e Modo Claro/Escuro conectada ao mockup interativo de 3 abas (`Agenda`, `Disciplinas`, `Mapa`), guia de instalação e verificação recolhível de SHA-256.
  - **Mapa 2D, Grade Horária & Detalhes de Disciplinas:** barra inferior alinhada com andares e atribuição `© OSM · UFOP` acima da barra flutuante (`82dp`/`82pt`), seletor de campus integrado à barra de busca e padronização tonal (`24dp`/`30dp`, sem bordas cinzas fora do Alto Contraste).
  - **Matriz Curricular, Planos de Ensino & Perfil:** resumo da Matriz colapsável por padrão com atalho contextual de troca de curso nas Configurações, importação de Plano de Ensino (PDF) no topo de Nova Avaliação com detecção automática da disciplina matriculada, remoção do botão manual de resumo na aba Atualizações e novo card `"Sobre o Vida Acadêmica & Código Aberto"` no FAQ.

<!-- versionCode: 37 -->

---

## v1.9.19 — Redesign Completo de UI/UX, Tipografia Onest & 9 Escadas Tonais

- **Android (`1.9.19` · Beta), iOS (`1.9.19`) & Mapa 2D (`rust-core`):**
  - **Tipografia `Onest` offline & numerais tabulares:** incorporação local da família `Onest` (`400`–`800`) no Android e no iOS, com alinhamento tabular em horários, contadores de faltas, cargas horárias, porcentagens e CRE.
  - **9 escadas tonais curadas (WCAG 2.1 AA) & elevação tonal:** novas paletas *Mata*, *Vinho* (padrão inicial), *Terracota*, *Ametista*, *Ouro Velho*, *Mineral*, *Cacau*, *Rubi* e *Cobalto* com degraus `Canvas -> Surface 1 -> Surface 2`, preservando preferências já salvas e bordas explícitas no modo de Alto Contraste.
  - **Agenda, Atividades, Disciplinas, Matriz & Grade Dinâmica:** destaque ao vivo de aulas em andamento/próximas, divisores de janela livre (`>= 50 min`), check-in em 3 cartões semânticos, agrupamento temporal de prazos com normalização de títulos em caixa alta, seções agrupadas (`26dp`) no detalhe da disciplina e seletor de versão integrado ao resumo da Matriz Curricular.
  - **Perfil, Personalização 3x3 & Mapa 2D Offline:** cartão horizontal de identificação acadêmica com edição em ambas as plataformas, 3 blocos Bento rápidos, alerta âmbar (`>= 50%` de faltas), estado `"Em curso"` com simulação direta de CRE, pré-visualização ao vivo com grade 3x3 de esferas cromáticas, créditos discretos `© OSM · UFOP ⓘ`, categorias em português e busca interna PT-BR no Mapa 2D.

<!-- versionCode: 36 -->

---

## v1.9.18 — Ajuste do Ícone Monocromático (Material You) & Favicon

- **Android (`1.9.18` · Beta), iOS (`1.9.18`) & Site (`docs/`):**
  - **Correção do ícone monocromático (Material You / Android 13+):** atualização de `ic_launcher_monochrome.xml` para renderização correta em temas dinâmicos do Android sem distorções.
  - **Atualização do favicon oficial (`docs/brand/favicon.svg`):** sincronização do novo SVG na barra de navegação e aba do navegador na página de download.

<!-- versionCode: 35 -->

---

## v1.9.17 — Novo Ícone Oficial (Android, iOS & Web)

- **Android (`1.9.17` · Beta), iOS (`1.9.17`) & Site (`docs/`):**
  - **Novo ícone oficial do Vida Acadêmica:** atualização completa da identidade visual usando `docs/brand/` como fonte única em todas as plataformas, com script reproduzível (`scripts/generate_brand_icons.py`) em Pillow/Lanczos.
  - **Android Adaptive & Monochrome Icon:** novos `mipmap-{mdpi..xxxhdpi}/ic_launcher.png` e `ic_launcher_round.png`, fundo sólido `#4A0E1C`, foreground escalado na safe-zone de 66% (canvas `108dp`) e suporte a ícone temático monocromático (`ic_launcher_monochrome.xml`) no Android 13+.
  - **iOS & Página de Download:** exportação do `AppIcon-1024.png` (1024×1024 RGB sem alfa) no `Assets.xcassets`, favicon vetorial `brand/favicon.svg`, logo atualizado na barra de navegação e `apple-touch-icon.png` (180×180).

<!-- versionCode: 34 -->

---

## v1.9.16 — Proteção Reforçada de Dados, Recuperação Segura & Abertura Mais Rápida

- **Android (`1.9.16` · Beta) & iOS (`1.9.16`):**
  - **Blindagem de chaves e proteção contra sobrescrita:** falha temporária na chave de proteção do aparelho não gera mais chave temporária nem sobrescreve dados locais; quando nenhum arquivo salvo puder ser aberto, os arquivos originais são preservados em quarentena e gravações ficam travadas até recuperação.
  - **Tela de recuperação de dados (Android):** em caso de erro ao abrir dados locais, o app exibe tela dedicada com 3 ações seguras — **Tentar novamente**, **Restaurar backup (.ufopbackup)** ou **Recomeçar do zero** (somente após confirmação).
  - **Paridade de proteção no iOS:** correção no acesso ao Keychain para não apagar a chave em falhas transitórias, backup local `.bak` automático antes de cada gravação e compatibilidade segura com dados legados sem `schemaVersion`.
  - **Abertura mais rápida e app mais leve (Android):** inicialização do leitor de PDF e carregamento do catálogo oficial de salas movidos para segundo plano (sem travar o primeiro quadro) e otimização do motor nativo Rust com redução de ~28% no binário `arm64-v8a`.

<!-- versionCode: 33 -->

---

## v1.9.15 — Matrizes Curriculares Históricas, Resolução por Ingresso & Referências Oficiais

- **Android (`1.9.15` · Beta) & iOS (`1.9.15`):**
  - **33 matrizes curriculares históricas completas (`21` cursos · `1.650` componentes):** integração sincronizada no Android e no iOS de `ufop_matrizes_antigas.json` sem alterar `ufop_matrizes_2026_2.json` nem as matrizes curadas de Eng. de Controle e Automação (`AUT` `2024/1` e `2026/1`).
  - **Resolução automática por ano/semestre de ingresso:** seleção automática da versão curricular aplicável pela matrícula ou histórico escolar (como `FAR` 2018/2, 2022/1, 2024/1 e 2026/2, `MED`, `AMB`, `LTP`, `EFB`/`EFL` e `ECO`), eliminando avisos falsos de matriz legada quando a versão histórica cobre o ingresso e liberando o seletor de versões para todos os 22 cursos multi-versão.
  - **4 novos cursos completos na Matriz e na Grade Dinâmica (`D06`, `EST`, `LTI`, `LTT`):** cursos que estavam vazios no catálogo 2026/2 passam a exibir suas matrizes oficiais completas (totalizando `82` matrizes com IDs únicos na Grade Dinâmica).
  - **42 referências oficiais e links de PPCs:** nova seção expansível **Matrizes anteriores e PPCs oficiais** na Matriz Curricular (expandida automaticamente no modo consulta legada) e botões diretos para abrir `officialMatrixUrl` e PPCs no navegador para cursos ainda sem detalhamento (`IA`, `D05`).

<!-- versionCode: 32 -->

---

## v1.9.14 — Abertura Direta .ufopgrade, AirDrop, QR Code Offline & Mapa Otimizado

- **Android (`1.9.14` · Beta) & iOS (`1.9.14`):**
  - **Abertura direta de arquivos `.ufopgrade` (`ufopgrade-v1`):** toque em arquivos recebidos pelo WhatsApp, Telegram, Arquivos ou AirDrop para pré-visualizar nome, curso, foto, semestre e quantidade de disciplinas/horários antes de importar para **Grades de Amigos** (com fila segura caso o Bloqueio do App esteja ativo) e interoperabilidade total `ufopgrade-v1` com Grades de Amigos persistidas também no iOS.
  - **AirDrop por aproximação (iOS 17+) & QR Code 100% offline (Android ↔ iOS):** compartilhe sua grade encostando dois iPhones com a Grade Horária aberta ou gere/leia o **QR Code compacto (`UFOPG1:`)** totalmente offline entre Android e iOS.
  - **Performance do Mapa 2D:** culling de viewport, cache de geometria/rótulos, simplificação adaptativa e carregamento sob demanda no núcleo Rust e nas telas de mapa Android e iOS.

<!-- versionCode: 31 -->

---

## v1.9.13 — Grade Dinâmica para Todos os Cursos da UFOP + Modularização

- **Android (`1.9.13` · Beta) & iOS (`1.9.13`):**
  - **Grade Dinâmica Interativa para 48 cursos da UFOP:** estudantes de cursos com grade detalhada no catálogo (ex.: **Farmácia (`FAR`)** com 62 disciplinas obrigatórias + slots optativos/eletivos, entre 48 cursos) agora abrem a Grade Dinâmica e o resumo no Perfil diretamente na matriz do próprio curso, com resolução acíclica de pré-requisitos e carga horária mínima por disciplina.
  - **Versões históricas e desambiguação preservadas:** cursos com versões curadas (como Eng. de Controle e Automação `2024/1` e `2026/1`) mantêm detecção automática pelo semestre de ingresso e compatibilidade com salvamentos anteriores; cursos com homônimos entre campi usam `campusHint`, e os 6 cursos sem detalhamento de disciplinas exibem aviso informativo claro.
  - **Seletor pesquisável escalável:** substituído o menu simples por modal/sheet com busca por nome, código ou campus, exibindo versão curricular, quantidade de disciplinas e carga horária total.
  - **Refatoração estrutural e automação:** modularização de telas e núcleo em Android/iOS sem alterações na API ou persistência, adoção de `BuildConfig.VERSION_NAME` como fonte única de versão no Android e novos scripts `bump-version.ps1` e `check-swift-hygiene.ps1`.

<!-- versionCode: 30 -->

---

## v1.9.12 — Adaptação para Tablets, iPadOS & Dobráveis + Matriz 2024/1 Completa

- **Android (`1.9.12` · Beta) & iOS (`1.9.12`):**
  - **Layouts adaptativos para tablets, iPadOS e dobráveis:** barra lateral adaptativa (`NavigationRail` / `TabView(.sidebarAdaptable)`), painéis mestre-detalhe lado a lado em **Agenda**, **Disciplinas** e **Perfil**, grade multi-colunas em **Atividades**, suporte a dobradiça (`FoldingFeature`) e múltiplas janelas / rotação livre em telas grandes.
  - **Matriz Curricular 2024/1 (Currículo 2) de Eng. de Controle e Automação completa no catálogo:** `49` disciplinas obrigatórias (`2670h` obrigatórias + `300h` eletivas + `640h` atividades = `3610h` totais), selecionada automaticamente pela matrícula ou histórico para ingressantes de `2024/1` a `2025/2` sem aviso falso de matriz legada, além de seletor de versão curricular no modal da Matriz.

<!-- versionCode: 29 -->

---

## v1.9.11 — Rotação da Grade Dinâmica, Matrizes por Ingresso & Aba Atualizações

- **Android (`1.9.11` · Beta) & iOS (`1.9.11`):**
  - **Rotação e área segura na Grade Dinâmica (Android):** removida a opção duplicada de tela cheia; ao selecionar **Horizontal** ou **Vertical**, o app alterna automaticamente entre paisagem e retrato em tela inteira usando a área segura (`WindowInsets.safeDrawing`), eliminando vazamentos de fundo e deslocamentos laterais.
  - **Controles simétricos e recolher por ícone:** o botão de recolher/expandir agora mostra apenas uma seta para dar mais espaço ao nome do curso; a pílula Horizontal/Vertical tem espaçamento uniforme em volta da opção selecionada e a mesma altura do botão Limpar.
  - **Versionamento curricular pelo semestre de ingresso:** a matriz de Eng. de Controle e Automação passa a identificar **2024/1 · Currículo 2** (ingressantes de 2024/1 a 2025/2, preservando seleções anteriores) e adiciona a **2026/1 · Currículo 3** (ingressantes a partir de 2026/1), detectada automaticamente pela matrícula/histórico.
  - **Perfil reorganizado:** **Atualizações & Histórico de Patches** ganhou aba própria fora de FAQ & Ajuda, e **Refazer Tour Guiado** foi movido para **Configurações / Ajustes**.

<!-- versionCode: 28 -->

---

## v1.9.10 — Mais Espaço na Grade Dinâmica (Cabeçalho Recolhível)

- **Android (`1.9.10` · Beta) & iOS (`1.9.10`):**
  - **Cabeçalho mais limpo:** removido o título duplicado `Grade Dinâmica` de dentro do cartão superior (Android).
  - **Botão Recolher / Expandir:** permite recolher os controles superiores (seletor de matriz, orientação, limpar, tela cheia e legenda) para ampliar a área visível da grade mantendo o resumo compacto de horas e progresso.

<!-- versionCode: 27 -->

---

## v1.9.9 — Correção do Atualizador Interno Android

- **Android (`1.9.9` · Beta · Atualizador In-App):**
  - **Corrigido o fechamento das telas sem concluir a atualização:** após baixar e validar o hash **SHA-256**, o app agora entrega o pacote diretamente ao instalador nativo do sistema (`ACTION_VIEW` + `FileProvider` com `FLAG_ACTIVITY_NEW_TASK` e `<queries>` no manifesto), exibindo o progresso real de instalação e o botão **Abrir**.
  - **Cache protegido e retomada segura:** o APK verificado não é apagado enquanto a nova versão ainda não assumiu, permitindo reabrir o instalador com um toque sem precisar baixar tudo de novo.
  - **Fallback reforçado e diagnóstico visível:** o modo alternativo por sessão (`PackageInstaller`) foi endurecido para exigir confirmação explícita (`USER_ACTION_REQUIRED`), encerrar sessões órfãs e persistir eventuais erros de sistema para exibição na reabertura.
- **iOS (`1.9.9`):** sincronização de versão e notas mantendo a Grade Dinâmica Interativa e todos os recursos da 1.9.8.

<!-- versionCode: 26 -->

---

## v1.9.8 — Grade Dinâmica Interativa (Matriz 2023 de Automação)

- **Android (`1.9.8` · Beta · Material 3 Expressive) & iOS (`1.9.8` · Apple Liquid Glass):**
  - **Nova aba Grade Dinâmica no Perfil (logo abaixo de Métricas & CRE / resumo de CRE):** teste inicial com a **Matriz Curricular 2023 (Currículo 2) de Engenharia de Controle e Automação** (`54` disciplinas · `2970h` na grade · `10` períodos).
  - **Desbloqueio interativo e cascata transitiva:** marque disciplinas concluídas para liberar automaticamente as próximas matérias que cumprem pré-requisitos, veja os requisitos pendentes ao tocar em disciplinas bloqueadas e desmarque dependentes automaticamente em cascata quando remover um pré-requisito.
  - **Modos Horizontal e Vertical com rolagem livre:** alterne entre colunas por período (Horizontal) ou linhas por período (Vertical) com preferência salva, rolagem livre horizontal e vertical nos dois modos (além de modo tela cheia) e salvamento automático na persistência local criptografada.

<!-- versionCode: 25 -->

---

## v1.9.7 — Atualizador In-App, GPLv3 & Adequação para Lojas

- **Android (`1.9.7` · Beta):**
  - **Atualização automática dentro do app:** verificação silenciosa via GitHub Releases, barra de progresso em segundo plano (com opção de continuar usando o app), checagem criptográfica **SHA-256** antes de instalar e reinicialização automática preservando 100% das disciplinas, faltas e dados criptografados.
  - **Botão manual em Perfil → FAQ:** `Verificar atualizações (GitHub)` com status em tempo real e sem poluir a barra de notificações do Android.
- **Compliance, Privacidade & Projeto:**
  - Adequação de identificadores (`io.github.nuncamorto.vidaacademica`), metadados e textos às políticas de propriedade intelectual da App Store (5.2.1) e Google Play, com aviso explícito de projeto estudantil independente.
  - Licença **GNU GPLv3** adicionada (`LICENSE`) e nova página web estática de downloads em **`nuncamorto.github.io/Vida-Academica`**.

<!-- versionCode: 24 -->

---

## v1.9.6 — Paridade iOS Liquid Glass, Filtro Multi-Tipo & Disciplinas

- **iOS (`Vida Academica UFOP` · Apple Liquid Glass):** paridade completa das atualizações **v1.5 → v1.9.6** adotando design **Apple Liquid Glass** (Xcode 26 / iOS 26 SDK com fallback `.ultraThinMaterial` para iOS 17–18):
  - Cadastro inicial em 4 etapas (Atestado de Matrícula PDF com detecção automática de EAD e salas oficiais 2026.2, Planos de Ensino, 7 cores de destaque e acessibilidade).
  - Criptografia local **AES-256-GCM** no Keychain, bloqueio por PIN e **Face ID / Touch ID**, remoção imediata de PDFs temporários da memória, backup portátil `.ufopbackup` e saída segura de conta.
  - Catálogo com **54 matrizes curriculares da UFOP**, histórico escolar PDF com cálculo e simulador de CRE e alerta de matriz legada (`< 2026/1`).
  - **Calendários Oficiais UFOP 2026.2, 2027.1 e 2027.2** integrados na Agenda dinâmica (7 dias + navegação entre semanas + check-in em qualquer data).
  - **Disciplinas** em **Blocos** ou **Barras** (sem selo redundante e sem truncamento), **Grade Horária** Vertical/Horizontal com check-in rápido, **Atividades** com seletor multi-tipo `Todos os tipos ▾`, Tour Guiado animado, Notas de Atualização e Widget Liquid Glass.
- **Android (`1.9.6`):**
  - Correção na aba **Disciplinas** ao alternar entre **Grade** e **Barras** (sem ocultar matérias ou fechar ao abrir detalhes) e leitura limpa de `12/18 · Atenção`.
  - Novo seletor multi-tipo em **Atividades** (`Todos os tipos ▾`) para filtrar um ou mais tipos (Provas, Trabalhos, Seminários e Concluídas) na mesma linha.
  - Alinhamento corrigido do chip **Pendente / Concluída** na ficha da avaliação.

---

## v1.9.5 — Salas Oficiais 2026.2, Disciplinas em Grade/Barras & Polimento Visual

- **Salas oficiais 2026.2 (ICEB e Bloco de Salas):** identificação automática da sala real no atestado e na grade; outros prédios permanecem sem sala fixa até nova tabela.
- **Disciplinas em Grade ou Barras:** novo modo de exibição escolhido pelo aluno e cartões mais limpos, sem excesso de selos.
- **Agenda sem redundância:** aviso `"Agora / Próxima aula"` integrado diretamente no card da aula quando você já está no dia dela.
- **Grade Horária com memória de orientação:** o app lembra se você prefere **Vertical** ou **Horizontal** ao sair e voltar.
- **Botões e filtros proporcionais:** visual mais compacto e elegante mantendo conforto de toque.

---

## v1.9.0 — Calendários Oficiais, Agenda Redesenhada & Acessibilidade

- **Calendários Acadêmicos Oficiais UFOP 2026.2, 2027.1 e 2027.2** integrados com suporte à Resolução CUNI 2945 e Calendário Presencial 2027.
- **Agenda redesenhada:** 7 dias da semana visíveis sem corte, card inteligente *Agora / Próxima aula*, aviso de período letivo/recesso e remoção do relógio analógico redundante.
- **Seletores nativos Material 3 de Data e Hora** com compensação de fuso horário UTC-3 (sem retroceder dias ao selecionar datas) e entrada por relógio ou teclado.
- **Grade Horária semanal interativa:** toque na aula para detalhes completos, filtro de horários vazios, modo compacto legível e suporte a rotação livre de tela.
- **Auditoria completa de Acessibilidade (IHC/WCAG AA no tema escuro):** contraste aprimorado, alvos de toque `>= 48dp`, navegação TalkBack aprimorada e confirmação com diálogo antes de excluir registros.

---

## v1.8.0 — Segurança, Acessibilidade & Novo Cadastro

- Criptografia local **AES-256-GCM (AndroidKeyStore)** protegendo dados acadêmicos em disco e remoção imediata de PDFs residuais após cada importação.
- Bloqueio opcional do aplicativo por senha e biometria (digital/facial), proteção contra capturas de tela (`FLAG_SECURE`) e bloqueio progressivo contra tentativas incorretas.
- Backup completo criptografado (`.ufopbackup`) com restauração no cadastro inicial ou em Configurações, e fluxo seguro de saída da conta com aviso de backup.
- Sistema global de Acessibilidade: perfil rápido TalkBack, escala de fonte (`100%` a `145%`), alto contraste WCAG, negrito reforçado, redução de movimento e áreas de toque de `56dp`.
- Cadastro inicial em 4 etapas: atestado com detecção automática de disciplinas EAD, envio opcional de Planos de Ensino (PDF) por disciplina, 7 cores de destaque (incluindo Amarelo, Ciano e Marrom) e acessibilidade.
- Tour Guiado animado pelas abas principais, nova área de FAQ & Ajuda e histórico de Notas de Atualização.

---

## v1.7.5 — Personalização, Widget & Matriz Legada

- Personalização de cores de destaque com persistência durável e sincronização imediata com o widget da tela inicial.
- Correção definitiva do widget acadêmico com atualização automática ao salvar aulas ou alternar tema.
- Reorganização do Perfil em sub-abas dedicadas: Métricas & CRE, Personalização e Configurações.
- Melhorias de legibilidade no Modo Claro (barra de status transparente com ícones escuros e contraste de interruptores) e proteção para Matriz Curricular Legada (`< 2026/1`).

---

## v1.7 — Catálogo UFOP, Matriz Curricular & Histórico

- Catálogo oficial com **54 cursos da UFOP** para seleção rápida e acompanhamento detalhado da matriz curricular.
- Importação de Histórico Escolar (PDF) com cálculo automático de CRE, carga horária integralizada e simulação de notas.
- Exportação e compartilhamento de grades horárias (`.ufopgrade`) com amigos e escolha de pasta de armazenamento.

---

## v1.6.5 — Atestado PDF, Planos de Ensino & Calendário

- Leitura inteligente do **Atestado de Matrícula (PDF)** do Minha UFOP para importar disciplinas, prédios e grade semanal.
- Importação de avaliações a partir de Planos de Ensino (PDF) e Calendário Acadêmico oficial assinado (SHA-256).
- Controle completo de presenças, faltas e aulas canceladas com cores por departamento.

import SwiftUI

public struct ReleaseNoteEntry: Identifiable, Sendable {
    public var id: String { version }
    public let version: String
    public let title: String
    public let badge: String
    public let isLatest: Bool
    public let items: [String]
}

public enum CampusReleaseNotesData {
    public static let currentVersionString = "1.9.40"

    public static let versions: [ReleaseNoteEntry] = [
        ReleaseNoteEntry(
            version: "v1.9.40",
            title: "Redesign Visual Rodada 3 (Opção A) & Fluidez 120 Hz",
            badge: "ATUAL",
            isLatest: true,
            items: [
                "Novo sistema visual Editorial Calibrado (Opção A) em 100% do app (Android e iOS): superfícies limpas com micro-tinta sutil nas 11 paletas (Claro e Escuro Warm Charcoal), raios concêntricos (20/12/28), listas agrupadas sem divisórias 1px e ícones soltos.",
                "Estudos, Grade Semanal e Compartilhar QR ao vivo: matérias e atividades mais limpas, Grade Semanal sem caixas cinzas e novo sheet de compartilhamento com QR Code ao vivo direto na tela.",
                "Curso, CRE, Matriz, Grade Dinâmica e Planejador: números padronizados em PT-BR (vírgula decimal e período 2026.2), gráfico do CRE com valores acima dos pontos e interface limpa sem card-dentro-de-card.",
                "Perfil, Configurações, Subtelas e Ajuda & FAQ renovados: prévia da cor do tema em Configurações, Segurança & Backup com proteção local ativa, Acessibilidade com prévia e grade 100%–145%, Tour Guiado em 4 etapas e animações fluidas 120 Hz."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.39",
            title: "Hotfix de Toques (Android) & Sincronização de Versão",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização de versão v1.9.39 (build 56) acompanhando o hotfix imediato de cliques nas abas do Android (telas 120 Hz) e a correção de compilação iOS no Xcode 26.",
                "Mantém integralmente os Requerimentos UFOP na Grade Dinâmica, adaptação de caráter curricular e limite semanal UFOP por curso sincronizado com o Planejador."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.38",
            title: "Requerimentos UFOP na Grade Dinâmica, Adaptação Curricular & Polimento Visual",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Quebra de pré-requisito e de carga horária mínima: toque em disciplinas bloqueadas (ou use o menu de contexto na Grade Dinâmica) para liberar por quebra, marcar como concluída sem remoção em cascata e acompanhar quebra de período consecutivo (PC) e abertura de vaga/turma.",
                "Adaptação de caráter curricular: reclassifique disciplinas entre Obrigatória, Eletiva, Facultativa ou Dispensada após mudanças de matriz, recalculando o progresso da grade automaticamente.",
                "Regras do Semestre e Planejador integrado: limite semanal UFOP por curso (32h padrão, 24h AUT/PRO, 34h Medicina), aumento de hora-aula isolado por curso, alerta configurável de períodos consecutivos e Checklist do 1º Ajuste sincronizado com o Planejador.",
                "Polimento visual Rodada 2, enriquecimento de salas em grades de amigos e correção de estabilidade e isolamento Swift 6/Xcode 26."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.37",
            title: "Pesquisas da Comunidade & Aviso de Atualização Aprimorado",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Pesquisas da Comunidade com voto anônimo por RA: novo pop-up heads-up flutuante no topo da tela e seção dedicada em Perfil → Pesquisas da Comunidade, usando o mesmo algoritmo SHA-256 local do Android para garantir 1 voto por estudante sem enviar sua matrícula.",
                "Notificação de atualização no iOS via GitHub Releases: checagem automática ao abrir ou retomar o app, pop-up heads-up no topo com gesto para dispensar, badge persistente na aba Perfil e em Atualizações e botão direto para baixar o .ipa ou abrir a release.",
                "Sincronização de versão v1.9.37 (build 54) com paridade completa de Pesquisas da Comunidade e notificações de atualização entre Android e iOS."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.36",
            title: "Estabilidade Geral, Desempenho na Grade Dinâmica, Modo Escuro & Acessibilidade",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Desempenho na Grade Dinâmica e no Planejador de Semestre: avaliação em lote das disciplinas para resposta mais fluida e busca de combinações sem conflito com ordenação inteligente e limite de busca.",
                "Preservação de siglas e proteção no Mapa 2D: normalizador de textos preservando siglas acadêmicas (como QA e AB), validação numérica na câmera e nos gestos do Mapa 2D e pluralização corrigida na Matriz Curricular.",
                "Sincronização de versão v1.9.36 (build 53) com a bateria de correções de estabilidade, teclado, Modo Escuro e acessibilidade (fonte 1.3×) no Android."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.35",
            title: "Gesto de Voltar Sem Piscadas & Predictive Back nos Overlays",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização de versão v1.9.35 (build 52) acompanhando a correção Android da piscada no gesto preditivo de voltar em Perfil e Curso.",
                "Adição de gesto preditivo contínuo na Grade Dinâmica, Planejador de Semestre e Matriz Curricular, além de polimento nas transições de saída do Mapa."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.34",
            title: "Hotfix de Toques e Cliques (Atualização Direta pelo App)",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização de versão v1.9.34 (build 51) consolidando o hotfix Android de correção de toques em todas as abas e telas sobrepostas.",
                "Garante detecção automática pelo atualizador interno sobre instalações anteriores da v1.9.33."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.33",
            title: "Correção de Toques e Cliques em Todas as Abas e Telas",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização de versão v1.9.33 (build 50) com o hotfix Android que corrige o cancelamento de toques nas abas Hoje, Estudos, Curso e Perfil e nas telas de Grade Dinâmica, Planejador de Semestre e Matriz Curricular.",
                "Mantém a proteção contra vazamento de toque do Mapa 2D ao alternar entre abas."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.32",
            title: "Estabilidade no Mapa, Transições Suaves & Otimizações para Android 10",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização de versão v1.9.32 (build 49) com o lançamento Android que corrige o vazamento de toque Mapa → Estudos, adiciona animações no Planejador, Grade Dinâmica e Matriz Curricular e estabiliza a rotação na Grade Dinâmica.",
                "Inclui o aviso unificado de encerramento do semestre/boas férias com data de retorno na aba Hoje, ícones de Android, Kotlin, Rust e Python no FAQ e otimizações de inicialização e memória para Android 10 (4 GB RAM)."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.31",
            title: "Dia de Prova Unificado, Check-in Estável & Animações mais Fluidas",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização de versão v1.9.31 (build 48) com o lançamento Android que traz unificação de cartões em dias de prova com opção de Substitutiva sem somar falta.",
                "Correção de estabilidade no fechamento do cartão de check-in e otimizações de fluidez nas animações."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.30",
            title: "Mapa 2D sem Travadas na Troca de Aba & Resposta Instantânea",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Troca de aba instantânea no Mapa 2D: o mapa permanece pronto em memória após a primeira abertura (preservando posição, zoom e leitura dos rótulos sob demanda), eliminando travadas ao entrar ou sair da aba Campus.",
                "Animações mais ágeis e sincronizadas: resposta mais rápida na barra superior, nos cartões de detalhes e na câmera do mapa, respeitando Reduzir Movimento.",
                "Busca mais ágil no mapa e carregamento da geometria fora da tela principal para abertura e troca de andares ainda mais suaves."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.29",
            title: "Performance do Mapa 2D, Estabilidade & Animações Fluidas",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Mapa 2D mais rápido e responsivo: busca instantânea pré-indexada (incluindo estacionamentos, quadras e áreas verdes), toque mais preciso em ícones no zoom geral e foco inteligente respeitando a barra superior e o cartão de detalhes.",
                "Animações fluidas com suporte a Reduzir Movimento: transições suaves nos cartões do mapa, filtros e banners respeitando a acessibilidade do sistema e do app.",
                "Estabilidade aprimorada: abertura de locais de aula no mapa com fallback confiável para o prédio quando a sala não possui planta interna."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.28",
            title: "Refinamento Visual do Planejador de Semestre",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Seletores arredondados e aba deslizante no Planejador: seletores de cenário, status e departamento em formato pílula, e seletor Grade | Catálogo com cor de destaque e animação elástica de deslize.",
                "Filtro de turno em menu compacto e combinações alinhadas: seletor dropdown de turno com a mesma altura e largura equilibrada do controle de combinações, sem cortes na barra da grade.",
                "Catálogo mais limpo e com mais área útil: busca arredondada com o filtro de horário livre embutido dentro do campo de busca, e quadros de turma simplificados com foco em nome da disciplina, horários e professor."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.27",
            title: "Planejador de Semestre (Zeppelin10), Novo Design & Tour em 10 Etapas",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Planejador de Semestre offline-first (2026/2 · Zeppelin10): catálogo oficial dos 48 departamentos (1.988 disciplinas e 3.460 turmas) acessível na aba Curso, com múltiplos cenários, grade semanal com mesclagem de blocos, bloqueios pessoais, gerador automático de combinações sem conflito, cruzamento de pré-requisitos com a Grade Dinâmica, botão Atualizar ofertas (catálogo consolidado ou consulta ao vivo por departamento) e ação Aplicar inclusões nas minhas matérias direto na aba Estudos.",
                "Novo Design System e arquitetura em 5 pilares: navegação consolidada em Hoje, Estudos, Campus, Curso e Perfil, primeira dobra mais limpa, importação de Histórico Escolar e Atestado de Matrícula em subseção dedicada (Importar Documentos (PDF)) na aba Curso e Feedback & Suporte em destaque na raiz do Perfil (com Campus e Backup concentrados em Configurações).",
                "Seletor arrastável em Estudos & Tour Guiado em 10 etapas: barra superior de Estudos (Matérias | Atividades | Grade) com pílula deslizante elástica, gesto contínuo de arraste e feedback háptico, além de Tour Guiado expandido percorrendo as 5 abas e subseções principais ao vivo."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.26",
            title: "Mapeamento Completo da Escola de Minas (EM)",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Planta completa dos 1º e 2º pavimentos da Escola de Minas (EM): gabinetes docentes, secretarias de departamentos, laboratórios, Empresas Juniores, Salão Principal, Lanchonete/Cantina, Centros Acadêmicos (CAs), BIBEM em 2 pavimentos, escada e rampa central, jardins internos com passarela coberta e banheiros/escadas nos quatro cantos.",
                "Busca aprimorada no Mapa 2D Offline: encontre rapidamente professores, departamentos, laboratórios, rampa, escadas, empresas juniores, copa/cozinha, CAs e serviços da Escola de Minas.",
                "Salas livres mais precisas: o indicador de ocupação e o filtro Salas livres agora consideram apenas salas de aula, auditórios e espaços agendáveis, sem marcar gabinetes, secretarias, lanchonete ou biblioteca como salas livres."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.25",
            title: "Mapa com Ícones de POIs, Pontos & Trajetos de Ônibus",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Ícones de POIs no mapa & Salas livres em destaque: pontos de interesse do campus agora exibem ícones por categoria diretamente no mapa 2D (incluindo paradas de ônibus), com o filtro Salas livres posicionado no topo para acesso mais rápido.",
                "Pontos e trajetos de ônibus integrados ao mapa offline: importação de paradas e percursos nos campi a partir do OpenStreetMap, com visualização dos trajetos no mapa, busca por pontos e atalho direto no detalhe da parada para abrir os horários de ônibus.",
                "Mais segurança na atualização de horários: validação estrita de endereços confiáveis durante a sincronização opcional dos horários de ônibus, mantendo o funcionamento 100% offline como padrão."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.24",
            title: "Horários de Ônibus no Mapa (Ouro Preto & Mariana)",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Consulta offline-first de horários de ônibus na aba Mapa: novo chip Ônibus logo após Salas livres reunindo 14 linhas oficiais — 12 linhas urbanas do Consórcio Rota Real em Ouro Preto e 2 linhas intermunicipais da Transcotta para Mariana, com destaque visual para linhas que entram no Campus UFOP.",
                "Seletor \"Seu ponto\" com recálculo automático: escolha qualquer ponto intermediário da linha para recalcular em tempo real o próximo horário e toda a grade de partidas (~HH:MM), com aviso transparente quando o horário for estimado a partir do ponto inicial.",
                "Atualização opcional, busca e favoritos (paridade Android e iOS): botão Atualizar para sincronização sob demanda com fallback 100% offline, busca sem acentos por número, nome da linha ou parada intermediária e linhas favoritas persistidas localmente no dispositivo."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.23",
            title: "Navegação com Arraste, QR Unificado & Grade Dinâmica",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Mapa integrado na cápsula única de 5 abas (Agenda, Disciplinas, Atividades, Mapa e Perfil) nas barras horizontal e vertical, com atalhos Cmd+1..5 alinhados e seletor arrastável contínuo com feedback háptico leve.",
                "Grade Dinâmica com conclusão em lote por período: toque no cabeçalho do período para marcar todas as disciplinas disponíveis em ponto fixo (respeitando pré-requisitos e carga horária mínima) após confirmação.",
                "Auditoria e limpeza case-insensitive de chaves legadas ao zerar ou atualizar a Grade Dinâmica, garantindo que o progresso não retorne após limpar a matriz."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.22",
            title: "Widgets Corrigidos & Notificações Locais Offline",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Widgets 4×2 e 2×2 na Tela Inicial com extensão WidgetKit dedicada e leitura local compartilhada, garantindo atualização confiável e suporte às paletas do app.",
                "Sistema completo de notificações 100% local e offline no iPhone/iPad (sem servidor, sem push externo e sem rastreamento), com preferências persistidas localmente e no backup .ufopbackup.",
                "5 tipos de alertas inteligentes: Cartão ao vivo (Live Activity) na tela de bloqueio com contagem regressiva e progresso; Aviso pré-aula (10, 15 ou 30 min) com Vou à aula, Vou faltar e Ver no mapa; Prazos 3d e 1d às 09:00 (Marcar concluída / Lembrar à noite); Alerta de faltas em 65% e 85%; e Resumo matinal às 07:30 em dias letivos.",
                "Nova seção Configurações → Notificações com controles independentes, seletor de antecedência (10/15/30 min), status de permissão e card informativo offline."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.21",
            title: "Navegação Fluida, Persistência & Otimização de Performance",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Indicador configurável de presença na Agenda (Badge no card ou Borda colorida contínua) em Personalização, sincronizado no backup .ufopbackup, com cor âmbar alinhada para aulas canceladas e badge de clima tematizado pelas 9 paletas.",
                "Cabeçalhos de modais mais limpos mostrando apenas a sigla do departamento (ex.: DECOM), botão circular de edição no Perfil, matrícula tabular sem prefixo e dropdown tonal de campus no Editar Perfil.",
                "Matriz Curricular com cabeçalho limpo, seletor dropdown tonal de versão persistido por curso (sem reset automático) e botões alinhados; Grade Horária compacta com controles icon-only; Mapa 2D com rótulo \"Ouro Preto\"; card unificado de Independência & GitHub no topo do FAQ.",
                "Barra de abas com ícones SF Symbols arredondados harmônicos com Onest e animação deslizante refinada, além de cache thread-safe de contraste WCAG, LazyVStack nas listas e formatadores de data estáticos."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.20",
            title: "Widgets Renovados, Novo Site & Fluxos Inteligentes",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Widgets 4×2 e 2×2 redesenhados para leitura rápida no corredor, com contagem regressiva tabular, sala em destaque, próximo prazo no rodapé, estado \"Dia livre\", toque contextual (Agenda/Atividades) e sincronismo com as 9 paletas e Claro/Escuro.",
                "Página de download reconstruída em Onest + JetBrains Mono com seletor interativo das 9 paletas sincronizado ao mockup do app e verificação recolhível de SHA-256.",
                "Mapa 2D com seletor de campus integrado à busca e barra inferior alinhada acima da barra flutuante; Grade Horária e modais de disciplina com superfícies tonais limpas.",
                "Matriz Curricular com resumo colapsável e troca de curso via Configurações; Nova Avaliação com importação de Plano de Ensino (PDF) no topo detectando a disciplina automaticamente; card \"Sobre o Vida Acadêmica & Código Aberto\" no FAQ."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.19",
            title: "Redesign Completo de UI/UX, Onest & 9 Escadas Tonais",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Tipografia Onest offline (400–800) com dígitos tabulares em horários, faltas, cargas horárias, porcentagens e CRE no iOS e Android.",
                "9 escadas tonais WCAG 2.1 AA (Mata, Vinho padrão, Terracota, Ametista, Ouro Velho, Mineral, Cacau, Rubi e Cobalto) com degraus Canvas -> Surface 1 -> Surface 2.",
                "Agenda, Atividades, Disciplinas, Matriz e Grade Dinâmica renovadas com destaque ao vivo de aulas, janelas livres, check-in em 3 cartões, agrupamento temporal e seção agrupada de 26pt.",
                "Perfil horizontal com edição, 3 blocos Bento, alerta âmbar (>= 50% faltas), CRE \"Em curso\" simulável, grade 3x3 com pré-visualização e Mapa 2D com créditos discretos e busca PT-BR."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.18",
            title: "Ajuste no Ícone Monocromático & Favicon",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização da versão 1.9.18 com a correção do ícone monocromático (Material You / Android 13+) e atualização do favicon oficial na página de download."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.17",
            title: "Novo Ícone Oficial do Vida Acadêmica",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Novo ícone oficial do Vida Acadêmica em alta resolução (1024×1024) no catálogo AppIcon do iOS, sincronizado com Android e página de download.",
                "Identidade visual unificada gerada a partir da arte oficial de marca sem canal alfa para total conformidade com a App Store.",
                "Sincronização completa de versão com a atualização de ícone adaptativo e monocromático do Android 1.9.17."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.16",
            title: "Proteção Reforçada de Dados & Abertura Mais Rápida",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Blindagem do Keychain: evita apagar ou substituir a chave de proteção em falhas temporárias, gerando cópia de segurança local (.bak) antes de cada atualização.",
                "Proteção contra perda de dados: caso os arquivos locais não possam ser lidos ou descriptografados, as cópias originais são preservadas em quarentena e gravações futuras ficam travadas até recuperação.",
                "Compatibilidade garantida para restauração e leitura de estados legados sem schemaVersion.",
                "Sincronização completa de versão com as melhorias de inicialização e otimização do Android 1.9.16."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.15",
            title: "Matrizes Históricas, Resolução por Ingresso & PPCs Oficiais",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Integração de 33 matrizes curriculares históricas completas de 21 cursos (1.650 componentes), preservando as matrizes curadas de Eng. de Controle e Automação (AUT 2024/1 e 2026/1).",
                "Resolução automática por ano e semestre de ingresso na Matriz Curricular e na Grade Dinâmica (FAR, MED, AMB, LTP, EFB/EFL, ECO e outros), sem falso aviso de matriz legada.",
                "Desbloqueio de 4 cursos que estavam sem disciplinas em 2026/2 (D06, EST, LTI e LTT), totalizando 82 matrizes com IDs únicos na Grade Dinâmica.",
                "42 referências oficiais e links de PPCs na seção expansível Matrizes anteriores e PPCs oficiais, além de acesso direto no navegador para cursos ainda pendentes (IA e D05)."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.14",
            title: "Abertura Direta .ufopgrade, AirDrop, QR Code Offline & Mapa Mais Rápido",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Abertura direta de arquivos .ufopgrade recebidos pelo WhatsApp, Telegram, Arquivos ou AirDrop com confirmação segura antes de salvar em Grades de Amigos (respeitando o bloqueio por senha e Face ID / Touch ID).",
                "Interoperabilidade total ufopgrade-v1 entre iOS e Android, com Grades de Amigos na Grade Horária e AirDrop por aproximação (iOS 17+).",
                "Compartilhamento e leitura via QR Code 100% offline (UFOPG1:) entre iOS e Android diretamente pela Grade Horária.",
                "Otimizações de performance no Mapa 2D Offline com culling de viewport, cache de geometria/rótulos e carregamento sob demanda."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.13",
            title: "Grade Dinâmica para 48 Cursos da UFOP & Modularização",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Grade Dinâmica Interativa liberada automaticamente para os 48 cursos com disciplinas detalhadas no catálogo UFOP (como Farmácia, entre outros), resolvida pelo curso real e semestre de ingresso.",
                "Construção acíclica automática de pré-requisitos, carga horária mínima e slots optativos/eletivos, preservando as versões históricas curadas de Automação (2024/1 e 2026/1) e nota informativa para os 6 cursos pendentes.",
                "Novo seletor pesquisável na Grade Dinâmica com busca por nome, código ou campus, exibindo versão curricular e carga horária total.",
                "Modularização da ponte Swift (`CoreFFI/`) e sincronização completa de versão com o lançamento Android 1.9.13."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.12",
            title: "Adaptação iPadOS & Tablets + Matriz 2024/1 Completa",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Experiência nativa para iPadOS, tablets e dobráveis seguindo o Apple HIG: barra lateral adaptativa, painéis mestre-detalhe lado a lado em Agenda, Disciplinas e Perfil, e grade multi-colunas em Atividades.",
                "Suporte completo às 4 orientações no iPad, múltiplas janelas (Split View / Stage Manager), efeitos de ponteiro/trackpad (.hoverEffect) e atalhos de teclado (⌘1–⌘4).",
                "Matriz Curricular 2024/1 (Currículo 2) de Eng. de Controle e Automação completa no catálogo e simulador de CRE (49 obrigatórias, 2670h + 300h eletivas + 640h atividades = 3610h), com seleção automática para ingressantes 2024/1–2025/2 sem aviso falso de matriz legada.",
                "Sincronização completa de versão com o lançamento Android 1.9.12."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.11",
            title: "Matrizes por Ingresso, UI Alinhada & Aba Atualizações",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Detecção automática da matriz da Grade Dinâmica pelo semestre de ingresso: Automação 2024/1 · Currículo 2 (2024/1–2025/2) e 2026/1 · Currículo 3 (2026/1+).",
                "Botão de recolher/expandir apenas com ícone de seta e controles Horizontal/Vertical/Limpar alinhados e simétricos sem botão extra de tela cheia.",
                "Nova subaba Atualizações dedicada ao histórico de patches fora de FAQ e botão Refazer Tour Guiado movido para Ajustes.",
                "Sincronização completa de versão com o lançamento Android 1.9.11."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.10",
            title: "Cabeçalho Recolhível na Grade Dinâmica",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Novo botão Recolher / Expandir no cartão superior da Grade Dinâmica para liberar mais área de visualização sem perder o progresso visível.",
                "Sincronização completa de versão com a atualização Android 1.9.10."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.9",
            title: "Sincronização de Versão & Estabilidade",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Sincronização de versão com a correção do atualizador interno do Android (v1.9.9).",
                "Mantém integralmente a Grade Dinâmica Interativa (Matriz 2023 · Automação), Calendários UFOP e criptografia AES-256-GCM."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.8",
            title: "Grade Dinâmica Interativa (Matriz 2023)",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Nova Grade Dinâmica Interativa na aba Perfil com a matriz completa de Eng. de Controle e Automação (Matriz 2023 · 54 disciplinas, 2970h).",
                "Desbloqueio automático por pré-requisitos ao marcar disciplinas concluídas e remoção transitiva em cascata ao desmarcar dependentes.",
                "Alternância persistente entre modos Horizontal e Vertical com rolagem bidirecional livre (horizontal e vertical), tela cheia opcional e persistência criptografada (.enc / .ufopbackup)."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.7",
            title: "Licença GPLv3, Conformidade & Melhorias",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Adequação completa de nomes, identificadores e avisos de aplicativo independente para estudantes.",
                "Projeto publicado sob licença GNU GPLv3."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.6",
            title: "Paridade iOS Liquid Glass, Filtro Multi-Tipo & Disciplinas",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Visual Apple Liquid Glass nativo para iOS 26 com fallback translúcido em iOS 17–18, 7 cores de destaque e modo claro/escuro.",
                "Segurança e privacidade: criptografia AES-256-GCM com chave no Keychain, exclusão imediata de PDFs temporários, bloqueio por senha e Face ID / Touch ID.",
                "Cadastro em 4 etapas (Atestado PDF com detecção EAD, Planos de Ensino opcionais com validação, Personalização e Acessibilidade), Tour Guiado e Notas de Atualização.",
                "Salas 2026.2 do ICEB e Bloco de Salas, Disciplinas em Grade ou Barras, Agenda com 7 dias completos e Calendários Acadêmicos 2026.2, 2027.1 e 2027.2.",
                "Filtro multi-tipo em Atividades (Todos os tipos ▾) e ficha de avaliação alinhada com edição e confirmação antes de excluir."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.5",
            title: "Salas 2026.2, Disciplinas em Grade/Barras & Polimento",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Mapeamento automático de salas (ICEB e Bloco de Salas) a partir do Atestado de Matrícula.",
                "Alternância persistente entre Grade e Barras em Disciplinas e Vertical/Horizontal na Grade Horária."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.9.0",
            title: "Calendários Acadêmicos, Agenda Redesenhada & Acessibilidade",
            badge: "ANTERIOR",
            isLatest: false,
            items: [
                "Calendários Acadêmicos 2026.2, 2027.1 e 2027.2 integrados para consulta dos estudantes.",
                "Agenda com 7 dias visíveis, aviso Agora / Próxima aula e melhorias de acessibilidade WCAG AA."
            ]
        ),
        ReleaseNoteEntry(
            version: "v1.8.0",
            title: "Segurança, Acessibilidade, Backup & Novo Cadastro",
            badge: "HISTÓRICO",
            isLatest: false,
            items: [
                "Backup completo criptografado (.ufopbackup), fluxo de saída seguro e painel global de acessibilidade."
            ]
        )
    ]
}

public struct ReleaseNotesSheetView: View {
    public let onDismiss: () -> Void
    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    public init(onDismiss: @escaping () -> Void) {
        self.onDismiss = onDismiss
    }

    public var body: some View {
        let accent = appearance.accentColor.primary(for: colorScheme)
        let hc = appearance.accessibility.highContrastMode
        let greenCheckTint = CampusSemanticColors.success(for: colorScheme)

        ZStack {
            LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    CampusLeadingIcon(
                        systemImage: "sparkles",
                        size: 20,
                        tint: accent
                    )

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Notas de Atualização")
                            .font(CampusTheme.font(size: 20, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                        Text("Novidades do Vida Acadêmica")
                            .font(CampusTheme.font(size: 12))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    }

                    Spacer()

                    Button(action: onDismiss) {
                        Image(systemName: "xmark")
                            .font(CampusTheme.iconFont(size: 13, weight: .bold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .frame(width: 34, height: 34)
                            .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(appearance.accessibility.minTouchHeight)
                }
                .padding(.horizontal, 20)
                .padding(.top, 18)
                .padding(.bottom, 12)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(spacing: 14) {
                        ForEach(CampusReleaseNotesData.versions) { release in
                            VStack(alignment: .leading, spacing: 10) {
                                HStack {
                                    Text(release.version)
                                        .font(CampusTheme.tabularFont(size: 16, weight: .bold))
                                        .foregroundStyle(release.isLatest ? accent : CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                                    Spacer()

                                    if release.isLatest {
                                        Text(release.badge)
                                            .font(CampusTheme.font(size: 10, weight: .bold))
                                            .foregroundStyle(accent)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 4)
                                            .background(
                                                Capsule(style: .continuous)
                                                    .fill(accent.opacity(colorScheme == .dark ? 0.22 : 0.14))
                                            )
                                    } else {
                                        Text(release.badge)
                                            .font(CampusTheme.font(size: 10, weight: .semibold))
                                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                    }
                                }

                                Text(release.title)
                                    .font(CampusTheme.font(size: 14, weight: .semibold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                                ForEach(release.items, id: \.self) { bullet in
                                    HStack(alignment: .top, spacing: 8) {
                                        Image(systemName: "checkmark.circle.fill")
                                            .font(CampusTheme.iconFont(size: 13))
                                            .foregroundStyle(greenCheckTint)
                                            .padding(.top, 2)

                                        Text(bullet)
                                            .font(CampusTheme.font(size: 13))
                                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                            .fixedSize(horizontal: false, vertical: true)
                                    }
                                }
                            }
                            .padding(16)
                            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: hc)
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.bottom, 20)
                }

                LiquidGlassPrimaryButton(
                    tint: accent,
                    foreground: appearance.accentColor.onPrimary(for: colorScheme),
                    minHeight: appearance.accessibility.minTouchHeight
                ) {
                    onDismiss()
                } label: {
                    Text("Entendi")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 14)
            }
        }
    }
}

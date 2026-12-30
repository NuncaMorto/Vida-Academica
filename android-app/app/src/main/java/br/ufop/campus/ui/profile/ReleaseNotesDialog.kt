package br.ufop.campus.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.CampusSheetRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

data class ReleaseNoteEntry(
    val version: String,
    val title: String,
    val badge: String,
    val isLatest: Boolean = false,
    val items: List<String>
)

object CampusReleaseNotes {
    val versions: List<ReleaseNoteEntry> = listOf(
        ReleaseNoteEntry(
            version = "v1.9.40",
            title = "Redesign Visual Rodada 3 (Opção A) & Fluidez 120 Hz",
            badge = "ATUAL",
            isLatest = true,
            items = listOf(
                "Novo sistema visual Editorial Calibrado (Opção A) em 100% do app: superfícies limpas com micro-tinta sutil nas 11 paletas (Claro e Escuro Warm Charcoal), raios concêntricos (20/12/28), listas agrupadas sem linhas divisórias e ícones soltos sem quadradinhos coloridos.",
                "Estudos, Grade Semanal e Compartilhar QR ao vivo: matérias e atividades sem ruído visual, Grade Semanal limpa com barra lateral por departamento e novo sheet de compartilhamento com QR Code ao vivo direto na tela.",
                "Curso, CRE, Matriz, Grade Dinâmica e Planejador: números padronizados em PT-BR (vírgula decimal e período 2026.2), gráfico do CRE com coeficientes acima dos pontos e visualização limpa sem card-dentro-de-card.",
                "Perfil, Configurações, Subtelas e Ajuda & FAQ renovados: prévia da cor do tema em Configurações, Segurança & Backup sem corte no título, Acessibilidade com grade de fonte 100%–145%, Tour Guiado em 4 etapas e animações fluidas 120 Hz respeitando Reduzir Movimento."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.39",
            title = "Hotfix de Toques e Cliques nas Abas & Estabilidade",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Hotfix de cliques ignorados nas abas (Hoje, Estudos, Curso e Perfil): corrigida a regressão da v1.9.38 que cancelava toques físicos com micro-movimento (especialmente em telas 120 Hz), com proteção automática em teste para evitar retorno.",
                "Diálogo de compartilhamento da Grade blindado contra travamento em caso de falha na exportação.",
                "Mantém todas as novidades da v1.9.38: Requerimentos UFOP na Grade Dinâmica (quebra de pré-requisito/CH, períodos consecutivos, abertura de vaga/turma), adaptação de caráter curricular e aumento de carga horária semanal por curso."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.38",
            title = "Requerimentos UFOP na Grade Dinâmica, Adaptação Curricular & Polimento Visual",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Quebra de pré-requisito e de carga horária mínima: toque em disciplinas bloqueadas (ou segure em qualquer card da Grade Dinâmica) para liberar por quebra, marcar como concluída sem remoção em cascata e registrar quebra de período consecutivo (PC) ou pedido de abertura de vaga/turma.",
                "Adaptação de caráter curricular: altere individualmente o caráter de disciplinas entre Obrigatória, Eletiva, Facultativa ou Dispensada após reformas de matriz, com recálculo automático do progresso.",
                "Regras do Semestre e Planejador integrado: teto semanal regulamentar da UFOP por curso (32h padrão, 24h AUT/PRO, 34h Medicina) com aumento de carga horária isolado por curso, alerta configurável de períodos consecutivos e Checklist do 1º Ajuste sincronizado com o Planejador Semestral.",
                "Polimento visual e estabilidade: refinamentos de interface em todas as abas, enriquecimento de salas em grades de amigos, Grade Semanal limpa em 5 dias sem sábado e blindagem de cliques, sheets e modais."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.37",
            title = "Pesquisas da Comunidade, Aviso de Atualização Aprimorado & Diagnóstico de Erros",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Pesquisas da Comunidade (voto anônimo por RA): participe de consultas da comunidade UFOP pelo pop-up flutuante no topo ou em Perfil → Pesquisas da Comunidade. Seu RA é convertido localmente em código anônimo apenas para garantir 1 voto por estudante.",
                "Aviso de nova atualização mais visível e confiável: novo pop-up heads-up no topo com comparação de versões e gesto para dispensar sem repetir alertas da mesma versão, badge persistente na aba Perfil/Atualizações e checagem automática confiável ao reabrir o app.",
                "Diagnóstico opt-in de falhas na reabertura: captura local sanitizada de crashes/erros sem expor seus dados acadêmicos, permitindo enviar relatório voluntário de suporte quando algo falhar."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.36",
            title = "Estabilidade Geral, Desempenho na Grade Dinâmica, Modo Escuro & Acessibilidade",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Grade Dinâmica instantânea e sincronizada: toques rápidos agora respondem sem engasgos e as disciplinas aprovadas no histórico escolar aparecem refletidas automaticamente.",
                "Teclado, Modo Escuro e fonte ampliada (1.3×): botões Cancelar e Salvar sempre acessíveis acima do teclado em cartões inferiores, contraste corrigido na barra de status e na barra de navegação no Modo Escuro, e fim dos cortes no calendário mensal, no avatar e nos botões com texto grande.",
                "Planejador, siglas e Mapa 2D: horários do Planejador de Semestre alinhados à Grade Semanal sem cortes, busca de combinações mais rápida, preservação de siglas (como QA e AB) e proteção extra nos gestos do Mapa 2D.",
                "Proteção de dados e polimento: reimportar o Atestado de Matrícula preserva faltas, anotações e avaliações; alarmes de lembretes mais confiáveis; onboarding de Acessibilidade abrindo no topo e rótulos do TalkBack refinados."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.35",
            title = "Gesto de Voltar Sem Piscadas & Predictive Back nos Overlays",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Fim da piscada ao voltar por gestos no Android: corrigido o handoff do gesto preditivo em todas as sub-telas de Perfil (Configurações e suas seções, Feedback, Atualizações e FAQ) e Curso (Métricas & CRE, Calendário e PDFs).",
                "Gesto preditivo contínuo nas telas full-screen: Grade Dinâmica, Planejador de Semestre e Matriz Curricular agora acompanham suavemente o arraste de voltar sem piscar ao fechar.",
                "Polimento extra de navegação: eliminado o salto de rolagem ao fechar sub-telas do Perfil e o flash rápido ao sair da aba Campus (Mapa) para outra aba."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.34",
            title = "Hotfix de Toques e Cliques (Atualização Direta pelo App)",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Toques e cliques restaurados em todo o app: consolida a correção de toques ignorados em botões, cartões e listas nas abas Hoje, Estudos, Curso e Perfil e nas telas de Grade Dinâmica, Planejador de Semestre e Matriz Curricular, preservando o isolamento do Mapa 2D.",
                "Build 51 (v1.9.34): garante atualização direta pelo atualizador interno sobre instalações anteriores da v1.9.33."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.33",
            title = "Correção de Toques e Cliques em Todas as Abas e Telas",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Toques e cliques restaurados em todo o app: corrigido o bug que cancelava toques em botões, cartões e listas nas abas Hoje, Estudos, Curso e Perfil, bem como na Grade Dinâmica, Planejador de Semestre e Matriz Curricular.",
                "Isolamento do Mapa 2D preservado: alternar entre a aba Campus e as demais telas continua sem vazamento de toque para o mapa ao fundo."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.32",
            title = "Estabilidade no Mapa, Transições Suaves & Otimizações para Android 10",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Mapa e transições mais fluidos: corrigido o vazamento de toque do Mapa 2D sobre a aba Estudos, adicionadas animações de entrada e saída no Planejador, Grade Dinâmica e Matriz Curricular, e estabilizada a rotação na Grade Dinâmica.",
                "Férias integradas na aba Hoje & ícones no FAQ: o aviso de encerramento do semestre e boas férias com a data de volta das aulas foi unificado na aba Hoje, e o FAQ agora exibe os ícones de Android, Kotlin, Rust e Python.",
                "Mais leve em aparelhos de 4 GB: correções visuais e otimizações de inicialização e uso de memória focadas em dispositivos Android 10 com 4 GB de RAM."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.31",
            title = "Dia de Prova Unificado, Check-in Estável & Animações mais Fluidas",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Dia de Prova unificado & Substitutiva: quando uma disciplina tem prova no dia, os horários dela na Agenda viram um único cartão destacado com opção de marcar Substitutiva sem somar falta em Disciplinas.",
                "Check-in corrigido sem reabrir sozinho: eliminada a corrida de atualização que fazia o modal de falta/presença fechar e reabrir ao tocar em Concluído ou no X, além de corrigir a contagem de prazos pendentes ao alternar para Estudos → Atividades.",
                "Animações mais suaves e menor uso de bateria: saída deslizante nos cartões inferiores, animações de toque/rotação em camada gráfica sem recomposições extras, barra de navegação sincronizada e coleta de estado sensível ao ciclo de vida."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.30",
            title = "Mapa 2D sem Travadas na Troca de Aba & Resposta Instantânea",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Troca de aba instantânea no Mapa 2D: o mapa permanece pronto em memória após a primeira abertura (preservando posição, zoom e medição sob demanda dos rótulos), eliminando travadas e saltos visuais ao entrar ou sair da aba Campus.",
                "Toque e animações sem atraso: resposta imediata ao tocar em prédios, salas, pontos de interesse ou no seletor de andares, com animações mais ágeis e sincronizadas entre a barra superior e o cartão de detalhes.",
                "Câmera mais obediente ao gesto: arrastar ou dar zoom com os dedos durante uma aproximação automática interrompe a animação na hora, sem puxar a câmera de volta."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.29",
            title = "Performance do Mapa 2D, Estabilidade & Animações Fluidas",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Mapa 2D muito mais rápido e responsivo: renderização vetorial otimizada fora da tela principal, busca instantânea pré-indexada (incluindo estacionamentos, quadras e áreas verdes), toque mais preciso em ícones no zoom geral e foco inteligente respeitando a barra superior e o cartão de detalhes.",
                "Animações fluidas com suporte a Reduzir Movimento: transições suaves entre abas e modos, entrada macia nos cartões do mapa e banners, zoom suave com toque duplo e pulso breve no local selecionado, barras de progresso animadas, cascata visual na Grade Dinâmica e indicador de aula em andamento.",
                "Estabilidade e fluidez geral: ações rápidas nas notificações e gravações do Planejador mais confiáveis sem engasgos, histórico escolar reconhecendo todos os códigos de dispensa/aproveitamento, QR Code da grade mais leve e atualização de Agenda e Disciplinas sem recálculos duplicados."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.28",
            title = "Refinamento Visual do Planejador de Semestre",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Seletores arredondados e aba deslizante no Planejador: seletores de cenário, status e departamento em formato pílula, e seletor Grade | Catálogo com cor de destaque e animação elástica de deslize com gesto de arraste.",
                "Filtro de turno em menu compacto e combinações alinhadas: seletor dropdown de turno com a mesma altura e largura equilibrada do controle de combinações, sem cortes na barra da grade.",
                "Catálogo mais limpo e com mais área útil: busca arredondada com o filtro de horário livre embutido dentro do campo de busca, e quadros de turma simplificados com foco em nome da disciplina, horários e professor."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.27",
            title = "Planejador de Semestre (Zeppelin10), Novo Design & Tour em 10 Etapas",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Planejador de Semestre offline-first (2026/2 · Zeppelin10): catálogo oficial dos 48 departamentos (1.988 disciplinas e 3.460 turmas) acessível na aba Curso, com múltiplos cenários, grade semanal com mesclagem de blocos, bloqueios pessoais, gerador automático de combinações sem conflito, cruzamento de pré-requisitos com a Grade Dinâmica, botão Atualizar ofertas (catálogo consolidado ou consulta ao vivo por departamento) e ação Aplicar inclusões nas minhas matérias direto na aba Estudos.",
                "Novo Design System e arquitetura em 5 pilares: navegação consolidada em Hoje, Estudos, Campus, Curso e Perfil, primeira dobra mais limpa, importação de Histórico Escolar e Atestado de Matrícula em subseção dedicada (Importar Documentos (PDF)) na aba Curso e Feedback & Suporte em destaque na raiz do Perfil (com Campus e Backup concentrados em Configurações).",
                "Seletor arrastável em Estudos & Tour Guiado em 10 etapas: barra superior de Estudos (Matérias | Atividades | Grade) com pílula deslizante elástica, gesto contínuo de arraste e feedback háptico, além de Tour Guiado expandido percorrendo as 5 abas e subseções principais ao vivo."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.26",
            title = "Mapeamento Completo da Escola de Minas (EM)",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Planta completa dos 1º e 2º pavimentos da Escola de Minas (EM): gabinetes docentes, secretarias de departamentos, laboratórios, Empresas Juniores, Salão Principal, Lanchonete/Cantina, Centros Acadêmicos (CAs), BIBEM em 2 pavimentos, escada e rampa central, jardins internos com passarela coberta e banheiros/escadas nos quatro cantos.",
                "Busca aprimorada no Mapa 2D Offline: encontre rapidamente professores, departamentos, laboratórios, rampa, escadas, empresas juniores, copa/cozinha, CAs e serviços da Escola de Minas.",
                "Salas livres mais precisas: o indicador de ocupação e o filtro Salas livres agora consideram apenas salas de aula, auditórios e espaços agendáveis, sem marcar gabinetes, secretarias, lanchonete ou biblioteca como salas livres."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.25",
            title = "Mapa com Ícones de POIs, Pontos & Trajetos de Ônibus",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Ícones de POIs no mapa & Salas livres em destaque: pontos de interesse do campus agora exibem ícones por categoria diretamente no mapa 2D (incluindo paradas de ônibus), com o filtro Salas livres posicionado no topo para acesso mais rápido.",
                "Pontos e trajetos de ônibus integrados ao mapa offline: importação de paradas e percursos nos campi a partir do OpenStreetMap, com visualização dos trajetos no mapa, busca por pontos e atalho direto no detalhe da parada para abrir os horários de ônibus.",
                "Mais segurança na atualização de horários: validação estrita de endereços confiáveis durante a sincronização opcional dos horários de ônibus, mantendo o funcionamento 100% offline como padrão."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.24",
            title = "Horários de Ônibus no Mapa (Ouro Preto & Mariana)",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Consulta offline-first de horários de ônibus na aba Mapa: novo chip Ônibus logo após Salas livres reunindo 14 linhas oficiais — 12 linhas urbanas do Consórcio Rota Real em Ouro Preto e 2 linhas intermunicipais da Transcotta para Mariana, com destaque visual para linhas que entram no Campus UFOP.",
                "Seletor \"Seu ponto\" com recálculo automático: escolha qualquer ponto intermediário da linha para recalcular em tempo real o próximo horário e toda a grade de partidas (~HH:MM), com aviso transparente quando o horário for estimado a partir do ponto inicial.",
                "Atualização opcional, busca e favoritos (paridade Android e iOS): botão Atualizar para sincronização sob demanda com fallback 100% offline, busca sem acentos por número, nome da linha ou parada intermediária e linhas favoritas persistidas localmente no dispositivo."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.23",
            title = "Navegação com Arraste, QR Unificado & Grade Dinâmica",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Mapa integrado na cápsula única de 5 abas (Agenda, Disciplinas, Atividades, Mapa e Perfil) nos modos horizontal e vertical, com atalhos Ctrl+1..5 alinhados e seletor arrastável contínuo com feedback háptico leve.",
                "Modal único de QR Code na Grade Horária com seletor de 2 abas (Meu QR Code e Ler QR Code), ativando a câmera apenas na aba de leitura e encerrando o CameraX imediatamente ao alternar ou fechar.",
                "Grade Dinâmica com conclusão em lote por período: toque no cabeçalho de qualquer período para concluir todas as disciplinas disponíveis (respeitando pré-requisitos e carga horária mínima) após confirmação.",
                "Correção no Limpar da Grade Dinâmica removendo atomicamente também as chaves legadas da matriz ativa, impedindo restauração de progresso antigo ao zerar a grade."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.22",
            title = "Widgets Corrigidos & Notificações Locais Offline",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Widgets 4×2 e 2×2 corrigidos na Tela Inicial: remoção de componentes incompatíveis que impediam o carregamento no Android, pré-visualização real no seletor do Android 12–15 e atualização mais resiliente.",
                "Sistema completo de notificações 100% local e offline no aparelho (sem servidor, sem push externo e sem rastreamento), com preferências salvas localmente e em backups .ufopbackup.",
                "5 tipos de alertas inteligentes: Cartão ao vivo na tela de bloqueio (Live Update) com progresso da aula; Aviso pré-aula (10, 15 ou 30 min) com Vou à aula, Vou faltar e Ver no mapa; Prazos 3d e 1d às 09:00 (Marcar concluída / Lembrar à noite); Alerta de faltas em 65% e 85%; e Resumo matinal às 07:30 em dias letivos.",
                "Nova tela Configurações → Notificações com chaves independentes, seletor de antecedência (10/15/30 min), status de permissão e resumo de funcionamento offline."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.21",
            title = "Navegação Fluida, Persistência & Otimização de Performance",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Indicador configurável de presença na Agenda (Badge no card ou Borda colorida contínua) em Personalização, sincronizado no backup .ufopbackup, junto à remoção do indicador de semana e badge de clima tematizado pelas 9 paletas.",
                "Cabeçalhos de modais mais limpos mostrando apenas a sigla do departamento (ex.: DECOM), botão circular de edição na aula e no Perfil, matrícula tabular sem prefixo e dropdown tonal de campus no Editar Perfil.",
                "Matriz Curricular com cabeçalho limpo, seletor dropdown tonal de versão persistido por curso (sem reset automático) e botões alinhados; Grade Horária sem quebra horizontal com controles icon-only; Mapa 2D com rótulo \"Ouro Preto\"; Feedback 2×2 e card unificado de Independência & GitHub no topo do FAQ.",
                "Barra de abas renovada com ícones arredondados harmônicos com Onest e pílula deslizante fluida via GPU, além de otimizações de cache de contraste WCAG, regex/formatadores, chaves estáveis em listas e avatar fora da main thread."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.20",
            title = "Widgets Renovados, Novo Site & Fluxos Inteligentes",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Widgets 4×2 e 2×2 redesenhados para leitura rápida no corredor, com contagem regressiva tabular, sala em destaque, próximo prazo no rodapé, estado \"Dia livre\", toque contextual (Agenda/Atividades) e sincronismo com as 9 paletas e Claro/Escuro.",
                "Página de download reconstruída em Onest + JetBrains Mono com seletor interativo das 9 paletas sincronizado ao mockup do app e verificação recolhível de SHA-256.",
                "Mapa 2D com seletor de campus integrado à busca e barra inferior alinhada acima da navegação; Grade Horária e modais de disciplina com superfícies tonais limpas sem bordas cinzas.",
                "Matriz Curricular com resumo colapsável e troca de curso restrita às Configurações; Nova Avaliação com importação de Plano de Ensino (PDF) no topo detectando a disciplina automaticamente; novo card \"Sobre o Vida Acadêmica & Código Aberto\" no FAQ."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.19",
            title = "Redesign Completo de UI/UX, Onest & 9 Escadas Tonais",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Tipografia Onest offline (400–800) com numerais tabulares em horários, faltas, cargas horárias, porcentagens e CRE no Android e iOS.",
                "9 escadas tonais WCAG 2.1 AA (Mata, Vinho padrão, Terracota, Ametista, Ouro Velho, Mineral, Cacau, Rubi e Cobalto) com degraus Canvas -> Surface 1 -> Surface 2.",
                "Agenda, Atividades, Disciplinas, Matriz e Grade Dinâmica renovadas com destaque ao vivo de aulas, janelas livres, check-in em 3 cartões, agrupamento temporal e seção agrupada de 26dp.",
                "Perfil horizontal com edição, 3 blocos Bento, alerta âmbar (>= 50% faltas), CRE \"Em curso\" simulável, grade 3x3 com pré-visualização e Mapa 2D com créditos discretos e busca PT-BR."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.18",
            title = "Ajuste no Ícone Monocromático (Material You)",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Correção do ícone monocromático (Material You / Android 13+) para exibição nítida e correta nos temas dinâmicos da tela inicial.",
                "Atualização do favicon oficial e da identidade visual na página de download."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.17",
            title = "Novo Ícone Oficial do Vida Acadêmica",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Novo ícone oficial em todo o ecossistema (Android, iOS e página de download), gerado a partir da arte oficial de identidade visual.",
                "Ícone adaptativo atualizado com fundo sólido bordô (#4A0E1C), camada principal ajustada na área segura e suporte ao ícone monocromático temático no Android 13+.",
                "Ícones legados e circulares regenerados em todas as densidades para maior nitidez em qualquer tela inicial."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.16",
            title = "Proteção Reforçada de Dados & Abertura Mais Rápida",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Blindagem contra perda de dados: se houver falha temporária ao acessar a chave de proteção do aparelho ou ao abrir arquivos locais, seus dados originais são preservados intactos em quarentena sem sobrescrita automática.",
                "Nova tela segura de recuperação: permite tentar carregar novamente, restaurar um backup (.ufopbackup) ou recomeçar do zero apenas após confirmação explícita.",
                "Abertura do app mais fluida: carregamento do leitor de PDF e do catálogo oficial de salas movido para segundo plano fora da tela inicial.",
                "Motor nativo do mapa otimizado com redução de ~28% no tamanho do componente arm64-v8a e ajustes equivalentes de proteção no iOS."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.15",
            title = "Matrizes Históricas, Resolução por Ingresso & PPCs Oficiais",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Integração de 33 matrizes curriculares históricas completas de 21 cursos (1.650 componentes), preservando as matrizes curadas de Eng. de Controle e Automação (AUT 2024/1 e 2026/1).",
                "Resolução automática por ano e semestre de ingresso na Matriz Curricular e na Grade Dinâmica (FAR, MED, AMB, LTP, EFB/EFL, ECO e outros), sem falso aviso de matriz legada.",
                "Desbloqueio de 4 cursos que estavam sem disciplinas em 2026/2 (D06, EST, LTI e LTT), totalizando 82 matrizes com IDs únicos na Grade Dinâmica.",
                "42 referências oficiais e links de PPCs na seção expansível Matrizes anteriores e PPCs oficiais, além de acesso direto no navegador para cursos ainda pendentes (IA e D05)."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.14",
            title = "Abertura Direta .ufopgrade, AirDrop, QR Code Offline & Mapa Mais Rápido",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Abertura direta de arquivos .ufopgrade recebidos pelo WhatsApp, Telegram, Arquivos ou AirDrop com confirmação segura antes de salvar em Grades de Amigos (respeitando o bloqueio por biometria/PIN).",
                "Interoperabilidade total ufopgrade-v1 entre Android e iOS, com gerenciamento completo de Grades de Amigos e compartilhamento via AirDrop por aproximação (iOS 17+) na Grade Horária.",
                "Compartilhamento e leitura via QR Code 100% offline (UFOPG1:) entre Android e iOS diretamente pela Grade Horária.",
                "Otimizações de performance no Mapa 2D Offline com culling de viewport, cache de geometria/rótulos e carregamento sob demanda."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.13",
            title = "Grade Dinâmica para 48 Cursos da UFOP & Modularização",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Grade Dinâmica Interativa liberada automaticamente para os 48 cursos com disciplinas detalhadas no catálogo UFOP (como Farmácia, entre outros), resolvida pelo curso real e semestre de ingresso do estudante.",
                "Geração acíclica automática de pré-requisitos, requisitos mínimos de carga horária e slots de optativas/eletivas, preservando as matrizes históricas curadas de Eng. de Controle e Automação (2024/1 e 2026/1) e exibindo aviso claro nos 6 cursos ainda sem detalhamento.",
                "Novo seletor modal pesquisável na Grade Dinâmica com busca por curso, código ou campus, exibindo versão curricular, número de disciplinas e carga horária.",
                "Modularização interna das telas de Perfil/Disciplinas e do núcleo em memória, com BuildConfig.VERSION_NAME como fonte única de versão."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.12",
            title = "Adaptação para Tablets, Dobráveis & Matriz 2024/1 Completa",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Layout adaptativo nativo para tablets, dobráveis e modo multi-janela (Material 3 WindowSizeClass + Jetpack WindowManager): Navigation Rail lateral e painéis mestre-detalhe lado a lado em Agenda, Disciplinas e Perfil.",
                "Suporte a todas as orientações em tablets e dobráveis abertos, com detecção de dobradiça (Book / Tabletop) e cards em múltiplas colunas na aba Atividades.",
                "Matriz Curricular 2024/1 (Currículo 2) de Eng. de Controle e Automação completa no catálogo e simulador de CRE (49 disciplinas obrigatórias, 2670h + 300h eletivas + 640h atividades = 3610h), selecionada automaticamente para ingressantes 2024/1–2025/2 sem aviso falso de matriz legada.",
                "Seletor de versão curricular no modal da Matriz Curricular quando o curso possui mais de uma versão cadastrada."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.11",
            title = "Grade Dinâmica com Rotação, Matrizes por Ingresso & Central de Atualizações",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Grade Dinâmica em tela cheia com rotação automática Horizontal/Vertical corrigida e área segura em landscape.",
                "Botão recolher/expandir apenas com seta e botões Horizontal/Vertical/Limpar simétricos para liberar mais largura ao nome do curso.",
                "Versionamento curricular automático pelo semestre de ingresso: Automação 2024/1 · Currículo 2 (2024/1–2025/2) e 2026/1 · Currículo 3 (2026/1+).",
                "Nova aba dedicada de Atualizações & Patches fora do FAQ, e opção Refazer Tour Guiado movida para Configurações."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.10",
            title = "Cabeçalho Recolhível na Grade Dinâmica",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Removido o título duplicado dentro do cartão da Grade Dinâmica para deixar o topo mais limpo;",
                "Novo botão Recolher / Expandir no cabeçalho da Grade Dinâmica, liberando mais área visível para navegar pelas disciplinas sem perder o progresso em tempo real."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.9",
            title = "Correção do Atualizador Interno Android",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Corrigida a instalação direta pelo atualizador interno no Android 14/15: após verificar o SHA-256, o app entrega o pacote diretamente ao instalador nativo do sistema (com barra de progresso real e botão Abrir) preservando 100% dos seus dados;",
                "Cache verificado protegido durante a troca do app para permitir retomar sem baixar novamente e diagnóstico persistido em caso de erro no sistema;",
                "Modo alternativo via sessão PackageInstaller reforçado com confirmação explícita do usuário e limpeza de sessões antigas."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.8",
            title = "Grade Dinâmica Interativa (Matriz 2023 de Automação)",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Nova aba Grade Dinâmica no Perfil (logo abaixo de Métricas & CRE), iniciando com a Matriz 2023 (Currículo 2) de Eng. de Controle e Automação (54 disciplinas · 2970h);",
                "Toque para concluir disciplinas e liberar pré-requisitos em tempo real, com desmarcação automática em cascata para dependentes e aviso dos requisitos faltantes ao tocar em matérias bloqueadas;",
                "Alternância persistida entre visualização Horizontal (colunas por período) e Vertical (linhas por período), ambas com rolagem livre horizontal e vertical, modo tela cheia e salvamento local criptografado."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.7",
            title = "Atualizador In-App, Licença GPLv3 & Página Web",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Novo atualizador automático dentro do app (via GitHub Releases): baixa em segundo plano com barra de progresso, valida integridade via SHA-256 e reinicia preservando 100% dos seus dados;",
                "Nova opção Verificar atualizações (GitHub) em Perfil → FAQ e aviso discreto no topo quando houver nova versão;",
                "Repositório aberto sob licença GNU GPLv3 com nova página web de download direto para Android."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.6",
            title = "Filtro Multi-Tipo em Atividades, Disciplinas & Alinhamento",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Correção na aba Disciplinas ao alternar entre Grade e Barras (sem ocultar matérias ou fechar ao abrir detalhes) e leitura limpa de 12/18 · Atenção;",
                "Novo seletor multi-tipo em Atividades (Todos os tipos ▾) para filtrar um ou mais tipos (Provas, Trabalhos, Seminários e Concluídas) na mesma linha;",
                "Alinhamento corrigido do chip Pendente / Concluída na ficha da avaliação."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.5",
            title = "Salas 2026.2, Disciplinas em Grade/Barras & Polimento Visual",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Salas de aula 2026.2 (ICEB e Bloco de Salas): identificação automática da sala no atestado e na grade; outros prédios permanecem sem sala fixa até nova tabela;",
                "Disciplinas em Grade ou Barras: novo modo de exibição escolhido pelo aluno e cartões mais limpos, sem excesso de selos;",
                "Agenda sem redundância: aviso \"Agora / Próxima aula\" integrado diretamente no card da aula quando você já está no dia dela;",
                "Grade Horária com memória de orientação: o app lembra se você prefere Vertical ou Horizontal ao sair e voltar;",
                "Botões e filtros proporcionais: visual mais compacto e elegante mantendo conforto de toque."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.9.0",
            title = "Calendários Acadêmicos, Agenda Redesenhada & Acessibilidade",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Calendários Acadêmicos 2026.2, 2027.1 e 2027.2 integrados (com referência pública à Resolução CUNI 2945 e calendário presencial 2027).",
                "Agenda redesenhada: 7 dias da semana visíveis sem corte, card inteligente 'Agora / Próxima aula', aviso de período letivo/recesso e remoção do relógio analógico redundante.",
                "Seletores nativos Material 3 de Data e Hora com compensação de fuso horário UTC-3 (sem retroceder dias ao selecionar datas) e entrada por relógio ou teclado.",
                "Grade Horária semanal interativa: toque na aula para detalhes completos, filtro de horários vazios, modo compacto legível e suporte a rotação livre de tela.",
                "Auditoria completa de Acessibilidade (IHC/WCAG AA no tema escuro): contraste aprimorado, alvos de toque >= 48dp, navegação TalkBack aprimorada e confirmação com diálogo antes de excluir registros."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.8.0",
            title = "Segurança, Acessibilidade & Novo Cadastro",
            badge = "ANTERIOR",
            isLatest = false,
            items = listOf(
                "Criptografia local AES-256-GCM (AndroidKeyStore) protegendo dados acadêmicos em disco e remoção imediata de PDFs residuais após cada importação.",
                "Bloqueio opcional do aplicativo por senha e biometria (digital/facial), proteção contra capturas de tela (FLAG_SECURE) e bloqueio progressivo contra tentativas incorretas.",
                "Backup completo criptografado (.ufopbackup) com restauração no cadastro inicial ou em Configurações, e fluxo seguro de saída da conta com aviso de backup.",
                "Sistema global de Acessibilidade: perfil rápido TalkBack, escala de fonte (100% a 145%), alto contraste WCAG, negrito reforçado, redução de movimento e áreas de toque de 56dp.",
                "Cadastro inicial em 4 etapas: atestado com detecção automática de disciplinas EAD, envio opcional de Planos de Ensino (PDF) por disciplina, 7 cores de destaque (incluindo Amarelo, Ciano e Marrom) e acessibilidade.",
                "Tour Guiado animado pelas abas principais, nova área de FAQ & Ajuda e histórico de Notas de Atualização."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.7.5",
            title = "Personalização, Widget & Matriz Legada",
            badge = "ANTERIOR",
            items = listOf(
                "Personalização de cores de destaque com persistência durável e sincronização imediata com o widget da tela inicial.",
                "Correção definitiva do widget acadêmico com atualização automática ao salvar aulas ou alternar tema.",
                "Reorganização do Perfil em sub-abas dedicadas: Métricas & CRE, Personalização e Configurações.",
                "Melhorias de legibilidade no Modo Claro (barra de status transparente com ícones escuros e contraste de interruptores) e proteção para Matriz Curricular Legada (< 2026/1)."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.7",
            title = "Catálogo Curricular, Matriz & Histórico",
            badge = "HISTÓRICO",
            items = listOf(
                "Catálogo com 54 cursos (ref. UFOP) para seleção rápida e acompanhamento detalhado da matriz curricular.",
                "Importação de Histórico Escolar (PDF) com cálculo automático de CRE, carga horária integralizada e simulação de notas.",
                "Exportação e compartilhamento de grades horárias (.ufopgrade) com amigos e escolha de pasta de armazenamento."
            )
        ),
        ReleaseNoteEntry(
            version = "v1.6.5",
            title = "Atestado PDF, Planos de Ensino & Calendário",
            badge = "HISTÓRICO",
            items = listOf(
                "Leitura inteligente do Atestado de Matrícula (PDF) compatível com o Minha UFOP para importar disciplinas, prédios e grade semanal.",
                "Importação de avaliações a partir de Planos de Ensino (PDF) e pacote de Calendário Acadêmico verificado via SHA-256.",
                "Controle completo de presenças, faltas e aulas canceladas com cores por departamento."
            )
        )
    )
}

@Composable
fun ReleaseNotesDialog(
    onDismiss: () -> Unit
) {
    val a11y = LocalCampusAccessibility.current.settings
    val buttonMinHeight = if (a11y.largeTouchTargets) 56.dp else 48.dp

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(CampusSheetRadius),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp,
            border = campusCardBorder(2.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Cabeçalho fixo
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        br.ufop.campus.ui.designsystem.CampusLeadingIcon(
                            icon = Icons.Outlined.AutoAwesome,
                            size = 22.dp,
                            tint = br.ufop.campus.ui.theme.campusAccentTextColor()
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Notas de Atualização",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = "Novidades e evolução do Vida Acadêmica",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minWidth = buttonMinHeight, minHeight = buttonMinHeight)
                            .semantics { contentDescription = "Fechar notas de atualização" }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Conteúdo rolável com todas as versões
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CampusReleaseNotes.versions.forEach { release ->
                        ReleaseVersionCard(
                            release = release,
                            highContrast = a11y.highContrastMode
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Rodapé fixo
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = buttonMinHeight),
                        shape = br.ufop.campus.ui.designsystem.CampusRadius.ControlShape
                    ) {
                        Text(
                            text = "Entendi",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseVersionCard(
    release: ReleaseNoteEntry,
    highContrast: Boolean
) {
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val greenCheckColor = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusCardRadius),
        color = surfaceColor,
        border = if (highContrast) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (release.isLatest) {
                            Icons.Outlined.AutoAwesome
                        } else {
                            Icons.Outlined.History
                        },
                        contentDescription = null,
                        tint = if (release.isLatest) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = release.version,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (release.isLatest) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.semantics { heading() }
                    )
                }

                if (release.isLatest) {
                    Surface(
                        shape = RoundedCornerShape(CampusPillRadius),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = release.badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Text(
                        text = release.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = release.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                release.items.forEach { bullet ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = greenCheckColor,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = bullet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

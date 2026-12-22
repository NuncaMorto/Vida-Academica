package br.ufop.campus.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

private data class FaqAccordionItem(
    val id: String,
    val question: String,
    val answer: String
)
private val PROFILE_FAQ_ITEMS = listOf(
    FaqAccordionItem(
        id = "ufop_absences_25",
        question = "Como funciona o limite de 25% de faltas na UFOP?",
        answer = "Na UFOP, cada hora-aula tem 50 minutos e a aprovação exige no mínimo 75% de frequência (limite de 25% de faltas). Por exemplo, uma disciplina de 60h corresponde a 72 aulas de 50 min, resultando no limite de 18 faltas no semestre (30h = 36 aulas -> 9 faltas; 90h = 108 aulas -> 27 faltas). Aulas marcadas como canceladas não contam como falta."
    ),
    FaqAccordionItem(
        id = "android_widget",
        question = "Como adicionar o widget de horários na tela inicial do Android?",
        answer = "Mantenha pressionado um espaço vazio na tela inicial do seu Android, toque em \"Widgets\" e procure por \"Vida Acadêmica\". Arraste o widget de horários para a tela inicial para acompanhar suas próximas aulas do dia sem abrir o app — ele se adapta automaticamente ao seu tema, cor de destaque e mudanças na grade."
    ),
    FaqAccordionItem(
        id = "share_compare_schedule",
        question = "Como compartilhar minha grade e comparar horários com amigos?",
        answer = "Na aba Estudos → Grade, use a opção de compartilhar para enviar seu arquivo .ufopgrade ou gerar um QR Code. Na própria aba Grade, importe a grade de um amigo para comparar horários livres e aulas em comum."
    ),
    FaqAccordionItem(
        id = "official_calendar_2026_2027",
        question = "Como consultar o calendário acadêmico de 2026.2 e 2027.1?",
        answer = "Acesse a aba Curso → Calendário Acadêmico. No topo da tela, alterne entre os semestres 2026.2, 2027.1 e 2027.2 (com referência às datas públicas divulgadas para o calendário acadêmico) e use os filtros de categoria ou a busca para encontrar qualquer marco."
    ),
    FaqAccordionItem(
        id = "security_pdfs",
        question = "Como funciona a segurança e a exclusão imediata de PDFs?",
        answer = "Todos os seus dados acadêmicos (disciplinas, faltas, notas, histórico e agenda) ficam salvos apenas no seu aparelho e protegidos com criptografia ligada à segurança do próprio Android. Ao importar Atestado de Matrícula, Histórico Escolar, Planos de Ensino ou Calendário em PDF, o aplicativo lê as informações na hora e apaga imediatamente qualquer arquivo temporário usado na leitura."
    ),
    FaqAccordionItem(
        id = "app_lock",
        question = "Como ativar o bloqueio por senha e digital?",
        answer = "Acesse Perfil → Configurações → Segurança & Privacidade e toque em \"Ativar bloqueio por senha\". Defina uma senha com pelo menos 4 caracteres e, se o seu celular possuir biometria cadastrada, habilite o desbloqueio por digital. Após 5 tentativas incorretas de senha, o app aplica um intervalo de proteção progressivo."
    ),
    FaqAccordionItem(
        id = "ead_syllabus",
        question = "Como funcionam os planos de ensino e disciplinas EAD?",
        answer = "Na aba Estudos → Matérias, ao tocar em uma matéria você pode anexar o Plano de Ensino em PDF para extrair cronograma e avaliações automaticamente. Turmas identificadas como EAD ou remotas exibem a indicação EAD e não exibem textos genéricos ou separadores vazios quando não houver sala física ou docente informado."
    ),
    FaqAccordionItem(
        id = "personalization_a11y",
        question = "Onde ficam Personalização e Acessibilidade?",
        answer = "Ambas ficam dentro de Perfil → Configurações → Aparência, Segurança & Acessibilidade. Em Personalização você escolhe Modo Claro/Escuro e uma das 9 cores de destaque (incluindo rosa e azul). Em Acessibilidade há perfil rápido para TalkBack, escala de fonte até 145%, alto contraste, texto em negrito, redução de animações e alvos de toque de 56dp."
    ),
    FaqAccordionItem(
        id = "encrypted_backup_logout",
        question = "Como funciona o backup protegido ao sair da conta?",
        answer = "Ao tocar em \"Sair da conta\" na Central do Perfil, o app oferece primeiro a criação de um arquivo de backup (.ufopbackup) protegido por uma senha escolhida por você. Depois, um segundo aviso confirma se você deseja apagar os dados deste aparelho e fechar o app. Você pode restaurar seu backup a qualquer momento em Configurações → Segurança & Privacidade."
    ),
    FaqAccordionItem(
        id = "legacy_curriculum",
        question = "Entrei na UFOP antes de 2026/1: como fica minha matriz?",
        answer = "O catálogo integrado traz a matriz vigente da UFOP (2026/2). Quem entrou na UFOP antes de 2026/1 pode ter equivalências ou cargas horárias específicas — o app sinaliza essa condição na Matriz Curricular e permite importar seu próprio Histórico Escolar (PDF) para calcular o CRE e acompanhar horas cursadas com precisão."
    )
)
private val GitHubOctocatIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GitHubOctocat",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 0.3f)
            curveTo(5.37f, 0.3f, 0f, 5.67f, 0f, 12.3f)
            curveTo(0f, 17.6f, 3.44f, 22.1f, 8.21f, 23.69f)
            curveTo(8.81f, 23.8f, 9.03f, 23.43f, 9.03f, 23.11f)
            curveTo(9.03f, 22.82f, 9.02f, 22.06f, 9.01f, 21.05f)
            curveTo(5.67f, 21.78f, 4.97f, 19.44f, 4.97f, 19.44f)
            curveTo(4.42f, 18.05f, 3.64f, 17.68f, 3.64f, 17.68f)
            curveTo(2.55f, 16.93f, 3.72f, 16.95f, 3.72f, 16.95f)
            curveTo(4.92f, 17.03f, 5.56f, 18.19f, 5.56f, 18.19f)
            curveTo(6.63f, 20.02f, 8.37f, 19.49f, 9.05f, 19.19f)
            curveTo(9.16f, 18.41f, 9.47f, 17.89f, 9.81f, 17.59f)
            curveTo(7.14f, 17.29f, 4.34f, 16.26f, 4.34f, 11.66f)
            curveTo(4.34f, 10.35f, 4.81f, 9.28f, 5.58f, 8.44f)
            curveTo(5.46f, 8.14f, 5.04f, 6.92f, 5.70f, 5.26f)
            curveTo(5.70f, 5.26f, 6.71f, 4.94f, 9.00f, 6.49f)
            curveTo(9.96f, 6.22f, 10.98f, 6.09f, 12f, 6.09f)
            curveTo(13.02f, 6.09f, 14.04f, 6.23f, 15.0f, 6.49f)
            curveTo(17.29f, 4.94f, 18.30f, 5.26f, 18.30f, 5.26f)
            curveTo(18.95f, 6.91f, 18.54f, 8.13f, 18.42f, 8.44f)
            curveTo(19.19f, 9.28f, 19.66f, 10.35f, 19.66f, 11.66f)
            curveTo(19.66f, 16.27f, 16.85f, 17.28f, 14.18f, 17.58f)
            curveTo(14.61f, 17.95f, 14.99f, 18.68f, 14.99f, 19.80f)
            curveTo(14.99f, 21.40f, 14.98f, 22.70f, 14.98f, 23.09f)
            curveTo(14.98f, 23.41f, 15.20f, 23.79f, 15.81f, 23.67f)
            curveTo(20.56f, 22.1f, 24f, 17.6f, 24f, 12.3f)
            curveTo(24f, 5.67f, 18.63f, 0.3f, 12f, 0.3f)
            close()
        }
    }.build()
}

private val AndroidStackIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "AndroidStack",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color(0xFF3DDC84)),
            pathFillType = PathFillType.EvenOdd
        ) {
            // Cabeça oficial do Android (bugdroid) com antenas e olhos recortados
            moveTo(17.523f, 15.341f)
            curveTo(17.523f, 15.706f, 17.227f, 16.002f, 16.862f, 16.002f)
            curveTo(16.497f, 16.002f, 16.201f, 15.706f, 16.201f, 15.341f)
            curveTo(16.201f, 14.976f, 16.497f, 14.68f, 16.862f, 14.68f)
            curveTo(17.227f, 14.68f, 17.523f, 14.976f, 17.523f, 15.341f)
            close()
            moveTo(7.799f, 15.341f)
            curveTo(7.799f, 15.706f, 7.503f, 16.002f, 7.138f, 16.002f)
            curveTo(6.773f, 16.002f, 6.477f, 15.706f, 6.477f, 15.341f)
            curveTo(6.477f, 14.976f, 6.773f, 14.68f, 7.138f, 14.68f)
            curveTo(7.503f, 14.68f, 7.799f, 14.976f, 7.799f, 15.341f)
            close()
            moveTo(17.6f, 11.48f)
            lineTo(19.65f, 7.93f)
            curveTo(19.77f, 7.72f, 19.7f, 7.45f, 19.49f, 7.33f)
            curveTo(19.28f, 7.21f, 19.01f, 7.28f, 18.89f, 7.49f)
            lineTo(16.81f, 11.09f)
            curveTo(15.36f, 10.43f, 13.73f, 10.06f, 12.0f, 10.06f)
            curveTo(10.27f, 10.06f, 8.64f, 10.43f, 7.19f, 11.09f)
            lineTo(5.11f, 7.49f)
            curveTo(4.99f, 7.28f, 4.72f, 7.21f, 4.51f, 7.33f)
            curveTo(4.3f, 7.45f, 4.23f, 7.72f, 4.35f, 7.93f)
            lineTo(6.4f, 11.48f)
            curveTo(3.15f, 13.24f, 0.94f, 16.51f, 0.6f, 20.36f)
            lineTo(23.4f, 20.36f)
            curveTo(23.06f, 16.51f, 20.85f, 13.24f, 17.6f, 11.48f)
            close()
        }
    }.build()
}

private val KotlinStackIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "KotlinStack",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Polígono geométrico oficial do logotipo Kotlin
        path(fill = SolidColor(Color(0xFF7F52FF))) {
            moveTo(2f, 2f)
            lineTo(22f, 2f)
            lineTo(12f, 12f)
            lineTo(22f, 22f)
            lineTo(2f, 22f)
            close()
        }
    }.build()
}

private val RustStackIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "RustStack",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Roda dentada estilizada (Rust gear) + monograma R central
        path(
            fill = SolidColor(Color(0xFFCE422B)),
            pathFillType = PathFillType.EvenOdd
        ) {
            moveTo(10.8f, 1.8f)
            lineTo(13.2f, 1.8f)
            lineTo(13.7f, 4.0f)
            lineTo(15.6f, 4.8f)
            lineTo(17.5f, 3.6f)
            lineTo(19.2f, 5.3f)
            lineTo(18.0f, 7.2f)
            lineTo(18.8f, 9.1f)
            lineTo(21.0f, 9.6f)
            lineTo(21.0f, 12.0f)
            lineTo(21.0f, 14.4f)
            lineTo(18.8f, 14.9f)
            lineTo(18.0f, 16.8f)
            lineTo(19.2f, 18.7f)
            lineTo(17.5f, 20.4f)
            lineTo(15.6f, 19.2f)
            lineTo(13.7f, 20.0f)
            lineTo(13.2f, 22.2f)
            lineTo(10.8f, 22.2f)
            lineTo(10.3f, 20.0f)
            lineTo(8.4f, 19.2f)
            lineTo(6.5f, 20.4f)
            lineTo(4.8f, 18.7f)
            lineTo(6.0f, 16.8f)
            lineTo(5.2f, 14.9f)
            lineTo(3.0f, 14.4f)
            lineTo(3.0f, 9.6f)
            lineTo(5.2f, 9.1f)
            lineTo(6.0f, 7.2f)
            lineTo(4.8f, 5.3f)
            lineTo(6.5f, 3.6f)
            lineTo(8.4f, 4.8f)
            lineTo(10.3f, 4.0f)
            close()
            // Recorte circular interno da engrenagem
            moveTo(12.0f, 6.2f)
            curveTo(8.8f, 6.2f, 6.2f, 8.8f, 6.2f, 12.0f)
            curveTo(6.2f, 15.2f, 8.8f, 17.8f, 12.0f, 17.8f)
            curveTo(15.2f, 17.8f, 17.8f, 15.2f, 17.8f, 12.0f)
            curveTo(17.8f, 8.8f, 15.2f, 6.2f, 12.0f, 6.2f)
            close()
        }
        // Letra R estilizada no centro da engrenagem
        path(
            fill = null,
            stroke = SolidColor(Color(0xFFCE422B)),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9.4f, 15.4f)
            lineTo(9.4f, 8.6f)
            lineTo(12.6f, 8.6f)
            curveTo(14.0f, 8.6f, 14.9f, 9.4f, 14.9f, 10.6f)
            curveTo(14.9f, 11.8f, 14.0f, 12.5f, 12.6f, 12.5f)
            lineTo(9.4f, 12.5f)
            moveTo(12.4f, 12.5f)
            lineTo(15.0f, 15.4f)
        }
    }.build()
}

private val PythonStackIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "PythonStack",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Serpente superior azul (Python)
        path(
            fill = SolidColor(Color(0xFF3776AB)),
            pathFillType = PathFillType.EvenOdd
        ) {
            moveTo(11.9f, 2.0f)
            curveTo(7.1f, 2.0f, 7.4f, 4.1f, 7.4f, 4.1f)
            lineTo(7.4f, 6.3f)
            lineTo(12.0f, 6.3f)
            lineTo(12.0f, 7.0f)
            lineTo(5.6f, 7.0f)
            curveTo(5.6f, 7.0f, 2.5f, 6.6f, 2.5f, 11.5f)
            curveTo(2.5f, 16.4f, 5.2f, 16.2f, 5.2f, 16.2f)
            lineTo(6.8f, 16.2f)
            lineTo(6.8f, 13.9f)
            curveTo(6.8f, 13.9f, 6.7f, 11.2f, 9.5f, 11.2f)
            lineTo(14.1f, 11.2f)
            curveTo(14.1f, 11.2f, 16.6f, 11.2f, 16.6f, 8.7f)
            lineTo(16.6f, 4.6f)
            curveTo(16.6f, 4.6f, 17.0f, 2.0f, 11.9f, 2.0f)
            close()
            moveTo(9.4f, 3.5f)
            curveTo(9.9f, 3.5f, 10.3f, 3.9f, 10.3f, 4.4f)
            curveTo(10.3f, 4.9f, 9.9f, 5.3f, 9.4f, 5.3f)
            curveTo(8.9f, 5.3f, 8.5f, 4.9f, 8.5f, 4.4f)
            curveTo(8.5f, 3.9f, 8.9f, 3.5f, 9.4f, 3.5f)
            close()
        }
        // Serpente inferior amarela (Python)
        path(
            fill = SolidColor(Color(0xFFFFC107)),
            pathFillType = PathFillType.EvenOdd
        ) {
            moveTo(12.1f, 22.0f)
            curveTo(16.9f, 22.0f, 16.6f, 19.9f, 16.6f, 19.9f)
            lineTo(16.6f, 17.7f)
            lineTo(12.0f, 17.7f)
            lineTo(12.0f, 17.0f)
            lineTo(18.4f, 17.0f)
            curveTo(18.4f, 17.0f, 21.5f, 17.4f, 21.5f, 12.5f)
            curveTo(21.5f, 7.6f, 18.8f, 7.8f, 18.8f, 7.8f)
            lineTo(17.2f, 7.8f)
            lineTo(17.2f, 10.1f)
            curveTo(17.2f, 10.1f, 17.3f, 12.8f, 14.5f, 12.8f)
            lineTo(9.9f, 12.8f)
            curveTo(9.9f, 12.8f, 7.4f, 12.8f, 7.4f, 15.3f)
            lineTo(7.4f, 19.4f)
            curveTo(7.4f, 19.4f, 7.0f, 22.0f, 12.1f, 22.0f)
            close()
            moveTo(14.6f, 20.5f)
            curveTo(14.1f, 20.5f, 13.7f, 20.1f, 13.7f, 19.6f)
            curveTo(13.7f, 19.1f, 14.1f, 18.7f, 14.6f, 18.7f)
            curveTo(15.1f, 18.7f, 15.5f, 19.1f, 15.5f, 19.6f)
            curveTo(15.5f, 20.1f, 15.1f, 20.5f, 14.6f, 20.5f)
            close()
        }
    }.build()
}

private data class TechStackBadgeSpec(
    val name: String,
    val role: String,
    val icon: ImageVector,
    val accentHex: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileFaqSubView() {
    val context = LocalContext.current
    val isDark = LocalCampusThemeController.current.isDark
    val minTouchTarget = campusMinTouchTarget()
    val accentText = campusAccentTextColor()
    val expandedIds = remember { mutableStateMapOf<String, Boolean>() }
    val techStackItems = remember {
        listOf(
            TechStackBadgeSpec("Android", "App nativo", AndroidStackIcon, Color(0xFF3DDC84)),
            TechStackBadgeSpec("Kotlin", "UI Compose", KotlinStackIcon, Color(0xFF7F52FF)),
            TechStackBadgeSpec("Rust", "Motor offline", RustStackIcon, Color(0xFFCE422B)),
            TechStackBadgeSpec("Python", "Dados UFOP", PythonStackIcon, Color(0xFF3776AB))
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = campusCardElevation(1.dp),
            border = campusCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = GitHubOctocatIcon,
                        contentDescription = null,
                        tint = accentText,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "AVISO DE INDEPENDÊNCIA",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentText,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                Text(
                    text = "Projeto estudantil independente e de código aberto",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Este é um aplicativo independente, desenvolvido por estudantes sem qualquer vínculo oficial, endosso ou afiliação com a Universidade Federal de Ouro Preto (UFOP). O código-fonte é aberto, auditável e focado em privacidade local, rapidez offline e acessibilidade.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/NuncaMorto/Vida-Academica")
                        )
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouchTarget),
                    shape = RoundedCornerShape(CampusPillRadius),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = accentText
                    ),
                    border = campusCardBorder()
                ) {
                    Icon(
                        imageVector = GitHubOctocatIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Acessar repositório no GitHub",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text(
            text = "PERGUNTAS FREQUENTES",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .semantics { heading() }
        )

        PROFILE_FAQ_ITEMS.forEach { item ->
            val isExpanded = expandedIds[item.id] == true
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CampusCardRadius),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = campusCardElevation(1.dp),
                border = campusCardBorder()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouchTarget)
                        .clickable { expandedIds[item.id] = !isExpanded }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = item.question,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (isExpanded) {
                                Icons.Default.KeyboardArrowUp
                            } else {
                                Icons.Default.KeyboardArrowDown
                            },
                            contentDescription = if (isExpanded) "Recolher resposta" else "Expandir resposta",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    CampusAnimatedVisibility(visible = isExpanded) {
                        Text(
                            text = item.answer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = campusCardElevation(1.dp),
            border = campusCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "TECNOLOGIAS DO APLICATIVO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentText,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Construído com stack nativa e ferramentas abertas para rodar 100% offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    techStackItems.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { tech ->
                                val chipTint = accessibleTextColor(tech.accentHex, isDark)
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${tech.name}: ${tech.role}"
                                        },
                                    shape = RoundedCornerShape(CampusPillRadius),
                                    color = tech.accentHex.copy(alpha = if (isDark) 0.16f else 0.10f),
                                    border = campusCardBorder()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(22.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = tech.icon,
                                                contentDescription = null,
                                                tint = Color.Unspecified,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = tech.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = chipTint
                                            )
                                            Text(
                                                text = tech.role,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

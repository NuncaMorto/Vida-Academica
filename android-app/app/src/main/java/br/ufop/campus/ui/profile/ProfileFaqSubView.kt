package br.ufop.campus.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.OnestFontFamily
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums
import java.text.Normalizer
import java.util.Locale

private val FAQ_DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

internal fun normalizeFaqSearchText(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    return FAQ_DIACRITICS_REGEX.replace(decomposed, "").lowercase(Locale.ROOT)
}

internal enum class FaqTopicCategory(val label: String) {
    ALL("Tudo"),
    ABSENCES_CRE("Faltas & CRE"),
    GRID_PDF("Grade & PDF"),
    BACKUP("Backup"),
    WIDGETS_MAP("Widgets & Mapa")
}

internal data class FaqAccordionItem(
    val id: String,
    val topic: FaqTopicCategory,
    val badge: String,
    val question: String,
    val answer: String,
    val keywords: String = ""
)

private val PROFILE_FAQ_ITEMS = listOf(
    FaqAccordionItem(
        id = "ufop_absences_25",
        topic = FaqTopicCategory.ABSENCES_CRE,
        badge = "FALTAS & CRE",
        question = "Como funciona o limite de 25% de faltas na UFOP?",
        answer = "Na UFOP, cada hora-aula tem 50 minutos e a aprovação exige no mínimo 75% de frequência (limite de 25% de faltas). Por exemplo, uma disciplina de 60h corresponde a 72 aulas de 50 min, resultando no limite de 18 faltas no semestre (30h = 36 aulas → 9 faltas; 90h = 108 aulas → 27 faltas). Aulas marcadas como canceladas não contam como falta.",
        keywords = "frequencia limite faltas horas aula 50 min reprovacao"
    ),
    FaqAccordionItem(
        id = "security_pdfs",
        topic = FaqTopicCategory.GRID_PDF,
        badge = "PDF & DADOS",
        question = "Importar Atestado e Histórico 100% offline",
        answer = "Todos os seus dados acadêmicos (disciplinas, faltas, notas, histórico e agenda) ficam salvos apenas no seu aparelho e protegidos com criptografia ligada à segurança do próprio Android. Ao importar Atestado de Matrícula, Histórico Escolar, Planos de Ensino ou Calendário em PDF, o aplicativo lê as informações na hora em memória e apaga imediatamente qualquer arquivo temporário.",
        keywords = "pdf privacidade seguranca offline atestado historico escolar"
    ),
    FaqAccordionItem(
        id = "share_compare_schedule",
        topic = FaqTopicCategory.GRID_PDF,
        badge = "GRADE",
        question = "Compartilhar horários e comparar com amigos",
        answer = "Na aba Estudos → Grade, toque em Compartilhar para enviar o arquivo da sua grade ou gerar um QR Code offline compatível com Android e iOS. Na própria aba Grade, importe a grade de colegas para comparar horários livres e aulas em comum.",
        keywords = "compartilhar grade qr code amigos comparar horarios"
    ),
    FaqAccordionItem(
        id = "android_widget",
        topic = FaqTopicCategory.WIDGETS_MAP,
        badge = "WIDGETS",
        question = "Adicionar widget da grade na tela inicial",
        answer = "Mantenha pressionado um espaço vazio na tela inicial do seu Android, toque em \"Widgets\" e procure por \"Vida Acadêmica\". Arraste o widget de horários para acompanhar suas próximas aulas do dia sem abrir o app — ele se adapta automaticamente ao seu tema, paleta de cor e mudanças na grade.",
        keywords = "widget tela inicial home horarios mapa"
    ),
    FaqAccordionItem(
        id = "encrypted_backup_logout",
        topic = FaqTopicCategory.BACKUP,
        badge = "PRIVACIDADE",
        question = "Backup criptografado por senha e exclusão local",
        answer = "Ao tocar em \"Sair da conta\" no Perfil, o app oferece primeiro a criação de um backup protegido por uma senha escolhida por você. Depois, um segundo aviso confirma se você deseja apagar os dados deste aparelho. Você pode restaurar seu backup a qualquer momento em Configurações → Segurança, Privacidade & Backup.",
        keywords = "backup senha criptografado sair conta restaurar"
    ),
    FaqAccordionItem(
        id = "app_lock",
        topic = FaqTopicCategory.BACKUP,
        badge = "SEGURANÇA",
        question = "Como ativar o bloqueio por senha e digital?",
        answer = "Acesse Perfil → Configurações → Segurança, Privacidade & Backup e toque em \"Ativar bloqueio por senha\". Defina uma senha com pelo menos 4 caracteres e, se o seu celular possuir biometria cadastrada, habilite o desbloqueio por digital. Após 5 tentativas incorretas, o app aplica um intervalo de proteção progressivo.",
        keywords = "bloqueio senha digital biometria seguranca"
    ),
    FaqAccordionItem(
        id = "official_calendar_2026_2027",
        topic = FaqTopicCategory.WIDGETS_MAP,
        badge = "CALENDÁRIO",
        question = "Como consultar o calendário acadêmico de 2026/2 e 2027/1?",
        answer = "Acesse a aba Curso → Calendário Acadêmico. No topo da tela, alterne entre os semestres 2026/2, 2027/1 e 2027/2 e use os filtros de categoria para encontrar qualquer marco letivo, feriado ou recesso.",
        keywords = "calendario academico feriado recesso 2026 2027"
    ),
    FaqAccordionItem(
        id = "ead_syllabus",
        topic = FaqTopicCategory.GRID_PDF,
        badge = "PLANO DE ENSINO",
        question = "Como funcionam os planos de ensino e disciplinas EAD?",
        answer = "Na aba Estudos → Matérias ou ao adicionar uma avaliação, você pode anexar o Plano de Ensino em PDF para extrair cronograma e provas automaticamente. Turmas identificadas como EAD exibem indicação limpa sem exigir sala física.",
        keywords = "plano ensino ead provas avaliacoes pdf"
    ),
    FaqAccordionItem(
        id = "legacy_curriculum",
        topic = FaqTopicCategory.ABSENCES_CRE,
        badge = "MATRIZ & CRE",
        question = "Entrei na UFOP antes de 2026/1: como fica minha matriz e CRE?",
        answer = "O catálogo integrado traz as matrizes da UFOP (incluindo versões anteriores). Você pode alternar a versão do currículo na Matriz Curricular ou Grade Dinâmica e importar seu Histórico Escolar (PDF) para calcular o CRE acumulado e semestral com precisão.",
        keywords = "matriz curricular cre historico versao curriculo antigo"
    ),
    FaqAccordionItem(
        id = "personalization_a11y",
        topic = FaqTopicCategory.WIDGETS_MAP,
        badge = "PERSONALIZAÇÃO",
        question = "Onde ficam paletas de cor, tema escuro e acessibilidade?",
        answer = "Ambas ficam em Perfil → Configurações → Aparência, Segurança & Acessibilidade. Em Personalização você escolhe Modo Claro/Escuro, indicador de presença na agenda e uma das 11 paletas (incluindo Ônix e Papel). Em Acessibilidade há perfil TalkBack, fonte até 145%, alto contraste, negrito, redução de animações e alvos de 56dp.",
        keywords = "tema escuro paleta cores onix papel acessibilidade talkback fonte"
    )
)
internal fun filterProfileFaqItems(
    query: String,
    topic: FaqTopicCategory = FaqTopicCategory.ALL
): List<FaqAccordionItem> {
    val normalizedQuery = normalizeFaqSearchText(query)
    return PROFILE_FAQ_ITEMS.filter { item ->
        val matchesTopic = topic == FaqTopicCategory.ALL || item.topic == topic
        val matchesQuery = normalizedQuery.isEmpty() ||
            normalizeFaqSearchText(item.question).contains(normalizedQuery) ||
            normalizeFaqSearchText(item.answer).contains(normalizedQuery) ||
            normalizeFaqSearchText(item.badge).contains(normalizedQuery) ||
            normalizeFaqSearchText(item.keywords).contains(normalizedQuery)
        matchesTopic && matchesQuery
    }
}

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

@Composable
internal fun ProfileFaqSubView() {
    val context = LocalContext.current
    val isDark = LocalCampusThemeController.current.isDark
    val minTouchTarget = campusMinTouchTarget()
    val accentText = campusAccentTextColor()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTopic by rememberSaveable { mutableStateOf(FaqTopicCategory.ALL) }
    val expandedIds = remember { mutableStateMapOf<String, Boolean>() }
    val cleanVersion = remember {
        CampusRepositoryHolder.CURRENT_APP_VERSION.substringBefore("-demo")
    }
    val techStackItems = remember {
        listOf(
            TechStackBadgeSpec("Android", "App nativo", AndroidStackIcon, Color(0xFF3DDC84)),
            TechStackBadgeSpec("Kotlin", "Compose", KotlinStackIcon, Color(0xFF7F52FF)),
            TechStackBadgeSpec("Rust", "Motor offline", RustStackIcon, Color(0xFFCE422B)),
            TechStackBadgeSpec("Python", "Dados UFOP", PythonStackIcon, Color(0xFF3776AB))
        )
    }

    val normalizedQuery = normalizeFaqSearchText(searchQuery)
    val filteredGuides = remember(normalizedQuery, selectedTopic) {
        filterProfileFaqItems(query = searchQuery, topic = selectedTopic)
    }
    val showFeaturedFormulaCard = normalizedQuery.isEmpty() &&
        (selectedTopic == FaqTopicCategory.ALL || selectedTopic == FaqTopicCategory.ABSENCES_CRE)
    val displayedPopularGuides = remember(filteredGuides, showFeaturedFormulaCard) {
        if (showFeaturedFormulaCard) {
            filteredGuides.filterNot { it.id == "ufop_absences_25" }
        } else {
            filteredGuides
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Cabeçalho Docs + Barra de Busca Instantânea
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    tint = accentText,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Documentação & Guias",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Surface(
                shape = RoundedCornerShape(CampusPillRadius),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "v$cleanVersion",
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minTouchTarget),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            ),
            shadowElevation = campusCardElevation(1.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouchTarget)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Buscar dúvidas, faltas, PDF, backup...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Buscar na documentação e perguntas frequentes" },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpar busca",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. Chips de Categoria / Tópico (Tudo, Faltas & CRE, Grade & PDF, Backup, Widgets & Mapa)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val reduceMotion = br.ufop.campus.ui.theme.LocalCampusAccessibility.current.settings.reduceMotion
            FaqTopicCategory.entries.forEach { topic ->
                val isSelected = selectedTopic == topic
                val chipBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    animationSpec = br.ufop.campus.ui.designsystem.CampusMotion.fastTween(reduceMotion),
                    label = "FaqTopicChipBg"
                )
                val chipFg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = br.ufop.campus.ui.designsystem.CampusMotion.fastTween(reduceMotion),
                    label = "FaqTopicChipFg"
                )
                Surface(
                    onClick = { selectedTopic = topic },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        },
                    shape = RoundedCornerShape(CampusPillRadius),
                    color = chipBg,
                    border = if (isSelected) {
                        null
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    }
                ) {
                    Text(
                        text = topic.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = chipFg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // 3. Artigo Estruturado em Destaque com Bloco Callout Visual (Regra de 25% de Faltas UFOP)
        CampusAnimatedVisibility(visible = showFeaturedFormulaCard) {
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
                    Text(
                        text = "GUIA EM DESTAQUE · FALTAS & FREQUÊNCIA",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentText,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "Como funciona o limite de 25% de faltas na UFOP?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Na UFOP, a frequência é contabilizada em horas-aula (50 min), não em horas-relógio:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Callout visual estilo GitHub Docs
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.60f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.40f else 0.22f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "60h = 72h/a → 18 faltas",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = OnestFontFamily
                                    ).tabularNums(),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isDark) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        accentText
                                    }
                                )
                                Text(
                                    text = "30h = 36h/a → 9 faltas\n90h = 108h/a → 27 faltas",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = OnestFontFamily
                                    ).tabularNums(),
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Aprovação exige ≥ 75% de presença. Aulas marcadas como canceladas não somam faltas.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Lista Limpa de Guias Populares (clicáveis / expansíveis)
        Text(
            text = if (normalizedQuery.isEmpty()) "GUIAS POPULARES" else "RESULTADOS (${displayedPopularGuides.size})",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .semantics { heading() }
        )

        if (displayedPopularGuides.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CampusCardRadius),
                color = MaterialTheme.colorScheme.surface,
                border = campusCardBorder()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Nenhum guia encontrado para \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = {
                            searchQuery = ""
                            selectedTopic = FaqTopicCategory.ALL
                        },
                        modifier = Modifier.defaultMinSize(minHeight = minTouchTarget)
                    ) {
                        Text("Mostrar todos os guias")
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CampusCardRadius),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = campusCardElevation(1.dp),
                border = campusCardBorder()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    displayedPopularGuides.forEachIndexed { index, item ->
                        val isExpanded = expandedIds[item.id] == true
                        val rowInteraction = remember(item.id) { MutableInteractionSource() }
                        val faqReduceMotion = br.ufop.campus.ui.theme.LocalCampusAccessibility.current.settings.reduceMotion
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouchTarget)
                                .clickable(
                                    interactionSource = rowInteraction,
                                    indication = null,
                                    onClick = { expandedIds[item.id] = !isExpanded }
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = item.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accentText
                                    )
                                    Text(
                                        text = item.question,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                br.ufop.campus.ui.designsystem.CampusAccordionChevronCapsule(
                                    expanded = isExpanded,
                                    interactionSource = rowInteraction,
                                    reduceMotion = faqReduceMotion
                                )
                            }

                            CampusAnimatedVisibility(visible = isExpanded) {
                                Text(
                                    text = item.answer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                        if (index < displayedPopularGuides.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // 5. Rodapé Editorial: Projeto Estudantil Independente + Stack 2x2 + CTA GitHub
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Projeto estudantil independente",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Sem vínculo oficial UFOP · Código aberto e 100% offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    techStackItems.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { tech ->
                                val chipTint = accessibleTextColor(tech.accentHex, isDark)
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${tech.name}: ${tech.role}"
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = tech.accentHex.copy(alpha = if (isDark) 0.14f else 0.09f),
                                    border = campusCardBorder()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Icon(
                                            imageVector = tech.icon,
                                            contentDescription = null,
                                            tint = Color.Unspecified,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = tech.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = chipTint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = tech.role,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = GitHubOctocatIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Ver código no GitHub",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

package br.ufop.campus.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.curriculum.DynamicGridSummary
import br.ufop.campus.core.ffi.AcademicCalendarUpdatePackage
import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.core.ffi.AcademicProfileSummary
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.semanticAbsenceRiskLevel
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun ProfileOverviewPane(
    activeSemester: String,
    studentProfile: StudentProfile,
    profileSummary: AcademicProfileSummary,
    currentDisciplines: List<DisciplineSummaryCard>,
    creReport: AcademicCreReport,
    dynamicGridSummary: DynamicGridSummary,
    dynamicGridSubtitle: String,
    avatarBitmap: ImageBitmap?,
    pendingCalendarUpdate: AcademicCalendarUpdatePackage?,
    calendarUpdateAppliedMessage: String?,
    isDark: Boolean,
    useTwoPaneLayout: Boolean,
    activeDestination: ProfileDestination?,
    onApplyPendingCalendarUpdate: () -> Unit,
    onDismissCalendarUpdateMessage: () -> Unit,
    onEditProfile: () -> Unit,
    onSelectDestination: (ProfileDestination) -> Unit,
    onOpenDynamicGrid: () -> Unit,
    onRequestLogout: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "APP INDEPENDENTE PARA ESTUDANTES",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Perfil",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Identidade Acadêmica · Semestre $activeSemester",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (pendingCalendarUpdate != null) {
        PendingCalendarUpdateBanner(
            pkg = pendingCalendarUpdate,
            onApply = onApplyPendingCalendarUpdate
        )
    } else if (calendarUpdateAppliedMessage != null) {
        StatusFeedbackBanner(
            message = calendarUpdateAppliedMessage,
            isError = false,
            onDismiss = onDismissCalendarUpdateMessage
        )
    }

    AcademicIdentityCard(
        studentProfile = studentProfile,
        activeSemester = activeSemester,
        activeCampus = profileSummary.activeCampus,
        avatarBitmap = avatarBitmap,
        onEditProfile = onEditProfile
    )

    val surfaceColor = MaterialTheme.colorScheme.surface
    val creAllInProgressNoGrades = remember(creReport) {
        creReport.overallCre == 0.0 &&
            creReport.semesters.isNotEmpty() &&
            creReport.semesters.all { it.approvedCount == 0 && it.failedCount == 0 && it.inProgressCount > 0 }
    }
    val creDisplayValue = if (creAllInProgressNoGrades) {
        "Em curso"
    } else {
        formatScore(creReport.overallCre, 2)
    }
    val integralPercent = remember(creReport.completedHours, creReport.totalRequiredHours, dynamicGridSummary.completionPercent) {
        if (creReport.completedHours > 0) {
            ((creReport.completedHours.toDouble() / creReport.totalRequiredHours.coerceAtLeast(1)) * 100.0)
                .toInt()
                .coerceIn(0, 100)
        } else {
            dynamicGridSummary.completionPercent
        }
    }
    val integralHoursLabel = if (creReport.completedHours > 0) {
        "${creReport.completedHours}/${creReport.totalRequiredHours}h"
    } else {
        "${dynamicGridSummary.completedHours}/${dynamicGridSummary.totalGridHours}h"
    }
    val attentionCount = remember(currentDisciplines) {
        currentDisciplines.count { semanticAbsenceRiskLevel(it.currentAbsences, it.maxAbsences) == 1 }
    }
    val freqValueColor = when {
        profileSummary.coursesAtRisk > 0 -> accessibleTextColor(StatusAbsentRed, isDark, surfaceColor)
        attentionCount > 0 -> accessibleTextColor(
            if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber,
            isDark,
            surfaceColor
        )
        else -> accessibleTextColor(
            if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
            isDark,
            surfaceColor
        )
    }
    val freqStatusLabel = when {
        profileSummary.coursesAtRisk > 0 -> "${profileSummary.coursesAtRisk} em risco"
        attentionCount > 0 -> "$attentionCount em atenção"
        else -> "Controlada"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            onClick = { onSelectDestination(ProfileDestination.METRICS_CRE) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = 84.dp),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            shadowElevation = campusCardElevation(1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "CRE Geral",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = creDisplayValue,
                    style = if (creAllInProgressNoGrades) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleLarge.tabularNums()
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${creReport.totalApproved} aprov.",
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            onClick = onOpenDynamicGrid,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = 84.dp),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            shadowElevation = campusCardElevation(1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Integralizado",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$integralPercent%",
                    style = MaterialTheme.typography.titleLarge.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = integralHoursLabel,
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            onClick = { onSelectDestination(ProfileDestination.METRICS_CRE) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = 84.dp),
            shape = RoundedCornerShape(CampusCardRadius),
            color = when {
                profileSummary.coursesAtRisk > 0 ->
                    StatusAbsentRed.copy(alpha = if (isDark) 0.16f else 0.08f)
                attentionCount > 0 ->
                    (if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber)
                        .copy(alpha = if (isDark) 0.16f else 0.08f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = campusCardBorder(),
            shadowElevation = campusCardElevation(1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Frequência",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${profileSummary.totalAbsences}/${profileSummary.totalMaxAbsences}",
                    style = MaterialTheme.typography.titleLarge.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = freqStatusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = freqValueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val rightDestination = activeDestination ?: ProfileDestination.METRICS_CRE
    SettingsCategoryGroup(title = "Central do Perfil") {
        SettingsMenuRow(
            icon = Icons.Outlined.Analytics,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Métricas & CRE",
            subtitle = "CRE ${formatScore(creReport.overallCre, 2)} · ${profileSummary.totalAbsences}/${profileSummary.totalMaxAbsences} faltas · ${creReport.completedHours}/${creReport.totalRequiredHours}h",
            isSelected = useTwoPaneLayout && rightDestination == ProfileDestination.METRICS_CRE,
            onClick = { onSelectDestination(ProfileDestination.METRICS_CRE) }
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
        SettingsMenuRow(
            icon = Icons.Outlined.AccountTree,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Grade Dinâmica",
            subtitle = dynamicGridSubtitle,
            onClick = onOpenDynamicGrid
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
        SettingsMenuRow(
            icon = Icons.Outlined.Settings,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Configurações",
            subtitle = "Personalização, segurança, acessibilidade, campus, PDFs, tour guiado e suporte",
            isSelected = useTwoPaneLayout && rightDestination == ProfileDestination.SETTINGS,
            onClick = { onSelectDestination(ProfileDestination.SETTINGS) }
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
        SettingsMenuRow(
            icon = Icons.Outlined.SystemUpdate,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Atualizações",
            subtitle = "Checar novas versões no GitHub e histórico de patches (v${CampusRepositoryHolder.CURRENT_APP_VERSION})",
            isSelected = useTwoPaneLayout && rightDestination == ProfileDestination.UPDATES,
            onClick = { onSelectDestination(ProfileDestination.UPDATES) }
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
        SettingsMenuRow(
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "FAQ & Ajuda",
            subtitle = "Dúvidas frequentes e informações sobre o funcionamento offline",
            isSelected = useTwoPaneLayout && rightDestination == ProfileDestination.FAQ,
            onClick = { onSelectDestination(ProfileDestination.FAQ) }
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
        SettingsMenuRow(
            icon = Icons.AutoMirrored.Outlined.ExitToApp,
            iconTint = StatusAbsentRed,
            title = "Sair da conta",
            subtitle = "Fazer backup protegido por senha e encerrar sessão neste aparelho",
            onClick = onRequestLogout
        )
    }
}

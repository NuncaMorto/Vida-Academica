package br.ufop.campus.ui.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.curriculum.UfopCourseCurriculum
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

@Composable
internal fun OnboardingStep1ProfileAndAttestation(
    fullName: String,
    onFullNameChange: (String) -> Unit,
    courseName: String,
    onCourseNameChange: (String) -> Unit,
    registrationNumber: String,
    onRegistrationNumberChange: (String) -> Unit,
    selectedCampus: String,
    onSelectCampus: (String) -> Unit,
    avatarBitmap: ImageBitmap?,
    isImportingPdf: Boolean,
    catalogCourses: List<UfopCourseCurriculum>,
    identifiedCourse: UfopCourseCurriculum?,
    onSelectCatalogCourse: (UfopCourseCurriculum) -> Unit,
    onPickPhoto: () -> Unit,
    onImportAttestationPdf: () -> Unit,
    onContinue: () -> Unit,
    buttonMinHeight: Dp
) {
    val accentText = campusAccentTextColor()
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val density = LocalDensity.current
    var showAttestationInfoDialog by remember { mutableStateOf(false) }
    var campusMenuExpanded by remember { mutableStateOf(false) }
    var campusAnchorWidthPx by remember { mutableIntStateOf(0) }

    // Seletor circular de foto de perfil (96.dp Circle) + botão único centralizado
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Surface(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isImportingPdf, onClick = onPickPhoto),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap,
                        contentDescription = "Foto de perfil selecionada",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        val initials = extractInitials(fullName)
                        if (initials.isNotEmpty()) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = "Selecionar foto",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.background)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.AddAPhoto,
                        contentDescription = "Escolher foto",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        TextButton(
            onClick = onPickPhoto,
            enabled = !isImportingPdf,
            shape = CampusRadius.ControlShape,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Text(
                text = if (avatarBitmap != null) "Trocar foto" else "Escolher foto",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    // Botão enxuto para importar Atestado de Matrícula (PDF) + ícone 'i' informativo no canto
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        FilledTonalButton(
            onClick = onImportAttestationPdf,
            enabled = !isImportingPdf,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = buttonMinHeight),
            shape = CampusRadius.ControlShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            if (isImportingPdf) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Text(
                    text = "Lendo atestado em PDF...",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Text(
                    text = "Importar Atestado (PDF)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            onClick = { showAttestationInfoDialog = true },
            modifier = Modifier
                .defaultMinSize(minWidth = buttonMinHeight, minHeight = buttonMinHeight)
                .size(buttonMinHeight)
                .semantics {
                    role = Role.Button
                    contentDescription = "Informações sobre o Atestado de Matrícula em PDF"
                },
            shape = CampusRadius.ControlShape,
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder()
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = accentText,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Text(
            text = "ou preencha manualmente",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }

    // Campos manuais de cadastro
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            OutlinedTextField(
                value = fullName,
                onValueChange = onFullNameChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nome completo") },
                placeholder = { Text("Ex.: Ana Carolina Silva") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null
                    )
                },
                singleLine = true,
                shape = CampusRadius.InputShape
            )

            OutlinedTextField(
                value = courseName,
                onValueChange = onCourseNameChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Curso") },
                placeholder = { Text("Ex.: Engenharia de Controle e Automação") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.School,
                        contentDescription = null
                    )
                },
                singleLine = true,
                shape = CampusRadius.InputShape
            )

            UfopCourseSuggestionAndPickerBlock(
                courseName = courseName,
                campusHint = selectedCampus,
                catalogCourses = catalogCourses,
                identifiedCourse = identifiedCourse,
                onSelectCourse = onSelectCatalogCourse
            )

            OutlinedTextField(
                value = registrationNumber,
                onValueChange = onRegistrationNumberChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Número de matrícula") },
                placeholder = { Text("Ex.: 24.2.1165") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Badge,
                        contentDescription = null
                    )
                },
                singleLine = true,
                shape = CampusRadius.InputShape
            )

            // Seletor dropdown arredondado para Campus universitário
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Campus universitário",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                val chevronRotation by animateFloatAsState(
                    targetValue = if (campusMenuExpanded) 180f else 0f,
                    animationSpec = CampusMotion.standardTween(reduceMotion),
                    label = "CampusDropdownChevron"
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { campusMenuExpanded = !campusMenuExpanded },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (campusAnchorWidthPx != coords.size.width) {
                                    campusAnchorWidthPx = coords.size.width
                                }
                            }
                            .defaultMinSize(minHeight = maxOf(buttonMinHeight, 54.dp))
                            .semantics {
                                role = Role.DropdownList
                                contentDescription = "Campus universitário: $selectedCampus. Toque para alterar."
                            },
                        shape = CampusRadius.InputShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (campusMenuExpanded) 1.5.dp else 1.dp,
                            color = if (campusMenuExpanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = accentText,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = selectedCampus,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(22.dp)
                                    .rotate(chevronRotation)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = campusMenuExpanded,
                        onDismissRequest = { campusMenuExpanded = false },
                        modifier = if (campusAnchorWidthPx > 0) {
                            Modifier.width(with(density) { campusAnchorWidthPx.toDp() })
                        } else {
                            Modifier
                        },
                        shape = CampusRadius.CardShape,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        UFOP_CAMPUS_OPTIONS.forEach { campus ->
                            val isSelected = selectedCampus == campus
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = campus,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            accentText
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.LocationOn,
                                        contentDescription = null,
                                        tint = if (isSelected) accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selecionado",
                                            tint = accentText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    onSelectCampus(campus)
                                    campusMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // CTA primário -> avança para Tela 2 (salva rascunho com onboardingCompleted = false)
    Button(
        onClick = onContinue,
        enabled = !isImportingPdf,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = buttonMinHeight),
        shape = CampusRadius.ControlShape
    ) {
        Text(
            text = "Continuar",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.width(CampusSpacing.Sm))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
    }

    Text(
        text = "Aplicativo independente para estudantes, sem vínculo oficial ou afiliação com a Universidade Federal de Ouro Preto (UFOP).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = CampusSpacing.Xs)
    )

    if (showAttestationInfoDialog) {
        AlertDialog(
            onDismissRequest = { showAttestationInfoDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = null,
                    tint = accentText
                )
            },
            title = {
                Text(
                    text = "Atestado de Matrícula (PDF)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Compatível com o Atestado de Matrícula em PDF emitido no Minha UFOP para preencher automaticamente nome, matrícula, curso, disciplinas, prédios e grade horária.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• Disciplinas EAD são detectadas automaticamente.\n• Privacidade: o arquivo PDF é lido apenas na memória e nunca fica salvo no aparelho.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAttestationInfoDialog = false }) {
                    Text("Entendi")
                }
            }
        )
    }
}

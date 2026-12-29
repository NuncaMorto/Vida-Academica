package br.ufop.campus.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusCardBorder
import kotlinx.coroutines.launch

/**
 * Retorna um callback de fechamento suave para `ModalBottomSheet` que anima `sheetState.hide()`
 * antes de invocar [onDismiss] (respeitando `reduceMotion` e prevenindo duplo disparo).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberAnimatedSheetDismiss(
    sheetState: SheetState,
    reduceMotion: Boolean = LocalCampusAccessibility.current.settings.reduceMotion,
    onDismiss: () -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    var isDismissing by remember { mutableStateOf(false) }

    return remember(sheetState, reduceMotion) {
        {
            if (!isDismissing) {
                isDismissing = true
                if (reduceMotion) {
                    try {
                        currentOnDismiss()
                    } finally {
                        isDismissing = false
                    }
                } else {
                    scope.launch {
                        try {
                            sheetState.hide()
                            currentOnDismiss()
                        } finally {
                            isDismissing = false
                        }
                    }
                }
            }
        }
    }
}

/**
 * Estrutura padronizada de BottomSheet (`CampusRadius.SheetTopShape`), com alça de arraste,
 * cabeçalho com botão de fechar `>= 48.dp` ("Fechar"), área de conteúdo e ação primária opcional no rodapé.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusSheetScaffold(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    showDragHandle: Boolean = true,
    primaryActionLabel: String? = null,
    primaryActionEnabled: Boolean = true,
    onPrimaryAction: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val animatedDismiss = rememberAnimatedSheetDismiss(
        sheetState = sheetState,
        onDismiss = onDismiss
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier.statusBarsPadding(),
        shape = CampusRadius.SheetTopShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = if (showDragHandle) {
            { BottomSheetDefaults.DragHandle() }
        } else {
            null
        }
    ) {
        SyncDialogSystemBars()
        CampusSheetScaffoldContent(
            title = title,
            subtitle = subtitle,
            onDismiss = animatedDismiss,
            primaryActionLabel = primaryActionLabel,
            primaryActionEnabled = primaryActionEnabled,
            onPrimaryAction = onPrimaryAction,
            content = content
        )
    }
}

/**
 * Conteúdo interno reutilizável para folhas que já gerenciam o container `ModalBottomSheet` externamente.
 */
@Composable
fun CampusSheetScaffoldContent(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    primaryActionLabel: String? = null,
    primaryActionEnabled: Boolean = true,
    onPrimaryAction: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val a11y = LocalCampusAccessibility.current.settings
    val touchTarget = campusTouchTargetSize()
    val closeVisualSize = if (a11y.largeTouchTargets) 44.dp else 36.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = CampusSpacing.Xl,
                    top = CampusSpacing.Xs,
                    end = CampusSpacing.Lg,
                    bottom = CampusSpacing.Md
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(CampusSpacing.Xs))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(CampusSpacing.Sm))

            Surface(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(closeVisualSize)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Fechar"
                    },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                border = if (a11y.highContrastMode) campusCardBorder(1.5.dp) else null
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CampusSpacing.Xl, vertical = CampusSpacing.Sm),
            content = content
        )

        if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
            Button(
                onClick = onPrimaryAction,
                enabled = primaryActionEnabled,
                shape = CampusRadius.ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = CampusSpacing.Xl,
                        end = CampusSpacing.Xl,
                        top = CampusSpacing.Md,
                        bottom = CampusSpacing.Lg
                    )
                    .heightIn(min = touchTarget)
            ) {
                Text(
                    text = primaryActionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

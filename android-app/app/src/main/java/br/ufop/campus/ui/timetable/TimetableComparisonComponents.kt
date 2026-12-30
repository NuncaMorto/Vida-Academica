package br.ufop.campus.ui.timetable

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.FriendScheduleInfo
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun GradeSelectorDropdown(
    selectedGradeLabel: String,
    activeFriend: FriendScheduleInfo?,
    studentProfile: StudentProfile,
    friendSchedules: List<FriendScheduleInfo>,
    isDark: Boolean,
    toolbarVisualHeight: Dp,
    onSelectMyGrade: () -> Unit,
    onSelectFriend: (String) -> Unit,
    onRequestRemoveFriend: (FriendScheduleInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        val userDisplayName = studentProfile.fullName.ifBlank { "Você" }
        val selectorAvatar = resolveGradeSelectorAvatarSource(
            activeFriend = activeFriend,
            studentProfile = studentProfile
        )
        ExpressiveSelectorPill(
            label = selectedGradeLabel,
            isHighlighted = activeFriend != null,
            leadingAvatarName = selectorAvatar.displayName,
            leadingAvatarBase64 = selectorAvatar.avatarBase64,
            leadingAvatarFilePath = selectorAvatar.avatarFilePath,
            visualHeight = toolbarVisualHeight,
            onClick = { expanded = true }
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = CampusRadius.CardShape,
            containerColor = MaterialTheme.colorScheme.surface,
            border = campusCardBorder()
        ) {
            val isViewingMyGrade = activeFriend == null
            val themeAccent = campusAccentTextColor()
            DropdownMenuItem(
                leadingIcon = {
                    FriendAvatarBadge(
                        friendName = userDisplayName,
                        avatarBase64 = null,
                        avatarFilePath = studentProfile.avatarPath,
                        size = 28.dp
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Minha grade",
                            fontWeight = if (isViewingMyGrade) {
                                FontWeight.Bold
                            } else {
                                FontWeight.SemiBold
                            },
                            color = if (isViewingMyGrade) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                themeAccent
                            }
                        )
                        val mySubtitle = when {
                            !isViewingMyGrade && studentProfile.fullName.isNotBlank() ->
                                "${studentProfile.fullName} · Voltar para minha grade"
                            !isViewingMyGrade ->
                                "Voltar para minha grade"
                            studentProfile.fullName.isNotBlank() ->
                                studentProfile.fullName
                            else ->
                                "Sua grade atual"
                        }
                        Text(
                            text = mySubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                trailingIcon = {
                    if (isViewingMyGrade) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selecionado",
                            tint = themeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "Voltar",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = themeAccent
                        )
                    }
                },
                onClick = {
                    onSelectMyGrade()
                    expanded = false
                }
            )

            if (friendSchedules.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                friendSchedules.forEach { friend ->
                    val isSelected = activeFriend?.id == friend.id
                    DropdownMenuItem(
                        leadingIcon = {
                            FriendAvatarBadge(
                                friendName = friend.friendName,
                                avatarBase64 = friend.avatarBase64,
                                size = 28.dp
                            )
                        },
                        text = {
                            Column {
                                Text(
                                    text = friend.friendName,
                                    fontWeight = if (isSelected) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    }
                                )
                                val subtitleText = if (friend.courseName.isNotBlank()) {
                                    "${friend.courseName} · Semestre ${friend.semester}"
                                } else {
                                    "Semestre ${friend.semester}"
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    expanded = false
                                    onRequestRemoveFriend(friend)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remover grade de ${friend.friendName}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        onClick = {
                            onSelectFriend(friend.id)
                            expanded = false
                        }
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Adicione a grade de amigos pelo botão de compartilhar!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun FriendAvatarBadge(
    friendName: String,
    avatarBase64: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    avatarFilePath: String? = null
) {
    val normalizedBase64 = remember(avatarBase64) {
        avatarBase64?.trim()?.takeIf { it.isNotEmpty() }
    }
    val normalizedFilePath = remember(avatarFilePath) {
        avatarFilePath?.trim()?.takeIf { it.isNotEmpty() }
    }
    val cachedBitmap = remember(normalizedBase64, normalizedFilePath) {
        normalizedBase64?.let { clean ->
            friendAvatarBitmapCache.get(clean)
        } ?: normalizedFilePath?.let { cleanPath ->
            val file = File(cleanPath)
            if (file.exists()) localAvatarBitmapCache.get("${cleanPath}:${file.lastModified()}") else null
        }
    }
    var decodedBitmap by remember(normalizedBase64, normalizedFilePath) {
        mutableStateOf<Bitmap?>(cachedBitmap)
    }
    LaunchedEffect(normalizedBase64, normalizedFilePath) {
        if (decodedBitmap != null) return@LaunchedEffect
        if (normalizedBase64 == null && normalizedFilePath == null) {
            decodedBitmap = null
            return@LaunchedEffect
        }
        decodedBitmap = withContext(Dispatchers.IO) {
            if (normalizedBase64 != null) {
                decodeAvatarBase64(normalizedBase64)
            } else {
                decodeLocalAvatarFile(normalizedFilePath)
            }
        }
    }
    val imageBitmap = remember(decodedBitmap) {
        decodedBitmap?.asImageBitmap()
    }
    val density = LocalDensity.current
    val effectiveSize = resolveAvatarBadgeSize(baseSize = size, fontScale = density.fontScale)
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = "Foto de $friendName",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(effectiveSize)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape)
        )
    } else {
        val initialsFontSize = with(density) { (effectiveSize * 0.40f).toSp() }
        val initialsLineHeight = with(density) { (effectiveSize * 0.44f).toSp() }
        Surface(
            modifier = modifier.size(effectiveSize),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = buildInitials(friendName),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = initialsFontSize,
                        lineHeight = initialsLineHeight
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun FriendScheduleFooterCard(
    friend: FriendScheduleInfo,
    semester: String,
    minTouchTarget: Dp,
    onBackToMyGrade: () -> Unit
) {
    val themeAccent = campusAccentTextColor()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                FriendAvatarBadge(
                    friendName = friend.friendName,
                    avatarBase64 = friend.avatarBase64,
                    size = 48.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = friend.friendName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = friend.courseName.ifBlank { "Estudante" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = themeAccent
                    )
                    Text(
                        text = "Grade compartilhada · Semestre $semester",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            FilledTonalButton(
                onClick = onBackToMyGrade,
                modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                shape = CampusRadius.ControlShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = themeAccent
                )
            ) {
                Text(
                    text = "Minha grade",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun RemoveFriendConfirmDialog(
    friendToDelete: FriendScheduleInfo,
    minTouchTarget: Dp,
    onDismiss: () -> Unit,
    onConfirmRemove: () -> Unit
) {
    // IHC-02: Confirmação antes de remover grade de um amigo
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CampusRadius.CardShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Remover grade de ${friendToDelete.friendName}?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "A grade compartilhada de ${friendToDelete.friendName} (${friendToDelete.semester}) será removida da sua lista. Você poderá importá-la novamente quando quiser.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = minTouchTarget)
            ) {
                Text(
                    text = "Cancelar",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmRemove,
                modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusAbsentRed,
                    contentColor = Color.White
                ),
                shape = CampusRadius.ControlShape
            ) {
                Text(
                    text = "Remover",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

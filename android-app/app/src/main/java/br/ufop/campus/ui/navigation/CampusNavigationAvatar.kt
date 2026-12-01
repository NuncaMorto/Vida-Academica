package br.ufop.campus.ui.navigation

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.ui.theme.campusAccentTextColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val navAvatarBitmapCache: LruCache<String, ImageBitmap> by lazy {
    LruCache<String, ImageBitmap>(6)
}

private val navAvatarLatestByPath = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

@Composable
internal fun rememberCachedNavAvatarBitmap(
    avatarPath: String?,
    avatarRefreshKey: Any
): ImageBitmap? {
    val initialBitmap = remember(avatarPath) {
        avatarPath?.takeIf { it.isNotBlank() }?.let { navAvatarLatestByPath[it] }
    }
    val avatarBitmap by produceState<ImageBitmap?>(
        initialValue = initialBitmap,
        key1 = avatarPath,
        key2 = avatarRefreshKey
    ) {
        value = if (avatarPath.isNullOrBlank()) {
            navAvatarLatestByPath.clear()
            null
        } else {
            withContext(Dispatchers.IO) {
                decodeNavAvatarBitmapCached(avatarPath, maxSizePx = 96)
            }
        }
    }
    return avatarBitmap
}

@Composable
internal fun ProfileTabAvatarIcon(
    avatarBitmap: ImageBitmap?,
    studentName: String,
    isSelected: Boolean,
    highContrast: Boolean,
    contentColor: Color
) {
    val activeAccentText = campusAccentTextColor()
    val ringWidth = if (isSelected) 2.dp else 1.dp
    val ringColor = when {
        isSelected && highContrast -> contentColor
        isSelected -> activeAccentText
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val initials = remember(studentName) { extractNavInitials(studentName) }

    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(
                if (isSelected) {
                    if (highContrast) {
                        contentColor.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    }
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .border(width = ringWidth, color = ringColor, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            avatarBitmap != null -> {
                Image(
                    bitmap = avatarBitmap,
                    contentDescription = "Perfil",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
            initials.isNotEmpty() -> {
                Text(
                    text = initials,
                    fontSize = 10.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected && !highContrast) activeAccentText else contentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Perfil",
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

internal fun extractNavInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts.first().take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}

private fun decodeNavAvatarBitmapCached(path: String, maxSizePx: Int = 96): ImageBitmap? {
    val file = File(path)
    if (!file.exists() || !file.isFile) {
        navAvatarLatestByPath.remove(path)
        return null
    }
    val key = "$path:${file.lastModified()}:${file.length()}:$maxSizePx"
    navAvatarBitmapCache.get(key)?.let { hit ->
        navAvatarLatestByPath[path] = hit
        return hit
    }
    val decoded = runCatching {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sampleSize = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / sampleSize > maxSizePx) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOptions)?.asImageBitmap()
    }.getOrNull()
    if (decoded != null) {
        navAvatarBitmapCache.put(key, decoded)
        navAvatarLatestByPath[path] = decoded
    }
    return decoded
}

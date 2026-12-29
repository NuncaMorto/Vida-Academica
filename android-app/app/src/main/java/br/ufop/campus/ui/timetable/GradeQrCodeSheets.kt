package br.ufop.campus.ui.timetable

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import br.ufop.campus.core.ffi.UfopGradeCodec
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusSheetRadius
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class GradeQrTab(val label: String) {
    MY_QR("Meu QR Code"),
    SCAN_QR("Ler QR Code")
}

private sealed interface QrGenerationState {
    data object Loading : QrGenerationState
    data class Ready(val qrPayload: String, val bitmap: ImageBitmap) : QrGenerationState
    data class Error(val message: String) : QrGenerationState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GradeQrCodeSheet(
    studentName: String,
    semester: String,
    coursesCount: Int = 0,
    bundleJson: String,
    minTouchTarget: Dp,
    initialTab: GradeQrTab = GradeQrTab.MY_QR,
    onQrScanned: (String) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val displayName = studentName.ifBlank { "Estudante UFOP" }

    var activeTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var copiedInline by remember(bundleJson) { mutableStateOf(false) }
    var cameraPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var invalidQrWarning by remember { mutableStateOf<String?>(null) }
    var cameraInitError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraPermissionGranted = granted
    }

    // Atualiza o estado da permissão se o usuário retornar das Configurações do sistema.
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraPermissionGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(activeTab) {
        invalidQrWarning = null
        cameraInitError = null
        if (activeTab == GradeQrTab.SCAN_QR && !cameraPermissionGranted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val qrState by produceState<QrGenerationState>(
        initialValue = QrGenerationState.Loading,
        key1 = bundleJson
    ) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val qrText = UfopGradeCodec.encodeCompactQr(bundleJson)
                val hints = mapOf(
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                    EncodeHintType.CHARACTER_SET to "UTF-8",
                    EncodeHintType.MARGIN to 2
                )
                val matrix = QRCodeWriter().encode(
                    qrText,
                    BarcodeFormat.QR_CODE,
                    720,
                    720,
                    hints
                )
                val width = matrix.width
                val height = matrix.height
                val pixels = IntArray(width * height)
                for (y in 0 until height) {
                    val rowOffset = y * width
                    for (x in 0 until width) {
                        pixels[rowOffset + x] = if (matrix.get(x, y)) {
                            AndroidColor.BLACK
                        } else {
                            AndroidColor.WHITE
                        }
                    }
                }
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
                QrGenerationState.Ready(
                    qrPayload = qrText,
                    bitmap = bitmap.asImageBitmap()
                )
            }.getOrElse { err ->
                QrGenerationState.Error(
                    err.message ?: "Não foi possível gerar o QR Code da sua grade."
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        scrimColor = Color.Black.copy(alpha = 0.56f),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = CampusSheetRadius, topEnd = CampusSheetRadius)
    ) {
        SyncDialogSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (activeTab == GradeQrTab.MY_QR) {
                        "QR Code da Grade"
                    } else {
                        "Ler QR Code de colega"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = if (activeTab == GradeQrTab.MY_QR) {
                        val semFormatted = semester.replace('.', '/')
                        if (coursesCount > 0) {
                            "$semFormatted · $coursesCount disciplinas selecionadas"
                        } else {
                            "$displayName · Semestre $semFormatted"
                        }
                    } else {
                        "Aponte para o QR Code de um colega (Android ou iOS)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            GradeQrTabSelector(
                activeTab = activeTab,
                minTouchTarget = minTouchTarget,
                onSelectTab = { selectedTab -> activeTab = selectedTab }
            )

            // Mantém altura mínima consistente entre as duas abas para evitar salto vertical
            // na barra de abas ao alternar "Meu QR Code" ↔ "Ler QR Code".
            val qrTabBodyMinHeight = if (minTouchTarget > 48.dp) 392.dp else 376.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = qrTabBodyMinHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
            ) {
                val reduceMotion = br.ufop.campus.ui.theme.LocalCampusAccessibility.current.settings.reduceMotion
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        CampusMotion.directionalTabTransform(
                            reduceMotion = reduceMotion,
                            forward = targetState.ordinal >= initialState.ordinal
                        )
                    },
                    label = "GradeQrTabContentTransition"
                ) { tab ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (tab) {
                            GradeQrTab.MY_QR -> {
                                MyGradeQrTabContent(
                                    displayName = displayName,
                                    qrState = qrState,
                                    copiedInline = copiedInline,
                                    minTouchTarget = minTouchTarget,
                                    onCopyPayload = { payload ->
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(
                                            ClipData.newPlainText("Código QR da Grade UFOP", payload)
                                        )
                                        copiedInline = true
                                        onCopiedFeedback("Código QR copiado para a área de transferência!")
                                    }
                                )
                            }

                            GradeQrTab.SCAN_QR -> {
                                GradeQrScannerTabContent(
                                    cameraPermissionGranted = cameraPermissionGranted,
                                    cameraInitError = cameraInitError,
                                    invalidQrWarning = invalidQrWarning,
                                    minTouchTarget = minTouchTarget,
                                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    onOpenSettings = {
                                        runCatching {
                                            val settingsIntent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            )
                                            context.startActivity(settingsIntent)
                                        }
                                    },
                                    onQrScanned = onQrScanned,
                                    onInvalidQrFound = {
                                        invalidQrWarning = "QR Code reconhecido, mas não é uma grade do Vida Acadêmica."
                                    },
                                    onCameraInitError = { errorMessage ->
                                        cameraInitError = errorMessage
                                    }
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minTouchTarget),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Text(
                    text = "Fechar",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun GradeQrTabSelector(
    activeTab: GradeQrTab,
    minTouchTarget: Dp,
    onSelectTab: (GradeQrTab) -> Unit
) {
    val tabMinHeight = maxOf(48.dp, minTouchTarget)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = campusCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradeQrTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = tabMinHeight)
                        .clip(RoundedCornerShape(12.dp))
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelectTab(tab) }
                        )
                        .semantics { selected = isSelected },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = tabMinHeight)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MyGradeQrTabContent(
    displayName: String,
    qrState: QrGenerationState,
    copiedInline: Boolean,
    minTouchTarget: Dp,
    onCopyPayload: (String) -> Unit
) {
    when (qrState) {
        is QrGenerationState.Loading -> {
            Surface(
                modifier = Modifier.size(252.dp),
                shape = RoundedCornerShape(CampusCardRadius),
                color = Color.White,
                border = campusCardBorder(),
                shadowElevation = campusCardElevation(2.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        is QrGenerationState.Ready -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = campusCardBorder(),
                tonalElevation = 0.dp,
                shadowElevation = 2.dp
            ) {
                Image(
                    bitmap = qrState.bitmap,
                    contentDescription = "QR Code da grade de $displayName",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .padding(18.dp)
                        .sizeIn(maxWidth = 220.dp, maxHeight = 220.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )
            }
        }

        is QrGenerationState.Error -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = qrState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }

    Text(
        text = "Escaneie em outro dispositivo em\nEstudos → Grade → Compartilhar → Ler QR Code.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )

    if (copiedInline) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Código QR copiado para a área de transferência",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }

    val readyState = qrState as? QrGenerationState.Ready
    FilledTonalButton(
        onClick = {
            val payload = readyState?.qrPayload ?: return@FilledTonalButton
            onCopyPayload(payload)
        },
        enabled = readyState != null,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minTouchTarget),
        shape = RoundedCornerShape(16.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Copiar código QR",
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GradeQrScannerTabContent(
    cameraPermissionGranted: Boolean,
    cameraInitError: String?,
    invalidQrWarning: String?,
    minTouchTarget: Dp,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onQrScanned: (String) -> Unit,
    onInvalidQrFound: () -> Unit,
    onCameraInitError: (String?) -> Unit
) {
    if (!cameraPermissionGranted) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = campusCardBorder()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Permissão de câmera necessária",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "A câmera é usada exclusivamente offline no seu aparelho para ler o QR Code da grade compartilhada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = onRequestPermission,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minTouchTarget),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = "Permitir câmera",
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minTouchTarget),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = "Abrir configurações",
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    } else {
        GradeQrCameraPreview(
            onQrScanned = onQrScanned,
            onInvalidQrFound = onInvalidQrFound,
            onCameraInitError = onCameraInitError
        )

        if (cameraInitError == null && invalidQrWarning == null) {
            Text(
                text = "Centralize o QR Code do colega dentro da moldura para importar automaticamente",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        if (cameraInitError != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = cameraInitError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (invalidQrWarning != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = invalidQrWarning,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun GradeQrCameraPreview(
    onQrScanned: (String) -> Unit,
    onInvalidQrFound: () -> Unit,
    onCameraInitError: (String?) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val hasHandledResult = remember { AtomicBoolean(false) }

    DisposableEffect(lifecycleOwner, previewView) {
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val qrReader = QRCodeReader()
        val frameBuffers = QrFrameScratchBuffers()
        val decodeHints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null
        var boundPreview: Preview? = null
        var boundImageAnalysis: ImageAnalysis? = null
        var isDisposed = false
        var lastInvalidQrNanos = 0L

        cameraProviderFuture.addListener(
            {
                if (isDisposed) {
                    // Composição já descartada: não derrubar bindings ativos de outra aba/reabertura.
                    return@addListener
                }
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                analyzeQrFrame(
                                    imageProxy = imageProxy,
                                    qrReader = qrReader,
                                    decodeHints = decodeHints,
                                    frameBuffers = frameBuffers,
                                    hasHandledResult = hasHandledResult,
                                    onValidQrFound = { rawText ->
                                        mainExecutor.execute {
                                            if (!isDisposed) {
                                                onQrScanned(rawText)
                                            }
                                        }
                                    },
                                    onInvalidQrFound = {
                                        val nowNanos = System.nanoTime()
                                        if (nowNanos - lastInvalidQrNanos >= INVALID_QR_THROTTLE_NANOS) {
                                            lastInvalidQrNanos = nowNanos
                                            mainExecutor.execute {
                                                if (!isDisposed) {
                                                    onInvalidQrFound()
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    boundProvider = cameraProvider
                    boundPreview = preview
                    boundImageAnalysis = imageAnalysis
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                    onCameraInitError(null)
                }.onFailure { err ->
                    if (!isDisposed) {
                        onCameraInitError(
                            err.message ?: "Não foi possível iniciar a câmera neste dispositivo."
                        )
                    }
                }
            },
            mainExecutor
        )

        onDispose {
            isDisposed = true
            val provider = boundProvider
            val preview = boundPreview
            val imageAnalysis = boundImageAnalysis
            boundProvider = null
            boundPreview = null
            boundImageAnalysis = null
            runCatching { imageAnalysis?.clearAnalyzer() }
            if (provider != null) {
                val useCases = listOfNotNull(preview, imageAnalysis).toTypedArray()
                if (useCases.isNotEmpty()) {
                    runCatching { provider.unbind(*useCases) }
                }
            }
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .sizeIn(maxWidth = 276.dp, maxHeight = 276.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(22.dp))
            .border(
                width = 1.5.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                shape = RoundedCornerShape(22.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize(0.68f)
                .border(
                    width = 2.dp,
                    color = Color.White.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(18.dp)
                )
        )
    }
}

private const val INVALID_QR_THROTTLE_NANOS: Long = 1_500_000_000L

private class QrFrameScratchBuffers {
    private var yBytes: ByteArray = ByteArray(0)
    private var rowData: ByteArray = ByteArray(0)

    fun ensureYBytes(size: Int): ByteArray {
        if (yBytes.size < size) {
            yBytes = ByteArray(size)
        }
        return yBytes
    }

    fun ensureRowData(size: Int): ByteArray {
        if (rowData.size < size) {
            rowData = ByteArray(size)
        }
        return rowData
    }
}

private fun analyzeQrFrame(
    imageProxy: ImageProxy,
    qrReader: QRCodeReader,
    decodeHints: Map<DecodeHintType, Any>,
    frameBuffers: QrFrameScratchBuffers,
    hasHandledResult: AtomicBoolean,
    onValidQrFound: (String) -> Unit,
    onInvalidQrFound: () -> Unit
) {
    try {
        if (hasHandledResult.get()) return
        val planes = imageProxy.planes
        if (planes.isEmpty()) return

        val width = imageProxy.width
        val height = imageProxy.height
        if (width <= 0 || height <= 0) return

        val yPlane = planes[0]
        val yBuffer = yPlane.buffer
        yBuffer.rewind()
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val expectedLength = width * height
        val yBytes = frameBuffers.ensureYBytes(expectedLength)

        if (pixelStride == 1 && rowStride == width) {
            yBuffer.get(yBytes, 0, minOf(expectedLength, yBuffer.remaining()))
        } else {
            val rowData = frameBuffers.ensureRowData(rowStride)
            for (row in 0 until height) {
                val remaining = yBuffer.remaining()
                if (remaining <= 0) break
                val bytesToRead = minOf(rowStride, remaining)
                yBuffer.get(rowData, 0, bytesToRead)
                val destOffset = row * width
                if (pixelStride == 1) {
                    System.arraycopy(rowData, 0, yBytes, destOffset, minOf(width, bytesToRead))
                } else {
                    var srcIdx = 0
                    for (col in 0 until width) {
                        if (srcIdx >= bytesToRead) break
                        yBytes[destOffset + col] = rowData[srcIdx]
                        srcIdx += pixelStride
                    }
                }
            }
        }

        val source = PlanarYUVLuminanceSource(
            yBytes,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )

        val decodedText = try {
            qrReader.decode(BinaryBitmap(HybridBinarizer(source)), decodeHints).text
        } catch (_: Throwable) {
            qrReader.reset()
            try {
                qrReader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), decodeHints).text
            } catch (_: Throwable) {
                null
            }
        } finally {
            qrReader.reset()
        }?.trim()

        if (!decodedText.isNullOrEmpty()) {
            val isValidGrade = UfopGradeCodec.parseAndValidatePreview(
                rawText = decodedText,
                sourceLabel = "QR Code"
            ).isSuccess
            if (isValidGrade) {
                if (hasHandledResult.compareAndSet(false, true)) {
                    onValidQrFound(decodedText)
                }
            } else {
                onInvalidQrFound()
            }
        }
    } finally {
        imageProxy.close()
    }
}

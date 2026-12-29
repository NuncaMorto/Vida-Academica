package br.ufop.campus.ui.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.security.AppLockManager
import br.ufop.campus.ui.designsystem.CampusArchBackdrop
import br.ufop.campus.ui.designsystem.CampusBrandMedallion
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_PIN_LENGTH = 4

/**
 * Tela cheia de bloqueio (Rodada 3 · Opção A — Página 12) com medalhão oficial real,
 * arcos sutis, 4 pontos PIN, teclado numérico circular minimalista, biometria e
 * alternância opcional para teclado completo (senhas alfanuméricas ou > 4 dígitos).
 */
@Composable
fun AppLockOverlay(
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val activity = remember(context) { context.findActivity() }
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val reduceMotion = a11y.reduceMotion
    val minTouchHeight = if (a11y.largeTouchTargets) 56.dp else 48.dp
    val accentText = campusAccentTextColor()
    val errorTextColor = accessibleTextColor(
        StatusAbsentRed,
        isDark,
        MaterialTheme.colorScheme.background
    )

    var status by remember { mutableStateOf(AppLockManager.getStatus(context)) }
    var pinInput by rememberSaveable { mutableStateOf("") }
    var useFullKeyboard by rememberSaveable { mutableStateOf(false) }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var lockoutRemainingMs by remember { mutableLongStateOf(status.lockoutRemainingMs) }
    var biometricAutoLaunched by rememberSaveable { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }

    val archReveal = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0.25f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            archReveal.snapTo(1f)
        } else {
            archReveal.animateTo(1f, CampusMotion.dataRevealTween(false))
        }
    }

    val isLockedOut = lockoutRemainingMs > 0L
    val lockoutSeconds = ((lockoutRemainingMs + 999L) / 1000L).coerceAtLeast(0L)
    val canUseBiometric = status.biometricEnabled && status.biometricHardwareAvailable && activity != null

    // Bloqueia botão Voltar físico/gesto enquanto o app estiver trancado.
    BackHandler(enabled = true) { /* Mantém bloqueado */ }

    fun triggerBiometric() {
        val hostActivity = activity ?: return
        errorMessage = null
        AppLockManager.launchBiometricPrompt(
            activity = hostActivity,
            onSuccess = {
                pinInput = ""
                password = ""
                errorMessage = null
                onUnlocked()
            },
            onFailure = { message ->
                errorMessage = message
            },
            onCancel = {
                // Usuário optou por digitar o PIN/senha manualmente.
            }
        )
    }

    fun attemptCredentialUnlock(candidate: String, fromPinPad: Boolean) {
        if (isLockedOut || isVerifying) return
        if (candidate.isEmpty()) {
            errorMessage = if (fromPinPad) {
                "Digite seu PIN para desbloquear."
            } else {
                "Digite sua senha para desbloquear."
            }
            return
        }
        isVerifying = true
        errorMessage = null
        scope.launch {
            val result = AppLockManager.verifyPasswordAsync(context, candidate)
            isVerifying = false
            when (result) {
                is AppLockManager.VerifyLockResult.Success -> {
                    pinInput = ""
                    password = ""
                    errorMessage = null
                    lockoutRemainingMs = 0L
                    onUnlocked()
                }
                is AppLockManager.VerifyLockResult.Failed -> {
                    status = AppLockManager.getStatus(context)
                    pinInput = ""
                    password = ""
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (result.lockoutMs > 0L) {
                        lockoutRemainingMs = result.lockoutMs
                        val seconds = ((result.lockoutMs + 999L) / 1000L).coerceAtLeast(1L)
                        errorMessage = "Muitas tentativas incorretas. Aguarde ${formatCooldown(seconds)}."
                    } else {
                        errorMessage = if (result.attemptsRemaining > 0) {
                            val plural = if (result.attemptsRemaining == 1) "tentativa restante" else "tentativas restantes"
                            "${if (fromPinPad) "PIN incorreto" else "Senha incorreta"}. ${result.attemptsRemaining} $plural."
                        } else {
                            "${if (fromPinPad) "PIN incorreto" else "Senha incorreta"}. Tente novamente."
                        }
                    }
                }
            }
        }
    }

    fun appendPinDigit(digit: String) {
        if (isLockedOut || isVerifying || pinInput.length >= DEFAULT_PIN_LENGTH) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        errorMessage = null
        val updated = pinInput + digit
        pinInput = updated
        if (updated.length == DEFAULT_PIN_LENGTH) {
            attemptCredentialUnlock(updated, fromPinPad = true)
        }
    }

    fun removeLastPinDigit() {
        if (isLockedOut || isVerifying || pinInput.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        pinInput = pinInput.dropLast(1)
    }

    // Contagem regressiva em tempo real do cooldown após tentativas incorretas.
    LaunchedEffect(lockoutRemainingMs > 0L) {
        while (lockoutRemainingMs > 0L) {
            delay(1_000L)
            val updated = AppLockManager.getStatus(context)
            status = updated
            lockoutRemainingMs = updated.lockoutRemainingMs
            if (updated.lockoutRemainingMs <= 0L) {
                errorMessage = null
            }
        }
    }

    // Dispara automaticamente o leitor biométrico ao exibir a tela de bloqueio, se habilitado.
    LaunchedEffect(canUseBiometric, isLockedOut) {
        if (canUseBiometric && !isLockedOut && !biometricAutoLaunched) {
            biometricAutoLaunched = true
            triggerBiometric()
        }
    }

    val feedbackText = when {
        isLockedOut -> "Bloqueio temporário ativo. Aguarde ${formatCooldown(lockoutSeconds)}."
        !errorMessage.isNullOrBlank() -> errorMessage
        else -> null
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            CampusArchBackdrop(
                isDark = isDark,
                accentColor = MaterialTheme.colorScheme.primary,
                revealProgress = archReveal.value,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = CampusSpacing.Xxl, vertical = CampusSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Cabeçalho centralizado: Medalhão oficial real + Título + Subtítulo + 4 pontos PIN
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CampusBrandMedallion(
                        isDark = isDark,
                        size = 76.dp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (useFullKeyboard) "Digite sua senha" else "Digite seu PIN",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )

                    Text(
                        text = feedbackText ?: if (canUseBiometric) {
                            "Use a senha ou biometria para continuar"
                        } else {
                            "Use sua senha para continuar"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (feedbackText != null) {
                            errorTextColor
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics {
                            if (feedbackText != null) {
                                liveRegion = LiveRegionMode.Polite
                            }
                        }
                    )

                    if (!useFullKeyboard) {
                        Spacer(modifier = Modifier.height(6.dp))
                        PinDotIndicators(
                            enteredCount = pinInput.length,
                            totalDots = DEFAULT_PIN_LENGTH,
                            isError = feedbackText != null,
                            reduceMotion = reduceMotion
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                AnimatedContent(
                    targetState = useFullKeyboard,
                    transitionSpec = { CampusMotion.numericCrossfadeTransform(reduceMotion) },
                    label = "AppLockInputMode"
                ) { fullKeyboardMode ->
                    if (!fullKeyboardMode) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 320.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            val keypadRows = listOf(
                                listOf("1", "2", "3"),
                                listOf("4", "5", "6"),
                                listOf("7", "8", "9")
                            )
                            keypadRows.forEach { rowDigits ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    rowDigits.forEach { digit ->
                                        PinKeypadDigitButton(
                                            digit = digit,
                                            enabled = !isLockedOut && !isVerifying,
                                            reduceMotion = reduceMotion,
                                            onClick = { appendPinDigit(digit) }
                                        )
                                    }
                                }
                            }

                            // Linha inferior: Biometria · 0 · Apagar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canUseBiometric) {
                                    PinKeypadActionButton(
                                        contentDescription = "Desbloquear com Digital ou Biometria",
                                        enabled = !isVerifying,
                                        reduceMotion = reduceMotion,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = if (a11y.highContrastMode) campusCardBorder() else null,
                                        onClick = { triggerBiometric() }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Fingerprint,
                                            contentDescription = null,
                                            tint = accentText,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.size(72.dp))
                                }

                                PinKeypadDigitButton(
                                    digit = "0",
                                    enabled = !isLockedOut && !isVerifying,
                                    reduceMotion = reduceMotion,
                                    onClick = { appendPinDigit("0") }
                                )

                                PinKeypadActionButton(
                                    contentDescription = "Apagar último dígito",
                                    enabled = !isLockedOut && !isVerifying && pinInput.isNotEmpty(),
                                    reduceMotion = reduceMotion,
                                    containerColor = Color.Transparent,
                                    border = null,
                                    onClick = { removeLastPinDigit() }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                        contentDescription = null,
                                        tint = if (pinInput.isNotEmpty()) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        },
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            if (isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            TextButton(
                                onClick = {
                                    pinInput = ""
                                    errorMessage = null
                                    useFullKeyboard = true
                                },
                                shape = CampusRadius.ControlShape,
                                modifier = Modifier.defaultMinSize(minHeight = minTouchHeight)
                            ) {
                                Text(
                                    text = "Usar teclado completo",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 400.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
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
                                        value = password,
                                        onValueChange = {
                                            password = it
                                            if (!isLockedOut) errorMessage = null
                                        },
                                        label = { Text("Senha do aplicativo") },
                                        placeholder = { Text("Digite sua senha") },
                                        singleLine = true,
                                        enabled = !isLockedOut && !isVerifying,
                                        isError = errorMessage != null,
                                        shape = CampusRadius.InputShape,
                                        visualTransformation = if (passwordVisible) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { passwordVisible = !passwordVisible },
                                                modifier = Modifier.semantics {
                                                    contentDescription = if (passwordVisible) {
                                                        "Ocultar senha"
                                                    } else {
                                                        "Mostrar senha"
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (passwordVisible) {
                                                        Icons.Rounded.VisibilityOff
                                                    } else {
                                                        Icons.Rounded.Visibility
                                                    },
                                                    contentDescription = null
                                                )
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { attemptCredentialUnlock(password, fromPinPad = false) }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .semantics {
                                                contentDescription = "Campo de senha para desbloquear o aplicativo"
                                            }
                                    )

                                    Button(
                                        onClick = { attemptCredentialUnlock(password, fromPinPad = false) },
                                        enabled = !isLockedOut && !isVerifying && password.isNotEmpty(),
                                        shape = CampusRadius.ControlShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = maxOf(minTouchHeight, 52.dp))
                                            .semantics {
                                                contentDescription = "Desbloquear aplicativo com senha"
                                            }
                                    ) {
                                        if (isVerifying) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Verificando...",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else {
                                            Text(
                                                text = if (isLockedOut) {
                                                    "Aguarde ${formatCooldown(lockoutSeconds)}"
                                                } else {
                                                    "Desbloquear"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    if (canUseBiometric) {
                                        OutlinedButton(
                                            onClick = { triggerBiometric() },
                                            enabled = !isVerifying,
                                            shape = CampusRadius.ControlShape,
                                            border = campusCardBorder(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = maxOf(minTouchHeight, 52.dp))
                                                .semantics {
                                                    contentDescription = "Desbloquear com Digital ou Biometria"
                                                }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Fingerprint,
                                                contentDescription = null,
                                                tint = accentText,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Desbloquear com biometria",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            TextButton(
                                onClick = {
                                    password = ""
                                    errorMessage = null
                                    useFullKeyboard = false
                                },
                                shape = CampusRadius.ControlShape,
                                modifier = Modifier.defaultMinSize(minHeight = minTouchHeight)
                            ) {
                                Text(
                                    text = "Voltar para teclado PIN",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun PinDotIndicators(
    enteredCount: Int,
    totalDots: Int,
    isError: Boolean,
    reduceMotion: Boolean
) {
    val activeColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val emptyBorderColor = MaterialTheme.colorScheme.outlineVariant

    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics {
            contentDescription = "$enteredCount de $totalDots dígitos inseridos"
        }
    ) {
        repeat(totalDots) { index ->
            val filled = index < enteredCount
            val dotScale by animateFloatAsState(
                targetValue = if (filled && !reduceMotion) 1.12f else 1f,
                animationSpec = CampusMotion.pressSpring(reduceMotion),
                label = "PinDotScale_$index"
            )
            val dotColor by animateColorAsState(
                targetValue = if (filled) activeColor else Color.Transparent,
                animationSpec = CampusMotion.fastTween(reduceMotion),
                label = "PinDotColor_$index"
            )
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(
                        width = 1.5.dp,
                        color = if (filled) activeColor else emptyBorderColor,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun PinKeypadDigitButton(
    digit: String,
    enabled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.94f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "PinDigitScale_$digit"
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(0.5.dp),
        modifier = Modifier
            .size(72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                role = Role.Button
                contentDescription = "Dígito $digit"
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.tabularNums(),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PinKeypadActionButton(
    contentDescription: String,
    enabled: Boolean,
    reduceMotion: Boolean,
    containerColor: Color,
    border: BorderStroke?,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.94f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "PinActionScale"
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = containerColor,
        border = border,
        modifier = Modifier
            .size(72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

private fun formatCooldown(seconds: Long): String {
    val mins = seconds / 60L
    val secs = seconds % 60L
    return if (mins > 0L) {
        "${mins}min ${secs}s"
    } else {
        "${secs}s"
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

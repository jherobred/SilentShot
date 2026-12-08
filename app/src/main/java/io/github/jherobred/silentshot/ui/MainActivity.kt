package io.github.jherobred.silentshot.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jherobred.silentshot.data.AppStateStore
import io.github.jherobred.silentshot.data.AppUiState
import io.github.jherobred.silentshot.service.SilentShotAccessibilityService
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/**
 * Control and HyperOS onboarding screen for enabling and monitoring SilentShot.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppStateStore.init(applicationContext)

        setContent {
            val uiState by AppStateStore.state.collectAsState()
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            var isEnabledInSettings by remember {
                mutableStateOf(isAccessibilityServiceEnabled(context))
            }

            LaunchedEffect(uiState.serviceConnected) {
                isEnabledInSettings = isAccessibilityServiceEnabled(context)
            }

            DisposableEffect(lifecycleOwner, context) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        isEnabledInSettings = isAccessibilityServiceEnabled(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            SilentShotTheme {
                SilentShotScreen(
                    uiState = uiState,
                    isEnabledInSettings = isEnabledInSettings,
                    onToggleFloatingButton = { enabled ->
                        AppStateStore.setFloatingButtonEnabled(context, enabled)
                    },
                    onOpenAccessibilitySettings = { onLaunchError ->
                        launchSettingsIntent(
                            context = context,
                            intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                            onError = onLaunchError,
                        )
                    },
                    onOpenAppInfo = { onLaunchError ->
                        launchSettingsIntent(
                            context = context,
                            intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                            onError = onLaunchError,
                        )
                    },
                )
            }
        }
    }
}

private enum class ServiceBindingStatus {
    ACTIVE,
    ENABLED_NOT_BOUND,
    NOT_ENABLED,
}

private data class StatusPalette(
    val container: Color,
    val content: Color,
    val indicator: Color,
)

private data class SilentShotExtendedColors(
    val cardBorder: Color,
    val buttonBorder: Color,
    val activeStatus: StatusPalette,
    val warningStatus: StatusPalette,
    val inactiveStatus: StatusPalette,
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF60CDFF),
    onPrimary = Color(0xFF07131D),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFE2E8F0),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF121824),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1A2232),
    onSurfaceVariant = Color(0xFFA3B3C6),
    outline = Color(0xFF283548),
    errorContainer = Color(0xFF2A1215),
    onErrorContainer = Color(0xFFFCA5A5),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0369A1),
    onPrimary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    errorContainer = Color(0xFFFEF2F2),
    onErrorContainer = Color(0xFF991B1B),
)

private val DarkExtendedColors = SilentShotExtendedColors(
    cardBorder = Color(0xFF283548),
    buttonBorder = Color(0xFF64748B),
    activeStatus = StatusPalette(
        container = Color(0xFF0F2922),
        content = Color(0xFF6EE7B7),
        indicator = Color(0xFF34D399),
    ),
    warningStatus = StatusPalette(
        container = Color(0xFF29200D),
        content = Color(0xFFFCD34D),
        indicator = Color(0xFFFBBF24),
    ),
    inactiveStatus = StatusPalette(
        container = Color(0xFF1E293B),
        content = Color(0xFFCBD5E1),
        indicator = Color(0xFF94A3B8),
    ),
)

private val LightExtendedColors = SilentShotExtendedColors(
    cardBorder = Color(0xFFCBD5E1),
    buttonBorder = Color(0xFF64748B),
    activeStatus = StatusPalette(
        container = Color(0xFFECFDF5),
        content = Color(0xFF065F46),
        indicator = Color(0xFF047857),
    ),
    warningStatus = StatusPalette(
        container = Color(0xFFFFFBEB),
        content = Color(0xFF92400E),
        indicator = Color(0xFFB45309),
    ),
    inactiveStatus = StatusPalette(
        container = Color(0xFFF1F5F9),
        content = Color(0xFF334155),
        indicator = Color(0xFF475569),
    ),
)

@Composable
private fun SilentShotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography(),
        content = content,
    )
}

@Composable
private fun SilentShotScreen(
    uiState: AppUiState,
    isEnabledInSettings: Boolean,
    onToggleFloatingButton: (Boolean) -> Unit,
    onOpenAccessibilitySettings: ((String) -> Unit) -> Unit,
    onOpenAppInfo: ((String) -> Unit) -> Unit,
) {
    val darkTheme = isSystemInDarkTheme()
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val showLaunchError: (String) -> Unit = { message ->
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val status = when {
        uiState.serviceConnected -> ServiceBindingStatus.ACTIVE
        isEnabledInSettings -> ServiceBindingStatus.ENABLED_NOT_BOUND
        else -> ServiceBindingStatus.NOT_ENABLED
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HeaderSection()

                StatusCard(
                    status = status,
                    extendedColors = extendedColors,
                    onOpenAccessibilitySettings = {
                        onOpenAccessibilitySettings(showLaunchError)
                    },
                )

                FloatingButtonCard(
                    enabled = uiState.floatingButtonEnabled,
                    extendedColors = extendedColors,
                    onToggle = onToggleFloatingButton,
                )

                HyperOsSetupCard(
                    extendedColors = extendedColors,
                    onOpenAppInfo = { onOpenAppInfo(showLaunchError) },
                    onOpenAccessibilitySettings = {
                        onOpenAccessibilitySettings(showLaunchError)
                    },
                )

                DiagnosticsFooter(
                    lastSavedEpochMs = uiState.lastSavedEpochMs,
                    lastErrorMessage = uiState.lastErrorMessage,
                    borderColor = extendedColors.cardBorder,
                )
            }
        }
    }
}

@Composable
private fun HeaderSection() {
    Column(
        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "SilentShot",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "Silent full-screen screenshot button saving to DCIM/Screenshots.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusCard(
    status: ServiceBindingStatus,
    extendedColors: SilentShotExtendedColors,
    onOpenAccessibilitySettings: () -> Unit,
) {
    val palette = when (status) {
        ServiceBindingStatus.ACTIVE -> extendedColors.activeStatus
        ServiceBindingStatus.ENABLED_NOT_BOUND -> extendedColors.warningStatus
        ServiceBindingStatus.NOT_ENABLED -> extendedColors.inactiveStatus
    }
    val statusLabel = when (status) {
        ServiceBindingStatus.ACTIVE -> "Active"
        ServiceBindingStatus.ENABLED_NOT_BOUND -> "Enabled (not bound yet)"
        ServiceBindingStatus.NOT_ENABLED -> "Not enabled"
    }
    val statusDetail = when (status) {
        ServiceBindingStatus.ACTIVE -> "Accessibility service is bound and listening."
        ServiceBindingStatus.ENABLED_NOT_BOUND ->
            "Enabled in Accessibility Settings, but the system has not bound the service process."
        ServiceBindingStatus.NOT_ENABLED ->
            "Turn on the SilentShot Accessibility service to show the floating shutter button."
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extendedColors.cardBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Service status",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.container,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.indicator),
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.content,
                    )
                }
            }

            Text(
                text = statusDetail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = "Open Accessibility Settings",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun FloatingButtonCard(
    enabled: Boolean,
    extendedColors: SilentShotExtendedColors,
    onToggle: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extendedColors.cardBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = enabled,
                    role = Role.Switch,
                    onValueChange = onToggle,
                )
                .padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Floating button",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Hides automatically during capture and on the lock screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedBorderColor = extendedColors.buttonBorder,
                ),
            )
        }
    }
}

@Composable
private fun HyperOsSetupCard(
    extendedColors: SilentShotExtendedColors,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extendedColors.cardBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Xiaomi HyperOS Setup",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "Complete these three steps once after installing the APK.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(color = extendedColors.cardBorder)

            SetupStepRow(
                stepNumber = "1",
                title = "Allow restricted settings",
                description = "For sideloaded APKs, open App Info, tap the top-right menu (or scroll to the bottom), and enable Allow restricted settings.",
                buttonLabel = "Open App Info",
                buttonBorderColor = extendedColors.buttonBorder,
                onClick = onOpenAppInfo,
            )

            HorizontalDivider(color = extendedColors.cardBorder)

            SetupStepRow(
                stepNumber = "2",
                title = "Enable Accessibility service",
                description = "Open Accessibility Settings -> Downloaded apps -> SilentShot -> Turn on.",
                buttonLabel = "Accessibility Settings",
                buttonBorderColor = extendedColors.buttonBorder,
                onClick = onOpenAccessibilitySettings,
            )

            HorizontalDivider(color = extendedColors.cardBorder)

            SetupStepRow(
                stepNumber = "3",
                title = "Keep alive on HyperOS",
                description = "In App Info, set Battery saver to No restrictions, and lock SilentShot in Recent Apps.",
                buttonLabel = "Open App Info",
                buttonBorderColor = extendedColors.buttonBorder,
                onClick = onOpenAppInfo,
            )
        }
    }
}

@Composable
private fun SetupStepRow(
    stepNumber: String,
    title: String,
    description: String,
    buttonLabel: String,
    buttonBorderColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stepNumber,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.heightIn(min = 44.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, buttonBorderColor),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsFooter(
    lastSavedEpochMs: Long?,
    lastErrorMessage: String?,
    borderColor: Color,
) {
    val formattedTime = remember(lastSavedEpochMs) {
        lastSavedEpochMs?.let { epochMs ->
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(epochMs))
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (formattedTime != null) {
                    "Last saved: $formattedTime"
                } else {
                    "No captures yet"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!lastErrorMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = "Last error: $lastErrorMessage",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val accessibilityEnabled = Settings.Secure.getInt(
        context.contentResolver,
        Settings.Secure.ACCESSIBILITY_ENABLED,
        0,
    ) == 1
    if (!accessibilityEnabled) {
        return false
    }

    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    if (enabledServices.isBlank()) {
        return false
    }

    val expectedComponent = ComponentName(context, SilentShotAccessibilityService::class.java)
    val fullName = expectedComponent.flattenToString()
    val shortName = expectedComponent.flattenToShortString()

    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabledServices)
    while (splitter.hasNext()) {
        val entry = splitter.next().trim()
        if (entry.equals(fullName, ignoreCase = true) ||
            entry.equals(shortName, ignoreCase = true)
        ) {
            return true
        }
        val parsed = ComponentName.unflattenFromString(entry)
        if (parsed == expectedComponent) {
            return true
        }
    }
    return false
}

private fun launchSettingsIntent(
    context: Context,
    intent: Intent,
    onError: (String) -> Unit,
) {
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        onError("Unable to open Android Settings on this device.")
    }
}

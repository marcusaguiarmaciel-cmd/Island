package com.island.app.ui.main

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.island.app.core.model.IslandActivity
import com.island.app.core.model.IslandState
import com.island.app.core.model.OverlayEngineMode
import com.island.app.core.model.SpringPreset
import com.island.app.core.util.PermissionHelper
import com.island.app.ui.theme.IslandTheme
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            IslandTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Phase2ControlScreen(viewModel = viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        window?.decorView?.post {
            viewModel.refreshCutout(window?.decorView?.rootWindowInsets)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Phase2ControlScreen(viewModel: MainViewModel) {
    val uiState by viewModel.islandUiState.collectAsStateWithLifecycle()
    val perms by viewModel.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
        if (perms.overlayGranted) {
            viewModel.toggleFallbackOverlay(true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Island",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Fase 2 • Mídia (Palette API) & Chamadas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            EngineStatusBadge(mode = uiState.engineMode)
        }

        // Phase 2: Media & Calls Listener Card
        SectionCard(title = "Mídia & Chamadas em Tempo Real", icon = Icons.Rounded.MusicNote) {
            Text(
                text = "Conceda Acesso a Notificações para a ilha detectar Spotify, YouTube Music, Apple Music e chamadas (Telefone, WhatsApp, Telegram, Meet).",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { PermissionHelper.openNotificationListenerSettings(context) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (perms.notificationListenerEnabled) {
                        Color(0xFF16A34A)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            ) {
                Icon(
                    imageVector = if (perms.notificationListenerEnabled) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.NotificationsActive
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (perms.notificationListenerEnabled) {
                        "Acesso a Notificações Ativo"
                    } else {
                        "Ativar Acesso a Notificações"
                    }
                )
            }

            // Live activity indicator
            val livePrimary = uiState.primaryActivity
            if (livePrimary is IslandActivity.Media || livePrimary is IslandActivity.Call) {
                Spacer(modifier = Modifier.height(10.dp))
                val summary = when (livePrimary) {
                    is IslandActivity.Media -> "Tocando: ${livePrimary.title} — ${livePrimary.artist}"
                    is IslandActivity.Call -> if (livePrimary.isIncoming) {
                        "Chamada recebida: ${livePrimary.callerName}"
                    } else {
                        "Em chamada: ${livePrimary.callerName}"
                    }
                    else -> ""
                }
                Text(
                    text = summary,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Simular Chamadas (teste rápido)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = viewModel::simulateIncomingCall,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Recebida", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = viewModel::simulateOngoingCall,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Em andamento", fontSize = 12.sp)
                }
            }
        }

        // Overlay engine card
        SectionCard(title = "Motor do Overlay", icon = Icons.Rounded.AccessibilityNew) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ativar Ilha",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Exibe a Dynamic Island sobre a câmera frontal",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.settings.enabled,
                    onCheckedChange = viewModel::setIslandEnabled
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { PermissionHelper.openAccessibilitySettings(context) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (perms.accessibilityEnabled) {
                        Color(0xFF16A34A)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            ) {
                Icon(
                    imageVector = if (perms.accessibilityEnabled) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.AccessibilityNew
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (perms.accessibilityEnabled) {
                        "Acessibilidade Ativa (Recomendado)"
                    } else {
                        "Ativar Acessibilidade (TYPE_ACCESSIBILITY_OVERLAY)"
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    if (!perms.overlayGranted) {
                        PermissionHelper.openOverlaySettings(context)
                    } else if (!perms.notificationsGranted &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val isFallbackRunning =
                            uiState.engineMode == OverlayEngineMode.FallbackOverlay
                        viewModel.toggleFallbackOverlay(!isFallbackRunning)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = when {
                        !perms.overlayGranted -> "Permitir Sobreposição (Fallback)"
                        uiState.engineMode == OverlayEngineMode.FallbackOverlay -> "Parar Modo Fallback"
                        else -> "Iniciar Modo Fallback (Overlay)"
                    }
                )
            }
        }

        // Interactive state test card
        SectionCard(title = "Testar Estados & Física de Mola", icon = Icons.Rounded.Tune) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val states = listOf(
                    IslandState.Idle to "Limpar demos",
                    IslandState.Compact to "Compact",
                    IslandState.Minimal to "Minimal (2x)",
                    IslandState.Expanded to "Expanded"
                )
                states.forEach { (target, label) ->
                    FilterChip(
                        selected = uiState.effectiveState == target,
                        onClick = { viewModel.previewState(target) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Preset de Mola (Spring)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(SpringPreset.IOS, SpringPreset.SMOOTH, SpringPreset.SNAPPY).forEach { preset ->
                    FilterChip(
                        selected = uiState.settings.springPreset == preset,
                        onClick = { viewModel.setSpringPreset(preset) },
                        label = { Text(preset.label) }
                    )
                }
            }
        }

        // Camera alignment card
        SectionCard(title = "Posição da Câmera (DisplayCutout)", icon = Icons.Rounded.CameraFront) {
            val cutout = uiState.cutoutInfo
            val statusText = if (cutout.hasCutout) {
                "Câmera detectada: ${cutout.cutoutWidthPx}×${cutout.cutoutHeightPx}px " +
                    "(topo ${cutout.cutoutTopPx}px, centroX Δ${cutout.centerXOffsetFromScreenCenterPx}px)"
            } else {
                "Nenhum recorte detectado (barra de status: ${cutout.statusBarHeightPx}px)"
            }

            Text(
                text = statusText,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(10.dp))

            LabeledSlider(
                label = "Offset X",
                valueText = "${uiState.settings.offsetXDp.roundToInt()} dp",
                value = uiState.settings.offsetXDp,
                range = -60f..60f,
                onValueChange = { viewModel.updateOffset(it, uiState.settings.offsetYDp) }
            )

            LabeledSlider(
                label = "Offset Y",
                valueText = "${uiState.settings.offsetYDp.roundToInt()} dp",
                value = uiState.settings.offsetYDp,
                range = -24f..48f,
                onValueChange = { viewModel.updateOffset(uiState.settings.offsetXDp, it) }
            )

            LabeledSlider(
                label = "Largura Idle",
                valueText = "${uiState.settings.idleWidthDp.roundToInt()} dp",
                value = uiState.settings.idleWidthDp,
                range = 76f..150f,
                onValueChange = { viewModel.updateIdleDimensions(it, uiState.settings.idleHeightDp) }
            )

            LabeledSlider(
                label = "Altura Idle",
                valueText = "${uiState.settings.idleHeightDp.roundToInt()} dp",
                value = uiState.settings.idleHeightDp,
                range = 24f..42f,
                onValueChange = { viewModel.updateIdleDimensions(uiState.settings.idleWidthDp, it) }
            )

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedButton(
                onClick = { viewModel.autoDetectCamera(view.rootWindowInsets) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Detectar câmera automaticamente")
            }
        }

        // Auto-hide behavior card
        SectionCard(title = "Visibilidade Inteligente", icon = Icons.Rounded.Tune) {
            ToggleRow(
                title = "Ocultar no estado Idle",
                subtitle = "A ilha só aparece quando houver uma atividade ativa",
                checked = uiState.settings.hideInIdle,
                onCheckedChange = viewModel::setHideInIdle
            )
            ToggleRow(
                title = "Ocultar em tela cheia",
                subtitle = "Esconde automaticamente em vídeos e jogos",
                checked = uiState.settings.hideInFullscreen,
                onCheckedChange = viewModel::setHideInFullscreen
            )
            ToggleRow(
                title = "Ocultar em modo paisagem",
                subtitle = "Esconde ao girar o aparelho na horizontal",
                checked = uiState.settings.hideInLandscape,
                onCheckedChange = viewModel::setHideInLandscape
            )
        }
    }
}

@Composable
private fun EngineStatusBadge(mode: OverlayEngineMode) {
    val (label, color) = when (mode) {
        OverlayEngineMode.Accessibility -> "Acessibilidade" to Color(0xFF22C55E)
        OverlayEngineMode.FallbackOverlay -> "Fallback" to Color(0xFFF59E0B)
        OverlayEngineMode.None -> "Inativo" to Color(0xFF71717A)
    }

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, fontSize = 13.sp)
            Text(
                text = valueText,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

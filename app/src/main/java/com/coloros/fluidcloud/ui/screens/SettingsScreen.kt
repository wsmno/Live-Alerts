package com.coloros.fluidcloud.ui.screens

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.coloros.fluidcloud.core.CalibrationConfig
import com.coloros.fluidcloud.core.CalibrationValues
import com.coloros.fluidcloud.service.FluidCloudAccessibilityService
import com.coloros.fluidcloud.ui.theme.FluidColors
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = remember { CalibrationConfig(context) }

    var values by remember { mutableStateOf(config.read()) }
    var serviceEnabled by remember { mutableStateOf(FluidCloudAccessibilityService.isRunning()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                serviceEnabled = FluidCloudAccessibilityService.isRunning()
                values = config.read()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun updateValues(next: CalibrationValues) {
        values = next
        config.save(next)
    }

    fun triggerDemo(key: String) {
        val svc = FluidCloudAccessibilityService.instance
        if (svc == null) {
            Toast.makeText(
                context,
                "Enable Live Alerts in Accessibility Settings first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (key == "hide") {
            svc.hideOverlay()
        } else {
            svc.triggerDemoPreset(key)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FluidColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // --- Hero Header ---
        HeroHeader(serviceEnabled = serviceEnabled, values = values)

        // --- Permission Onboarding Card ---
        PermissionCard(
            serviceEnabled = serviceEnabled,
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        )

        // --- Test Live Alerts Demo Deck ---
        GlassCard {
            SectionTitle(
                icon = Icons.Rounded.AutoAwesome,
                title = "Test Live Alerts",
                subtitle = "Tap any card to summon the live capsule over your camera hole"
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DemoTile(
                    label = "Media",
                    sub = "Waveform",
                    icon = Icons.Rounded.MusicNote,
                    accent = Color(0xFF1DB954),
                    modifier = Modifier.weight(1f),
                    onClick = { triggerDemo("media") }
                )
                DemoTile(
                    label = "Timer",
                    sub = "02:45 Live",
                    icon = Icons.Rounded.Timer,
                    accent = FluidColors.Amber,
                    modifier = Modifier.weight(1f),
                    onClick = { triggerDemo("timer") }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DemoTile(
                    label = "Delivery",
                    sub = "OTP · Rider",
                    icon = Icons.Rounded.DeliveryDining,
                    accent = FluidColors.SwiggyOrange,
                    modifier = Modifier.weight(1f),
                    onClick = { triggerDemo("delivery") }
                )
                DemoTile(
                    label = "Maps",
                    sub = "250 m Turn",
                    icon = Icons.Rounded.Navigation,
                    accent = Color(0xFF34A853),
                    modifier = Modifier.weight(1f),
                    onClick = { triggerDemo("navigation") }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DemoTile(
                    label = "Charging",
                    sub = "65W Ring",
                    icon = Icons.Rounded.Bolt,
                    accent = FluidColors.Emerald,
                    modifier = Modifier.weight(1f),
                    onClick = { triggerDemo("charging") }
                )
                DemoTile(
                    label = "Split Mode",
                    sub = "2 Alerts",
                    icon = Icons.Rounded.Layers,
                    accent = FluidColors.AccentBlue,
                    modifier = Modifier.weight(1f),
                    onClick = { triggerDemo("split") }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x18FFFFFF))
                    .clickable { triggerDemo("hide") }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = FluidColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Hide Live Capsule",
                        color = FluidColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // --- Live Cutout Calibration Tool ---
        GlassCard {
            SectionTitle(
                icon = Icons.Rounded.Tune,
                title = "Cutout Calibration",
                subtitle = "Drag sliders to align the pill pixel-perfectly on your camera hole"
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetChip(
                    label = "Top-Left (Oppo F19 Pro)",
                    selected = values.cutoutPreset == CalibrationConfig.PRESET_TOP_LEFT
                ) {
                    updateValues(
                        values.copy(
                            autoCutout = false,
                            cutoutPreset = CalibrationConfig.PRESET_TOP_LEFT,
                            offsetXDp = -115f,
                            offsetYDp = 8f,
                            widthDp = 128f,
                            heightDp = 34f,
                            cornerRadiusDp = 17f
                        )
                    )
                }
                PresetChip(
                    label = "Center Hole",
                    selected = values.cutoutPreset == CalibrationConfig.PRESET_CENTER
                ) {
                    updateValues(
                        values.copy(
                            autoCutout = false,
                            cutoutPreset = CalibrationConfig.PRESET_CENTER,
                            offsetXDp = 0f,
                            offsetYDp = 6f,
                            widthDp = 132f,
                            heightDp = 34f,
                            cornerRadiusDp = 17f
                        )
                    )
                }
                PresetChip(
                    label = "Auto Detect",
                    selected = values.cutoutPreset == CalibrationConfig.PRESET_AUTO
                ) {
                    updateValues(
                        values.copy(
                            autoCutout = true,
                            cutoutPreset = CalibrationConfig.PRESET_AUTO,
                            offsetXDp = 0f,
                            offsetYDp = 6f,
                            widthDp = 132f,
                            heightDp = 34f,
                            cornerRadiusDp = 17f
                        )
                    )
                }
                PresetChip(
                    label = "Wide Pill",
                    selected = values.cutoutPreset == CalibrationConfig.PRESET_WIDE_PILL
                ) {
                    updateValues(
                        values.copy(
                            autoCutout = false,
                            cutoutPreset = CalibrationConfig.PRESET_WIDE_PILL,
                            offsetXDp = 0f,
                            offsetYDp = 6f,
                            widthDp = 172f,
                            heightDp = 36f,
                            cornerRadiusDp = 18f
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            CalibrationSlider(
                label = "X-Offset",
                value = values.offsetXDp,
                range = -180f..180f,
                unit = "dp",
                onValueChange = { updateValues(values.copy(offsetXDp = it, autoCutout = false)) }
            )
            CalibrationSlider(
                label = "Y-Offset",
                value = values.offsetYDp,
                range = 0f..48f,
                unit = "dp",
                onValueChange = { updateValues(values.copy(offsetYDp = it, autoCutout = false)) }
            )
            CalibrationSlider(
                label = "Width",
                value = values.widthDp,
                range = 92f..220f,
                unit = "dp",
                onValueChange = { updateValues(values.copy(widthDp = it)) }
            )
            CalibrationSlider(
                label = "Height",
                value = values.heightDp,
                range = 28f..46f,
                unit = "dp",
                onValueChange = {
                    updateValues(
                        values.copy(
                            heightDp = it,
                            cornerRadiusDp = values.cornerRadiusDp.coerceAtMost(it * 0.5f)
                        )
                    )
                }
            )
            CalibrationSlider(
                label = "Corner Radius",
                value = values.cornerRadiusDp,
                range = 10f..23f,
                unit = "dp",
                onValueChange = { updateValues(values.copy(cornerRadiusDp = it)) }
            )
        }

        // --- Glass & Physics Preferences ---
        GlassCard {
            Text(
                text = "Liquid Acrylic & Motion",
                color = FluidColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(10.dp))

            ToggleRow(
                title = "Live Window Blur",
                subtitle = "Frost behind expanded cards where supported",
                checked = values.enableBlur,
                onCheckedChange = { updateValues(values.copy(enableBlur = it)) }
            )
            ToggleRow(
                title = "Luminous Touch Glow",
                subtitle = "Soft radial light bloom under finger taps",
                checked = values.enableLuminousGlow,
                onCheckedChange = { updateValues(values.copy(enableLuminousGlow = it)) }
            )
            ToggleRow(
                title = "Haptic Micro-Ticks",
                subtitle = "Crisp tick feedback on tap and hold",
                checked = values.enableHaptics,
                onCheckedChange = { updateValues(values.copy(enableHaptics = it)) }
            )
            ToggleRow(
                title = "Show on Lock Screen",
                subtitle = "Swipe up to expand, down to tuck away",
                checked = values.showOnLockScreen,
                onCheckedChange = { updateValues(values.copy(showOnLockScreen = it)) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Milestone 1 · ColorOS 15/16/17 Fluid Cloud Engine",
            color = FluidColors.TextSecondary.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun HeroHeader(serviceEnabled: Boolean, values: CalibrationValues) {
    val badgeColor by animateColorAsState(
        targetValue = if (serviceEnabled) FluidColors.Emerald else FluidColors.Amber,
        label = "statusColor"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF161A22), Color(0xFF0E1015))
                )
            )
            .border(1.dp, FluidColors.SpecularTop, RoundedCornerShape(28.dp))
            .padding(20.dp)
    ) {
        // Mini top-edge live preview reflecting calibration sliders
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF07080A))
                .border(0.75.dp, Color(0x1FFFFFFF), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .offset(x = (values.offsetXDp * 0.58f).dp, y = (values.offsetYDp * 0.6f).dp)
                    .width((values.widthDp * 0.72f).dp)
                    .height((values.heightDp * 0.72f).dp)
                    .clip(RoundedCornerShape((values.cornerRadiusDp * 0.72f).dp))
                    .background(Color.Black)
                    .border(0.75.dp, Color(0x40FFFFFF), RoundedCornerShape((values.cornerRadiusDp * 0.72f).dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1DB954))
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F232A))
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(5, 9, 12, 7, 10).forEach { h ->
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(h.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(0xFF1DB954))
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Live Alerts",
                    color = FluidColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Fluid Cloud · Liquid Acrylic",
                    color = FluidColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .border(0.75.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
                Text(
                    text = if (serviceEnabled) "Active" else "Setup Needed",
                    color = badgeColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(serviceEnabled: Boolean, onOpenSettings: () -> Unit) {
    GlassCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (serviceEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.OpenInNew,
                contentDescription = null,
                tint = if (serviceEnabled) FluidColors.Emerald else FluidColors.AccentBlue,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (serviceEnabled) "Overlay Engine Ready" else "Enable Overlay Permission",
                    color = FluidColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (serviceEnabled) {
                        "Tap any demo alert below to test morphing & gestures."
                    } else {
                        "Turn on \"Live Alerts Fluid Cloud Overlay\" inside Accessibility Settings."
                    },
                    color = FluidColors.TextSecondary,
                    fontSize = 12.5.sp
                )
            }
        }
        if (!serviceEnabled) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FluidColors.AccentBlue)
            ) {
                Text(
                    text = "Open Accessibility Settings",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(FluidColors.Surface)
            .border(0.75.dp, FluidColors.Border, RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = FluidColors.AccentBlue,
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(
                text = title,
                color = FluidColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = FluidColors.TextSecondary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun DemoTile(
    label: String,
    sub: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(FluidColors.SurfaceElevated)
            .border(0.75.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column {
            Text(
                text = label,
                color = FluidColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = sub,
                color = FluidColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) FluidColors.AccentBlue.copy(alpha = 0.22f) else Color(0x14FFFFFF))
            .border(
                0.75.dp,
                if (selected) FluidColors.AccentBlue else Color(0x1FFFFFFF),
                RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) FluidColors.AccentBlue else FluidColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun CalibrationSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = FluidColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${value.roundToInt()} $unit",
                color = FluidColors.AccentBlue,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = FluidColors.AccentBlue,
                inactiveTrackColor = Color(0x2BFFFFFF)
            )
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
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = FluidColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = FluidColors.TextSecondary,
                fontSize = 11.5.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = FluidColors.AccentBlue,
                uncheckedThumbColor = Color(0xFFCCCCCC),
                uncheckedTrackColor = Color(0x2BFFFFFF)
            )
        )
    }
}

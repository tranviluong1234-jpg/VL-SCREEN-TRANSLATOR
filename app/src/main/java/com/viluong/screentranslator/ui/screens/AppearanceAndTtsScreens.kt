package com.viluong.screentranslator.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.viluong.screentranslator.model.OverlayDisplayStyle
import com.viluong.screentranslator.model.UserSettings
import com.viluong.screentranslator.tts.VietnameseTtsEngine
import com.viluong.screentranslator.ui.theme.LiquidGlassCard
import kotlin.math.roundToInt

@Composable
fun DisplaySettingsScreen(
    settings: UserSettings,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Cài đặt kiểu hiển thị & Smart Scroll", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kiểu hiển thị Chế độ A", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                OverlayDisplayStyle.entries.forEach { style ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = settings.overlayStyle == style,
                            onClick = { onUpdateSettings { it.copy(overlayStyle = style) } }
                        )
                        Text(style.displayName, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF0F172A))
                    }
                }
            }
        }

        LiquidGlassCard(highlighted = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tự động nhận diện cỡ chữ gốc (Thông minh)", fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                        Text("Đo chiều cao từng dòng chữ gốc để đặt bản dịch khớp đúng kích thước và vị trí.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                    }
                    Switch(
                        checked = settings.autoFitFontSize,
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoFitFontSize = enabled) } }
                    )
                }
            }
        }

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thông số phát hiện cuộn (Smart Scroll)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))

                Text("Chu kỳ phát hiện thay đổi khi vuốt: ${settings.motionDetectIntervalMs} ms (150–250 ms)", color = Color(0xFF0F172A))
                Slider(
                    value = settings.motionDetectIntervalMs.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(motionDetectIntervalMs = v.roundToInt().toLong()) } },
                    valueRange = 150f..250f
                )

                Text("Độ trễ ổn định sau khi ngừng cuộn: ${settings.scrollSettleDelayMs} ms (250–400 ms)", color = Color(0xFF0F172A))
                Slider(
                    value = settings.scrollSettleDelayMs.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(scrollSettleDelayMs = v.roundToInt().toLong()) } },
                    valueRange = 250f..400f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Chế độ tiết kiệm pin", fontWeight = FontWeight.Medium, color = Color(0xFF1E1B4B))
                        Text("Giảm tần suất quét khung hình và giữ tối đa 1 tác vụ OCR", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                    }
                    Switch(
                        checked = settings.batterySaverMode,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(batterySaverMode = enabled, maxConcurrentOcr = if (enabled) 1 else it.maxConcurrentOcr) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TextSizeSettingsScreen(
    settings: UserSettings,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Cỡ chữ thông minh & kích thước Overlay", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))

        LiquidGlassCard(highlighted = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tự động khớp kích thước chữ gốc", fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                    Text("Khuyến nghị bật để tiêu đề lớn hiển thị lớn và chữ nhỏ hiển thị vừa khít.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                }
                Switch(
                    checked = settings.autoFitFontSize,
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoFitFontSize = enabled) } }
                )
            }
        }

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (settings.autoFitFontSize) "Cỡ chữ dự phòng thủ công (đang ưu tiên tự động): ${settings.overlayTextSizeSp.roundToInt()} sp"
                    else "Kích thước chữ cố định: ${settings.overlayTextSizeSp.roundToInt()} sp",
                    color = Color(0xFF1E1B4B)
                )
                Slider(
                    value = settings.overlayTextSizeSp,
                    onValueChange = { v -> onUpdateSettings { it.copy(overlayTextSizeSp = v) } },
                    valueRange = 10f..24f
                )

                Text("Xem trước bản dịch Kính lỏng (Lam Tím - Trắng):", style = MaterialTheme.typography.labelMedium, color = Color(0xFF475569))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(settings.overlayBgColorArgb).copy(alpha = settings.overlayBgAlpha),
                                    Color(0xFFE0E7FF).copy(alpha = settings.overlayBgAlpha)
                                )
                            )
                        )
                        .border(1.dp, Color(0x996366F1), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Đây là bản dịch Tiếng Việt mẫu đặt đè chính xác lên vị trí chữ gốc.",
                        color = Color(settings.overlayTextColorArgb),
                        fontSize = settings.overlayTextSizeSp.sp
                    )
                }
            }
        }
    }
}

@Composable
fun OverlayBackgroundSettingsScreen(
    settings: UserSettings,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit
) {
    val palette = listOf(
        0xFFF8FAFF.toInt() to 0xFF1E1B4B.toInt(),
        0xFFEEF2FF.toInt() to 0xFF1E1B4B.toInt(),
        0xFFFFFFFF.toInt() to 0xFF0F172A.toInt(),
        0xFF312E81.toInt() to 0xFFF8FAFC.toInt(),
        0xFF0F172A.toInt() to 0xFFF8FAFC.toInt()
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Cài đặt nền Overlay", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Chọn sắc độ nền kính & màu chữ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    palette.forEach { (bg, fg) ->
                        val selected = settings.overlayBgColorArgb == bg
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(bg))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color(0xFF4F46E5) else Color(0x80A5B4FC),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    onUpdateSettings {
                                        it.copy(overlayBgColorArgb = bg, overlayTextColorArgb = fg)
                                    }
                                }
                        )
                    }
                }

                Text("Độ che phủ nền: ${(settings.overlayBgAlpha * 100).roundToInt()}%", color = Color(0xFF1E1B4B))
                Slider(
                    value = settings.overlayBgAlpha,
                    onValueChange = { alpha -> onUpdateSettings { it.copy(overlayBgAlpha = alpha) } },
                    valueRange = 0.45f..1.0f
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(settings.overlayBgColorArgb).copy(alpha = settings.overlayBgAlpha))
                        .border(1.dp, Color(0x996366F1), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Xem trước độ rõ nét của bản dịch trên lớp phủ Chế độ A.",
                        color = Color(settings.overlayTextColorArgb),
                        fontSize = settings.overlayTextSizeSp.sp
                    )
                }
            }
        }
    }
}

@Composable
fun TtsSettingsScreen(
    settings: UserSettings,
    ttsState: VietnameseTtsEngine.TtsState,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onTestSpeak: () -> Unit,
    onInstallVoiceData: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Giọng đọc Tiếng Việt (TTS)", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bật tự động đọc bản dịch mới", fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                        Text("Đọc theo thứ tự từ trên xuống, không đọc lặp.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                    }
                    Switch(
                        checked = settings.ttsEnabled,
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(ttsEnabled = enabled) } }
                    )
                }

                Text("Tốc độ đọc: ${String.format("%.1fx", settings.ttsSpeechRate)}", color = Color(0xFF1E1B4B))
                Slider(
                    value = settings.ttsSpeechRate,
                    onValueChange = { rate -> onUpdateSettings { it.copy(ttsSpeechRate = rate) } },
                    valueRange = 0.6f..1.8f
                )

                Text(
                    text = ttsState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ttsState.vietnameseAvailable) Color(0xFF059669) else Color(0xFFE11D48)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTestSpeak,
                        enabled = ttsState.vietnameseAvailable,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Đọc thử Tiếng Việt")
                    }
                    if (!ttsState.vietnameseAvailable) {
                        OutlinedButton(onClick = onInstallVoiceData, shape = RoundedCornerShape(12.dp)) {
                            Text("Cài dữ liệu giọng Việt")
                        }
                    }
                }
            }
        }
    }
}

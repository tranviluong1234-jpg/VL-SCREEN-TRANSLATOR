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
import androidx.compose.material3.Card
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.viluong.screentranslator.model.OverlayDisplayStyle
import com.viluong.screentranslator.model.UserSettings
import com.viluong.screentranslator.tts.VietnameseTtsEngine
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
        Text("Cài đặt kiểu hiển thị & Smart Scroll", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kiểu hiển thị Chế độ A", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OverlayDisplayStyle.entries.forEach { style ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = settings.overlayStyle == style,
                            onClick = { onUpdateSettings { it.copy(overlayStyle = style) } }
                        )
                        Text(style.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thông số phát hiện cuộn (Smart Scroll)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                Text("Chu kỳ phát hiện thay đổi khi vuốt: ${settings.motionDetectIntervalMs} ms (150–250 ms)")
                Slider(
                    value = settings.motionDetectIntervalMs.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(motionDetectIntervalMs = v.roundToInt().toLong()) } },
                    valueRange = 150f..250f
                )

                Text("Độ trễ ổn định sau khi ngừng cuộn: ${settings.scrollSettleDelayMs} ms (250–400 ms)")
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
                        Text("Chế độ tiết kiệm pin", fontWeight = FontWeight.Medium)
                        Text("Giảm tần suất quét khung hình và giữ tối đa 1 tác vụ OCR", style = MaterialTheme.typography.bodySmall)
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
        Text("Cài đặt kích thước chữ Overlay", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Kích thước chữ mục tiêu: ${settings.overlayTextSizeSp.roundToInt()} sp")
                Slider(
                    value = settings.overlayTextSizeSp,
                    onValueChange = { v -> onUpdateSettings { it.copy(overlayTextSizeSp = v) } },
                    valueRange = 10f..24f
                )

                Text("Xem trước bản dịch đè trên chữ gốc:", style = MaterialTheme.typography.labelMedium)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(settings.overlayBgColorArgb).copy(alpha = settings.overlayBgAlpha))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Đây là bản dịch Tiếng Việt mẫu hiển thị trực tiếp ở đúng vị trí chữ gốc khi bạn cuộn màn hình.",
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
        0xFF111827.toInt() to 0xFFF8FAFC.toInt(),
        0xFF0F172A.toInt() to 0xFFE2E8F0.toInt(),
        0xFFFFFFFF.toInt() to 0xFF0F172A.toInt(),
        0xFFF1F5F9.toInt() to 0xFF1E293B.toInt(),
        0xFF1E3A8A.toInt() to 0xFFFFFFFF.toInt()
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Cài đặt nền Overlay", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Chọn cặp màu nền & chữ mặc định", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    palette.forEach { (bg, fg) ->
                        val selected = settings.overlayBgColorArgb == bg
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(bg))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    onUpdateSettings {
                                        it.copy(overlayBgColorArgb = bg, overlayTextColorArgb = fg)
                                    }
                                }
                        )
                    }
                }

                Text("Độ che phủ nền: ${(settings.overlayBgAlpha * 100).roundToInt()}%")
                Slider(
                    value = settings.overlayBgAlpha,
                    onValueChange = { alpha -> onUpdateSettings { it.copy(overlayBgAlpha = alpha) } },
                    valueRange = 0.45f..1.0f
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(settings.overlayBgColorArgb).copy(alpha = settings.overlayBgAlpha))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Xem trước độ tương phản nền overlay Chế độ A.",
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
        Text("Giọng đọc Tiếng Việt (TTS)", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bật tự động đọc bản dịch mới", fontWeight = FontWeight.SemiBold)
                        Text("Đọc theo thứ tự từ trên xuống, không đọc lặp.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.ttsEnabled,
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(ttsEnabled = enabled) } }
                    )
                }

                Text("Tốc độ đọc: ${String.format("%.1fx", settings.ttsSpeechRate)}")
                Slider(
                    value = settings.ttsSpeechRate,
                    onValueChange = { rate -> onUpdateSettings { it.copy(ttsSpeechRate = rate) } },
                    valueRange = 0.6f..1.8f
                )

                Text(
                    text = ttsState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ttsState.vietnameseAvailable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTestSpeak,
                        enabled = ttsState.vietnameseAvailable
                    ) {
                        Text("Đọc thử Tiếng Việt")
                    }
                    if (!ttsState.vietnameseAvailable) {
                        OutlinedButton(onClick = onInstallVoiceData) {
                            Text("Cài dữ liệu giọng Việt")
                        }
                    }
                }
            }
        }
    }
}

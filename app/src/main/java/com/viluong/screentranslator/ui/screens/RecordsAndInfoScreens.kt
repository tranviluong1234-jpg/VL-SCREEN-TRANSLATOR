package com.viluong.screentranslator.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.viluong.screentranslator.BuildConfig
import com.viluong.screentranslator.data.TranslationHistoryEntity
import com.viluong.screentranslator.model.DiagnosticEvent
import com.viluong.screentranslator.model.DiagnosticSeverity
import com.viluong.screentranslator.model.RuntimeSnapshot
import com.viluong.screentranslator.ui.theme.LiquidGlassCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    items: List<TranslationHistoryEntity>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Lịch sử dịch", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))
            if (items.isNotEmpty()) {
                TextButton(onClick = onClearAll) { Text("Xóa tất cả", color = Color(0xFFE11D48)) }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Tìm kiếm nội dung đã dịch") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF4F46E5),
                unfocusedBorderColor = Color(0x99A5B4FC)
            )
        )

        if (items.isEmpty()) {
            LiquidGlassCard {
                Text(
                    "Chưa có lịch sử dịch nào được lưu trên thiết bị.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF475569)
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { item ->
                    LiquidGlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${item.sourceLang.uppercase()} → ${item.targetLang.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4F46E5)
                            )
                            Text(item.translatedText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            Text(item.sourceText, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onSpeak(item.translatedText) }) { Text("Đọc") }
                                TextButton(onClick = { clipboard.setText(AnnotatedString(item.translatedText)) }) { Text("Sao chép") }
                                TextButton(onClick = { onDeleteItem(item.id) }) { Text("Xóa", color = Color(0xFFE11D48)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiagnosticsScreen(
    snapshot: RuntimeSnapshot,
    events: List<DiagnosticEvent>,
    onExportText: () -> String,
    onClear: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Chẩn đoán & Nhật ký", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))
        Text(
            "Không ghi lại chữ gốc hoặc bản dịch vào nhật ký nhằm bảo vệ quyền riêng tư.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF475569)
        )

        LiquidGlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("OCR gần nhất: ${snapshot.lastOcrLatencyMs} ms · Dịch gần nhất: ${snapshot.lastTranslationLatencyMs} ms", color = Color(0xFF1E1B4B))
                Text("Tỉ lệ dùng Cache: ${snapshot.cacheHitRatePercent}% · Số vùng hiển thị: ${snapshot.activeBlockCount}", color = Color(0xFF475569))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { clipboard.setText(AnnotatedString(onExportText())) }, shape = RoundedCornerShape(12.dp)) {
                Text("Sao chép nhật ký")
            }
            OutlinedButton(onClick = onClear, shape = RoundedCornerShape(12.dp)) { Text("Xóa nhật ký") }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(events, key = { it.id }) { event ->
                LiquidGlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                    Column {
                        Text(
                            "${formatter.format(Date(event.timestampMs))} · ${event.severity} · ${event.tag}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = when (event.severity) {
                                DiagnosticSeverity.ERROR -> Color(0xFFE11D48)
                                DiagnosticSeverity.WARNING -> Color(0xFFD97706)
                                DiagnosticSeverity.INFO -> Color(0xFF4F46E5)
                            }
                        )
                        Text(event.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F172A))
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Thông tin ứng dụng", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Vĩ Lương Screen Translator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                Text("Package: ${BuildConfig.APPLICATION_ID}", color = Color(0xFF475569))
                Text("Phiên bản: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = Color(0xFF475569))
                Text("Thiết bị hiện tại: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})", color = Color(0xFF475569))
            }
        }

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cam kết bảo mật & Offline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                Text(
                    "• Ứng dụng không sử dụng API key dịch trực tuyến.\n" +
                        "• Không gửi ảnh chụp màn hình hoặc văn bản lên máy chủ.\n" +
                        "• Ảnh màn hình được xử lý tức thì trong RAM và giải phóng ngay sau mỗi khung hình.\n" +
                        "• Mọi tác vụ OCR, nhận diện ngôn ngữ và dịch sang Tiếng Việt đều chạy trên thiết bị.",
                    color = Color(0xFF475569)
                )
            }
        }
    }
}

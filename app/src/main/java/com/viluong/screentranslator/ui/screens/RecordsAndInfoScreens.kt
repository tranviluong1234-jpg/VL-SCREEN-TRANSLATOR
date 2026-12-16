package com.viluong.screentranslator.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
            Text("Lịch sử dịch", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (items.isNotEmpty()) {
                TextButton(onClick = onClearAll) { Text("Xóa tất cả") }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Tìm kiếm nội dung đã dịch") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        if (items.isEmpty()) {
            Text(
                "Chưa có lịch sử dịch nào được lưu trên thiết bị.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${item.sourceLang.uppercase()} → ${item.targetLang.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(item.translatedText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(item.sourceText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onSpeak(item.translatedText) }) { Text("Đọc") }
                                TextButton(onClick = { clipboard.setText(AnnotatedString(item.translatedText)) }) { Text("Sao chép") }
                                TextButton(onClick = { onDeleteItem(item.id) }) { Text("Xóa") }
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
        Text("Chẩn đoán & Nhật ký", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Không ghi lại chữ gốc hoặc bản dịch vào nhật ký nhằm bảo vệ quyền riêng tư.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("OCR gần nhất: ${snapshot.lastOcrLatencyMs} ms · Dịch gần nhất: ${snapshot.lastTranslationLatencyMs} ms")
                Text("Tỉ lệ dùng Cache: ${snapshot.cacheHitRatePercent}% · Số vùng hiển thị: ${snapshot.activeBlockCount}")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { clipboard.setText(AnnotatedString(onExportText())) }) {
                Text("Sao chép nhật ký")
            }
            OutlinedButton(onClick = onClear) { Text("Xóa nhật ký") }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(events, key = { it.id }) { event ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "${formatter.format(Date(event.timestampMs))} · ${event.severity} · ${event.tag}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = when (event.severity) {
                                DiagnosticSeverity.ERROR -> MaterialTheme.colorScheme.error
                                DiagnosticSeverity.WARNING -> MaterialTheme.colorScheme.tertiary
                                DiagnosticSeverity.INFO -> MaterialTheme.colorScheme.primary
                            }
                        )
                        Text(event.message, style = MaterialTheme.typography.bodySmall)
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
        Text("Thông tin ứng dụng", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Vĩ Lương Screen Translator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Package: ${BuildConfig.APPLICATION_ID}")
                Text("Phiên bản: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                Text("Thiết bị hiện tại: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cam kết bảo mật & Offline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "• Ứng dụng không sử dụng API key dịch trực tuyến.\n" +
                        "• Không gửi ảnh chụp màn hình hoặc văn bản lên máy chủ.\n" +
                        "• Ảnh màn hình được xử lý tức thì trong RAM và giải phóng ngay sau mỗi khung hình.\n" +
                        "• Mọi tác vụ OCR, nhận diện ngôn ngữ và dịch sang Tiếng Việt đều chạy trên thiết bị."
                )
            }
        }
    }
}

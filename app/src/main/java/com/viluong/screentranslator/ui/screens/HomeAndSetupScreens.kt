package com.viluong.screentranslator.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.viluong.screentranslator.R
import com.viluong.screentranslator.model.LanguagePackInfo
import com.viluong.screentranslator.model.OcrScript
import com.viluong.screentranslator.model.RuntimeSnapshot
import com.viluong.screentranslator.model.ServiceStatus
import com.viluong.screentranslator.model.UserSettings
import com.viluong.screentranslator.tile.TranslateTileService
import com.viluong.screentranslator.ui.TranslatorViewModel
import java.util.concurrent.Executors

@Composable
fun HomeScreen(
    snapshot: RuntimeSnapshot,
    permissions: TranslatorViewModel.PermissionStatusUi,
    packs: List<LanguagePackInfo>,
    settings: UserSettings,
    onToggleService: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val downloadedSources = packs.count { it.languageCode != "vi" && it.isDownloaded }
    val viModelReady = packs.any { it.languageCode == "vi" && it.isDownloaded }
    val modelsReady = viModelReady && downloadedSources > 0
    val isRunning = snapshot.serviceStatus == ServiceStatus.ACTIVE || snapshot.serviceStatus == ServiceStatus.PAUSED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Vĩ Lương Screen Translator",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Dịch toàn màn hình offline sang Tiếng Việt qua Quick Settings · Không gửi dữ liệu ra máy chủ.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Primary Start/Stop Action Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when (snapshot.serviceStatus) {
                        ServiceStatus.ACTIVE -> "Đang hoạt động — Tự động dịch khi cuộn"
                        ServiceStatus.PAUSED -> "Đang tạm dừng — Giữ bản dịch trên màn hình"
                        ServiceStatus.ERROR -> "Gặp lỗi: ${snapshot.lastError ?: "Không xác định"}"
                        else -> "Chưa kích hoạt"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                snapshot.lastStopReason?.let { reason ->
                    Text(
                        text = "Lần dừng gần nhất: $reason",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onToggleService,
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (isRunning) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    Text(if (isRunning) "Dừng dịch màn hình" else "Bắt đầu dịch màn hình")
                }
            }
        }

        // System Status Matrix (explicitly required by Section XIII)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Trạng thái hệ thống", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                StatusRow("Trạng thái dịch", snapshot.serviceStatus.name)
                StatusRow("MediaProjection", if (snapshot.mediaProjectionActive) "Đang chụp phiên hiện tại" else "Chưa cấp phiên")
                StatusRow("Quyền Overlay", if (permissions.canDrawOverlays) "Đã cấp" else "Chưa cấp (Bắt buộc)")
                StatusRow("OCR trên thiết bị", if (snapshot.ocrBusy) "Đang quét (${snapshot.lastOcrLatencyMs} ms)" else "Sẵn sàng (${settings.preferredOcrScript.name})")
                StatusRow("Mô hình dịch offline", if (modelsReady) "Sẵn sàng (Tiếng Việt + $downloadedSources nguồn)" else "Chưa tải đủ mô hình")
                StatusRow("Giọng đọc Tiếng Việt", if (settings.ttsEnabled) "Đang bật" else "Đang tắt")
            }
        }

        // Quick Settings Tile Setup Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thêm nút DỊCH MÀN HÌNH vào Quick Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "1. Kéo thanh thông báo xuống 2 lần.\n" +
                        "2. Nhấn biểu tượng Chỉnh sửa (bút chì).\n" +
                        "3. Kéo ô \"DỊCH MÀN HÌNH\" lên vùng hoạt động.\n" +
                        "4. Đang ở bất kỳ app nào, chỉ cần chạm ô để dịch và cuộn liên tục.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    OutlinedButton(
                        onClick = {
                            val sbm = context.getSystemService(StatusBarManager::class.java)
                            sbm?.requestAddTileService(
                                ComponentName(context, TranslateTileService::class.java),
                                context.getString(R.string.qs_tile_label),
                                Icon.createWithResource(context, R.drawable.ic_qs_translate),
                                Executors.newSingleThreadExecutor()
                            ) { }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Yêu cầu thêm nút Quick Settings tự động")
                    }
                }
            }
        }

        // Quick Navigation Links to All 11 Screens
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Công cụ & Thiết lập nhanh", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(4.dp))
                NavRow("1. Hướng dẫn cấp quyền & Tối ưu pin", onClick = { onNavigate("permissions") })
                NavRow("2. Tải & Quản lý mô hình dịch offline", onClick = { onNavigate("models") })
                NavRow("3. Quản lý ngôn ngữ & OCR", onClick = { onNavigate("languages") })
                NavRow("4. Cài đặt kiểu hiển thị & Smart Scroll", onClick = { onNavigate("display") })
                NavRow("5. Cài đặt kích thước chữ Overlay", onClick = { onNavigate("text_size") })
                NavRow("6. Cài đặt nền & độ trong suốt Overlay", onClick = { onNavigate("overlay_bg") })
                NavRow("7. Cài đặt giọng đọc Tiếng Việt (TTS)", onClick = { onNavigate("tts") })
                NavRow("8. Lịch sử dịch (Room Database)", onClick = { onNavigate("history") })
                NavRow("9. Chẩn đoán & Nhật ký hệ thống", onClick = { onNavigate("diagnostics") })
                NavRow("10. Thông tin ứng dụng & Thiết bị", onClick = { onNavigate("about") })
            }
        }
    }
}

@Composable
fun PermissionsScreen(
    permissions: TranslatorViewModel.PermissionStatusUi,
    onRequestOverlay: () -> Unit,
    onRequestBattery: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Hướng dẫn cấp quyền", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        PermissionCard(
            title = "1. Quyền Hiển thị trên ứng dụng khác (Overlay)",
            granted = permissions.canDrawOverlays,
            description = "Bắt buộc để đặt lớp chữ dịch Tiếng Việt đè lên chữ gốc và hiển thị bảng điều khiển nổi.",
            buttonLabel = "Mở cài đặt Overlay",
            onAction = onRequestOverlay
        )

        PermissionCard(
            title = "2. Quyền Thông báo (Android 13+)",
            granted = permissions.hasNotifications,
            description = "Hiển thị thông báo duy trì Foreground Service MediaProjection và nút Tạm dừng/Dừng nhanh.",
            buttonLabel = "Mở thông tin ứng dụng",
            onAction = onOpenAppDetails
        )

        PermissionCard(
            title = "3. Bỏ tối ưu hóa pin (Khuyến nghị)",
            granted = permissions.ignoringBatteryOpt,
            description = "Ngăn hệ thống đóng dịch vụ dịch màn hình khi bạn đang đọc truyện hoặc lướt web dài.",
            buttonLabel = "Cho phép chạy nền không hạn chế",
            onAction = onRequestBattery
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("4. Quyền MediaProjection (Theo từng phiên)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Từ Android 14 trở lên, quyền chụp màn hình được hệ thống yêu cầu mỗi lần bắt đầu phiên dịch mới. " +
                        "Ứng dụng không lưu token cũ và tự giải phóng hoàn toàn khi dừng.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (permissions.isHonorDevice) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lưu ý thiết bị HONOR / MagicOS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Trên MagicOS, hãy vào Cài đặt > Pin > Khởi chạy ứng dụng, tắt 'Quản lý tự động' cho Vĩ Lương Screen Translator " +
                            "và bật cả 3 tùy chọn: Tự khởi chạy, Khởi chạy phụ, Chạy trong nền.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Kiểm tra lại trạng thái quyền")
        }
    }
}

@Composable
fun LanguagesScreen(
    settings: UserSettings,
    onSelectScript: (OcrScript) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Quản lý ngôn ngữ & OCR", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Ngôn ngữ đích luôn cố định là Tiếng Việt. Ngôn ngữ nguồn được nhận diện tự động theo từng đoạn văn bản.",
            style = MaterialTheme.typography.bodyMedium
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bộ chữ OCR ưu tiên", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OcrScript.entries.forEach { script ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.preferredOcrScript == script,
                            onClick = { onSelectScript(script) }
                        )
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(script.displayName, style = MaterialTheme.typography.bodyMedium)
                            if (!script.mlKitSupported) {
                                Text(
                                    "Giới hạn thư viện: ML Kit OCR v2 chưa hỗ trợ nhận diện chữ Thái offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModelsScreen(
    packs: List<LanguagePackInfo>,
    networkAvailable: Boolean,
    onDownload: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Tải mô hình dịch offline", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            if (networkAvailable) {
                "Kết nối mạng sẵn sàng. Bạn cần tải mô hình Tiếng Việt (bắt buộc) và các ngôn ngữ nguồn muốn dịch offline (~30MB/ngôn ngữ)."
            } else {
                "Hiện không có kết nối Internet. Bạn chỉ có thể dịch với các mô hình đã tải sẵn trên thiết bị."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (networkAvailable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
        )

        OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Làm mới trạng thái mô hình")
        }

        packs.forEach { pack ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(pack.displayNameVi, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${if (pack.isDownloaded) "Đã tải sẵn offline" else "Chưa tải"} · ${pack.ocrNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        pack.errorMessage?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }

                    Spacer(modifier = Modifier.padding(4.dp))

                    when {
                        pack.isDownloading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                        pack.isDownloaded -> TextButton(onClick = { onDelete(pack.languageCode) }) {
                            Text("Xóa")
                        }
                        else -> Button(
                            onClick = { onDownload(pack.languageCode) },
                            enabled = networkAvailable
                        ) {
                            Text("Tải")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun NavRow(label: String, onClick: () -> Unit) {
    Column {
        TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Text(label)
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun PermissionCard(
    title: String,
    granted: Boolean,
    description: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    if (granted) "Đã cấp" else "Chưa cấp",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )
            }
            Text(description, style = MaterialTheme.typography.bodySmall)
            if (!granted) {
                Button(onClick = onAction) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

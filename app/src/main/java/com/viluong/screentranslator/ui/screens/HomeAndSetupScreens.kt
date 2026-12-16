package com.viluong.screentranslator.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.viluong.screentranslator.ui.theme.LiquidGlassCard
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Vĩ Lương Screen Translator",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1E1B4B)
        )
        Text(
            text = "Dịch toàn màn hình offline sang Tiếng Việt qua Quick Settings · Xử lý 100% trên thiết bị.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF475569)
        )

        LiquidGlassCard(highlighted = true) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when (snapshot.serviceStatus) {
                        ServiceStatus.ACTIVE -> "Đang hoạt động — Tự động dịch khi cuộn"
                        ServiceStatus.PAUSED -> "Đang tạm dừng — Giữ bản dịch trên màn hình"
                        ServiceStatus.ERROR -> "Gặp lỗi: ${snapshot.lastError ?: "Không xác định"}"
                        else -> "Chưa kích hoạt"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1E1B4B)
                )

                snapshot.lastStopReason?.let { reason ->
                    Text(
                        text = "Lần dừng gần nhất: $reason",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF475569)
                    )
                }

                Button(
                    onClick = onToggleService,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = if (isRunning) {
                        ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFE11D48),
                            contentColor = Color.White
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4F46E5),
                            contentColor = Color.White
                        )
                    }
                ) {
                    Text(
                        if (isRunning) "Dừng dịch màn hình" else "Bắt đầu dịch màn hình",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Trạng thái hệ thống", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                StatusRow("Trạng thái dịch", snapshot.serviceStatus.name)
                StatusRow("MediaProjection", if (snapshot.mediaProjectionActive) "Đang chụp phiên hiện tại" else "Chưa cấp phiên")
                StatusRow("Quyền Overlay", if (permissions.canDrawOverlays) "Đã cấp" else "Chưa cấp (Bắt buộc)")
                StatusRow("Cỡ chữ thông minh", if (settings.autoFitFontSize) "Tự động theo chữ gốc" else "${settings.overlayTextSizeSp.toInt()} sp")
                StatusRow("OCR trên thiết bị", if (snapshot.ocrBusy) "Đang quét (${snapshot.lastOcrLatencyMs} ms)" else "Sẵn sàng (${settings.preferredOcrScript.name})")
                StatusRow("Mô hình dịch offline", if (modelsReady) "Sẵn sàng (Việt + $downloadedSources nguồn)" else "Chưa tải đủ mô hình")
                StatusRow("Giọng đọc Tiếng Việt", if (settings.ttsEnabled) "Đang bật" else "Đang tắt")
            }
        }

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thêm nút DỊCH MÀN HÌNH vào Quick Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                Text(
                    text = "1. Kéo thanh thông báo xuống 2 lần.\n" +
                        "2. Nhấn biểu tượng Chỉnh sửa (bút chì).\n" +
                        "3. Kéo ô \"DỊCH MÀN HÌNH\" lên vùng hoạt động.\n" +
                        "4. Đang ở bất kỳ app nào, chỉ cần chạm ô để dịch và cuộn liên tục.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF475569)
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
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Yêu cầu thêm nút Quick Settings tự động")
                    }
                }
            }
        }

        LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Công cụ & Thiết lập nhanh", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(4.dp), color = Color(0xFF1E1B4B))
                NavRow("1. Hướng dẫn cấp quyền & Tối ưu pin", onClick = { onNavigate("permissions") })
                NavRow("2. Tải & Quản lý 59 mô hình dịch offline", onClick = { onNavigate("models") })
                NavRow("3. Quản lý ngôn ngữ & OCR", onClick = { onNavigate("languages") })
                NavRow("4. Cài đặt kiểu hiển thị & Smart Scroll", onClick = { onNavigate("display") })
                NavRow("5. Cỡ chữ thông minh & kích thước Overlay", onClick = { onNavigate("text_size") })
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
        Text("Hướng dẫn cấp quyền", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))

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

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("4. Quyền MediaProjection (Theo từng phiên)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                Text(
                    "Từ Android 14 trở lên, quyền chụp màn hình được hệ thống yêu cầu mỗi lần bắt đầu phiên dịch mới. " +
                        "Ứng dụng không lưu token cũ và tự giải phóng hoàn toàn khi dừng.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF475569)
                )
            }
        }

        if (permissions.isHonorDevice) {
            LiquidGlassCard(highlighted = true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lưu ý thiết bị HONOR / MagicOS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                    Text(
                        "Trên MagicOS, hãy vào Cài đặt > Pin > Khởi chạy ứng dụng, tắt 'Quản lý tự động' cho Vĩ Lương Screen Translator " +
                            "và bật cả 3 tùy chọn: Tự khởi chạy, Khởi chạy phụ, Chạy trong nền.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF475569)
                    )
                }
            }
        }

        OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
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
        Text("Quản lý ngôn ngữ & OCR", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))
        Text(
            "Ngôn ngữ đích luôn cố định là Tiếng Việt. Ngôn ngữ nguồn được nhận diện tự động theo từng đoạn văn bản.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF475569)
        )

        LiquidGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bộ chữ OCR ưu tiên", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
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
                            Text(script.displayName, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF0F172A))
                            if (!script.mlKitSupported) {
                                Text(
                                    "Giới hạn thư viện: ML Kit OCR v2 chưa hỗ trợ nhận diện chữ Thái offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFE11D48)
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
    searchQuery: String,
    networkAvailable: Boolean,
    bundleDownloading: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onDownloadEssentialBundle: () -> Unit,
    onDownload: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val downloadedCount = packs.count { it.isDownloaded }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Gói ngôn ngữ dịch offline (${packs.size})", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))

        LiquidGlassCard(highlighted = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (networkAvailable) {
                        "Mạng sẵn sàng · Đã tải $downloadedCount/${packs.size} gói ngôn ngữ (~30MB/gói)."
                    } else {
                        "Không phát hiện kết nối mạng · Nếu bạn đang bật VPN/4G, vẫn có thể thử nhấn Tải để ML Kit kiểm tra lại."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (networkAvailable) Color(0xFF3730A3) else Color(0xFFBE123C)
                )

                Button(
                    onClick = onDownloadEssentialBundle,
                    enabled = !bundleDownloading,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (bundleDownloading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(modifier = Modifier.padding(4.dp))
                        Text("Đang tải bộ thiết yếu...")
                    } else {
                        Text("Tải nhanh bộ thiết yếu (Việt, Anh, Trung, Nhật, Hàn)")
                    }
                }

                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Làm mới trạng thái tất cả gói")
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text("Tìm kiếm trong 59 ngôn ngữ (VD: Trung, Nhật, Hàn, Thái, Pháp...)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF4F46E5),
                unfocusedBorderColor = Color(0x99A5B4FC)
            )
        )

        packs.forEach { pack ->
            LiquidGlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(pack.displayNameVi, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1B4B))
                        Text(
                            text = "${if (pack.isDownloaded) "Đã tải sẵn offline" else "Chưa tải"} · ${pack.ocrNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pack.isDownloaded) Color(0xFF059669) else Color(0xFF475569)
                        )
                        pack.errorMessage?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE11D48))
                        }
                    }

                    Spacer(modifier = Modifier.padding(4.dp))

                    when {
                        pack.isDownloading -> CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        pack.isDownloaded -> TextButton(onClick = { onDelete(pack.languageCode) }) {
                            Text("Xóa", color = Color(0xFFE11D48))
                        }
                        else -> Button(
                            onClick = { onDownload(pack.languageCode) },
                            shape = RoundedCornerShape(12.dp)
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
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = Color(0xFF1E1B4B))
    }
}

@Composable
private fun NavRow(label: String, onClick: () -> Unit) {
    Column {
        TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Text(label, color = Color(0xFF1E1B4B))
            }
        }
        HorizontalDivider(color = Color(0x33A5B4FC))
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
    LiquidGlassCard(highlighted = !granted) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), color = Color(0xFF1E1B4B))
                Text(
                    if (granted) "Đã cấp" else "Chưa cấp",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (granted) Color(0xFF059669) else Color(0xFFE11D48)
                )
            }
            Text(description, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
            if (!granted) {
                Button(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

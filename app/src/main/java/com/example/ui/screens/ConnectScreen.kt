package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.DiscoveredTvDevice
import com.example.data.SavedTvDevice
import com.example.data.TvConnectionState
import com.example.ui.components.CollapsibleGuideCard
import com.example.ui.components.GlassActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.HelpQuestionButton
import com.example.ui.components.SectionHeaderWithHelp
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.BgObsidianTop
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassFillBase
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ConnectScreen(
  connectionState: TvConnectionState,
  savedDevices: List<SavedTvDevice>,
  discoveredDevices: List<DiscoveredTvDevice>,
  isScanningLan: Boolean,
  localSubnetHint: String?,
  lastIp: String,
  lastPort: String,
  onConnect: (ip: String, port: String, name: String) -> Unit,
  onDisconnect: () -> Unit,
  onScanLan: (port: String) -> Unit,
  onRemoveSaved: (ip: String, port: Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var ipInput by rememberSaveable { mutableStateOf("") }
  var portInput by rememberSaveable { mutableStateOf("5555") }
  var nameInput by rememberSaveable { mutableStateOf("") }
  val focusManager = LocalFocusManager.current

  LaunchedEffect(lastIp) {
    if (ipInput.isBlank() && lastIp.isNotBlank()) {
      ipInput = lastIp
    }
  }
  LaunchedEffect(lastPort) {
    if (lastPort.isNotBlank() && portInput == "5555") {
      portInput = lastPort
    }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        SectionHeaderWithHelp(
          title = "Kết nối Android TV",
          subtitle = "Giao thức ADB qua mạng Wi-Fi / LAN (mặc định cổng 5555)",
          helpTitle = "Cách kết nối TV qua IP:5555",
          helpSteps =
            listOf(
              "Đảm bảo điện thoại và Android TV đang kết nối cùng một mạng Wi-Fi (hoặc chung router LAN).",
              "Trên TV, vào Cài đặt > Hệ thống > Giới thiệu > bấm liên tiếp 7 lần vào 'Số bản dựng' để mở Tùy chọn nhà phát triển.",
              "Vào Tùy chọn nhà phát triển trên TV và bật 'Gỡ lỗi USB' hoặc 'Gỡ lỗi qua mạng (ADB Debugging)'.",
              "Xem địa chỉ IP của TV trong Cài đặt > Mạng & Internet (ví dụ 192.168.1.50), nhập vào ô bên dưới rồi bấm Kết nối.",
              "Lần đầu kết nối, trên màn hình TV sẽ hiện bảng hỏi: hãy tích 'Luôn cho phép' và chọn OK.",
            ),
          helpSafetyNote =
            "Chỉ bật Gỡ lỗi ADB qua mạng khi dùng ở Wi-Fi gia đình hoặc văn phòng tin cậy. Không mở cổng 5555 ra mạng công cộng.",
          helpTestTag = "help_connect_button",
        )
      }

      // Trạng thái TV đang kết nối
      if (connectionState is TvConnectionState.Connected) {
        item {
          val dev = connectionState.device
          GlassCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(46.dp)
                      .clip(CircleShape)
                      .background(StatusConnected.copy(alpha = 0.18f))
                      .border(1.dp, StatusConnected.copy(alpha = 0.5f), CircleShape),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Tv,
                    contentDescription = null,
                    tint = StatusConnected,
                  )
                }
                Column {
                  Text(
                    text = "${dev.manufacturer} ${dev.model}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                  )
                  Text(
                    text = "${dev.ip}:${dev.port} • Android ${dev.androidVersion} (SDK ${dev.sdkVersion})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AccentCyan,
                    fontFamily = JetBrainsMonoFontFamily,
                  )
                  Text(
                    text = "Độ phân giải: ${dev.resolution}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(14.dp))
            GlassActionButton(
              onClick = onDisconnect,
              danger = true,
              modifier = Modifier.fillMaxWidth().testTag("disconnect_tv_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.LinkOff,
                  contentDescription = null,
                  tint = StatusError,
                  modifier = Modifier.size(18.dp),
                )
                Text("Ngắt kết nối TV", color = TextPrimary, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }

      // Thẻ nhập IP:5555
      item {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Router,
                contentDescription = null,
                tint = AccentCyan,
              )
              Text(
                text = "Kết nối thủ công bằng IP",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            HelpQuestionButton(
              title = "Nhập địa chỉ IP & Cổng",
              steps =
                listOf(
                  "Địa chỉ IP TV thường có dạng 192.168.1.x hoặc 192.168.0.x.",
                  "Cổng ADB TCP/IP mặc định của Android TV là 5555 (không cần đổi trừ khi bạn thiết lập cổng khác).",
                  "Tên gợi nhớ giúp bạn phân biệt TV phòng khách, TV phòng ngủ trong danh sách đã lưu.",
                ),
              safetyNote =
                "Nếu kết nối báo TV đang chờ xác nhận, hãy nhìn lên màn hình TV để bấm Cho phép.",
              testTag = "help_manual_ip_button",
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          val fieldColors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = AccentCyan,
              unfocusedBorderColor = GlassBorderLight,
              focusedContainerColor = GlassFillBase,
              unfocusedContainerColor = GlassFillBase,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedLabelColor = AccentCyan,
              unfocusedLabelColor = TextSecondary,
            )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedTextField(
              value = ipInput,
              onValueChange = { ipInput = it },
              label = { Text("Địa chỉ IP TV") },
              placeholder = {
                Text(
                  text = localSubnetHint?.let { "$it.50" } ?: "192.168.1.50",
                  color = TextMuted,
                )
              },
              singleLine = true,
              keyboardOptions =
                KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
              shape = RoundedCornerShape(16.dp),
              colors = fieldColors,
              modifier = Modifier.weight(1.8f).testTag("tv_ip_input"),
            )
            OutlinedTextField(
              value = portInput,
              onValueChange = { value -> portInput = value.filter { it.isDigit() }.take(5) },
              label = { Text("Cổng") },
              placeholder = { Text("5555", color = TextMuted) },
              singleLine = true,
              keyboardOptions =
                KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
              keyboardActions =
                KeyboardActions(
                  onDone = {
                    focusManager.clearFocus()
                    onConnect(ipInput, portInput, nameInput)
                  }
                ),
              shape = RoundedCornerShape(16.dp),
              colors = fieldColors,
              modifier = Modifier.weight(1f).testTag("tv_port_input"),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = nameInput,
            onValueChange = { nameInput = it },
            label = { Text("Tên gợi nhớ (tuỳ chọn)") },
            placeholder = { Text("Ví dụ: TV Phòng Khách", color = TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("tv_name_input"),
          )

          if (connectionState is TvConnectionState.Error) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    if (connectionState.needsTvAuthorization) {
                      StatusWarning.copy(alpha = 0.16f)
                    } else {
                      StatusError.copy(alpha = 0.16f)
                    }
                  )
                  .border(
                    1.dp,
                    if (connectionState.needsTvAuthorization) {
                      StatusWarning.copy(alpha = 0.5f)
                    } else {
                      StatusError.copy(alpha = 0.5f)
                    },
                    RoundedCornerShape(14.dp),
                  )
                  .padding(12.dp),
            ) {
              Text(
                text = connectionState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          val isConnecting = connectionState is TvConnectionState.Connecting
          Button(
            onClick = {
              focusManager.clearFocus()
              onConnect(ipInput, portInput, nameInput)
            },
            enabled = !isConnecting && ipInput.isNotBlank(),
            shape = RoundedCornerShape(18.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = AccentCyan,
                contentColor = BgObsidianTop,
                disabledContainerColor = GlassFillElevated,
                disabledContentColor = TextMuted,
              ),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("connect_tv_button"),
          ) {
            if (isConnecting) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = BgObsidianTop,
                strokeWidth = 2.5.dp,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text("Đang kết nối ADB...", fontWeight = FontWeight.Bold)
            } else {
              Icon(imageVector = Icons.Rounded.Link, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Kết nối ngay", fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Quét nhanh mạng LAN
      item {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Radar,
                contentDescription = null,
                tint = AccentIndigo,
              )
              Column {
                Text(
                  text = "Quét TV trong mạng Wi-Fi",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text =
                    localSubnetHint?.let { "Dải mạng hiện tại: $it.1 – $it.254" }
                      ?: "Chưa phát hiện dải mạng Wi-Fi LAN",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextMuted,
                )
              }
            }
            HelpQuestionButton(
              title = "Quét tự động cổng 5555",
              steps =
                listOf(
                  "Ứng dụng sẽ kiểm tra nhanh 254 địa chỉ IP trong mạng Wi-Fi hiện tại để tìm thiết bị đang mở cổng ADB (5555).",
                  "Quá trình quét mất khoảng 2–4 giây. Khi thấy IP hiện ra, chỉ cần chạm vào để điền và kết nối ngay.",
                ),
              safetyNote =
                "Nếu quét không thấy TV, hãy kiểm tra TV đã bật 'Gỡ lỗi qua mạng' chưa hoặc nhập IP thủ công.",
              testTag = "help_scan_lan_button",
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          GlassActionButton(
            onClick = { onScanLan(portInput) },
            enabled = !isScanningLan,
            accent = true,
            modifier = Modifier.fillMaxWidth().testTag("scan_lan_button"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (isScanningLan) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  color = AccentCyan,
                  strokeWidth = 2.dp,
                )
                Text("Đang quét mạng LAN...", color = TextPrimary, fontWeight = FontWeight.SemiBold)
              } else {
                Icon(
                  imageVector = Icons.Rounded.WifiFind,
                  contentDescription = null,
                  tint = AccentCyan,
                )
                Text(
                  text = "Quét tìm TV mở cổng ${portInput.ifBlank { "5555" }}",
                  color = TextPrimary,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }

          if (discoveredDevices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              discoveredDevices.forEach { dev ->
                Surface(
                  onClick = {
                    ipInput = dev.ip
                    portInput = dev.port.toString()
                    onConnect(dev.ip, dev.port.toString(), nameInput)
                  },
                  shape = RoundedCornerShape(16.dp),
                  color = GlassFillElevated,
                  border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.45f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Lan,
                        contentDescription = null,
                        tint = AccentCyan,
                      )
                      Column {
                        Text(
                          text = "${dev.ip}:${dev.port}",
                          style = MaterialTheme.typography.titleMedium,
                          fontFamily = JetBrainsMonoFontFamily,
                        )
                        Text(
                          text = "Độ trễ ${dev.latencyMs} ms • Chạm để kết nối",
                          style = MaterialTheme.typography.labelMedium,
                          color = StatusConnected,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Danh sách TV đã lưu
      if (savedDevices.isNotEmpty()) {
        item {
          GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.BookmarkAdded,
                contentDescription = null,
                tint = AccentCyan,
              )
              Text(
                text = "TV đã kết nối gần đây",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              savedDevices.forEach { saved ->
                Surface(
                  onClick = {
                    ipInput = saved.ip
                    portInput = saved.port.toString()
                    nameInput = saved.name
                    onConnect(saved.ip, saved.port.toString(), saved.name)
                  },
                  shape = RoundedCornerShape(16.dp),
                  color = GlassFillBase,
                  border = BorderStroke(1.dp, GlassBorderLight),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = saved.name.ifBlank { "Android TV" },
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                      )
                      Text(
                        text = "${saved.ip}:${saved.port}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCyan,
                      )
                    }
                    IconButton(onClick = { onRemoveSaved(saved.ip, saved.port) }) {
                      Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Xóa ${saved.ip} khỏi danh sách đã lưu",
                        tint = TextMuted,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Thẻ hướng dẫn thu gọn cho người mới
      item {
        CollapsibleGuideCard(
          title = "Hướng dẫn nhanh cho người mới",
          summary = "Cách bật ADB trên Android TV, Google TV, Xiaomi Box, Sony, TCL",
          steps =
            listOf(
              "Mở Cài đặt trên TV -> Thiết bị (hoặc Hệ thống) -> Giới thiệu -> nhấn OK 7 lần vào mục 'Số bản dựng' (Build).",
              "Quay lại Cài đặt -> Tùy chọn nhà phát triển -> bật 'Gỡ lỗi qua mạng' (hoặc Gỡ lỗi USB).",
              "Xem địa chỉ IP của TV ở phần Wi-Fi/Mạng, nhập vào ứng dụng và nhấn Kết nối ngay.",
              "Khi TV hiện bảng xác nhận vân tay RSA, chọn 'Luôn cho phép từ thiết bị này' rồi nhấn OK.",
            ),
          safetyNote =
            "Trên một số TV Box (như Mi Box / Google TV), tính năng Gỡ lỗi mạng có thể tự tắt sau khi mất điện. Nếu không kết nối được, hãy kiểm tra lại mục này trên TV.",
        )
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

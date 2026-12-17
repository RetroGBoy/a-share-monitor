package com.workbuddy.ashare.monitor.feature.system

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.designsystem.*

@Composable
fun SystemScreen(vm: SystemViewModel) {
    val state by vm.ui.collectAsState()

    androidx.compose.runtime.LaunchedEffect(Unit) { vm.load() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("系统中心 · 设备 / 网络 / OTA")
                Tag("原生", FinColors.Down)
            }
        }

        state.message?.let { item { Tag(it, FinColors.Blue) } }

        // 设备识别
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("终端设备识别", FinColors.Blue)
                Spacer(Modifier.height(8.dp))
                val d = state.device
                if (d == null) Text("读取中…", color = FinColors.Muted, fontSize = 13.sp)
                else {
                    InfoRow("安装标识", d.installId.take(18) + "…")
                    InfoRow("设备指纹", d.deviceId)
                    InfoRow("机型", "${d.brand} ${d.model}")
                    InfoRow("系统", "Android ${d.osVersion} (SDK ${d.sdk})")
                    InfoRow("应用版本", "${d.appVersion} (${d.appCode})")
                    InfoRow("模拟器", if (d.emulator) "是" else "否")
                }
            }
        }

        // 网络状态
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("网络状态", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                val n = state.network
                if (n == null) Text("读取中…", color = FinColors.Muted, fontSize = 13.sp)
                else {
                    InfoRow("连接状态", if (n.connected) (if (n.validated) "已连接（可上网）" else "已连接") else "未连接",
                        if (n.connected) FinColors.Down else FinColors.Up)
                    InfoRow("网络类型", when (n.type) { "wifi" -> "Wi-Fi"; "cellular" -> "蜂窝移动"; "ethernet" -> "以太网"; "vpn" -> "VPN"; else -> "未连接" })
                    InfoRow("运营商", n.operator.ifEmpty { "—" })
                    InfoRow("下行带宽", if (n.bandwidthKbps > 0) "${n.bandwidthKbps} Kbps" else "—")
                }
            }
        }

        // OTA
        item {
            SectionCard(accent = FinColors.Up) {
                SectionTitle("OTA 在线升级", FinColors.Up)
                Spacer(Modifier.height(8.dp))
                Text("升级服务器", color = FinColors.Faint, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.OutlinedTextField(
                        value = state.serverUrl,
                        onValueChange = { vm.onServerInput(it) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                    Spacer(Modifier.width(8.dp))
                    GhostButton("保存", onClick = { vm.saveServer(state.serverUrl) })
                    Spacer(Modifier.width(6.dp))
                    GhostButton("检查", onClick = { vm.checkUpdate() })
                }
                Spacer(Modifier.height(10.dp))
                state.update?.let { u ->
                    InfoRow("当前版本码", u.currentApkCode.toString())
                    InfoRow("服务器版本码", u.serverApkCode.toString())
                    Tag(if (u.hasApkUpdate) "发现新版本，可升级" else "当前已是最新版本",
                        if (u.hasApkUpdate) FinColors.Up else FinColors.Down)
                    if (u.hasApkUpdate) {
                        Spacer(Modifier.height(10.dp))
                        when {
                            state.downloading -> {
                                Text("正在下载 ${com.workbuddy.ashare.monitor.ota.OtaProtocol.apkInfo(u.manifest).version} ${state.downloadProgress}%",
                                    color = FinColors.Gold, fontSize = 12.sp)
                                Spacer(Modifier.height(6.dp))
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { state.downloadProgress / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = FinColors.Gold, trackColor = FinColors.Surface3
                                )
                            }
                            state.downloadedApk != null -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PrimaryButton("安装", onClick = { vm.installDownloaded() })
                                    GhostButton("重新下载", onClick = { vm.downloadAndInstall() })
                                }
                            }
                            else -> {
                                PrimaryButton("下载并安装更新", onClick = { vm.downloadAndInstall() },
                                    modifier = Modifier.fillMaxWidth())
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("下载后自动校验 MD5；第三方 APK 需你在系统弹窗中确认安装。",
                            color = FinColors.Faint, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("实时推送（WebSocket 长连接）", color = FinColors.Text,
                        fontSize = 12.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(
                        checked = state.pushEnabled,
                        onCheckedChange = { vm.togglePush() }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("默认从 GitHub 检查更新；实时推送需自建服务并填写其地址。",
                    color = FinColors.Faint, fontSize = 10.sp)
            }
        }

        // 内容重要性分级推送
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("重大内容提醒", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("按重要性推送（仅 P0/P1）", color = FinColors.Text,
                        fontSize = 12.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(
                        checked = state.contentPushEnabled,
                        onCheckedChange = { vm.toggleContentPush() }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("反常识信号提示（概率参考）", color = FinColors.Text,
                        fontSize = 12.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(
                        checked = state.contrarianEnabled,
                        onCheckedChange = { vm.toggleContrarian() }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("依据内容重要性分级决定是否打断：持仓相关的紧急/重要事件才推送；" +
                    "反常识信号（利好兑现风险/利空出尽机会）遵循 Sell on the News / 预期差理论，" +
                    "仅为提高胜率的概率参考，非确定性结论。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }

        // 首页自动刷新间隔
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("首页自动刷新", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text("自动刷新间隔（毫秒）", color = FinColors.Faint, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.OutlinedTextField(
                        value = state.refreshMs,
                        onValueChange = { vm.onRefreshInput(it) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
                    )
                    Spacer(Modifier.width(8.dp))
                    GhostButton("保存", onClick = { vm.saveRefreshMs() })
                }
                Spacer(Modifier.height(8.dp))
                Text("提供快捷档位：", color = FinColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1000L, 3000L, 5000L, 10000L, 30000L).forEach { ms ->
                        Tag("${ms / 1000}s", if (state.refreshMs == ms.toString()) FinColors.Gold else FinColors.Faint,
                            modifier = Modifier.clickable { vm.onRefreshInput(ms.toString()); vm.saveRefreshMs() })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("打开 App 即自动联网刷新，前台按此间隔轮询，切后台暂停。交易所指数快照约 2–3 秒更新一次；填 5ms 等极短值无新数据且会触发限流，系统自动提升到最小 1000ms。",
                    color = FinColors.Gold, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
    }
}

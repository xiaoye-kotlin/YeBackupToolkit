package com.xiaoye.backuptoolkit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaoye.yeui.YeButton
import com.xiaoye.yeui.YeButtonStyle
import com.xiaoye.yeui.YeCaption
import com.xiaoye.yeui.YeCard
import com.xiaoye.yeui.YeNavClearance
import com.xiaoye.yeui.YeSectionTitle
import com.xiaoye.yeui.YeTag
import com.xiaoye.yeui.YeText
import com.xiaoye.yeui.YeTextField
import com.xiaoye.yeui.YeTheme

@Composable
fun SettingsScreen(vm: BackupViewModel, onPickImport: () -> Unit) {
    val cs = YeTheme.colors
    val root by vm.rootInfo.collectAsStateWithLifecycle()
    val bo by vm.backupOptions.collectAsStateWithLifecycle()
    val rootPath by vm.backupRoot.collectAsStateWithLifecycle()
    val dark by vm.darkTheme.collectAsStateWithLifecycle()
    val free by vm.freeSpace.collectAsStateWithLifecycle()
    var pathInput by remember(rootPath) { mutableStateOf(rootPath) }

    Column(
        Modifier.fillMaxSize().bouncyEnter(0).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(top = 14.dp, bottom = YeNavClearance),
    ) {
        YeText("设置与诊断", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        YeCaption("按需调整，默认配置已覆盖绝大多数场景")
        Spacer(Modifier.height(8.dp))

        YeSectionTitle("Root 与设备")
        YeCard {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YeTag(
                        if (root.available) "${root.flavor} · root 正常" else "未获取 root",
                        if (root.available) cs.accent.copy(alpha = 0.2f) else cs.errorContainer,
                        if (root.available) cs.accentDeep else cs.error,
                    )
                    Spacer(Modifier.weight(1f))
                    YeButton("重新检测", { vm.recheckRoot() }, style = YeButtonStyle.Secondary, compact = true)
                }
                Spacer(Modifier.height(8.dp))
                YeCaption(root.detail)
                Spacer(Modifier.height(6.dp))
                YeCaption("Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MODEL}")
                YeCaption("AID 说明：Android 给每个应用分配的 Linux 用户标识（uid，如 u0_a449 = 10449），决定私有目录属主与沙箱身份。恢复原 AID 可保持应用登录态与数据归属不变。")
            }
        }
        Spacer(Modifier.height(8.dp))

        YeSectionTitle("备份路径")
        YeCard {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                YeTextField(value = pathInput, onValueChange = { pathInput = it }, label = "备份存储根目录（需 root 可写）")
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YeCaption("可用空间：${fmtSize(free)}")
                    Spacer(Modifier.weight(1f))
                    YeButton("保存路径", { vm.updateBackupRoot(pathInput) }, compact = true)
                }
                Spacer(Modifier.height(6.dp))
                YeCaption("每个应用位于 <根目录>/AppBackup/<包名>/<版本时间戳>/")
            }
        }
        Spacer(Modifier.height(8.dp))

        YeSectionTitle("备份内容")
        YeCard {
            fun set(fn: (com.xiaoye.backuptoolkit.model.BackupOptions) -> com.xiaoye.backuptoolkit.model.BackupOptions) =
                vm.updateBackupOptions(fn(bo))
            SwitchRow("APK 安装包", "base.apk 与所有 split_*.apk", bo.includeApk) { set { it.copy(includeApk = !it.includeApk) } }
            SwitchRow("内部私有目录", "/data/user/<用户>/<包名> 全量", bo.includeInternal) { set { it.copy(includeInternal = !it.includeInternal) } }
            SwitchRow("设备加密私有目录", "/data/user_de/<用户>/<包名>", bo.includeDeviceProtected) { set { it.copy(includeDeviceProtected = !it.includeDeviceProtected) } }
            SwitchRow("外部私有目录", "/data/media/<用户>/Android/data 与 media", bo.includeExternal) { set { it.copy(includeExternal = !it.includeExternal) } }
            SwitchRow("OBB 扩展数据包", "/data/media/<用户>/Android/obb", bo.includeObb) { set { it.copy(includeObb = !it.includeObb) } }
            SwitchRow("root 扫描关联文件", "按包名与 AID 归属查找散落在其它目录的文件", bo.includeDiscoveredExtra) { set { it.copy(includeDiscoveredExtra = !it.includeDiscoveredExtra) } }
            SwitchRow("记录 SSAID / Android ID", "保持应用设备标识，减少掉登录", bo.includeSsaid) { set { it.copy(includeSsaid = !it.includeSsaid) } }
            SwitchRow("Keystore 完整快照", "备份 /data/misc/keystore/persistent.sqlite（恢复时需谨慎）", bo.includeKeystoreSnapshot) { set { it.copy(includeKeystoreSnapshot = !it.includeKeystoreSnapshot) } }
            SwitchRow("备份前强制停止应用", "避免数据写入中造成不一致", bo.forceStop) { set { it.copy(forceStop = !it.forceStop) } }
            SwitchRow("排除 cache / code_cache", "减小体积，不备份可重建缓存", bo.excludeCache) { set { it.copy(excludeCache = !it.excludeCache) } }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    YeText("压缩方式", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    YeCaption("gzip 平衡速度与体积；不压缩适合大游戏快速备份")
                }
                Spacer(Modifier.width(8.dp))
                ChoiceChip("tar.gz", bo.compressionLevel > 1) { set { it.copy(compressionLevel = 6) } }
                Spacer(Modifier.width(4.dp))
                ChoiceChip("不压缩", bo.compressionLevel <= 1) { set { it.copy(compressionLevel = 1) } }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    YeText("关联目录扫描深度", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    YeCaption("越大越全面，耗时越长（${bo.scanDepth} 层）")
                }
                Spacer(Modifier.width(8.dp))
                YeButton("${bo.scanDepth}", { set { it.copy(scanDepth = if (it.scanDepth >= 8) 3 else it.scanDepth + 1) } },
                    style = YeButtonStyle.Secondary, compact = true)
            }
        }
        Spacer(Modifier.height(8.dp))

        YeSectionTitle("外观与数据")
        YeCard {
            SwitchRow("深色主题", "YeUI 深色色板", dark) { vm.setDark(it) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                YeButton("导入备份包", onPickImport, style = YeButtonStyle.Secondary, compact = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                YeButton("重新加载数据", { vm.refresh() }, style = YeButtonStyle.Secondary, compact = true, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))

        YeSectionTitle("关于")
        YeCard {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                YeText("Ye 备份工具箱 v1.0.0", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                YeCaption("UI 基于 xiaoye-kotlin/YeUI（液态玻璃 · 弹性弹簧 · 底部液态导航栏）")
                YeCaption("兼容 Android 8~17，绕过已移除的隐藏接口 getInstalledPackages(JI)，适配 KernelSU / Magisk / APatch。")
                YeCaption("归档使用 tar --selinux，完整保留 uid/gid、权限、时间戳、软硬链接与 SELinux MCS 类别。")
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ChoiceChip(text: String, active: Boolean, onClick: () -> Unit) {
    val cs = YeTheme.colors
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) cs.primary else cs.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        YeText(text, color = if (active) cs.onPrimary else cs.onSurfaceSecondary, fontSize = 12.sp)
    }
}

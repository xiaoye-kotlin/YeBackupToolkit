package com.xiaoye.backuptoolkit.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.xiaoye.backuptoolkit.model.BackupVersion
import com.xiaoye.backuptoolkit.model.RestoreOptions
import com.xiaoye.yeui.YeBottomSheet
import com.xiaoye.yeui.YeButtonStyle
import com.xiaoye.yeui.YeCaption
import com.xiaoye.yeui.YeCard
import com.xiaoye.yeui.YeEmpty
import com.xiaoye.yeui.YeNavClearance
import com.xiaoye.yeui.YeTag
import com.xiaoye.yeui.YeText
import com.xiaoye.yeui.YeTextField
import com.xiaoye.yeui.YeTheme

@Composable
fun VersionsScreen(vm: BackupViewModel, onPickImport: () -> Unit) {
    val cs = YeTheme.colors
    val indexes by vm.indexes.collectAsStateWithLifecycle()
    val versionApp by vm.versionAppPkg.collectAsStateWithLifecycle()
    val selected by vm.selectedVersions.collectAsStateWithLifecycle()
    val noteEditor by vm.noteEditor.collectAsStateWithLifecycle()
    val compare by vm.compareText.collectAsStateWithLifecycle()
    val restoreOptions by vm.restoreOptions.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var noteInput by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<BackupVersion?>(null) }
    var moreVersion by remember { mutableStateOf<BackupVersion?>(null) }

    val list = remember(indexes, versionApp) {
        if (versionApp == null) vm.allVersions() else vm.versionsOf(versionApp).map { versionApp to it }
    }

    Box(Modifier.fillMaxSize().bouncyEnter(0)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp)
                .padding(top = 14.dp, bottom = YeNavClearance + if (selected.isNotEmpty()) 64.dp else 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    YeText("版本快照", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                MiniAction("导入") { onPickImport() }
            }
            Spacer(Modifier.height(14.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip("全部", versionApp == null) { vm.setVersionApp(null) } }
                itemsIndexed(indexes, key = { _, idx -> idx.packageName }) { i, idx ->
                    FilterChip(idx.appLabel, versionApp == idx.packageName, index = i) {
                        vm.setVersionApp(idx.packageName)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (list.isEmpty()) {
                YeEmpty("还没有备份版本，去「备份」页勾选应用创建第一个版本吧")
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(list, key = { _, (pkg, v) -> "$pkg|${v.id}" }) { index, (pkg, v) ->
                        VersionCard(
                            version = v,
                            checked = "$pkg|${v.id}" in selected,
                            index = index,
                            onCheck = { vm.toggleVersion("$pkg|${v.id}") },
                            onRestore = { pendingRestore = v },
                            onShare = { vm.shareVersion(v) },
                            onMore = { moreVersion = v },
                        )
                    }
                }
            }
        }

        if (selected.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp)
                    .padding(bottom = 72.dp).fillMaxWidth(),
            ) {
                YeCard(modifier = Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        YeCaption("已选 ${selected.size}")
                        Spacer(Modifier.weight(1f))
                        MiniAction("导出所选") { vm.exportSelectedVersions() }
                        Spacer(Modifier.width(6.dp))
                        MiniAction("恢复所选", primary = true) {
                            vm.restoreSelectedVersions(vm.restoreOptions.value)
                        }
                    }
                }
            }
        }
    }

    YeBottomSheet(show = moreVersion != null, onDismiss = { moreVersion = null }, title = "版本操作") { close ->
        val v = moreVersion ?: return@YeBottomSheet
        YeCaption("${v.appLabel} · ${v.versionName} · ${formatFullTime(v.createdAt)}")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TapButton("改备注", { noteInput = v.note; moreVersion = null; vm.editNote(v) },
                style = YeButtonStyle.Secondary, modifier = Modifier.weight(1f))
            TapButton("对比", { moreVersion = null; vm.compare(v) },
                style = YeButtonStyle.Secondary, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TapButton("导出", { moreVersion = null; vm.exportVersion(v) },
                style = YeButtonStyle.Secondary, modifier = Modifier.weight(1f))
            TapButton("删除", { moreVersion = null; vm.deleteVersion(v) },
                style = YeButtonStyle.DangerGhost, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        TapButton("一键压缩并分享（含工具箱）", { moreVersion = null; vm.shareVersion(v) }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        TapButton("关闭", { close() }, style = YeButtonStyle.Ghost, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
    }

    YeBottomSheet(show = noteEditor != null, onDismiss = { vm.noteEditor.value = null }, title = "编辑备注") { close ->
        YeCaption("${noteEditor?.appLabel} · 版本 ${noteEditor?.id}")
        Spacer(Modifier.height(10.dp))
        YeTextField(value = noteInput, onValueChange = { noteInput = it }, label = "备注内容", singleLine = false)
        Spacer(Modifier.height(14.dp))
        TapButton("保存", { close(); vm.saveNote(noteInput) }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
    }

    YeBottomSheet(show = compare.isNotBlank(), onDismiss = { vm.compareText.value = "" }, title = "版本对比") { _ ->
        YeText(compare, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        TapButton("关闭", { vm.compareText.value = "" }, style = YeButtonStyle.Secondary, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
    }

    YeBottomSheet(show = pendingRestore != null, onDismiss = { pendingRestore = null }, title = "恢复选项") { close ->
        val v = pendingRestore ?: return@YeBottomSheet
        YeCaption("${v.appLabel} · ${v.versionName} · ${formatFullTime(v.createdAt)}")
        Spacer(Modifier.height(8.dp))
        val o = restoreOptions
        fun set(fn: (RestoreOptions) -> RestoreOptions) = vm.updateRestoreOptions(fn(o))
        SwitchRow("恢复 APK", "按备份中的 APK 重装", o.restoreApk) { set { it.copy(restoreApk = !it.restoreApk) } }
        SwitchRow("恢复全部数据", "私有目录 / 外部 / OBB / 关联文件", o.restoreData) { set { it.copy(restoreData = !it.restoreData) } }
        SwitchRow("恢复原 AID", "需要短暂重启框架；关闭则免重启重映射", o.restoreAid) { set { it.copy(restoreAid = !it.restoreAid) } }
        SwitchRow("保留 SSAID", "减少掉登录与设备指纹变化", o.restoreSsaid) { set { it.copy(restoreSsaid = !it.restoreSsaid) } }
        SwitchRow("恢复前清空数据", "避免旧文件残留", o.clearBeforeRestore) { set { it.copy(clearBeforeRestore = !it.clearBeforeRestore) } }
        Spacer(Modifier.height(12.dp))
        TapButton("立即恢复", {
            close()
            val opts = vm.restoreOptions.value
            if (opts.restoreAid) {
                vm.askConfirm(ConfirmRequest(
                    title = "恢复原 AID 需要重启系统框架",
                    summary = "将把 ${v.appLabel} 的 AID 还原为 ${v.aid.aidLabel} (${v.aid.uid})，期间重启 system_server（约 20~40 秒，不会重启整机）。失败会自动回滚并改用 UID 重映射。",
                    confirmText = "继续恢复",
                ) { vm.restoreVersion(v, opts) })
            } else vm.restoreVersion(v, opts)
        }, modifier = Modifier.fillMaxWidth(), loading = busy)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun FilterChip(text: String, active: Boolean, index: Int = 0, onClick: () -> Unit) {
    val cs = YeTheme.colors
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) cs.primary else cs.surfaceContainer)
            .bouncyClick { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        YeText(text, color = if (active) cs.onPrimary else cs.onSurfaceSecondary,
            fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MiniAction(text: String, primary: Boolean = false, onClick: () -> Unit) {
    val cs = YeTheme.colors
    Box(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (primary) cs.primary else cs.surfaceContainer)
            .bouncyClick { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        YeText(text, color = if (primary) cs.onPrimary else cs.primary,
            fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun VersionCard(
    version: BackupVersion,
    checked: Boolean,
    index: Int,
    onCheck: () -> Unit,
    onRestore: () -> Unit,
    onShare: () -> Unit,
    onMore: () -> Unit,
) {
    val cs = YeTheme.colors
    YeCard(modifier = Modifier.bouncyEnter(index)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CheckMark(checked, onCheck)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    YeText(version.appLabel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    YeCaption("${version.versionName} · ${formatFullTime(version.createdAt)}")
                }
                YeTag(fmtSize(version.totalBytes), cs.primaryContainer, cs.primary)
            }
            if (version.note.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(cs.accent.copy(alpha = 0.10f)).padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    YeText(version.note, fontSize = 12.sp, color = cs.accentDeep, maxLines = 2)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                YeTag("AID ${version.aid.aidLabel}", cs.primaryContainer, cs.primary)
                if (!version.aid.ssaid.isNullOrEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    YeTag("SSAID", cs.surfaceContainer, cs.onSurfaceSecondary)
                }
                Spacer(Modifier.width(6.dp))
                YeTag("${version.entryCount} 项", cs.surfaceContainer, cs.onSurfaceSecondary)
                Spacer(Modifier.weight(1f))
                MiniAction("恢复", primary = true) { onRestore() }
                Spacer(Modifier.width(6.dp))
                MiniAction("分享") { onShare() }
                Spacer(Modifier.width(6.dp))
                MiniAction("更多") { onMore() }
            }
        }
    }
}

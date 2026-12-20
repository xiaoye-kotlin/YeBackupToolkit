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
import com.xiaoye.backuptoolkit.model.AppInfo
import com.xiaoye.yeui.YeBottomSheet
import com.xiaoye.yeui.YeButton
import com.xiaoye.yeui.YeButtonStyle
import com.xiaoye.yeui.YeCaption
import com.xiaoye.yeui.YeCard
import com.xiaoye.yeui.YeEmpty
import com.xiaoye.yeui.YeNavClearance
import com.xiaoye.yeui.YeSpinner
import com.xiaoye.yeui.YeTag
import com.xiaoye.yeui.YeText
import com.xiaoye.yeui.YeTextField
import com.xiaoye.yeui.YeTheme

@Composable
fun AppsScreen(vm: BackupViewModel) {
    val cs = YeTheme.colors
    val root by vm.rootInfo.collectAsStateWithLifecycle()
    val icons by vm.icons.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val selected by vm.selectedApps.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val scan by vm.scanProgress.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val extra by vm.extraPreview.collectAsStateWithLifecycle()
    val extraPkg by vm.extraPreviewPkg.collectAsStateWithLifecycle()
    var noteSheet by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var showExtra by remember { mutableStateOf(false) }
    val visible = remember(search, filter, vm.apps.value, vm.indexes.value) { vm.visibleApps() }

    Box(Modifier.fillMaxSize().bouncyEnter(0)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp)
                .padding(top = 14.dp, bottom = YeNavClearance + 64.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    YeText("Ye 备份工具箱", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    YeCaption(
                        if (root.available) "${root.flavor} 已授权 · AID / SSAID / 私有目录全量"
                        else "未获取 root 权限，请先在 root 管理器授权",
                    )
                }
                if (root.available) {
                    YeTag("READY", cs.accent.copy(alpha = 0.14f), cs.accentDeep)
                }
            }
            Spacer(Modifier.height(14.dp))

            YeTextField(value = search, onValueChange = { vm.search.value = it }, label = "搜索应用名 / 包名 / AID")
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppFilter.entries.forEach { f ->
                    val label = when (f) {
                        AppFilter.ALL -> "全部"; AppFilter.USER -> "用户"; AppFilter.SYSTEM -> "系统"; AppFilter.BACKED_UP -> "已备份"
                    }
                    val active = filter == f
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (active) cs.primary else cs.surfaceContainer)
                            .bouncyClick { vm.filter.value = f }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        YeText(label, color = if (active) cs.onPrimary else cs.onSurfaceSecondary,
                            fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                YeCaption("共 ${visible.size} 个应用${if (loading && scan.second > 0) " · ${scan.first}/${scan.second}" else ""}")
                Spacer(Modifier.weight(1f))
                TextAction("全选") { vm.selectApps(visible.map { it.packageName }) }
                TextAction("反选") { vm.selectApps(visible.filter { it.packageName !in selected }.map { it.packageName }) }
                TextAction("清空") { vm.clearAppSelection() }
            }
            Spacer(Modifier.height(6.dp))

            if (loading && visible.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    YeSpinner(text = "正在读取应用与 AID…")
                }
            } else if (visible.isEmpty()) {
                YeEmpty("没有匹配的应用")
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(visible, key = { _, app -> app.packageName }) { index, app ->
                        AppRow(
                            app = app,
                            drawable = icons[app.packageName],
                            checked = app.packageName in selected,
                            versionCount = vm.versionCount(app.packageName),
                            lastBackup = vm.lastBackup(app.packageName),
                            index = index,
                            onCheck = { vm.toggleApp(app.packageName) },
                            onPreviewExtra = { vm.previewExtra(app.packageName); showExtra = true },
                            onOpenVersions = { vm.setVersionApp(app.packageName); vm.setTab(1) },
                        )
                    }
                }
            }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp)
                .padding(bottom = 72.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YeCard(modifier = Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    YeCaption("已选 ${selected.size} 个应用")
                    Spacer(Modifier.weight(1f))
                    PrimaryAction("备份", enabled = root.available && selected.isNotEmpty() && !busy) {
                        noteSheet = true
                    }
                }
            }
        }
    }

    YeBottomSheet(show = noteSheet, onDismiss = { noteSheet = false }, title = "备份所选 · 添加备注") { close ->
        YeCaption("将为 ${selected.size} 个应用分别创建独立版本，可随时切换恢复。")
        Spacer(Modifier.height(12.dp))
        YeTextField(value = note, onValueChange = { note = it }, label = "例如：刷机前 / 重要更新前", singleLine = false)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            YeButton("取消", { noteSheet = false }, style = YeButtonStyle.Secondary, modifier = Modifier.weight(1f))
            YeButton("开始备份", { close(); vm.backupSelected(note); note = "" }, modifier = Modifier.weight(1f), loading = busy)
        }
        Spacer(Modifier.height(10.dp))
    }

    YeBottomSheet(show = showExtra, onDismiss = { showExtra = false }, title = "关联目录 · $extraPkg") { _ ->
        if (extra.isEmpty()) YeEmpty("未发现额外关联目录")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(extra) { i, p ->
                Column(Modifier.bouncyEnter(i).fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                    YeText(p.path, fontSize = 12.sp)
                    YeCaption("${p.reason} · ${fmtSize(p.sizeBytes)}")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        YeButton("关闭", { showExtra = false }, style = YeButtonStyle.Secondary, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun TextAction(text: String, onClick: () -> Unit) {
    val cs = YeTheme.colors
    Box(Modifier.bouncyClick { onClick() }.padding(horizontal = 7.dp, vertical = 3.dp)) {
        YeText(text, color = cs.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PrimaryAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = YeTheme.colors
    Box(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (enabled) cs.primary else cs.outline.copy(alpha = 0.45f))
            .bouncyClick(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        YeText(text, color = if (enabled) cs.onPrimary else cs.onSurfaceVariantSummary,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AppRow(
    app: AppInfo,
    drawable: android.graphics.drawable.Drawable?,
    checked: Boolean,
    versionCount: Int,
    lastBackup: Long,
    index: Int,
    onCheck: () -> Unit,
    onPreviewExtra: () -> Unit,
    onOpenVersions: () -> Unit,
) {
    val cs = YeTheme.colors
    YeCard(modifier = Modifier.bouncyEnter(index)) {
        Row(
            Modifier.fillMaxWidth().bouncyClick(scale = 0.985f) { onOpenVersions() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckMark(checked, onCheck)
            Spacer(Modifier.width(12.dp))
            AppIcon(drawable, app.label, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                YeText(app.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                YeText(app.packageName, fontSize = 11.sp, style = YeTheme.typography.caption,
                    color = cs.onSurfaceVariantSummary, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                    YeTag(app.aidLabel, cs.primaryContainer, cs.primary)
                    if (versionCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        YeTag("$versionCount 版本", cs.accent.copy(alpha = 0.14f), cs.accentDeep)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                YeCaption(formatTime(lastBackup))
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(cs.surfaceContainer)
                        .bouncyClick { onPreviewExtra() }.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    YeCaption("关联", color = cs.primary)
                }
            }
        }
    }
}

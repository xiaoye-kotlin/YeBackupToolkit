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
import androidx.compose.foundation.layout.size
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
import com.xiaoye.yeui.YeButton
import com.xiaoye.yeui.YeButtonStyle
import com.xiaoye.yeui.YeCaption
import com.xiaoye.yeui.YeCard
import com.xiaoye.yeui.YeEmpty
import com.xiaoye.yeui.YeNavClearance
import com.xiaoye.yeui.YeSpinner
import com.xiaoye.yeui.YeTag
import com.xiaoye.yeui.YeText
import com.xiaoye.yeui.YeTheme

@Composable
fun TasksScreen(vm: BackupViewModel) {
    val cs = YeTheme.colors
    val progress by vm.progress.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().bouncyEnter(0).padding(horizontal = 16.dp)
        .padding(top = 14.dp, bottom = YeNavClearance)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                YeText("任务与日志", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                YeCaption("备份与恢复过程实时可见")
            }
            if (busy) YeButton("取消", { vm.cancel() }, style = YeButtonStyle.DangerGhost, compact = true)
            else YeButton("刷新", { vm.refresh() }, style = YeButtonStyle.Secondary, compact = true)
        }
        Spacer(Modifier.height(14.dp))

        if (progress.isNotEmpty()) {
            progress.forEachIndexed { i, p ->
                YeCard(modifier = Modifier.bouncyEnter(i)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (p.running) YeSpinner(Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            YeText(p.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            YeTag(p.stage, cs.primaryContainer, cs.primary)
                        }
                        Spacer(Modifier.height(8.dp))
                        val bar = springFloat(p.percent / 100f, damping = 0.62f, stiffness = 300f)
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(cs.outline)) {
                            if (bar > 0f) {
                                Box(
                                    Modifier.fillMaxWidth(fraction = bar.coerceIn(0f, 1f)).height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (p.success) cs.accent else cs.primary),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        YeCaption("${p.message}${if (p.total > 0) " · ${p.current}/${p.total}" else ""}")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        YeCaption("操作历史")
        Spacer(Modifier.height(4.dp))
        if (logs.isEmpty()) {
            YeEmpty("暂无操作记录")
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(logs, key = { _, log -> log.id }) { index, log ->
                    val isOpen = expanded == log.id
                    YeCard(modifier = Modifier.bouncyEnter(index)) {
                        Column(
                            Modifier.fillMaxWidth().bouncyClick(scale = 0.99f) {
                                expanded = if (isOpen) null else log.id
                            }.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val kind = when (log.kind) {
                                    "backup" -> "备份"; "restore" -> "恢复"; "delete" -> "删除"; "note" -> "备注"; else -> log.kind
                                }
                                YeTag(kind, cs.primaryContainer, cs.primary)
                                Spacer(Modifier.width(8.dp))
                                YeText(log.packageName, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 1, modifier = Modifier.weight(1f))
                                YeTag(if (log.success) "成功" else "失败",
                                    if (log.success) cs.accent.copy(alpha = 0.14f) else cs.errorContainer,
                                    if (log.success) cs.accentDeep else cs.error)
                            }
                            Spacer(Modifier.height(4.dp))
                            YeCaption(formatFullTime(log.startedAt) + " · " + log.message)
                            if (isOpen && log.details.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .background(cs.surfaceContainer).padding(10.dp)) {
                                    YeText(log.details, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.xiaoye.backuptoolkit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.io.File
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaoye.backuptoolkit.core.RootShell
import com.xiaoye.backuptoolkit.ui.AppsScreen
import com.xiaoye.backuptoolkit.ui.AmbientBackground
import com.xiaoye.backuptoolkit.ui.BackupViewModel
import com.xiaoye.backuptoolkit.ui.BackupViewModelFactory
import com.xiaoye.backuptoolkit.ui.SettingsScreen
import com.xiaoye.backuptoolkit.ui.TasksScreen
import com.xiaoye.backuptoolkit.ui.VersionsScreen
import com.xiaoye.backuptoolkit.ui.YeBackupTheme
import com.xiaoye.backuptoolkit.ui.bouncyClick
import com.xiaoye.backuptoolkit.ui.bouncyEnter
import com.xiaoye.backuptoolkit.ui.springFloat
import com.xiaoye.yeui.YeCaption
import com.xiaoye.yeui.YeCard
import com.xiaoye.yeui.YeSpinner
import com.xiaoye.yeui.YeText
import com.xiaoye.yeui.YeTheme
import com.xiaoye.yeui.YeConfirmDialog
import com.xiaoye.yeui.YeGlyph
import com.xiaoye.yeui.YeGlassHost
import com.xiaoye.yeui.YeLiquidNavigationBar
import com.xiaoye.yeui.YeNavItem
import com.xiaoye.yeui.YePageHost
import com.xiaoye.yeui.YeScaffold
import com.xiaoye.yeui.rememberYeBackdrop
import com.xiaoye.yeui.rememberYeSnackbarHostState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var vm: BackupViewModel

    private val pickImport = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        CoroutineScope(Dispatchers.IO).launch {
            val name = "yebt_imp_${UUID.randomUUID().toString().take(8)}.tar.gz"
            val out = java.io.File(filesDir, name)
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
                vm.importVersion(out.absolutePath)
            } catch (t: Throwable) {
                vm.showToast("读取导入文件失败：${t.message}")
            } finally {
                out.delete()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RootShell.init(this)
        vm = ViewModelProvider(this, BackupViewModelFactory(this))[BackupViewModel::class.java]
        setContent {
            val dark by vm.darkTheme.collectAsStateWithLifecycle()
            YeBackupTheme(dark = dark) {
                RootUI(vm) { pickImport.launch("*/*") }
            }
        }
    }
}

private val tabs = listOf(
    YeNavItem("备份", YeGlyph.Classroom),
    YeNavItem("版本", YeGlyph.Assistant),
    YeNavItem("任务", YeGlyph.Tasks),
    YeNavItem("设置", YeGlyph.Profile),
)

@Composable
private fun RootUI(vm: BackupViewModel, onPickImport: () -> Unit) {
    val backdrop = rememberYeBackdrop()
    val snackbar = rememberYeSnackbarHostState()
    val tab by vm.activeTab.collectAsStateWithLifecycle()
    val toast by vm.toast.collectAsStateWithLifecycle()
    val confirm by vm.confirm.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(toast) {
        if (toast.isNotBlank()) {
            snackbar.show(toast)
            vm.consumeToast()
        }
    }

    val context = LocalContext.current
    val shareUris by vm.shareFiles.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(shareUris) {
        if (shareUris.isEmpty()) return@LaunchedEffect
        try {
            val uris = shareUris.map { Uri.parse(it) }
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                    clipData = android.content.ClipData.newUri(context.contentResolver, "备份包", uris[0])
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "application/octet-stream"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    clipData = android.content.ClipData.newUri(context.contentResolver, "备份包", uris[0]).apply {
                        uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
                    }
                }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "分享备份包"))
        } catch (t: Throwable) {
            vm.showToast("打开系统分享失败：${t.message}")
        }
        vm.consumeShare()
    }

    YeScaffold(snackbar = snackbar) {
        Box(Modifier.fillMaxSize()) {
            YeGlassHost(backdrop = backdrop, background = { AmbientBackground() }) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        YePageHost(target = tab, order = { it }) { page ->
                            when (page) {
                                0 -> AppsScreen(vm)
                                1 -> VersionsScreen(vm, onPickImport)
                                2 -> TasksScreen(vm)
                                else -> SettingsScreen(vm, onPickImport)
                            }
                        }
                    }
                    YeLiquidNavigationBar(
                        backdrop = backdrop,
                        items = tabs,
                        selected = tab,
                        onSelect = { vm.setTab(it) },
                    )
                }
            }
            TaskOverlay(vm)
        }
    }

    YeConfirmDialog(
        show = confirm != null,
        title = confirm?.title ?: "",
        summary = confirm?.summary,
        confirmText = confirm?.confirmText ?: "确定",
        onConfirm = {
            val req = confirm
            vm.dismissConfirm()
            req?.action?.invoke()
        },
        onDismiss = { vm.dismissConfirm() },
    )
}

/** 全局任务浮层：点击后立刻出现，带弹簧入场、实时进度与取消。 */
@Composable
private fun TaskOverlay(vm: BackupViewModel) {
    val cs = YeTheme.colors
    val busy by vm.busy.collectAsStateWithLifecycle()
    val title by vm.taskTitle.collectAsStateWithLifecycle()
    val message by vm.taskMessage.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val main = progress.firstOrNull { it.running }
    val percent = main?.percent ?: 0

    AnimatedVisibility(
        visible = busy,
        enter = slideInVertically(
            initialOffsetY = { -it / 2 },
            animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f),
        ) + fadeIn(),
        exit = slideOutVertically(
            targetOffsetY = { -it / 3 },
            animationSpec = spring(dampingRatio = 0.6f, stiffness = 460f),
        ) + fadeOut(),
    ) {
        Box(Modifier.fillMaxSize().padding(top = 12.dp)) {
            YeCard(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .padding(horizontal = 16.dp).bouncyEnter(0),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YeSpinner(Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            YeText(title.ifBlank { "正在处理…" }, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            YeCaption(message.ifBlank { "正在准备…" })
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .background(cs.errorContainer)
                                .bouncyClick { vm.cancel() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            YeText("取消", color = cs.error, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val bar = springFloat(percent / 100f, damping = 0.62f, stiffness = 300f)
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(cs.outline)) {
                        if (bar > 0f) {
                            Box(
                                Modifier.fillMaxWidth(fraction = bar.coerceIn(0f, 1f)).height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)).background(cs.primary),
                            )
                        }
                    }
                }
            }
        }
    }
}

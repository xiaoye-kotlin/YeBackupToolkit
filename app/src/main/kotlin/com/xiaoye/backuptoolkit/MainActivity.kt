package com.xiaoye.backuptoolkit

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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

    YeScaffold(snackbar = snackbar) {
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

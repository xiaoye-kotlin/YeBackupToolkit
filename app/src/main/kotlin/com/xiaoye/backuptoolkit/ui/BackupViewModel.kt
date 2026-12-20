package com.xiaoye.backuptoolkit.ui

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xiaoye.backuptoolkit.core.AppScanner
import com.xiaoye.backuptoolkit.core.AidManager
import com.xiaoye.backuptoolkit.core.BackupEngine
import com.xiaoye.backuptoolkit.core.BackupRepository
import com.xiaoye.backuptoolkit.core.PathDiscovery
import com.xiaoye.backuptoolkit.core.RestoreEngine
import com.xiaoye.backuptoolkit.core.RootShell
import com.xiaoye.backuptoolkit.model.AppIndex
import com.xiaoye.backuptoolkit.model.AppInfo
import com.xiaoye.backuptoolkit.model.BackupOptions
import com.xiaoye.backuptoolkit.model.BackupVersion
import com.xiaoye.backuptoolkit.model.ExtraPath
import com.xiaoye.backuptoolkit.model.OperationLog
import com.xiaoye.backuptoolkit.model.RestoreOptions
import com.xiaoye.backuptoolkit.model.TaskProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppFilter { ALL, USER, SYSTEM, BACKED_UP }

data class ConfirmRequest(
    val title: String,
    val summary: String,
    val confirmText: String = "确定",
    val destructive: Boolean = false,
    val action: () -> Unit,
)

class BackupViewModel(private val appContext: Context) : ViewModel() {

    private val repo = BackupRepository(appContext)
    private val scanner = AppScanner(appContext)
    private val backupEngine = BackupEngine(repo, scanner)
    private val restoreEngine = RestoreEngine(repo)

    val rootInfo = MutableStateFlow(RootShell.detect())
    val apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val icons = MutableStateFlow<Map<String, Drawable>>(emptyMap())
    val loading = MutableStateFlow(false)
    val scanProgress = MutableStateFlow(0 to 0)
    val indexes = MutableStateFlow<List<AppIndex>>(emptyList())
    val logs = MutableStateFlow<List<OperationLog>>(emptyList())
    val progress = MutableStateFlow<List<TaskProgress>>(emptyList())
    val selectedApps = MutableStateFlow<Set<String>>(emptySet())
    val selectedVersions = MutableStateFlow<Set<String>>(emptySet())
    val search = MutableStateFlow("")
    val filter = MutableStateFlow(AppFilter.USER)
    val activeTab = MutableStateFlow(0)
    val versionAppPkg = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val freeSpace = MutableStateFlow(0L)
    val backupRoot = MutableStateFlow(repo.backupRoot)
    val backupOptions = MutableStateFlow(repo.backupOptions)
    val restoreOptions = MutableStateFlow(repo.restoreOptions)
    val darkTheme = MutableStateFlow(
        appContext.getSharedPreferences("yebt_prefs", Context.MODE_PRIVATE).getBoolean("dark_theme", false),
    )
    val toast = MutableStateFlow("")
    val confirm = MutableStateFlow<ConfirmRequest?>(null)
    val noteEditor = MutableStateFlow<BackupVersion?>(null)
    val compareText = MutableStateFlow("")
    val extraPreview = MutableStateFlow<List<ExtraPath>>(emptyList())
    val extraPreviewPkg = MutableStateFlow("")

    private var job: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            rootInfo.value = RootShell.detect()
            refresh()
        }
    }

    fun refresh() = viewModelScope.launch(Dispatchers.IO) {
        loading.value = true
        scanProgress.value = 0 to 0
        val list = scanner.scan { a, b -> scanProgress.value = a to b }
        apps.value = list
        // 图标逐个加载并缓存，未授权 root 时也能正常显示
        val iconMap = HashMap<String, Drawable>()
        list.filter { !it.isSystem }.forEach { app ->
            scanner.icon(app.packageName)?.let { iconMap[app.packageName] = it }
        }
        icons.value = iconMap
        indexes.value = repo.listAllIndexes()
        logs.value = repo.loadLogs()
        freeSpace.value = repo.freeSpaceBytes()
        loading.value = false
    }

    fun recheckRoot() = viewModelScope.launch(Dispatchers.IO) {
        rootInfo.value = RootShell.detect(force = true)
        AidManager.refresh()
        refresh()
    }

    fun visibleApps(): List<AppInfo> {
        val q = search.value.trim().lowercase()
        val backedUp = indexes.value.map { it.packageName }.toSet()
        return apps.value.filter { app ->
            val matchFilter = when (filter.value) {
                AppFilter.ALL -> true
                AppFilter.USER -> !app.isSystem
                AppFilter.SYSTEM -> app.isSystem
                AppFilter.BACKED_UP -> app.packageName in backedUp
            }
            val matchQuery = q.isEmpty() || app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q) || app.aidLabel.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    fun versionCount(pkg: String): Int = indexes.value.firstOrNull { it.packageName == pkg }?.versions?.size ?: 0
    fun lastBackup(pkg: String): Long = indexes.value.firstOrNull { it.packageName == pkg }
        ?.versions?.maxOfOrNull { it.createdAt } ?: 0
    fun versionsOf(pkg: String?): List<BackupVersion> = indexes.value
        .firstOrNull { it.packageName == pkg }?.versions ?: emptyList()
    fun allVersions(): List<Pair<String, BackupVersion>> = indexes.value.flatMap { idx ->
        idx.versions.map { idx.packageName to it }
    }.sortedByDescending { it.second.createdAt }

    fun toggleApp(pkg: String) = selectedApps.update { s ->
        if (pkg in s) s - pkg else s + pkg
    }
    fun selectApps(pkgs: List<String>, add: Boolean = false) = selectedApps.update { s ->
        if (add) s + pkgs else pkgs.toSet()
    }
    fun clearAppSelection() = selectedApps.update { emptySet() }
    fun toggleVersion(key: String) = selectedVersions.update { s ->
        if (key in s) s - key else s + key
    }
    fun clearVersionSelection() = selectedVersions.update { emptySet() }
    fun setTab(i: Int) { activeTab.value = i }
    fun setVersionApp(pkg: String?) { versionAppPkg.value = pkg }
    fun setDark(v: Boolean) {
        darkTheme.value = v
        appContext.getSharedPreferences("yebt_prefs", Context.MODE_PRIVATE).edit().putBoolean("dark_theme", v).apply()
    }

    fun showToast(msg: String) { toast.value = msg }
    fun consumeToast() { toast.value = "" }
    fun askConfirm(req: ConfirmRequest) { confirm.value = req }
    fun dismissConfirm() { confirm.value = null }

    fun updateBackupOptions(v: BackupOptions) {
        backupOptions.value = v
        repo.backupOptions = v
    }
    fun updateRestoreOptions(v: RestoreOptions) {
        restoreOptions.value = v
        repo.restoreOptions = v
    }
    fun updateBackupRoot(path: String) {
        val clean = path.trim().ifEmpty { BackupRepository.DEFAULT_ROOT }
        repo.backupRoot = clean
        backupRoot.value = repo.backupRoot
        refresh()
    }

    fun cancel() { job?.cancel(); busy.value = false; showToast("已请求取消当前任务") }

    fun backupSelected(note: String) {
        val pkgs = selectedApps.value.toList()
        if (pkgs.isEmpty()) { showToast("请先勾选要备份的应用"); return }
        runTask("批量备份 ${pkgs.size} 个应用") {
            var ok = 0
            var fail = 0
            for ((i, pkg) in pkgs.withIndex()) {
                if (!job?.isActive.orFalse()) break
                progress.value = progress.value + TaskProgress("batch", "批量备份", "处理中", i, pkgs.size, pkg)
                val r = backupEngine.backup(pkg, note, backupOptions.value, ::updateProgress) { job?.isActive != false }
                if (r.isSuccess) ok++ else fail++
            }
            refresh()
            progress.value = progress.value.filter { it.id != "batch" }
            showToast("备份完成：成功 $ok，失败 $fail")
        }
    }

    fun restoreVersion(version: BackupVersion, options: RestoreOptions = restoreOptions.value) {
        runTask("恢复 ${version.appLabel}") {
            val r = restoreEngine.restore(version, options, ::updateProgress) { job?.isActive != false }
            refresh()
            if (r.isSuccess) showToast("已恢复 ${version.appLabel} 的版本 ${version.id}" +
                if (r.getOrThrow().isNotBlank()) "\n${r.getOrThrow()}" else "")
            else showToast("恢复失败：${r.exceptionOrNull()?.message}")
        }
    }

    fun restoreSelectedVersions(options: RestoreOptions = restoreOptions.value) {
        val keys = selectedVersions.value.toList()
        if (keys.isEmpty()) { showToast("请先勾选要恢复的版本"); return }
        val versions = allVersions().filter { (pkg, v) -> "$pkg|${v.id}" in keys }
        runTask("批量恢复 ${versions.size} 个版本") {
            var ok = 0; var fail = 0
            for ((i, pair) in versions.withIndex()) {
                if (job?.isActive == false) break
                progress.value = progress.value + TaskProgress("batch_rs", "批量恢复", "处理中", i, versions.size, pair.second.appLabel)
                val r = restoreEngine.restore(pair.second, options, ::updateProgress) { job?.isActive != false }
                if (r.isSuccess) ok++ else fail++
            }
            clearVersionSelection()
            refresh()
            progress.value = progress.value.filter { it.id != "batch_rs" }
            showToast("恢复完成：成功 $ok，失败 $fail")
        }
    }

    fun editNote(version: BackupVersion) { noteEditor.value = version }
    fun saveNote(text: String) {
        val v = noteEditor.value ?: return
        if (repo.updateNote(v.packageName, v.id, text)) {
            repo.appendLog(OperationLog(java.util.UUID.randomUUID().toString(), "note", v.packageName, v.id,
                System.currentTimeMillis(), System.currentTimeMillis(), true, "更新备注：${text.take(60)}"))
            showToast("备注已保存")
        } else showToast("备注保存失败")
        noteEditor.value = null
        refresh()
    }

    fun deleteVersion(version: BackupVersion) {
        askConfirm(ConfirmRequest(
            title = "删除备份版本",
            summary = "将永久删除 ${version.appLabel} 的版本 ${version.id}（${repo.fmtSize(version.totalBytes)}），无法撤销。",
            confirmText = "删除", destructive = true,
        ) {
            if (repo.deleteVersion(version.packageName, version.id)) showToast("已删除版本 ${version.id}")
            else showToast("删除失败")
            refresh()
        })
    }

    fun compare(version: BackupVersion) {
        val all = versionsOf(version.packageName)
        val idx = all.indexOfFirst { it.id == version.id }
        val other = all.getOrNull(idx + 1) ?: all.getOrNull(idx - 1)
        compareText.value = if (other == null) "该应用只有一个版本，无法对比。"
        else "版本 ${other.id}  →  ${version.id}\n\n" + repo.compare(other, version)
    }

    fun exportVersion(version: BackupVersion) = viewModelScope.launch(Dispatchers.IO) {
        val r = repo.exportVersion(version.packageName, version.id)
        showToast(r.fold({ "已导出到 $it" }, { "导出失败：${it.message}" }))
    }

    fun importVersion(path: String) = viewModelScope.launch(Dispatchers.IO) {
        val r = repo.importVersion(path)
        showToast(r.fold({ "已导入版本 ${it.id}" }, { "导入失败：${it.message}" }))
        refresh()
    }

    fun previewExtra(pkg: String) = viewModelScope.launch(Dispatchers.IO) {
        val app = apps.value.firstOrNull { it.packageName == pkg } ?: return@launch
        val plan = PathDiscovery.plan(pkg, app.uid, backupOptions.value, repo.backupRoot)
        extraPreviewPkg.value = pkg
        extraPreview.value = plan.extra
    }

    private fun updateProgress(p: TaskProgress) {
        progress.value = progress.value.filter { it.id != p.id } + p
    }

    private fun runTask(title: String, block: suspend () -> Unit) {
        if (busy.value) { showToast("已有任务正在执行"); return }
        job = viewModelScope.launch(Dispatchers.IO) {
            busy.value = true
            try { block() }
            catch (t: Throwable) { showToast("$title 异常：${t.message}") }
            finally {
                busy.value = false
                progress.value = progress.value.filter { !it.running }
            }
        }
    }

    val repository: BackupRepository get() = repo
}

class BackupViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = BackupViewModel(context.applicationContext) as T
}

private fun Boolean?.orFalse(): Boolean = this ?: false

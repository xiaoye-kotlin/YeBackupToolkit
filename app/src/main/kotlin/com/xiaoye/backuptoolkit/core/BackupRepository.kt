package com.xiaoye.backuptoolkit.core

import android.content.Context
import com.xiaoye.backuptoolkit.model.AppIndex
import com.xiaoye.backuptoolkit.model.BackupOptions
import com.xiaoye.backuptoolkit.model.BackupVersion
import com.xiaoye.backuptoolkit.model.OperationLog
import com.xiaoye.backuptoolkit.model.RestoreOptions
import org.json.JSONObject
import java.util.UUID

/** 多版本备份仓库：索引、备注、日志、导出导入、设置，全部经 root 访问以避免 Android 作用域存储限制。 */
class BackupRepository(private val context: Context) {

    companion object {
        const val DEFAULT_ROOT = "/sdcard/Backups/YeBackupToolkit"
        private const val PREF = "yebt_prefs"
    }

    fun fmtSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    }

    var backupRoot: String
        get() {
            val v = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString("backup_root", DEFAULT_ROOT) ?: DEFAULT_ROOT
            return v.trimEnd('/')
        }
        set(value) {
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("backup_root", value.trimEnd('/')).apply()
            RootShell.run("mkdir -p ${RootShell.shQuote(value.trimEnd('/'))}")
        }

    var backupOptions: BackupOptions
        get() = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("backup_options", null)
            ?.let { runCatching { BackupOptions.from(JSONObject(it)) }.getOrNull() } ?: BackupOptions()
        set(value) {
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString("backup_options", value.toJson().toString()).apply()
        }

    var restoreOptions: RestoreOptions
        get() = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("restore_options", null)
            ?.let { runCatching { RestoreOptions.from(JSONObject(it)) }.getOrNull() } ?: RestoreOptions()
        set(value) {
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString("restore_options", value.toJson().toString()).apply()
        }

    fun ensureRoot() {
        RootShell.run("mkdir -p ${RootShell.shQuote("$backupRoot/AppBackup")}")
    }

    fun appDir(pkg: String) = "$backupRoot/AppBackup/$pkg"
    fun versionDir(pkg: String, id: String) = "${appDir(pkg)}/$id"
    private fun indexPath(pkg: String) = "${appDir(pkg)}/index.json"
    private fun logsPath() = "$backupRoot/operations.json"

    fun loadIndex(pkg: String): AppIndex {
        val text = RootShell.readText(indexPath(pkg)) ?: return AppIndex(pkg, pkg)
        return runCatching {
            val o = JSONObject(text)
            AppIndex.from(o).apply { appLabel = o.optString("appLabel", pkg) }
        }.getOrDefault(AppIndex(pkg, pkg))
    }

    fun saveIndex(index: AppIndex): Boolean {
        ensureRoot()
        val json = index.toJson().toString(2)
        return writeText(indexPath(index.packageName), json)
    }

    fun listAllIndexes(): List<AppIndex> {
        ensureRoot()
        val out = RootShell.run("find ${RootShell.shQuote("$backupRoot/AppBackup")} -maxdepth 2 -name index.json 2>/dev/null").output
        return out.lines().filter { it.isNotBlank() }.mapNotNull { path ->
            val pkg = path.substringAfter("/AppBackup/").substringBefore('/')
            runCatching { loadIndex(pkg) }.getOrNull()?.takeIf { it.versions.isNotEmpty() }
        }.sortedBy { it.appLabel.lowercase() }
    }

    fun addVersion(version: BackupVersion, note: String = version.note) {
        val v = version.copy(note = note)
        val idx = loadIndex(v.packageName).apply {
            appLabel = v.appLabel
            versions.removeAll { it.id == v.id }
            versions.add(v)
            versions.sortByDescending { it.createdAt }
        }
        saveIndex(idx)
    }

    fun updateNote(pkg: String, versionId: String, note: String): Boolean {
        val idx = loadIndex(pkg)
        val pos = idx.versions.indexOfFirst { it.id == versionId }
        if (pos < 0) return false
        idx.versions[pos] = idx.versions[pos].copy(note = note)
        return saveIndex(idx)
    }

    fun deleteVersion(pkg: String, versionId: String): Boolean {
        val idx = loadIndex(pkg)
        if (idx.versions.none { it.id == versionId }) return false
        val dir = versionDir(pkg, versionId)
        val r = RootShell.run("rm -rf ${RootShell.shQuote(dir)}")
        if (!r.ok) return false
        idx.versions.removeAll { it.id == versionId }
        if (idx.versions.isEmpty()) {
            RootShell.run("rm -rf ${RootShell.shQuote(appDir(pkg))}")
        } else saveIndex(idx)
        appendLog(OperationLog(UUID.randomUUID().toString(), "delete", pkg, versionId, System.currentTimeMillis(), System.currentTimeMillis(), true, "已删除版本 $versionId"))
        return true
    }

    fun loadLogs(limit: Int = 100): List<OperationLog> {
        val text = RootShell.readText(logsPath()) ?: return emptyList()
        return runCatching {
            val arr = JSONObject(text).optJSONArray("logs") ?: return emptyList()
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> OperationLog.from(o) } }
                .sortedByDescending { it.startedAt }.take(limit)
        }.getOrDefault(emptyList())
    }

    fun appendLog(log: OperationLog) {
        val current = loadLogs(200).toMutableList()
        current.add(0, log)
        val trimmed = current.take(200)
        val json = JSONObject().put("logs", org.json.JSONArray(trimmed.map { it.toJson() })).toString()
        writeText(logsPath(), json)
    }

    fun freeSpaceBytes(): Long {
        val r = RootShell.run("df -k ${RootShell.shQuote(backupRoot)} 2>/dev/null | tail -1 | awk '{print $4*1024}'")
        return r.output.toLongOrNull() ?: 0
    }

    /**
     * 将某个版本打包导出到 /sdcard/Download/YeBackupToolkit/。
     * 包内同时包含「备份工具箱自己」的 APK 与私有数据，接收方可直接安装并导入。
     */
    fun exportVersion(pkg: String, versionId: String, toolboxApkPath: String, outPath: String): Result<String> {
        val dir = versionDir(pkg, versionId)
        if (!RootShell.exists(dir)) return Result.failure(IllegalStateException("版本目录不存在"))
        val out = outPath
        val stage = "/data/local/tmp/yebt_export_${UUID.randomUUID().toString().take(8)}"
        val script = buildString {
            append("set -e\n")
            append("rm -rf ${RootShell.shQuote(stage)}\n")
            append("mkdir -p ${RootShell.shQuote(stage)}/${RootShell.shQuote(versionId)} ${RootShell.shQuote(stage)}/Toolbox ${RootShell.shQuote(out.substringBeforeLast('/'))}\n")
            append("cp -a ${RootShell.shQuote(dir)}/. ${RootShell.shQuote(stage)}/${RootShell.shQuote(versionId)}/\n")
            append("cp -f ${RootShell.shQuote(toolboxApkPath)} ${RootShell.shQuote(stage)}/Toolbox/base.apk 2>/dev/null || true\n")
            append("tar --selinux -czpf ${RootShell.shQuote(stage)}/Toolbox/toolbox_data.tar.gz -C / data/user/0/${RootShell.shQuote(context.packageName)} 2>/dev/null || true\n")
            val info = "${RootShell.shQuote(stage)}/Toolbox/info.txt"
            append("echo 'YeBackupToolkit 自包含备份包' > $info\n")
            append("echo '目标应用：$pkg' >> $info\n")
            append("echo '版本：$versionId' >> $info\n")
            append("echo '导出时间：' >> $info; date >> $info\n")
            append("echo '工具箱包名：${context.packageName}' >> $info\n")
            append("tar -czpf ${RootShell.shQuote(out)} -C ${RootShell.shQuote(stage)} . 2>&1\n")
            append("rm -rf ${RootShell.shQuote(stage)}\n")
            append("test -s ${RootShell.shQuote(out)}\n")
        }
        val r = RootShell.runScript(script, timeoutMs = 600_000L)
        return if (r.ok) Result.success(out)
        else Result.failure(IllegalStateException(r.stderr.ifBlank { r.stdout }.takeLast(800)))
    }

    /** 导入外部导出的版本包。 */
    fun importVersion(archivePath: String): Result<BackupVersion> {
        val tmp = "/data/local/tmp/yebt_import_${UUID.randomUUID().toString().take(8)}"
        val r = RootShell.runScript(buildString {
            append("set -e\n")
            append("mkdir -p ${RootShell.shQuote(tmp)}\n")
            append("tar -xzpf ${RootShell.shQuote(archivePath)} -C ${RootShell.shQuote(tmp)}\n")
            append("echo IMPORT_OK\n")
        }, timeoutMs = 600_000L)
        if (!r.ok || "IMPORT_OK" !in r.stdout) {
            return Result.failure(IllegalStateException(r.stderr.ifBlank { r.stdout }.takeLast(800)))
        }
        val manifestPath = RootShell.run("find ${RootShell.shQuote(tmp)} -name manifest.json 2>/dev/null | head -1").output
        if (manifestPath.isBlank()) return Result.failure(IllegalStateException("导入包中未找到备份版本 manifest.json"))
        val idDir = manifestPath.substringBeforeLast('/')
        val id = idDir.substringAfterLast('/')
        val json = RootShell.readText(manifestPath)
            ?: return Result.failure(IllegalStateException("导入包缺少 manifest.json"))
        // 备份时写入的是 {"format":..., "version":{...}}，兼容旧版直接以版本对象为根的清单
        val root = runCatching { JSONObject(json) }.getOrElse {
            return Result.failure(IllegalStateException("manifest.json 解析失败：${it.message}"))
        }
        val versionObj = root.optJSONObject("version") ?: root
        var version = runCatching { BackupVersion.from(versionObj) }.getOrElse {
            return Result.failure(it)
        }.copy(id = id)
        if (version.packageName.isBlank()) {
            val info = RootShell.readText("$tmp/Toolbox/info.txt") ?: ""
            val fromInfo = info.lineSequence().firstOrNull { it.startsWith("目标应用：") }
                ?.removePrefix("目标应用：")?.trim().orEmpty()
            version = version.copy(packageName = fromInfo)
        }
        if (version.packageName.isBlank()) {
            return Result.failure(IllegalStateException("导入包无法识别目标应用，请确认是本工具导出的备份包"))
        }
        ensureRoot()
        val target = versionDir(version.packageName, id)
        val move = RootShell.runScript(
            "mkdir -p ${RootShell.shQuote(appDir(version.packageName))}\n" +
                "rm -rf ${RootShell.shQuote(target)}\n" +
                "cp -a ${RootShell.shQuote(idDir)} ${RootShell.shQuote(target)}\n" +
                "rm -rf ${RootShell.shQuote(tmp)}\n",
            timeoutMs = 600_000L,
        )
        if (!move.ok) return Result.failure(IllegalStateException(move.stderr))
        addVersion(version)
        appendLog(OperationLog(UUID.randomUUID().toString(), "backup", version.packageName, id, System.currentTimeMillis(), System.currentTimeMillis(), true, "导入备份版本 $id"))
        return Result.success(version)
    }

    fun writeText(path: String, content: String): Boolean {
        val safe = content.replace("YEBT_JSON_EOF", "YEBT_JSON_END")
        val r = RootShell.runScript(buildString {
            append("mkdir -p ${RootShell.shQuote(path.substringBeforeLast('/'))}\n")
            append("cat > ${RootShell.shQuote(path)} <<'YEBT_JSON_EOF'\n")
            append(safe)
            append("\nYEBT_JSON_EOF\n")
            append("echo WROTE_OK\n")
        })
        return r.ok && "WROTE_OK" in r.stdout
    }

    /** 对比两个版本的摘要差异。 */
    fun compare(a: BackupVersion, b: BackupVersion): String = buildString {
        append("应用版本：${a.versionName}(${a.versionCode})  →  ${b.versionName}(${b.versionCode})\n")
        append("备份体积：${fmtSize(a.totalBytes)}  →  ${fmtSize(b.totalBytes)} (${delta(a.totalBytes, b.totalBytes)})\n")
        append("文件条目：${a.entryCount}  →  ${b.entryCount} (${delta(a.entryCount.toLong(), b.entryCount.toLong())})\n")
        append("原始 AID：${a.aid.aidLabel}(${a.aid.uid})  →  ${b.aid.aidLabel}(${b.aid.uid})\n")
        append("SSAID：${a.aid.ssaid ?: "-"}  →  ${b.aid.ssaid ?: "-"}\n")
        append("设备：${a.device.model} Android ${a.device.androidVersion}  →  ${b.device.model} Android ${b.device.androidVersion}\n")
        append("备注：${a.note.ifBlank { "（无）" }}  →  ${b.note.ifBlank { "（无）" }}\n")
        val ak = a.archives.map { it.fileName }.toSet()
        val bk = b.archives.map { it.fileName }.toSet()
        if ((ak - bk).isNotEmpty()) append("仅旧版包含：${(ak - bk).joinToString(", ")}\n")
        if ((bk - ak).isNotEmpty()) append("仅新版包含：${(bk - ak).joinToString(", ")}\n")
    }

    private fun delta(old: Long, new: Long): String {
        val d = new - old
        return if (d == 0L) "不变" else (if (d > 0) "+" else "-") + fmtSize(kotlin.math.abs(d))
    }

}

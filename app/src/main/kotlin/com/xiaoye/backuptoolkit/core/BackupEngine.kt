package com.xiaoye.backuptoolkit.core

import com.xiaoye.backuptoolkit.model.ArchiveEntry
import com.xiaoye.backuptoolkit.model.BackupOptions
import com.xiaoye.backuptoolkit.model.BackupVersion
import com.xiaoye.backuptoolkit.model.DeviceSnapshot
import com.xiaoye.backuptoolkit.model.OperationLog
import com.xiaoye.backuptoolkit.model.TaskProgress
import org.json.JSONObject
import java.util.UUID

/** 单应用/批量备份执行引擎（全程 root，tar.gz 原样保留权限与 SELinux 上下文）。 */
class BackupEngine(
    private val repo: BackupRepository,
    private val scanner: AppScanner,
) {

    suspend fun backup(
        pkg: String,
        note: String,
        options: BackupOptions,
        onProgress: suspend (TaskProgress) -> Unit,
        isActive: () -> Boolean = { true },
    ): Result<BackupVersion> {
        val started = System.currentTimeMillis()
        val id = started.toString()
        val taskId = "bk_${pkg}_$id"
        val label = try {
            scanner.scan().firstOrNull { it.packageName == pkg }?.label ?: pkg
        } catch (_: Throwable) { pkg }
        suspend fun emit(stage: String, cur: Int, total: Int, msg: String, running: Boolean = true, success: Boolean = false) {
            onProgress(TaskProgress(taskId, "备份 $label", stage, cur, total, msg, running, success))
        }
        try {
            repo.ensureRoot()
            emit("准备", 0, 5, "检查 root 与磁盘空间")
            val free = repo.freeSpaceBytes()
            if (free < 50L * 1024 * 1024) {
                return fail(taskId, pkg, id, started, "备份目录剩余空间不足 50 MB", onProgress)
            }

            val app = scanner.scan().firstOrNull { it.packageName == pkg }
                ?: return fail(taskId, pkg, id, started, "应用未安装或无法读取：$pkg", onProgress)
            val aid = AidManager.capture(pkg, app.uid)
            if (options.forceStop) {
                emit("停止应用", 1, 5, "am force-stop $pkg")
                for (u in PathDiscovery.androidUsers()) {
                    RootShell.runAsync("am force-stop --user $u ${RootShell.shQuote(pkg)}")
                }
            }
            if (!isActive()) return fail(taskId, pkg, id, started, "已取消", onProgress)

            emit("扫描目录", 2, 5, "收集私有目录与 root 关联路径")
            var scanNote = "收集私有目录与 root 关联路径"
            val plan = PathDiscovery.plan(pkg, aid.uid, options, repo.backupRoot) { msg -> scanNote = msg }
            emit("扫描目录", 2, 5, scanNote)
            val dir = repo.versionDir(pkg, id)
            if (!RootShell.runAsync("mkdir -p ${RootShell.shQuote(dir)}").ok) {
                return fail(taskId, pkg, id, started, "无法创建版本目录", onProgress)
            }
            if (!isActive()) return fail(taskId, pkg, id, started, "已取消", onProgress)

            val groups = plan.targets.groupBy { it.kind }
            val archives = ArrayList<ArchiveEntry>()
            val stepTotal = 3 + groups.size
            var step = 3
            val device = DeviceSnapshot(
                model = getProp("ro.product.model"),
                brand = getProp("ro.product.brand"),
                androidVersion = getProp("ro.build.version.release"),
                sdk = getProp("ro.build.version.sdk").toIntOrNull() ?: 0,
                fingerprint = getProp("ro.build.fingerprint"),
                rootFlavor = RootShell.detect().flavor,
            )

            for ((kind, targets) in groups) {
                if (!isActive()) return fail(taskId, pkg, id, started, "已取消", onProgress)
                val kindLabel = when (kind) {
                    "apk" -> "APK 安装包"; "user" -> "内部私有数据"; "user_de" -> "设备加密数据"
                    "external" -> "外部私有数据"; "obb" -> "OBB 扩展包"
                    "extra" -> "root 发现的关联文件"; "keystore" -> "Keystore 快照"
                    else -> kind
                }
                emit("打包 $kindLabel", step, stepTotal, "${targets.size} 个路径")
                val relPaths = targets.mapNotNull { t ->
                    val rel = t.absPath.removePrefix("/")
                    if (rel.isBlank() || rel == ".") null else rel
                }
                val excludes = mutableListOf<String>()
                if (options.excludeCache && kind in listOf("user", "user_de", "external")) {
                    targets.forEach { t ->
                        val rel = t.absPath.removePrefix("/").trimEnd('/')
                        excludes.add("$rel/cache")
                        excludes.add("$rel/code_cache")
                    }
                }
                val outName = "$id-$kind.tar${if (options.compressionLevel <= 1) "" else ".gz"}"
                val res = TarArchive.create(
                    relPaths = relPaths,
                    outPath = "$dir/$outName",
                    excludes = excludes,
                    fastUncompressed = options.compressionLevel <= 1,
                )
                if (res.isFailure) {
                    return fail(taskId, pkg, id, started, "打包 ${kindLabel} 失败：${res.exceptionOrNull()?.message}", onProgress)
                }
                val st = res.getOrThrow()
                if (st.bytes <= 0) {
                    return fail(taskId, pkg, id, started, "归档 $outName 为空", onProgress)
                }
                archives.add(ArchiveEntry(outName, kind, st.bytes, st.sha256, st.entryCount))
                step++
            }
            if (archives.isEmpty()) {
                return fail(taskId, pkg, id, started, "未产生任何备份归档", onProgress)
            }
            emit("写入索引", stepTotal - 1, stepTotal, "保存版本清单与备注")
            val version = BackupVersion(
                id = id,
                packageName = pkg,
                appLabel = app.label,
                versionName = app.versionName,
                versionCode = app.versionCode,
                note = note.trim(),
                createdAt = started,
                device = device,
                aid = aid,
                options = options,
                archives = archives,
                extraPaths = plan.extra.filter { it.included },
                totalBytes = archives.sumOf { it.bytes },
                entryCount = archives.sumOf { it.entryCount },
            )
            val manifest = JSONObject().put("format", "YeBackupToolkit/1").put("version", version.toJson()).toString(2)
            if (!repo.writeText("$dir/manifest.json", manifest)) {
                return fail(taskId, pkg, id, started, "manifest.json 写入失败", onProgress)
            }
            repo.addVersion(version)
            repo.appendLog(
                OperationLog(
                    id = UUID.randomUUID().toString(), kind = "backup", packageName = pkg, versionId = id,
                    startedAt = started, finishedAt = System.currentTimeMillis(), success = true,
                    message = "备份完成：${app.label} · ${repo.fmtSize(version.totalBytes)} · ${version.entryCount} 项",
                    details = buildString {
                        append("AID: ${aid.aidLabel} (${aid.uid})\n")
                        append("SSAID: ${aid.ssaid ?: "未记录"}\n")
                        archives.forEach { append("${it.kind}: ${it.fileName} ${repo.fmtSize(it.bytes)} / ${it.entryCount} 项\n") }
                        if (plan.extra.isNotEmpty()) append("关联路径: ${plan.extra.size} 个\n")
                        if (plan.warnings.isNotEmpty()) append("提示: ${plan.warnings.joinToString("; ")}\n")
                    },
                ),
            )
            emit("完成", stepTotal, stepTotal, "备份完成", running = false, success = true)
            return Result.success(version)
        } catch (t: Throwable) {
            return fail(taskId, pkg, id, started, t.message ?: t.toString(), onProgress)
        }
    }

    private suspend fun fail(
        taskId: String, pkg: String, id: String, started: Long,
        message: String, onProgress: suspend (TaskProgress) -> Unit,
    ): Result<Nothing> {
        repo.appendLog(
            OperationLog(UUID.randomUUID().toString(), "backup", pkg, id, started, System.currentTimeMillis(), false, message),
        )
        onProgress(TaskProgress(taskId, "备份 $pkg", "失败", 0, 1, message, running = false, success = false))
        return Result.failure(IllegalStateException(message))
    }

    private fun getProp(key: String): String = RootShell.run("getprop ${RootShell.shQuote(key)}").output
}

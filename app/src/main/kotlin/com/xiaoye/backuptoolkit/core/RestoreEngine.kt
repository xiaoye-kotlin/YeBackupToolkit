package com.xiaoye.backuptoolkit.core

import com.xiaoye.backuptoolkit.model.BackupVersion
import com.xiaoye.backuptoolkit.model.OperationLog
import com.xiaoye.backuptoolkit.model.RestoreOptions
import com.xiaoye.backuptoolkit.model.TaskProgress
import java.util.UUID

/** 任意历史版本恢复引擎：校验完整性 → 安装 APK → 恢复原 AID/SSAID → 解包数据 → 修复属主与 SELinux。 */
class RestoreEngine(private val repo: BackupRepository) {

    suspend fun restore(
        version: BackupVersion,
        options: RestoreOptions,
        onProgress: suspend (TaskProgress) -> Unit,
        isActive: () -> Boolean = { true },
    ): Result<String> {
        val started = System.currentTimeMillis()
        val pkg = version.packageName
        val taskId = "rs_${pkg}_${version.id}"
        val notes = mutableListOf<String>()
        suspend fun emit(stage: String, cur: Int, total: Int, msg: String, running: Boolean = true, success: Boolean = false) {
            onProgress(TaskProgress(taskId, "恢复 ${version.appLabel}", stage, cur, total, msg, running, success))
        }
        try {
            val dir = repo.versionDir(pkg, version.id)
            emit("校验", 0, 6, "校验备份完整性")
            val validArchives = version.archives.filter { a ->
                val p = "$dir/${a.fileName}"
                RootShell.exists(p) && (a.sha256.isEmpty() || TarArchive.sha256(p) == a.sha256)
            }
            if (validArchives.size != version.archives.size) {
                return fail(started, version, "备份文件缺失或 SHA-256 校验失败，已中止恢复", onProgress)
            }
            if (!isActive()) return fail(started, version, "已取消", onProgress)

            emit("停止应用", 1, 6, "am force-stop $pkg")
            for (u in PathDiscovery.androidUsers()) {
                RootShell.runAsync("am force-stop --user $u ${RootShell.shQuote(pkg)}")
            }

            var currentUid = AidManager.snapshot(force = true).uidByPkg[pkg] ?: -1
            val apkArchive = version.archives.firstOrNull { it.kind == "apk" }
            if (options.restoreApk && apkArchive != null) {
                emit("安装 APK", 2, 6, "${version.appLabel} ${version.versionName}")
                val tmp = "/data/local/tmp/yebt_apks_${UUID.randomUUID().toString().take(8)}"
                val ex = TarArchive.extract("$dir/${apkArchive.fileName}", tmp, restoreSelinux = false)
                if (ex.isFailure) return fail(started, version, "APK 解包失败：${ex.exceptionOrNull()?.message}", onProgress)
                val apks = RootShell.run("find ${RootShell.shQuote(tmp)} -type f -name '*.apk' 2>/dev/null | sort").output
                    .lines().filter { it.isNotBlank() }
                if (apks.isEmpty()) {
                    RootShell.run("rm -rf ${RootShell.shQuote(tmp)}")
                    return fail(started, version, "APK 归档中未找到 .apk 文件", onProgress)
                }
                val args = apks.joinToString(" ") { RootShell.shQuote(it) }
                val install = RootShell.runAsync("pm install -r -d --user 0 $args", timeoutMs = 600_000L)
                RootShell.run("rm -rf ${RootShell.shQuote(tmp)}")
                if (!install.ok) {
                    return fail(started, version, "APK 安装失败：${install.stderr.ifBlank { install.stdout }.takeLast(600)}", onProgress)
                }
                currentUid = AidManager.snapshot(force = true).uidByPkg[pkg] ?: currentUid
                notes.add("APK 已安装，当前 AID=${AidManager.aidLabel(currentUid)} ($currentUid)")
            } else if (currentUid < 0) {
                return fail(started, version, "应用未安装且该备份版本不含 APK", onProgress)
            }
            if (!isActive()) return fail(started, version, "已取消", onProgress)

            val backupUid = version.aid.uid
            var aidRestored = false
            if (options.restoreAid && version.aid.valid && backupUid != currentUid) {
                emit("恢复原 AID", 3, 6, "${AidManager.aidLabel(currentUid)} → ${version.aid.aidLabel} ($backupUid)")
                val r = AidManager.restoreAid(pkg, backupUid, version.aid.ssaid) { msg -> emit("恢复原 AID", 3, 6, msg) }
                if (r.isSuccess) {
                    currentUid = r.getOrThrow()
                    aidRestored = true
                    notes.add("原 AID 已恢复：${version.aid.aidLabel} ($backupUid)")
                } else {
                    notes.add("原 AID 恢复未生效，已自动改用 UID 重映射：${r.exceptionOrNull()?.message}")
                }
            } else {
                val ssaid = version.aid.ssaid
                if (options.restoreSsaid && !ssaid.isNullOrEmpty()) {
                    if (AidManager.restoreSsaid(pkg, currentUid, ssaid)) {
                        notes.add("SSAID/Android ID 已保留：$ssaid")
                    }
                }
            }
            if (!isActive()) return fail(started, version, "已取消", onProgress)

            val dataArchives = validArchives.filter { a ->
                when (a.kind) {
                    "apk" -> false
                    "keystore" -> options.restoreKeystoreSnapshot
                    "extra" -> options.restoreExtraPaths
                    else -> options.restoreData
                }
            }
            val remapNeeded = currentUid != backupUid && backupUid >= 10000
            val remapTargets = mutableListOf<Pair<String, Int>>()
            val currentCtx = AidManager.snapshot().contextByPkg[pkg] ?: ""

            dataArchives.forEachIndexed { idx, a ->
                if (!isActive()) return fail(started, version, "已取消", onProgress)
                emit("解包数据", 4, 4 + dataArchives.size, "${a.kind} (${repo.fmtSize(a.bytes)}) · ${idx + 1}/${dataArchives.size}")
                val path = "$dir/${a.fileName}"
                val topDirs = TarArchive.list(path, limit = 20)
                    .map { it.trimEnd('/') }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(12)
                val targetRoot = if (a.kind == "keystore") "/data/misc/keystore" else "/"
                if (options.clearBeforeRestore && a.kind != "extra" && a.kind != "keystore") {
                    val clearScript = buildString {
                        topDirs.forEach { rel ->
                            val abs = if (rel.startsWith("/")) rel else "/$rel"
                            append("if [ -d ${RootShell.shQuote(abs)} ]; then find ${RootShell.shQuote(abs)} -mindepth 1 -maxdepth 1 -exec rm -rf {} + 2>/dev/null || true; fi\n")
                        }
                    }
                    RootShell.runScript(clearScript)
                }
                val ex = TarArchive.extract(path, targetRoot, restoreSelinux = options.restoreSelinux && !remapNeeded)
                if (ex.isFailure) return fail(started, version, "解包 ${a.fileName} 失败：${ex.exceptionOrNull()?.message}", onProgress)
                topDirs.forEach { rel ->
                    val abs = if (rel.startsWith("/")) rel else "/$rel"
                    val gid = when {
                        abs.contains("/Android/data/") || abs.contains("/Android/media/") || abs.contains("/Android/obb/") -> 1078
                        a.kind == "extra" || a.kind == "keystore" -> -1
                        else -> currentUid
                    }
                    if (remapNeeded && gid >= 0) remapTargets.add(abs to gid)
                }
            }

            if (remapNeeded && remapTargets.isNotEmpty()) {
                emit("修复属主", 4 + dataArchives.size, 5 + dataArchives.size, "AID $backupUid → $currentUid")
                val r = AidManager.remapOwnership(remapTargets, backupUid, currentUid)
                if (r.isFailure) notes.add("UID 重映射警告：${r.exceptionOrNull()?.message}")
                else notes.add("文件属主已从 $backupUid 重映射到 $currentUid")
            }
            // 未恢复原 AID 时，按当前应用 SELinux MCS 类别重新打标，避免类别不匹配导致无法访问
            if (!aidRestored && options.restoreSelinux && currentCtx.isNotBlank() && dataArchives.isNotEmpty()) {
                emit("修复 SELinux", 5, 6, currentCtx)
                val dirs = dataArchives.filter { it.kind in listOf("user", "user_de") }
                    .flatMap { a -> TarArchive.list("$dir/${a.fileName}", limit = 20) }
                    .map { it.trimEnd('/') }
                    .filter { it.contains("/data/user/") || it.contains("/data/user_de/") }
                    .map { if (it.startsWith("/")) it else "/$it" }
                    .distinct()
                val extDirs = dataArchives.filter { it.kind in listOf("external", "obb") }
                    .flatMap { a -> TarArchive.list("$dir/${a.fileName}", limit = 20) }
                    .map { it.trimEnd('/') }
                    .filter { it.contains("/Android/") }
                    .map { if (it.startsWith("/")) it else "/$it" }
                    .distinct()
                val ctxScript = buildString {
                    if (dirs.isNotEmpty()) {
                        append("for d in ${dirs.joinToString(" ") { RootShell.shQuote(it) }}; do\n")
                        append("  [ -e \"\$d\" ] && chcon -R ${RootShell.shQuote(currentCtx)} \"\$d\" 2>/dev/null || true\n")
                        append("done\n")
                    }
                    if (extDirs.isNotEmpty()) {
                        append("for d in ${extDirs.joinToString(" ") { RootShell.shQuote(it) }}; do\n")
                        append("  [ -e \"\$d\" ] && chcon -R u:object_r:media_rw_data_file:s0 \"\$d\" 2>/dev/null || true\n")
                        append("done\n")
                    }
                }
                if (ctxScript.isNotBlank()) RootShell.runScript(ctxScript)
            }
            if (options.restoreKeystoreSnapshot) {
                RootShell.run("chown keystore:keystore /data/misc/keystore/persistent.sqlite; chmod 0600 /data/misc/keystore/persistent.sqlite")
                notes.add("Keystore 快照已覆盖，可能需要重启才能生效")
            }
            if (options.launchAfter) {
                RootShell.runAsync("monkey -p ${RootShell.shQuote(pkg)} -c android.intent.category.LAUNCHER 1")
            }
            AidManager.refresh()
            val summary = "已恢复 ${version.appLabel} 版本 ${version.id} · ${repo.fmtSize(version.totalBytes)}"
            repo.appendLog(
                OperationLog(
                    UUID.randomUUID().toString(), "restore", pkg, version.id, started, System.currentTimeMillis(),
                    true, summary, notes.joinToString("\n"),
                ),
            )
            emit("完成", 6, 6, summary, running = false, success = true)
            return Result.success(notes.joinToString("\n"))
        } catch (t: Throwable) {
            return fail(started, version, t.message ?: t.toString(), onProgress)
        }
    }

    private suspend fun fail(
        started: Long, version: BackupVersion, message: String,
        onProgress: suspend (TaskProgress) -> Unit,
    ): Result<Nothing> {
        repo.appendLog(
            OperationLog(
                UUID.randomUUID().toString(), "restore", version.packageName, version.id,
                started, System.currentTimeMillis(), false, message,
            ),
        )
        onProgress(TaskProgress("rs_${version.packageName}_${version.id}", "恢复 ${version.appLabel}", "失败", 0, 1, message, running = false, success = false))
        return Result.failure(IllegalStateException(message))
    }
}

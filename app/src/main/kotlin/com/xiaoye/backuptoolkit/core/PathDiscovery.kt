package com.xiaoye.backuptoolkit.core

import com.xiaoye.backuptoolkit.model.BackupOptions
import com.xiaoye.backuptoolkit.model.ExtraPath

/** 核心备份目标 + 基于 root 的 UID / 包名全盘关联目录发现。 */
object PathDiscovery {

    data class Target(
        val kind: String,        // apk | user | user_de | external | obb | extra | keystore
        val absPath: String,     // 设备上的绝对路径
        val archiveRoot: String, // 归档内相对根目录（不含前导 /），如 "data/user/0"
    )

    data class Plan(
        val targets: List<Target>,
        val extra: List<ExtraPath>,
        val users: List<Int>,
        val warnings: List<String>,
    )

    fun androidUsers(): List<Int> =
        RootShell.run("ls -d /data/system/users/[0-9]* 2>/dev/null | sed 's#.*/##' | sort -n")
            .output.lines().mapNotNull { it.trim().toIntOrNull() }.ifEmpty { listOf(0) }

    /** APK 文件路径（base.apk 与 split_*.apk）。 */
    fun apkFiles(pkg: String): List<String> {
        val script = buildString {
            append("find /data/app /data/app-asec /system/app /system/priv-app /vendor/app /product/app /product/priv-app ")
            append("-maxdepth 4 -type f \\( -name 'base.apk' -o -name 'split_*.apk' \\) 2>/dev/null | while read f; do\n")
            append("  case \"\$f\" in *'/")
            append(pkg)
            append("-'*|*'/")
            append(pkg)
            append("'/*) echo \"\$f\" ;; esac\n")
            append("done | sort -u\n")
        }
        return RootShell.runScript(script).output.lines().filter { it.isNotBlank() }
    }

    /**
     * 构建一次备份的完整路径计划。
     * @param backupRoot 备份存储根目录，扫描时排除，避免自递归
     */
    fun plan(
        pkg: String,
        uid: Int,
        options: BackupOptions,
        backupRoot: String,
        onProgress: (String) -> Unit = {},
    ): Plan {
        val warnings = mutableListOf<String>()
        val users = androidUsers()
        val targets = mutableListOf<Target>()
        val handled = mutableListOf<String>()

        fun add(kind: String, path: String, archiveRoot: String): Boolean {
            if (!RootShell.exists(path)) return false
            if (handled.any { path == it || path.startsWith("$it/") }) return false
            handled.add(path)
            targets.add(Target(kind, path, archiveRoot))
            return true
        }

        if (options.includeApk) {
            apkFiles(pkg).forEach { apk ->
                add("apk", apk, apk.substringBeforeLast('/').removePrefix("/"))
            }
        }

        for (u in users) {
            if (options.includeInternal) {
                add("user", "/data/user/$u/$pkg", "data/user/$u")
            }
            if (options.includeDeviceProtected) {
                add("user_de", "/data/user_de/$u/$pkg", "data/user_de/$u")
            }
            if (options.includeExternal) {
                add("external", "/data/media/$u/Android/data/$pkg", "data/media/$u/Android/data")
                add("external", "/data/media/$u/Android/media/$pkg", "data/media/$u/Android/media")
            }
            if (options.includeObb) {
                add("obb", "/data/media/$u/Android/obb/$pkg", "data/media/$u/Android/obb")
            }
        }

        val extra = mutableListOf<ExtraPath>()
        if (options.includeDiscoveredExtra && uid >= 10000) {
            onProgress("root 扫描 $pkg (AID $uid) 关联目录…")
            val found = discoverExtra(pkg, uid, options.scanDepth, handled, backupRoot, users)
            found.forEach { p ->
                add("extra", p.path, p.path.substringBeforeLast('/').removePrefix("/"))
                extra.add(p)
            }
            if (found.isEmpty()) onProgress("未发现额外关联目录")
            else onProgress("发现 ${found.size} 个额外关联路径")
        }

        if (options.includeKeystoreSnapshot && RootShell.exists("/data/misc/keystore/persistent.sqlite")) {
            add("keystore", "/data/misc/keystore/persistent.sqlite", "data/misc/keystore")
        }

        if (targets.none { it.kind != "keystore" }) {
            warnings.add("未找到该应用的任何可备份数据目录")
        }
        return Plan(targets, extra, users, warnings)
    }

    /** 按 UID 归属与包名关键字，在常见数据分区中查找额外生成的文件/目录。 */
    private fun discoverExtra(
        pkg: String,
        uid: Int,
        depth: Int,
        handled: List<String>,
        backupRoot: String,
        users: List<Int>,
    ): List<ExtraPath> {
        val namePattern = RootShell.shQuote("*$pkg*")
        val nameRoots = listOf(
            "/data/user", "/data/user_de", "/data/media", "/data/app",
            "/data/misc", "/data/local/tmp", "/data/adb/modules", "/data/vendor",
            "/sdcard/Android", "/storage/emulated/0",
        )
        val uidRoots = listOf(
            "/data/user", "/data/user_de", "/data/media", "/data/misc",
            "/data/local/tmp", "/data/adb", "/data/vendor",
        )
        val d = depth.coerceIn(2, 10)
        val excl = handled.joinToString(" -o ") { "-path ${RootShell.shQuote(it)}" }
            .ifEmpty { "-false" }
        val script = buildString {
            append("{\n")
            for (r in nameRoots) {
                append("find ${RootShell.shQuote(r)} -maxdepth $d \\( $excl \\) -prune -o ")
                append("-name $namePattern -print 2>/dev/null\n")
            }
            for (r in uidRoots) {
                append("find ${RootShell.shQuote(r)} -maxdepth $d \\( $excl \\) -prune -o ")
                append("\\( -user $uid -o -group $uid \\) -print 2>/dev/null\n")
            }
            append("} | grep -v ${RootShell.shQuote("^$backupRoot")} | grep -v '/yebt_' ")
            append("| grep -v '/Backups/' | sort -u | head -200\n")
        }
        val out = RootShell.runScript(script, timeoutMs = 300_000L)
        val paths = out.output.lines()
            .map { it.trim() }
            .filter { it.startsWith("/") && it != "/" }
            .distinct()
            .filter { p -> handled.none { p == it || p.startsWith("$it/") } }
            .toMutableList()

        // 去掉已被更上层目录包含的子路径
        val parents = paths.filter { p ->
            paths.none { other -> other != p && p.startsWith("$other/") }
        }.distinct().take(120)

        if (parents.isEmpty()) return emptyList()

        val sizeScript = buildString {
            parents.forEach { p -> append("du -sk ${RootShell.shQuote(p)} 2>/dev/null || true\n") }
        }
        val sizes = RootShell.runScript(sizeScript).output.lines().associate { line ->
            val parts = line.split(Regex("\\s+"), limit = 2)
            (parts.getOrNull(1) ?: "") to ((parts.getOrNull(0)?.toLongOrNull() ?: 0) * 1024)
        }
        return parents.map { p ->
            val byName = p.contains(pkg)
            val byUid = !byName
            ExtraPath(
                path = p,
                reason = if (byName) "包名匹配" else "AID $uid 归属",
                sizeBytes = sizes[p] ?: 0,
                included = true,
            )
        }
    }
}

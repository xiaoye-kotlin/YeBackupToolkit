package com.xiaoye.backuptoolkit.core

import java.util.UUID

/** 基于设备 root toybox tar 的归档封装：原生保留 uid/gid/mode/mtime/软链/硬链/SELinux 上下文。 */
object TarArchive {

    data class Stat(val bytes: Long, val sha256: String, val entryCount: Int)

    fun create(
        relPaths: List<String>,
        outPath: String,
        excludes: List<String> = emptyList(),
        fastUncompressed: Boolean = false,
        onLine: ((String) -> Unit)? = null,
    ): Result<Stat> {
        if (relPaths.isEmpty()) return Result.failure(IllegalArgumentException("归档路径为空"))
        val listFile = "/data/local/tmp/yebt_list_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val ext = if (fastUncompressed) "tar" else "tar.gz"
        val finalOut = if (outPath.endsWith(".tar.gz") || outPath.endsWith(".tar")) {
            outPath.removeSuffix(".tar.gz").removeSuffix(".tar") + "." + ext
        } else outPath + "." + ext
        return try {
            val listContent = relPaths.joinToString("\n") { it.trimStart('/') }
            val script = buildString {
                append("set -e\n")
                append("cat > ${RootShell.shQuote(listFile)} <<'YEBT_LIST_EOF'\n")
                append(listContent)
                append("\nYEBT_LIST_EOF\n")
                val zipFlag = if (fastUncompressed) "" else "z"
                val selinux = "--selinux"
                val exclArgs = excludes.joinToString(" ") { "--exclude=${RootShell.shQuote(it)}" }
                append("mkdir -p ${RootShell.shQuote(finalOut.substringBeforeLast('/'))}\n")
                append("tar $selinux -c${zipFlag}pf ${RootShell.shQuote(finalOut)} $exclArgs -C / -T ${RootShell.shQuote(listFile)} 2>&1 || \\\n")
                append("  tar -c${zipFlag}pf ${RootShell.shQuote(finalOut)} $exclArgs -C / -T ${RootShell.shQuote(listFile)} 2>&1\n")
                append("echo ARCHIVE_SIZE=$(stat -c %s ${RootShell.shQuote(finalOut)})\n")
                append("echo ARCHIVE_SHA=$(sha256sum ${RootShell.shQuote(finalOut)} | awk '{print $1}')\n")
                append("echo ARCHIVE_COUNT=$(tar -${zipFlag}tf ${RootShell.shQuote(finalOut)} 2>/dev/null | wc -l)\n")
            }
            val r = RootShell.runScript(script, timeoutMs = 3_600_000L, onLine = onLine)
            if (!r.ok) return Result.failure(IllegalStateException(r.stderr.ifBlank { r.stdout }.takeLast(1500)))
            val size = r.output.lines().firstOrNull { it.startsWith("ARCHIVE_SIZE=") }?.substringAfter("=")?.toLongOrNull() ?: 0
            val sha = r.output.lines().firstOrNull { it.startsWith("ARCHIVE_SHA=") }?.substringAfter("=") ?: ""
            val cnt = r.output.lines().firstOrNull { it.startsWith("ARCHIVE_COUNT=") }?.substringAfter("=")?.toIntOrNull() ?: 0
            Result.success(Stat(size, sha, cnt))
        } finally {
            RootShell.run("rm -f ${RootShell.shQuote(listFile)}")
        }
    }

    fun extract(archivePath: String, targetRoot: String = "/", restoreSelinux: Boolean = true, onLine: ((String) -> Unit)? = null): Result<Unit> {
        val zipFlag = if (archivePath.endsWith(".gz")) "z" else ""
        val flag = if (restoreSelinux) "--selinux " else ""
        val script = buildString {
            append("set -e\n")
            append("tar ${flag}-x${zipFlag}pf ${RootShell.shQuote(archivePath)} -C ${RootShell.shQuote(targetRoot)} 2>&1 || \\\n")
            append("tar -x${zipFlag}pf ${RootShell.shQuote(archivePath)} -C ${RootShell.shQuote(targetRoot)} 2>&1\n")
            append("echo EXTRACT_OK\n")
        }
        val r = RootShell.runScript(script, timeoutMs = 3_600_000L, onLine = onLine)
        return if (r.ok && "EXTRACT_OK" in r.stdout) Result.success(Unit)
        else Result.failure(IllegalStateException(r.stderr.ifBlank { r.stdout }.takeLast(1500)))
    }

    fun sha256(path: String): String =
        RootShell.run("sha256sum ${RootShell.shQuote(path)} 2>/dev/null | awk '{print $1}'").output

    fun list(archivePath: String, limit: Int = 500): List<String> {
        val zipFlag = if (archivePath.endsWith(".gz")) "z" else ""
        return RootShell.run("tar -${zipFlag}tf ${RootShell.shQuote(archivePath)} 2>/dev/null | head -$limit")
            .output.lines().filter { it.isNotBlank() }
    }
}

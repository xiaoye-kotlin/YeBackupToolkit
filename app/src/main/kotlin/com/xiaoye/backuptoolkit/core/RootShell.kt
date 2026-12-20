package com.xiaoye.backuptoolkit.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Root 环境探测与命令执行器，兼容 KernelSU / Magisk / APatch / 传统 su。 */
object RootShell {

    data class SuInfo(
        val available: Boolean,
        val flavor: String,
        val version: String,
        val path: String,
        val detail: String,
    )

    data class Result(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
    ) {
        val ok: Boolean get() = exitCode == 0
        val output: String get() = stdout.trim()
    }

    @Volatile
    private var cached: SuInfo? = null

    /** 应用私有临时目录：Android 17 起第三方应用无法直接写 /data/local/tmp。 */
    @Volatile
    private var scriptDir: File? = null

    fun init(context: Context) {
        scriptDir = File(context.filesDir, "yebt_scripts").apply { mkdirs() }
    }

    private fun scripts(): File =
        scriptDir ?: File("/data/local/tmp").also { scriptDir = it }

    fun detect(force: Boolean = false): SuInfo {
        cached?.let { if (!force || it.available) return it }
        val versionCmd = run("su -V")
        val helpCmd = run("su --help 2>&1 | head -5")
        val banner = (helpCmd.stdout + "\n" + versionCmd.stdout).lowercase()
        val flavor = when {
            "kernelsu" in banner -> "KernelSU"
            "apatch" in banner -> "APatch"
            "magisk" in banner -> "Magisk"
            versionCmd.ok && versionCmd.output.isNotEmpty() -> "su"
            else -> "未知"
        }
        val id = run("su -c id")
        val ok = id.ok && "uid=0" in id.stdout
        val info = SuInfo(
            available = ok,
            flavor = if (ok) flavor else "未授权",
            version = versionCmd.output.ifEmpty { "-" },
            path = if (ok) "su" else "-",
            detail = if (ok) id.output else (id.stderr.ifBlank { "未能获取 root 权限，请在 root 管理器中为 Ye备份工具箱 授予 su 权限" }),
        )
        if (ok) cached = info
        return info
    }

    /** 直接执行 su 命令。 */
    fun run(command: String, timeoutMs: Long = 120_000L, onLine: ((String) -> Unit)? = null): Result =
        runRaw(listOf("su", "-c", command), timeoutMs, onLine)

    /** 以普通应用身份执行命令（无需 root），用于未授权时仍可列出应用。 */
    fun runPlain(command: String, timeoutMs: Long = 60_000L): Result =
        runRaw(listOf("sh", "-c", command), timeoutMs, null)

    /**
     * 将脚本文本写入临时文件后以 root 执行，避免命令行长度与参数转义问题。
     * 脚本内容由调用方生成，所有外部输入应经过 [shQuote] 转义。
     */
    fun runScript(script: String, timeoutMs: Long = 600_000L, onLine: ((String) -> Unit)? = null): Result {
        val name = "yebt_${UUID.randomUUID().toString().replace("-", "").take(12)}.sh"
        val file = File(scripts(), name)
        return try {
            file.writeText(script)
            file.setExecutable(true, false)
            run("sh ${shQuote(file.absolutePath)}", timeoutMs, onLine)
        } finally {
            file.delete()
        }
    }

    suspend fun runAsync(command: String, timeoutMs: Long = 120_000L, onLine: ((String) -> Unit)? = null): Result =
        withContext(Dispatchers.IO) { run(command, timeoutMs, onLine) }

    suspend fun runScriptAsync(script: String, timeoutMs: Long = 600_000L, onLine: ((String) -> Unit)? = null): Result =
        withContext(Dispatchers.IO) { runScript(script, timeoutMs, onLine) }

    private fun runRaw(cmd: List<String>, timeoutMs: Long, onLine: ((String) -> Unit)?): Result {
        val pb = ProcessBuilder(cmd)
        pb.redirectErrorStream(false)
        val p = try {
            pb.start()
        } catch (t: Throwable) {
            return Result(-1, "", t.message ?: "无法启动 su: $t")
        }
        val out = StringBuilder()
        val err = StringBuilder()
        val outThread = Thread {
            try {
                p.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        out.append(line).append('\n')
                        onLine?.invoke(line)
                    }
                }
            } catch (_: Throwable) {
            }
        }
        val errThread = Thread {
            try {
                p.errorStream.bufferedReader().use { r ->
                    var c = r.read()
                    while (c != -1) { err.append(c.toChar()); c = r.read() }
                }
            } catch (_: Throwable) {
            }
        }
        outThread.isDaemon = true
        errThread.isDaemon = true
        outThread.start()
        errThread.start()
        val finished = try {
            p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            p.destroyForcibly()
            return Result(-2, out.toString(), "执行被中断")
        }
        if (!finished) {
            p.destroyForcibly()
            return Result(-3, out.toString(), "命令超时 (${timeoutMs}ms)")
        }
        outThread.join(2000)
        errThread.join(2000)
        return Result(p.exitValue(), out.toString(), err.toString())
    }

    /** POSIX shell 单引号转义。 */
    fun shQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    fun exists(path: String): Boolean = run("test -e ${shQuote(path)} && echo 1").output == "1"

    fun readText(path: String): String? {
        val r = run("cat ${shQuote(path)} 2>/dev/null")
        return if (r.ok) r.stdout else null
    }
}

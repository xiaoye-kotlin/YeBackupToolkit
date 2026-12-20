package com.xiaoye.backuptoolkit.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import com.xiaoye.backuptoolkit.model.AppInfo

/**
 * 已安装应用扫描器。
 * 优先 root `pm list packages -f -U`；未授权时退回普通 `pm list packages -f`，
 * 全程不调用 Android 17 已移除的隐藏接口 IPackageManager.getInstalledPackages(JI)。
 */
class AppScanner(private val context: Context) {

    fun scan(onProgress: ((Int, Int) -> Unit)? = null): List<AppInfo> {
        var raw = RootShell.run("pm list packages -f -U 2>/dev/null", timeoutMs = 60_000L)
        if (raw.output.isEmpty()) {
            raw = RootShell.runPlain("pm list packages -f 2>/dev/null", timeoutMs = 60_000L)
        }
        val aidSnap = if (RootShell.detect().available) AidManager.snapshot() else null
        val entries = raw.output.lines().mapNotNull { line ->
            if (!line.startsWith("package:")) return@mapNotNull null
            val body = line.removePrefix("package:")
            val pkgStart = body.lastIndexOf('=')
            if (pkgStart < 0) return@mapNotNull null
            val apk = body.substring(0, pkgStart)
            val rest = body.substring(pkgStart + 1)
            val parts = rest.split(Regex("\\s+"))
            val pkg = parts.getOrNull(0) ?: return@mapNotNull null
            val uid = parts.getOrNull(1)?.removePrefix("uid:")?.toIntOrNull() ?: -1
            Triple(pkg, uid, apk)
        }.distinctBy { it.first }

        val pm = context.packageManager
        val result = ArrayList<AppInfo>(entries.size)
        entries.forEachIndexed { idx, (pkg, uidFromPm, apk) ->
            var label = pkg.substringAfterLast('.')
            var versionName = ""
            var versionCode = 0L
            var isSystem = !apk.startsWith("/data/app")
            var icon: Drawable? = null
            var uid = uidFromPm
            try {
                val ai = pm.getApplicationInfo(pkg, 0)
                if (uid < 0) uid = ai.uid
                label = pm.getApplicationLabel(ai).toString().ifBlank { label }
                isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 || !apk.startsWith("/data/app")
                try {
                    icon = pm.getApplicationIcon(pkg)
                } catch (_: Throwable) {
                    icon = ai.loadIcon(pm)
                }
            } catch (_: Throwable) {
                try {
                    icon = pm.getApplicationIcon(pkg)
                } catch (_: Throwable) {
                }
            }
            try {
                val pi = pm.getPackageInfo(pkg, 0)
                versionName = pi.versionName ?: ""
                versionCode = pi.longVersionCode
            } catch (_: Throwable) {
            }
            result.add(
                AppInfo(
                    packageName = pkg,
                    label = label,
                    versionName = versionName,
                    versionCode = versionCode,
                    uid = uid,
                    aidLabel = AidManager.aidLabel(uid),
                    apkPath = apk,
                    dataDir = "/data/user/0/$pkg",
                    isSystem = isSystem,
                    seContext = aidSnap?.contextByPkg?.get(pkg) ?: "",
                    ssaid = aidSnap?.ssaidByPkg?.get(pkg)?.second,
                ),
            )
            if (idx % 25 == 0) onProgress?.invoke(idx + 1, entries.size)
        }
        onProgress?.invoke(entries.size, entries.size)
        return result.sortedWith(compareBy<AppInfo> { it.isSystem }.thenBy { it.label.lowercase() })
    }

    fun icon(pkg: String): Drawable? = try {
        context.packageManager.getApplicationIcon(pkg)
    } catch (_: Throwable) {
        null
    }

    fun dataSize(pkg: String): Long {
        val r = RootShell.run(
            "du -sk /data/user/0/${RootShell.shQuote(pkg)} /data/media/0/Android/data/${RootShell.shQuote(pkg)} 2>/dev/null | awk '{s+=\$1} END {print s*1024}'",
        )
        return r.output.toLongOrNull() ?: 0
    }
}

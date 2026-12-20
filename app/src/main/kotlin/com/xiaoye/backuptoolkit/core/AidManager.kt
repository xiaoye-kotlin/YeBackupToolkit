package com.xiaoye.backuptoolkit.core

import com.xiaoye.backuptoolkit.model.AidInfo
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * AID（Android Application ID / Linux UID，如 u0_a449 = 10449）与 SSAID（Android ID）管理。
 * 支持采集、通过 packages.xml 恢复原始 AID、SSAID 保留以及文件属主重映射。
 */
object AidManager {

    data class Snapshot(
        val uidByPkg: Map<String, Int>,
        val ssaidByPkg: Map<String, Pair<String, String>>, // pkg -> (settingId, value)
        val contextByPkg: Map<String, String>,
        val packageXmlText: String?,
        val packageXmlIsAbx: Boolean,
        val ssaidXmlText: String?,
        val ssaidXmlIsAbx: Boolean,
        val packagesListText: String?,
    )

    @Volatile
    private var cached: Snapshot? = null

    fun snapshot(force: Boolean = false): Snapshot {
        cached?.let { if (!force) return it }
        val packagesList = RootShell.readText("/data/system/packages.list") ?: ""
        val uidByPkg = HashMap<String, Int>()
        packagesList.lineSequence().forEach { line ->
            val p = line.split(Regex("\\s+"))
            if (p.size >= 2) p[1].toIntOrNull()?.let { uidByPkg[p[0]] = it }
        }

        val ssaidPath = "/data/system/users/0/settings_ssaid.xml"
        val ssaidDecoded = if (RootShell.exists(ssaidPath)) XmlAbx.decode(ssaidPath).getOrNull() else null
        val ssaidByPkg = HashMap<String, Pair<String, String>>()
        ssaidDecoded?.text?.let { xml ->
            Regex("<setting\\b[^>]*>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
                val el = m.value
                val pkg = Regex("""\bpackage="([^"]*)"""").find(el)?.groupValues?.get(1) ?: return@forEach
                val id = Regex("""\bid="([^"]*)"""").find(el)?.groupValues?.get(1) ?: ""
                val value = Regex("""\bvalue="([^"]*)"""").find(el)?.groupValues?.get(1) ?: ""
                ssaidByPkg[pkg] = id to value
            }
        }

        val contextByPkg = HashMap<String, String>()
        val ctxOut = RootShell.run("ls -Zd /data/user/0/* 2>/dev/null")
        ctxOut.stdout.lineSequence().forEach { line ->
            val p = line.trim().split(Regex("\\s+"))
            if (p.size >= 2 && p[1].endsWith("/data/user/0/")) {
                contextByPkg[p[1].substringAfterLast('/')] = p[0]
            }
        }

        val pkgXmlPath = "/data/system/packages.xml"
        val pkgDecoded = if (RootShell.exists(pkgXmlPath)) XmlAbx.decode(pkgXmlPath).getOrNull() else null
        val s = Snapshot(
            uidByPkg = uidByPkg,
            ssaidByPkg = ssaidByPkg,
            contextByPkg = contextByPkg,
            packageXmlText = pkgDecoded?.text,
            packageXmlIsAbx = pkgDecoded?.isAbx ?: true,
            ssaidXmlText = ssaidDecoded?.text,
            ssaidXmlIsAbx = ssaidDecoded?.isAbx ?: true,
            packagesListText = packagesList,
        )
        cached = s
        return s
    }

    fun refresh() {
        cached = null
    }

    fun aidLabel(uid: Int): String {
        if (uid < 10000) return "uid=$uid"
        val user = uid / 100000
        val app = uid % 10000
        return "u${user}_a$app"
    }

    fun capture(pkg: String, currentUid: Int = -1): AidInfo {
        val s = snapshot()
        val uid = if (currentUid >= 10000) currentUid else (s.uidByPkg[pkg] ?: -1)
        val ssaid = s.ssaidByPkg[pkg]
        val seCtx = s.contextByPkg[pkg] ?: ""
        val attrs = s.packageXmlText?.let { XmlAbx.extractAttributes(it, "package", "name", pkg) } ?: emptyMap()
        return AidInfo(
            uid = uid,
            aidLabel = aidLabel(uid),
            gids = emptyList(),
            sharedUserId = attrs["sharedUserId"],
            seInfo = attrs["seInfo"] ?: "",
            seContext = attrs["seInfo"] ?: seCtx,
            ssaid = ssaid?.second,
            ssaidSettingId = ssaid?.first,
            dataDirContext = seCtx.ifEmpty { null },
        )
    }

    /**
     * 恢复原始 AID：修改 packages.xml（ABX 自动处理）与 packages.list，
     * 并同步 SSAID 中的 UID 与值，然后重启 framework 使其生效。
     * 失败时自动回滚系统文件，避免破坏系统包状态。
     */
    suspend fun restoreAid(
        pkg: String,
        targetUid: Int,
        targetSsaid: String?,
        onProgress: suspend (String) -> Unit = {},
    ): Result<Int> {
        val s = snapshot(force = true)
        val currentUid = s.uidByPkg[pkg] ?: -1
        if (targetUid == currentUid) {
            if (!targetSsaid.isNullOrEmpty()) restoreSsaid(pkg, currentUid, targetSsaid, s)
            return Result.success(currentUid)
        }
        val pkgXml = s.packageXmlText
            ?: return Result.failure(IllegalStateException("无法解析 /data/system/packages.xml"))
        val entry = XmlAbx.extractAttributes(pkgXml, "package", "name", pkg)
        if (entry.isEmpty()) {
            return Result.failure(IllegalStateException("packages.xml 中未找到 $pkg，请先安装 APK 后再恢复 AID"))
        }
        val oldUidStr = entry["userId"] ?: currentUid.toString()
        onProgress("修改 packages.xml: ${oldUidStr} → $targetUid")
        val (patchedPkgXml, hit) = XmlAbx.patchElementAttribute(
            pkgXml, "package", "name", pkg, "userId", targetUid.toString(),
        )
        if (!hit) return Result.failure(IllegalStateException("未能定位 $pkg 的 userId 属性"))

        // 同步 shared-user 的 userId（若应用使用 sharedUserId）
        var finalPkgXml = patchedPkgXml
        val sharedUserId = entry["sharedUserId"]
        if (!sharedUserId.isNullOrEmpty()) {
            val suEntry = XmlAbx.extractAttributes(finalPkgXml, "shared-user", "name", sharedUserId)
            val suUid = suEntry["userId"]?.toIntOrNull()
            if (suUid != null && suUid != targetUid) {
                finalPkgXml = XmlAbx.patchElementAttribute(
                    finalPkgXml, "shared-user", "name", sharedUserId, "userId", targetUid.toString(),
                ).first
            }
        }

        // 同步 SSAID 条目（name 属性为 UID）
        var finalSsaidXml: String? = null
        if (!s.ssaidXmlText.isNullOrEmpty() && !targetSsaid.isNullOrEmpty()) {
            var xml = s.ssaidXmlText
            val patched = XmlAbx.patchElementAttribute(xml, "setting", "package", pkg, "value", targetSsaid).first
            val pat2 = XmlAbx.patchElementAttribute(patched, "setting", "package", pkg, "defaultValue", targetSsaid).first
            val pat3 = XmlAbx.patchElementAttribute(pat2, "setting", "package", pkg, "name", targetUid.toString()).first
            finalSsaidXml = pat3
        } else if (!s.ssaidXmlText.isNullOrEmpty() && oldUidStr != targetUid.toString()) {
            finalSsaidXml = XmlAbx.patchElementAttribute(
                s.ssaidXmlText, "setting", "package", pkg, "name", targetUid.toString(),
            ).first
        }

        val finalPackagesList = s.packagesListText?.lineSequence()?.joinToString("\n") { line ->
            val p = line.split(Regex("\\s+"))
            if (p.isNotEmpty() && p[0] == pkg && p.size >= 2) {
                p[0] + " " + targetUid + line.removePrefix(p[0] + " " + p[1])
            } else line
        }

        val bakDir = "/data/local/tmp/yebt_sysbak_${UUID.randomUUID().toString().take(8)}"
        val backupScript = buildString {
            append("mkdir -p ${RootShell.shQuote(bakDir)}\n")
            append("cp -p /data/system/packages.xml ${RootShell.shQuote("$bakDir/packages.xml")}\n")
            append("cp -p /data/system/packages.list ${RootShell.shQuote("$bakDir/packages.list")}\n")
            if (RootShell.exists("/data/system/users/0/settings_ssaid.xml")) {
                append("cp -p /data/system/users/0/settings_ssaid.xml ${RootShell.shQuote("$bakDir/settings_ssaid.xml")}\n")
            }
        }
        if (!RootShell.runScript(backupScript).ok) {
            return Result.failure(IllegalStateException("无法备份系统包配置文件"))
        }

        val writePkg = XmlAbx.encode(finalPkgXml, "/data/system/packages.xml", s.packageXmlIsAbx)
        if (writePkg.isFailure) {
            restoreSystemFiles(bakDir)
            return Result.failure(writePkg.exceptionOrNull() ?: IllegalStateException("写入 packages.xml 失败"))
        }
        if (finalSsaidXml != null) {
            XmlAbx.encode(finalSsaidXml, "/data/system/users/0/settings_ssaid.xml", s.ssaidXmlIsAbx)
        }
        if (finalPackagesList != null) {
            RootShell.run("cat > /data/system/packages.list <<'YEBT_LIST_EOF'\n$finalPackagesList\nYEBT_LIST_EOF\n")
            RootShell.run("chown system:system /data/system/packages.list; chmod 0660 /data/system/packages.list")
        }

        // 校验编码后的 XML 可正确解码且 AID 已生效
        val verify = XmlAbx.decode("/data/system/packages.xml").getOrNull()
        val verifiedUid = verify?.let { XmlAbx.extractAttributes(it.text, "package", "name", pkg)["userId"]?.toIntOrNull() }
        if (verifiedUid != targetUid) {
            restoreSystemFiles(bakDir)
            return Result.failure(IllegalStateException("packages.xml 回读校验失败，已回滚"))
        }

        onProgress("重启系统框架以应用 AID（约需 20~40 秒）")
        RootShell.run("kill -9 \$(pidof system_server) 2>/dev/null || am crash system_server 2>/dev/null || true")

        var applied = false
        repeat(60) { i ->
            delay(1000)
            val check = RootShell.run("awk -v p=${RootShell.shQuote(pkg)} '$1==p {print $2; exit}' /data/system/packages.list 2>/dev/null")
            val v = check.output.toIntOrNull()
            if (v == targetUid) { applied = true; return@repeat }
            if (i == 59) {
                restoreSystemFiles(bakDir)
                RootShell.run("kill -9 \$(pidof system_server) 2>/dev/null || true")
            }
        }
        RootShell.run("rm -rf ${RootShell.shQuote(bakDir)}")
        refresh()
        if (!applied) {
            return Result.failure(IllegalStateException("框架重启后 AID 未生效，已回滚系统配置，将自动改用 UID 重映射"))
        }
        return Result.success(targetUid)
    }

    private fun restoreSystemFiles(bakDir: String) {
        val script = buildString {
            append("if [ -f ${RootShell.shQuote("$bakDir/packages.xml")} ]; then\n")
            append("  CTX=\$(ls -Zd /data/system/packages.xml | awk '{print \$1}')\n")
            append("  cat ${RootShell.shQuote("$bakDir/packages.xml")} > /data/system/packages.xml\n")
            append("  chown system:system /data/system/packages.xml; chmod 0660 /data/system/packages.xml\n")
            append("  [ -n \"\$CTX\" ] && chcon \"\$CTX\" /data/system/packages.xml 2>/dev/null || true\n")
            append("fi\n")
            append("if [ -f ${RootShell.shQuote("$bakDir/packages.list")} ]; then\n")
            append("  cat ${RootShell.shQuote("$bakDir/packages.list")} > /data/system/packages.list\n")
            append("  chown system:system /data/system/packages.list; chmod 0660 /data/system/packages.list\n")
            append("fi\n")
            append("if [ -f ${RootShell.shQuote("$bakDir/settings_ssaid.xml")} ]; then\n")
            append("  CTX=\$(ls -Zd /data/system/users/0/settings_ssaid.xml | awk '{print \$1}')\n")
            append("  cat ${RootShell.shQuote("$bakDir/settings_ssaid.xml")} > /data/system/users/0/settings_ssaid.xml\n")
            append("  chown system:system /data/system/users/0/settings_ssaid.xml; chmod 0660 /data/system/users/0/settings_ssaid.xml\n")
            append("  [ -n \"\$CTX\" ] && chcon \"\$CTX\" /data/system/users/0/settings_ssaid.xml 2>/dev/null || true\n")
            append("fi\n")
            append("rm -rf ${RootShell.shQuote(bakDir)}\n")
        }
        RootShell.runScript(script)
        refresh()
    }

    /** 仅恢复 SSAID（当前 UID 未变时）。 */
    fun restoreSsaid(pkg: String, uid: Int, ssaid: String, s: Snapshot = snapshot()): Boolean {
        val xml = s.ssaidXmlText ?: return false
        var out = XmlAbx.patchElementAttribute(xml, "setting", "package", pkg, "value", ssaid).first
        out = XmlAbx.patchElementAttribute(out, "setting", "package", pkg, "defaultValue", ssaid).first
        out = XmlAbx.patchElementAttribute(out, "setting", "package", pkg, "name", uid.toString()).first
        val path = "/data/system/users/0/settings_ssaid.xml"
        val r = XmlAbx.encode(out, path, s.ssaidXmlIsAbx)
        refresh()
        return r.isSuccess
    }

    /**
     * 将备份文件属主从旧 AID 重映射到新 AID（免重启方案）。
     * @param targets 路径 -> 目标 GID（内部私有目录为 newUid，外部目录为 1078 ext_data_rw）
     */
    fun remapOwnership(targets: List<Pair<String, Int>>, oldUid: Int, newUid: Int): Result<Int> {
        val script = buildString {
            append("set -e\n")
            append("FIND=\$(command -v /data/adb/ksu/bin/busybox 2>/dev/null || command -v busybox 2>/dev/null || echo find)\n")
            var count = 0
            targets.forEach { (path, targetGid) ->
                if (oldUid == newUid && targetGid >= 0) return@forEach
                val q = RootShell.shQuote(path)
                append("if [ -e $q ]; then\n")
                append("  \"\$FIND\" $q \\( -user $oldUid -o -group $oldUid \\) -exec chown -h $newUid:$targetGid {} + 2>/dev/null || true\n")
                append("fi\n")
                count++
            }
            append("echo REMAP_$count\n")
        }
        val r = RootShell.runScript(script)
        return if (r.ok) Result.success(0) else Result.failure(IllegalStateException(r.stderr.ifBlank { r.stdout }))
    }
}

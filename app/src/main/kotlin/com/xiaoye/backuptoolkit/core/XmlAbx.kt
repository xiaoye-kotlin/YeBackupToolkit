package com.xiaoye.backuptoolkit.core

import java.util.UUID

/** Android ABX 二进制 XML 与普通 XML 的解码/编码及属性修改工具。 */
object XmlAbx {

    data class Decoded(val text: String, val isAbx: Boolean)

    private fun tmpName(ext: String = "xml") =
        "/data/local/tmp/yebt_${UUID.randomUUID().toString().replace("-", "").take(10)}.$ext"

    fun isAbx(path: String): Boolean {
        val r = RootShell.run("head -c 4 ${RootShell.shQuote(path)} | od -An -tx1 | tr -d ' \\n'")
        return r.output == "41425800"
    }

    /** 将系统 XML（自动识别 ABX）解码为 UTF-8 文本。 */
    fun decode(path: String): Result<Decoded> {
        val tmp = tmpName()
        return try {
            val script = buildString {
                append("set -e\n")
                append("if abx2xml ${RootShell.shQuote(path)} ${RootShell.shQuote(tmp)} >/dev/null 2>&1; then\n")
                append("  echo ABX\n")
                append("elif [ -r ${RootShell.shQuote(path)} ]; then\n")
                append("  cp ${RootShell.shQuote(path)} ${RootShell.shQuote(tmp)}\n")
                append("  echo PLAIN\n")
                append("else\n")
                append("  echo '文件不可读' >&2; exit 1\n")
                append("fi\n")
            }
            val r = RootShell.runScript(script)
            if (!r.ok) return Result.failure(IllegalStateException(r.stderr.ifBlank { r.stdout }))
            val body = RootShell.run("cat ${RootShell.shQuote(tmp)}")
            if (!body.ok) return Result.failure(IllegalStateException(body.stderr))
            val isAbx = r.output == "ABX"
            // abx2xml 输出带 CRLF，统一为 LF 便于正则处理
            Result.success(Decoded(body.stdout.replace("\r\n", "\n"), isAbx))
        } finally {
            RootShell.run("rm -f ${RootShell.shQuote(tmp)}")
        }
    }

    /** 将修改后的文本编码回目标文件，并保留原属主、权限与 SELinux 上下文。 */
    fun encode(text: String, targetPath: String, asAbx: Boolean): Result<Unit> {
        val inTmp = tmpName("in")
        val outTmp = tmpName("out")
        return try {
            val script = buildString {
                append("set -e\n")
                append("ORIG=${RootShell.shQuote(targetPath)}\n")
                append("IN=${RootShell.shQuote(inTmp)}\n")
                append("OUT=${RootShell.shQuote(outTmp)}\n")
                append("STAT=\$(stat -c '%u %g %a' \"\$ORIG\" 2>/dev/null || echo '1000 1000 600')\n")
                append("CTX=\$(ls -Zd \"\$ORIG\" 2>/dev/null | awk '{print \$1}' || true)\n")
                append("cp \"\$ORIG\" \"\$IN.bak\" 2>/dev/null || true\n")
                append("cat > \"\$IN\" <<'YEBT_XML_EOF'\n")
                append(text)
                append("\nYEBT_XML_EOF\n")
                if (asAbx) {
                    append("xml2abx \"\$IN\" \"\$OUT\" >/dev/null\n")
                } else {
                    append("cp \"\$IN\" \"\$OUT\"\n")
                }
                append("cat \"\$OUT\" > \"\$ORIG\"\n")
                append("set -- \$STAT\n")
                append("chown \"\$1:\$2\" \"\$ORIG\" 2>/dev/null || true\n")
                append("chmod \"\$3\" \"\$ORIG\" 2>/dev/null || true\n")
                append("if [ -n \"\$CTX\" ]; then chcon \"\$CTX\" \"\$ORIG\" 2>/dev/null || true; fi\n")
                append("rm -f \"\$IN\" \"\$IN.bak\" \"\$OUT\"\n")
                append("echo OK\n")
            }
            // 注意：heredoc 内文本不含分隔符；转义由调用方保证 XML 不含该标记
            val r = RootShell.runScript(script)
            if (r.ok && "OK" in r.stdout) Result.success(Unit)
            else Result.failure(IllegalStateException(r.stderr.ifBlank { r.stdout }))
        } finally {
            RootShell.run("rm -f ${RootShell.shQuote(inTmp)} ${RootShell.shQuote(outTmp)} ${RootShell.shQuote(inTmp)}.bak")
        }
    }

    /** 修改指定元素的某一属性，返回新文本与是否命中。 */
    fun patchElementAttribute(
        xml: String,
        tag: String,
        matchAttr: String,
        matchValue: String,
        attr: String,
        newValue: String,
    ): Pair<String, Boolean> {
        val tagRegex = Regex("<$tag\\b[^>]*>", RegexOption.DOT_MATCHES_ALL)
        var hit = false
        val updated = tagRegex.replace(xml) { m ->
            val element = m.value
            val attrRegex = Regex("""\b$matchAttr="([^"]*)"""")
            val match = attrRegex.find(element)
            if (match == null || match.groupValues[1] != matchValue) return@replace element
            hit = true
            val attrPat = Regex("""(\b$attr=")[^"]*(")""")
            if (attrPat.containsMatchIn(element)) {
                attrPat.replace(element, "\$1$newValue\$2")
            } else {
                element.replaceFirst(">", " $attr=\"$newValue\">")
            }
        }
        return updated to hit
    }

    /** 从指定元素读取属性。 */
    fun getElementAttribute(xml: String, tag: String, matchAttr: String, matchValue: String, attr: String): String? {
        val tagRegex = Regex("<$tag\\b[^>]*>", RegexOption.DOT_MATCHES_ALL)
        for (m in tagRegex.findAll(xml)) {
            val el = m.value
            val match = Regex("""\b$matchAttr="([^"]*)"""").find(el) ?: continue
            if (match.groupValues[1] != matchValue) continue
            return Regex("""\b$attr="([^"]*)"""").find(el)?.groupValues?.get(1)
        }
        return null
    }

    /** 提取 XML 中所有指定标签的键值（用于列出应用 AID / SSAID）。 */
    fun extractAttributes(xml: String, tag: String, matchAttr: String, matchValue: String): Map<String, String> {
        val tagRegex = Regex("<$tag\\b[^>]*>", RegexOption.DOT_MATCHES_ALL)
        for (m in tagRegex.findAll(xml)) {
            val el = m.value
            val match = Regex("""\b$matchAttr="([^"]*)"""").find(el) ?: continue
            if (match.groupValues[1] != matchValue) continue
            return Regex("""([A-Za-z0-9_.:-]+)="([^"]*)"""").findAll(el)
                .associate { it.groupValues[1] to it.groupValues[2] }
        }
        return emptyMap()
    }
}

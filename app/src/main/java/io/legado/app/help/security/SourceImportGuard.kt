package io.legado.app.help.security

import io.legado.app.exception.NoStackTraceException
import io.legado.app.utils.compress.resolveArchiveEntryFile
import java.io.File

/**
 * 一条导入侧防线发现。
 *
 * @param ruleId 规则编号（IMP-*）
 * @param field 命中的字段或片段方位
 * @param excerpt 原文摘录
 * @param level 告警级别
 * @param message 人读说明
 */
data class ImportFinding(
    val ruleId: String,
    val field: String,
    val excerpt: String,
    val level: AuditLevel,
    val message: String,
)

/**
 * 书源 / 规则导入校验与归档解压防线。
 *
 * 边界：
 * - 只在「实体落库之前」做大小、结构、危险字段与重复 ID 校验；不改动解析规则引擎语义；
 * - 危险字段默认 **只告警不硬拦**（避免把依赖某些写法的既有书源打死）；唯一硬拦的是超限体积，
 *   因为它直接关系到解析内存与 UI 卡顿，且没有合法场景需要在单条导入里塞入超大文本；
 * - 所有 WARN / BLOCK 都经 [SecurityAudit] 留痕，可回源到 来源 / 字段 / 规则。
 */
object SourceImportGuard {

    /** 单条导入文本上限：2 MiB。超过直接拒绝，避免 GSON 解析与正则回溯把界面拖住。 */
    const val MAX_IMPORT_TEXT_BYTES = 2L * 1024 * 1024

    /** 单个疑似正则片段长度上限，超过且含量词时提示回溯风险。 */
    private const val MAX_REGEX_SEGMENT_LEN = 2000

    // region 规则编号

    const val RULE_SIZE = "IMP-SIZE-01"
    const val RULE_LOCAL_REF = "IMP-FILE-01"
    const val RULE_PRIVATE_NET = "IMP-NET-01"
    const val RULE_OBFUSCATION = "IMP-OBF-01"
    const val RULE_DANGEROUS_API = "IMP-API-01"
    const val RULE_REGEX_BLOWUP = "IMP-REGEX-01"
    const val RULE_DUP_ID = "IMP-DUP-01"

    // endregion

    // region 危险特征正则（命中即告警；不据此自动删除实体）

    private val localRefRegex = Regex("""(?:file|content)://""", RegexOption.IGNORE_CASE)

    private val loopbackRegex = Regex("""\b(?:127\.0\.0\.1|0\.0\.0\.0|localhost)\b""", RegexOption.IGNORE_CASE)

    private val privateNetRegex = Regex(
        """\b(?:10\.|192\.168\.|169\.254\.|172\.(?:1[6-9]|2[0-9]|3[01])\.)\d{1,3}(?:\.\d{1,3})?"""
    )

    private val obfuscationRegex = Regex(
        """(?:data:[^,;]+;base64,|\batob\s*\(|\beval\s*\(|new\s+Function\s*\()""",
        RegexOption.IGNORE_CASE
    )

    private val dangerousApiRegex = Regex(
        """(?:java\.lang\.Runtime|getRuntime|ProcessBuilder|java\.io\.File|java\.lang\.reflect|\bexec\s*\(|System\.exit)"""
    )

    private val quoteSegmentRegex = Regex("""["']([^"']*)["']""")

    private val quantifierRegex = Regex("""[*+]{2,}|\{\d+,\s*\d+\}|\(\?[:=!]""")

    // endregion

    /**
     * 导入文本总入口：体积超限硬拦；其余可疑特征逐条告警并留痕。
     *
     * @param text 待导入原文（JSON / JS / 规则文本）
     * @param label 场景标签，如 "bookSource" / "rssSource" / "replaceRule"
     * @return 本次发现的全部条目（WARN 为主；BLOCK 已在抛空前落痕）
     */
    fun auditText(text: String, label: String): List<ImportFinding> {
        val findings = mutableListOf<ImportFinding>()

        // 1. 体积上限：硬拦，阻断解析。
        val byteSize = text.toByteArray().size
        if (byteSize > MAX_IMPORT_TEXT_BYTES) {
            val finding = ImportFinding(
                ruleId = RULE_SIZE,
                field = "<whole-text>",
                excerpt = "size=${byteSize}B",
                level = AuditLevel.BLOCK,
                message = "导入文本 ${byteSize}B 超过上限 ${MAX_IMPORT_TEXT_BYTES}B，已拒绝解析",
            )
            findings.add(finding)
            SecurityAudit.record(
                level = AuditLevel.BLOCK,
                area = "import",
                source = label,
                field = finding.field,
                ruleId = finding.ruleId,
                excerpt = finding.excerpt,
                message = finding.message,
            )
            throw NoStackTraceException(finding.message)
        }

        // 2. 可疑特征扫描（WARN，暂行放行）。
        fun scan(regex: Regex, ruleId: String, field: String, message: String) {
            regex.find(text)?.let { hit ->
                val finding = ImportFinding(
                    ruleId = ruleId,
                    field = field,
                    excerpt = hit.value,
                    level = AuditLevel.WARN,
                    message = message,
                )
                findings.add(finding)
                SecurityAudit.record(
                    level = AuditLevel.WARN,
                    area = "import",
                    source = label,
                    field = field,
                    ruleId = ruleId,
                    excerpt = hit.value,
                    message = message,
                )
            }
        }

        scan(localRefRegex, RULE_LOCAL_REF, "url/script", "引用了本地 file:// 或 content:// 资源，离线包 / 自解压风险需复核")
        scan(loopbackRegex, RULE_PRIVATE_NET, "url/script", "指向环回地址，疑似内网调试残留或本地探针")
        scan(privateNetRegex, RULE_PRIVATE_NET, "url/script", "指向私网 / 链路本地地址，内网访问风险需复核")
        scan(obfuscationRegex, RULE_OBFUSCATION, "script", "含 base64 内嵌 / atob / eval / Function 动态构造，混淆脚本风险需复核")
        scan(dangerousApiRegex, RULE_DANGEROUS_API, "script", "触及文件 / 反射 / 进程类危险 API 名，需人工确认用途")

        // 3. 超长且带量词的疑似正则：回溯爆炸风险告警。
        quoteSegmentRegex.findAll(text).forEach { match ->
            val segment = match.groupValues[1]
            if (segment.length > MAX_REGEX_SEGMENT_LEN && quantifierRegex.containsMatchIn(segment)) {
                val finding = ImportFinding(
                    ruleId = RULE_REGEX_BLOWUP,
                    field = "regex/rule",
                    excerpt = segment,
                    level = AuditLevel.WARN,
                    message = "超长正则片段(${segment.length} 字符)含量词，存在灾难性回溯风险，建议精简",
                )
                findings.add(finding)
                SecurityAudit.record(
                    level = AuditLevel.WARN,
                    area = "import",
                    source = label,
                    field = finding.field,
                    ruleId = finding.ruleId,
                    excerpt = finding.excerpt,
                    message = finding.message,
                )
            }
        }

        return findings
    }

    /**
     * 批内重复 ID 冲突提示。既有落库口径是同 key 覆盖，这里只把冲突显式暴露出来供选择，不改写覆盖语义。
     *
     * @param items 已解析实体
     * @param keyExtractor 取实体稳定唯一键（bookSourceUrl / sourceUrl / uuid 等）
     */
    fun <T> auditDuplicates(items: List<T>, label: String, keyExtractor: (T) -> String): List<ImportFinding> {
        val findings = mutableListOf<ImportFinding>()
        // eachCount 只返回 Map<K, Int>，无 lambda 参数；条目遍历在 forEach 里按 (key, count) 解构。
        items.groupingBy { keyExtractor(it) }.eachCount().forEach { (key, count) ->
            if (key.isNotBlank() && count > 1) {
                val finding = ImportFinding(
                    ruleId = RULE_DUP_ID,
                    field = "id",
                    excerpt = key,
                    level = AuditLevel.WARN,
                    message = "批次内 ID 重复 $count 次：$key，落库将按同键覆盖，请确认保留项",
                )
                findings.add(finding)
                SecurityAudit.record(
                    level = AuditLevel.WARN,
                    area = "import",
                    source = label,
                    field = "id",
                    ruleId = RULE_DUP_ID,
                    excerpt = key,
                    message = finding.message,
                )
            }
        }
        return findings
    }

    /**
     * 归档（zip）解压炸弹与路径穿越防线。
     *
     * 现状：路径穿越已有 [resolveArchiveEntryFile] 用 canonical 后代判定兜底；
     * 本守卫补齐缺失的「解压体积 / 条目数」预算，两层叠加使用。
     */
    object ZipBombGuard {

        /** 归档内条目数上限。 */
        const val MAX_ENTRIES = 2000

        /** 单个条目解压后体积上限：50 MiB。 */
        const val MAX_ENTRY_UNCOMPRESSED = 50L * 1024 * 1024

        /** 整包解压后累计体积上限：200 MiB。 */
        const val MAX_TOTAL_UNCOMPRESSED = 200L * 1024 * 1024

        /**
         * 逐条校验条目预算。
         *
         * @param entryName 归档条目名
         * @param entrySize 该条目解压后字节数（未知时传 -1，按流式累计另算）
         * @param runningTotal 截至当前累计已解压字节数
         * @param entryCount 截至当前条目数
         * @throws SecurityException 超预算或路径越界时抛出
         */
        fun checkEntry(entryName: String, entrySize: Long, runningTotal: Long, entryCount: Int) {
            if (entryCount > MAX_ENTRIES) {
                throw SecurityException("归档条目数超过 $MAX_ENTRIES 上限，疑似解压炸弹")
            }
            if (entrySize >= MAX_ENTRY_UNCOMPRESSED) {
                throw SecurityException("归档条目 ${entryName} 解压后 ${entrySize}B 超过单条目上限 ${MAX_ENTRY_UNCOMPRESSED}B")
            }
            if (runningTotal + entrySize.coerceAtLeast(0) > MAX_TOTAL_UNCOMPRESSED) {
                throw SecurityException("归档累计解压体积超过 ${MAX_TOTAL_UNCOMPRESSED}B 上限，疑似解压炸弹")
            }
        }

        /**
         * 解析条目落地路径，拒绝绝对路径 / 盘符 / `..` 越界。复用既有 canonical 后代判定，不另造口径。
         */
        fun resolveDestination(destDir: File, entryName: String): File =
            resolveArchiveEntryFile(destDir, entryName)
    }
}

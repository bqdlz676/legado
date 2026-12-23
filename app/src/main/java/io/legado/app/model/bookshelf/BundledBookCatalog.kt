package io.legado.app.model.bookshelf

import io.legado.app.constant.AppLog
import io.legado.app.help.data.DataAssets

/**
 * 内置公版古籍目录的一条解析记录。
 *
 * 字段一一对应 `assets/books/_catalog.tsv` 的列，不另造 schema；目录里没有的信息
 * （如独立分类列）不在此处补造，映射口径见 [BundledBooksImporter]。
 *
 * @property file 目录文件名，即 `books/<file>` 末段；目录内唯一，作为装机唯一键的组成部分。
 * @property bytes 正文字节数（目录登记值，不是运行时文件大小）。
 * @property chars 正文字数（目录登记值）。
 * @property lines 正文行数（目录登记值）。
 * @property sha256 正文摘要（目录登记值，用于完整性核对，不在装机链里重算）。
 * @property title 书名（目录列）。
 * @property author 作者（目录列；待核条目作者可能是「待核」占位）。
 * @property edition 底本 / 版本（目录列）。
 * @property license 许可声明（目录列）。
 * @property source 来源（目录列）。
 * @property status 核校状态（目录列：已核 / 待核）。
 * @property language 语言（`_language.tsv` 关联：cn / en；缺关联时为空串）。
 */
data class BundledBookEntry(
    val file: String,
    val bytes: Long,
    val chars: Int,
    val lines: Int,
    val sha256: String,
    val title: String,
    val author: String,
    val edition: String,
    val license: String,
    val source: String,
    val status: String,
    val language: String,
)

/**
 * 准入判定原因码：拒收归类，供面板分组列示；同一口径不散落第二份枚举。
 *
 * 为什么按许可文本归类：目录只有 `license` / `status` / `sha256` / `bytes` 等既有字段，
 * 准入判定只引用这些字段，不臆造法务结论；每类拒收都带一句人读原因上屏。
 */
object AdmissionReason {
    /** 校验字段缺失：sha256 / 字节数未登记，完整性未闭环。 */
    const val CHECKSUM_INCOMPLETE = "checksum_incomplete"

    /** 文首现代版权主张：禁商用，法务闭环前不进包。 */
    const val LICENSE_MODERN = "license_modern_copyright"

    /** NC 声明：限个人使用、禁商用再分发，权利未闭环。 */
    const val LICENSE_NC = "license_nc_share"

    /** 整理 / 译本层权利待法务复核，法务闭环前不装机。 */
    const val LICENSE_REVIEW = "license_pending_review"

    /** 状态未达「已核」：核校未闭环。 */
    const val STATUS_UNVERIFIED = "status_unverified"

    /** 准入：公版许可 + 已核 + 校验字段齐。 */
    const val ELIGIBLE = "eligible"
}

/** 单条准入判定结果：[admitted] 为真时 [reason] 为准入说明；拒收带 [reasonCode] 归类。 */
data class AdmissionVerdict(
    val admitted: Boolean,
    val reasonCode: String,
    val reason: String,
)

/** 拒收条目：目录条目 + 归类码 + 人读原因，供面板展开清单逐条列示。 */
data class RejectedEntry(
    val entry: BundledBookEntry,
    val reasonCode: String,
    val reason: String,
)

/** 批次准入报告：准入条目与拒收条目分列，不在装机链里悄悄丢掉未准入条目。 */
data class AdmissionReport(
    val admitted: List<BundledBookEntry>,
    val rejected: List<RejectedEntry>,
)

/**
 * 内置古籍目录读取与准入判定（纯 JVM，不碰 DAO / UI）。
 *
 * 准入口径（与公版古籍约束一致）：许可列以「公版」开头 **且** 状态为「已核」，
 * 且校验字段（sha256 / 字节数）已登记。「权利待核」「早期公版 etext 待法务复核」
 * 一律不装机——宁可少收，不夹带权利未闭环内容。
 */
object BundledBookCatalog {

    /** 目录清单路径（相对 DataAssets 根）。 */
    private const val CATALOG_PATH = "books/_catalog.tsv"

    /** 语言关联表路径（相对 DataAssets 根）。 */
    private const val LANGUAGE_PATH = "books/_language.tsv"

    /** 准入：公版许可 + 已核 + 校验字段齐。其它许可 / 待核条目不上书架。 */
    fun isEligible(entry: BundledBookEntry): Boolean = judge(entry).admitted

    /**
     * 单条准入判定（只引用目录既有字段：许可 / 状态 / 校验登记值）。
     *
     * 判定顺序（先硬门槛后许可归类，命中即返回）：
     * 1. 校验字段缺失（sha256 空或字节数 0）→ [AdmissionReason.CHECKSUM_INCOMPLETE]；
     * 2. 许可含现代版权主张 → [AdmissionReason.LICENSE_MODERN]；
     * 3. 许可含 NC / World Library 再分发限制 → [AdmissionReason.LICENSE_NC]；
     * 4. 许可待法务复核 / 权利待核，或状态非「已核」→ [AdmissionReason.LICENSE_REVIEW] / [AdmissionReason.STATUS_UNVERIFIED]；
     * 5. 公版开头 + 已核 + 校验齐 → [AdmissionReason.ELIGIBLE]。
     */
    fun judge(entry: BundledBookEntry): AdmissionVerdict {
        if (entry.sha256.isBlank() || entry.bytes <= 0L) {
            return AdmissionVerdict(
                admitted = false,
                reasonCode = AdmissionReason.CHECKSUM_INCOMPLETE,
                reason = "校验字段缺失（sha256 / 字节数未登记），完整性未闭环",
            )
        }
        val license = entry.license
        if (license.contains("版权主张") || license.contains("现代版权")) {
            return AdmissionVerdict(
                admitted = false,
                reasonCode = AdmissionReason.LICENSE_MODERN,
                reason = "文首现代版权主张，禁商用，法务闭环前不进包",
            )
        }
        if (license.contains("NC") || license.contains("World Library") ||
            license.contains("禁商用再分发")
        ) {
            return AdmissionVerdict(
                admitted = false,
                reasonCode = AdmissionReason.LICENSE_NC,
                reason = "权利待核：NC 声明（限个人使用、禁商用再分发），权利未闭环",
            )
        }
        if (entry.status != "已核") {
            return AdmissionVerdict(
                admitted = false,
                reasonCode = AdmissionReason.LICENSE_REVIEW,
                reason = when {
                    license.contains("待法务复核") -> "译本 / 整理层权利待法务复核，法务闭环前不装机"
                    license.contains("待核") -> "权利待核，法务闭环前不装机"
                    else -> "状态待核，未完成核校"
                },
            )
        }
        return if (license.startsWith("公版")) {
            AdmissionVerdict(true, AdmissionReason.ELIGIBLE, "公版许可且已核校")
        } else {
            AdmissionVerdict(
                admitted = false,
                reasonCode = AdmissionReason.STATUS_UNVERIFIED,
                reason = "许可 / 状态未达准入口径（非公版且未标注已核）",
            )
        }
    }

    /** 批次归类：准入条目进装机链，拒收条目带原因留面板清单，不静默丢弃。 */
    fun classify(entries: List<BundledBookEntry>): AdmissionReport {
        val admitted = ArrayList<BundledBookEntry>()
        val rejected = ArrayList<RejectedEntry>()
        entries.forEach { entry ->
            val verdict = judge(entry)
            if (verdict.admitted) {
                admitted += entry
            } else {
                rejected += RejectedEntry(entry, verdict.reasonCode, verdict.reason)
            }
        }
        return AdmissionReport(admitted, rejected)
    }

    /**
     * 读目录 + 语言关联表并解析成记录列表。
     * 清单缺件 / 解析异常时返空列表并落 [AppLog]，不抛到启动链；调用方按空清单兜底。
     */
    fun load(): List<BundledBookEntry> {
        val catalogText = DataAssets.readText(CATALOG_PATH) ?: run {
            AppLog.put("内置古籍目录缺失：$CATALOG_PATH")
            return emptyList()
        }
        val languageMap = loadLanguage()
        val out = ArrayList<BundledBookEntry>()
        catalogText.split('\n').forEachIndexed { index, raw ->
            if (index == 0 || raw.isBlank()) return@forEachIndexed // 表头与空行不进列表
            val cols = raw.split('\t')
            if (cols.size < 11) {
                AppLog.put("内置古籍目录行字段不足（${cols.size} 列），跳过：${raw.take(60)}")
                return@forEachIndexed
            }
            out += BundledBookEntry(
                file = cols[0].trim(),
                bytes = cols[1].trim().toLongOrNull() ?: 0L,
                chars = cols[2].trim().toIntOrNull() ?: 0,
                lines = cols[3].trim().toIntOrNull() ?: 0,
                sha256 = cols[4].trim(),
                title = cols[5].trim(),
                author = cols[6].trim(),
                edition = cols[7].trim(),
                license = cols[8].trim(),
                source = cols[9].trim(),
                status = cols[10].trim(),
                language = languageMap[cols[0].trim()].orEmpty(),
            )
        }
        return out
    }

    /** 语言关联表：file → language（cn / en）；缺件返空映射。 */
    private fun loadLanguage(): Map<String, String> {
        val text = DataAssets.readText(LANGUAGE_PATH) ?: return emptyMap()
        val map = HashMap<String, String>()
        text.split('\n').forEachIndexed { index, raw ->
            if (index == 0 || raw.isBlank()) return@forEachIndexed
            val cols = raw.split('\t')
            if (cols.size >= 2) map[cols[0].trim()] = cols[1].trim()
        }
        return map
    }
}

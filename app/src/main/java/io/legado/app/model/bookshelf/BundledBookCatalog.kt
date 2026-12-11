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
 * 内置古籍目录读取与准入判定（纯 JVM，不碰 DAO / UI）。
 *
 * 准入口径（与公版古籍约束一致）：许可列以「公版」开头 **且** 状态为「已核」。
 * 「权利待核」「早期公版 etext 待法务复核」一律不装机——宁可少收，不夹带权利未闭环内容。
 */
object BundledBookCatalog {

    /** 目录清单路径（相对 DataAssets 根）。 */
    private const val CATALOG_PATH = "books/_catalog.tsv"

    /** 语言关联表路径（相对 DataAssets 根）。 */
    private const val LANGUAGE_PATH = "books/_language.tsv"

    /** 准入：公版许可 + 已核。其它许可 / 待核条目不上书架。 */
    fun isEligible(entry: BundledBookEntry): Boolean =
        entry.license.startsWith("公版") && entry.status == "已核"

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

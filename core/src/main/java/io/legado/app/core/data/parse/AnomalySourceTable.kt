package io.legado.app.core.data.parse

import io.legado.app.core.anomaly.AnomalySourceIndex.AnomalySourceRow
import io.legado.app.core.data.AssetReader
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain

/**
 * 异象史源表 TSV 解析件（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 〔职责边界〕本件只把 `anomaly/sources.tsv` 的 UTF-8 文本拆成
 * [AnomalySourceIndex.AnomalySourceRow] 清单 + 坏行留痕；类型是否登记、锚点四字段
 * 齐全度、双有源冲突归史源索引件裁决，本件不重算词表匹配、不排演出帧、不换算坐标。
 *
 * 〔列口径〕回源《异象史源表-schema 与装载契约》§3.2：必填
 * `anomalyId / bookName / sectionName / lineNo / quote / sourceResolved`；可选
 * `fallbackReason / bodies / tier / confidence / era / source`。可选列本件透传期
 * 不读（天体 / 档位 / 年代归 W251 / W253 网关搬运），表头缺列不炸，落空值口径。
 *
 * 〔坏行口径〕列数不符由 [TsvTableParser] 记入 [malformed]；业务不合格（缺 anomalyId、
 * 行号非正 / 非数值）记入 [skippedBusiness]，不抛运行时异常、不返 null 冒充空行。
 * 类型未登记不在本件剔除：索引层 [AnomalySourceIndex] 落 `unknown-type` 留痕。
 */
class AnomalySourceTable private constructor(
    /** 解析出的外部行清单（登记序即表内序，确定性）。 */
    val rows: List<AnomalySourceRow>,
    /** 列数不符等结构性坏行（解析器带出，供排障回源）。 */
    val malformed: List<TsvMalformed>,
    /** 业务不合格坏行计数（缺标识 / 行号非法）；与 [malformed] 分列留痕。 */
    val skippedBusiness: Int,
) {

    /** 坏行合计：结构坏行 + 业务坏行；供自检 / 校验件回查装载质量。 */
    val skippedCount: Int get() = malformed.size + skippedBusiness

    companion object {

        /** 契约登记资产名；与 `DataAssetRegistry` ANOMALY 域契约逐字对齐。 */
        const val ASSET_NAME: String = "anomaly/sources.tsv"

        /** 注册表工厂：契约未登记 / 供给未注入返回 null，装配层回落纯内置兜底段。 */
        fun fromRegistry(): AnomalySourceTable? {
            val reader = DataAssetRegistry.open(DataDomain.ANOMALY, ASSET_NAME) ?: return null
            return fromReader(reader)
        }

        /** 句柄装配口径：文本由供给方注入；测试 / 生产互换实现不改解析件。 */
        fun fromReader(reader: AssetReader?): AnomalySourceTable = fromText(reader?.text)

        /** 文本装配口径：null 文本按空表处理；解析失败行进坏行统计，不抛。 */
        fun fromText(text: String?): AnomalySourceTable {
            if (text == null) return AnomalySourceTable(emptyList(), emptyList(), 0)
            val table = TsvTableParser.parse(text)
            val rows = ArrayList<AnomalySourceRow>()
            var skipped = 0
            for (m in table.rows) {
                val anomalyId = m["anomalyId"]?.trim().orEmpty()
                if (anomalyId.isEmpty()) {
                    skipped++
                    continue
                }
                val lineNo = m["lineNo"]?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                rows += AnomalySourceRow(
                    anomalyId = anomalyId,
                    bookName = m["bookName"]?.trim().orEmpty(),
                    sectionName = m["sectionName"]?.trim().orEmpty(),
                    lineNo = lineNo,
                    quote = m["quote"]?.trim().orEmpty(),
                    sourceResolved = parseResolved(m["sourceResolved"]),
                    fallbackReason = m["fallbackReason"]?.trim()?.ifEmpty { null },
                )
            }
            return AnomalySourceTable(rows, table.malformed, skipped)
        }

        /** 有源标记解析：`true / 1 / yes / y`（忽略大小写）判有源；其余一律兜底态。 */
        private fun parseResolved(raw: String?): Boolean {
            val v = raw?.trim()?.lowercase().orEmpty()
            return v == "true" || v == "1" || v == "yes" || v == "y"
        }
    }
}

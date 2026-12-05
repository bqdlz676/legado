package io.legado.app.core.a2.csv2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：字段转义、换行承接、列数对齐均无兜底情形。
 * - [ASSUMED] 推定：不齐行补齐空字段；表头按启发式推定。
 * - [CLAMPED] 钳制：字段宽度 / 列数越界时夹回合法区间。
 * - [INVALID] 非法：引号未闭合、文档整体不可解析。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单个字段回执。
 *
 * @param text 解码后的字段文本（引号与转义已还原）
 * @param quoted 原始字段是否被成对引号包裹
 * @param mark 三态标记
 */
data class CsvField2(
    val text: String,
    val quoted: Boolean,
    val mark: Mark2,
)

/**
 * 单行记录回执。
 *
 * @param index 记录序号（从 0 起）
 * @param fields 字段列表；已按最大列数补齐
 * @param width 本行字段数
 * @param padded 本行是否因不齐而补过空字段
 * @param mark 三态标记
 */
data class CsvRecord2(
    val index: Int,
    val fields: List<CsvField2>,
    val width: Int,
    val padded: Boolean,
    val mark: Mark2,
)

/**
 * 分隔文档回执（只读）。
 *
 * @param records 记录列表
 * @param header 表头文本；未检出表头时为 null
 * @param headerDetected 是否检出表头
 * @param delimiter 实际使用的分隔符
 * @param multilineFields 字段内换行的字段个数
 * @param mark 三态标记
 */
data class CsvDoc2(
    val records: List<CsvRecord2>,
    val header: List<String>?,
    val headerDetected: Boolean,
    val delimiter: Char,
    val multilineFields: Int,
    val mark: Mark2,
)

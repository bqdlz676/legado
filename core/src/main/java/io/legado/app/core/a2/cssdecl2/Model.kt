package io.legado.app.core.a2.cssdecl2

/**
 * CSS 声明块三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：声明切分、冒号配对、括号保护均无兜底情形。
 * - [ASSUMED] 推定：取值为空按空值保留；注释未闭合按截尾推定。
 * - [CLAMPED] 钳制：重复属性末次生效，早先出现的声明被后值覆盖收口。
 * - [INVALID] 非法：缺冒号、属性名为空、整段为空等不可解析声明。
 */
enum class CssMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单条声明回执（只读）。
 *
 * @param index 段序号（从 0 起，按原始分号切段计数，非法段同样占号）
 * @param property 属性名（已去首尾空白；非法时为空串）
 * @param value 属性值（已去首尾空白；空值保留为空串并记推定）
 * @param raw 原始切段文本（去注释、去首尾空白后的原貌）
 * @param mark 三态标记
 * @param reason 非法 / 兜底原因留痕；正常态为 null
 */
data class CssDeclItem2(
    val index: Int,
    val property: String,
    val value: String,
    val raw: String,
    val mark: CssMark2,
    val reason: String?,
)

/**
 * 重复属性覆盖回执：早先声明被同属性末次声明覆盖。
 *
 * @param property 重复属性名
 * @param earlierIndex 早先声明段序号
 * @param laterIndex 末次（生效）声明段序号
 */
data class CssOverride2(
    val property: String,
    val earlierIndex: Int,
    val laterIndex: Int,
)

/**
 * 声明块回执（只读）。
 *
 * @param declarations 切段后的声明列表（非法段保留并附原因，不丢弃下标）
 * @param overrides 重复属性覆盖记录，按出现先后排列
 * @param duplicateCount 被覆盖的早先声明条数
 * @param commentCount 完整剥离的注释条数
 * @param protectedSemicolonCount 受括号 / 引号保护、未被切段的分号个数
 * @param mark 块级三态标记
 */
data class CssBlock2(
    val declarations: List<CssDeclItem2>,
    val overrides: List<CssOverride2>,
    val duplicateCount: Int,
    val commentCount: Int,
    val protectedSemicolonCount: Int,
    val mark: CssMark2,
) {

    /** 末次生效口径：属性名 → 末次非非法声明的值；非法声明不进生效表。 */
    fun effective(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (item in declarations) {
            if (item.mark == CssMark2.INVALID) continue
            out[item.property] = item.value
        }
        return out
    }
}

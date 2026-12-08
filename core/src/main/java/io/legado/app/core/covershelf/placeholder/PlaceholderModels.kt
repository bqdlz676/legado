package io.legado.app.core.covershelf.placeholder

/**
 * 占位配色 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：裁决成立 / 无可用书名互斥，禁 `null` 兜底；色值只出描述性分量，不碰绘制。
 */

/**
 * 单个色样（不可变）。
 * @param label 对外回源色名；验收按色名逐字对照，禁改字。
 * @param red 红分量，恒在 0..255。
 * @param green 绿分量，恒在 0..255。
 * @param blue 蓝分量，恒在 0..255。
 */
data class PlaceholderSwatch(
    val label: String,
    val red: Int,
    val green: Int,
    val blue: Int,
)

/**
 * 单书配色方案（不可变）。
 * @param foreground 前景色样（深墨 / 石青 / 落文金之一）。
 * @param background 底色样（绢帛底 / 纸白之一）。
 * @param contrastRatio 最终前景 / 底色亮度对比比；恒 ≥ [PlaceholderPaletteConstants.CONTRAST_FLOOR]。
 * @param hashKey 书名散列 32 位键值；回传留痕，便于接线层核对同书同色。
 * @param fellBack 原散列对不足底线、已回退安全对的标记；true 时前景 / 底色即安全对。
 */
data class PlaceholderPlan(
    val foreground: PlaceholderSwatch,
    val background: PlaceholderSwatch,
    val contrastRatio: Double,
    val hashKey: Long,
    val fellBack: Boolean,
)

/** 封闭结果：裁决成立 / 无可用书名 两态互斥，禁 `null`。 */
sealed class PlaceholderResult {

    /** 已裁决：前景、底色、对比比齐备。 */
    data class Decided(
        val plan: PlaceholderPlan,
    ) : PlaceholderResult()

    /** 无可用书名：书名 null / 归一后空白；上层须先补标题，不猜默认配色兜底。 */
    data class UnusableTitle(
        val reason: String,
    ) : PlaceholderResult()
}

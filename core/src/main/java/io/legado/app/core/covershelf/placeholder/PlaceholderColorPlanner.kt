package io.legado.app.core.covershelf.placeholder

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 占位配色门面 · 书名 → 前景 / 底色 / 对比比（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只裁决配色与对比底线；取字、字号、横竖排归 `core.cover` 既有裁决件，
 * 列排布归 gridfit 包，位图绘制不在本件。
 *
 * 口径顺序：书名空闸（null / 空白）→ 自写 FNV-1a 32 位稳定散列 → 前景 / 底色按散列位轮换 →
 * 亮度对比比核算 → 不足底线强制回退墨色压纸白安全对。同输入两次裁决一致；
 * 不用 `kotlin.random`、不用 `String.hashCode`、不读系统钟。
 */
object PlaceholderColorPlanner {

    /**
     * 裁决单本书占位配色。
     * @param book 输入快照。
     * @return 两态互斥结果：裁决成立 / 无可用书名。
     */
    fun plan(book: PlaceholderBook): PlaceholderResult {
        // 空闸：书名 null 直接判无可用书名；不猜默认色兜底。
        val rawTitle = book.title ?: return PlaceholderResult.UnusableTitle(
            "书名 null，无可用散列键；须上层回传非空标题",
        )
        // 空闸：去首尾空白后为空（纯空格 / 标点书名）同样不产配色。
        val normalized = rawTitle.trim()
        if (normalized.isEmpty()) {
            return PlaceholderResult.UnusableTitle(
                "书名归一后空白，无可用散列键；须上层回传含字符标题",
            )
        }

        val hashKey = stableHash(normalized)
        // 前景取散列低位列；底色取散列右移 8 位后的另一列位，避免前景 / 底色同号联动。
        // 下标先在 Long 域取模再转 Int：散列高位置位时 `.toInt()` 会变负，负余数取下标越界；
        // Long 域模结果恒在 [0, size)，不改变低位置位散列的正常取值。
        val foreground = PlaceholderPaletteConstants.FOREGROUND[
            ((hashKey and PlaceholderPaletteConstants.MASK32) %
                PlaceholderPaletteConstants.FOREGROUND.size).toInt()]
        val background = PlaceholderPaletteConstants.BACKGROUND[
            ((hashKey ushr 8) % PlaceholderPaletteConstants.BACKGROUND.size).toInt()]

        val ratio = contrastRatio(foreground, background)
        // 底线闸：散列对对比不足时强制安全对；打 fellBack 标记录留痕，不静默保留弱对比对。
        if (ratio >= PlaceholderPaletteConstants.CONTRAST_FLOOR) {
            return PlaceholderResult.Decided(
                PlaceholderPlan(
                    foreground = foreground,
                    background = background,
                    contrastRatio = ratio,
                    hashKey = hashKey,
                    fellBack = false,
                ),
            )
        }
        val safeRatio = contrastRatio(
            PlaceholderPaletteConstants.SAFE_FOREGROUND,
            PlaceholderPaletteConstants.SAFE_BACKGROUND,
        )
        return PlaceholderResult.Decided(
            PlaceholderPlan(
                foreground = PlaceholderPaletteConstants.SAFE_FOREGROUND,
                background = PlaceholderPaletteConstants.SAFE_BACKGROUND,
                contrastRatio = safeRatio,
                hashKey = hashKey,
                fellBack = true,
            ),
        )
    }

    /**
     * FNV-1a 32 位稳定散列：按 UTF-16 码元逐个异或再乘质数，低 32 位回绕。
     * 为什么自写：`String.hashCode` 按 UTF-16 求和、分布偏弱且跨实现口径可能漂移；
     * 本件只要求同书名同色的确定性，码元口径已足够，不引入随机源与平台依赖。
     */
    private fun stableHash(text: String): Long {
        var hash = PlaceholderPaletteConstants.FNV_OFFSET_BASIS
        for (unit in text) {
            hash = hash xor unit.code.toLong()
            hash = (hash * PlaceholderPaletteConstants.FNV_PRIME) and
                PlaceholderPaletteConstants.MASK32
        }
        return hash
    }

    /** 单通道 sRGB 线性化：≤0.03928 线性段 / 否则伽马段；亮度对比须在线性空间算。 */
    private fun linearize(channel: Int): Double {
        val s = channel / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** 相对亮度：按 BT.709 加权三通道线性分量。 */
    private fun luminance(swatch: PlaceholderSwatch): Double =
        0.2126 * linearize(swatch.red) +
            0.7152 * linearize(swatch.green) +
            0.0722 * linearize(swatch.blue)

    /** 亮度对比比 = (亮 L + 0.05) / (暗 L + 0.05)；比值恒 ≥1。 */
    private fun contrastRatio(foreground: PlaceholderSwatch, background: PlaceholderSwatch): Double {
        val light = max(luminance(foreground), luminance(background))
        val dark = min(luminance(foreground), luminance(background))
        return (light + 0.05) / (dark + 0.05)
    }
}

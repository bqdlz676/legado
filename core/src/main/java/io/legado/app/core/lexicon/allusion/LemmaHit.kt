package io.legado.app.core.lexicon.allusion

/**
 * 一条典面命中：区间由调用方（AC 匹配引擎 / 句读层）给定，本层不做扫描。
 *
 * 为什么命中区间外置：匹配引擎归 `core/text/match`、句读归 `core/text/sentence`
 * （均为他单交付，本单不许改）；本层只消费 `(surface, start, end)` 三元组做典故回查，
 * 纯 JVM 可测，不反依赖扫描层。
 *
 * @property surface 典面原文（调用方给定，原样保留，本层不做繁简 / 空白归一）。
 * @property start 半开区间起点（含），下标对齐调用方原文。
 * @property end 半开区间终点（不含）；与 [start] 同口径，端点相接不算重叠。
 */
data class LemmaHit(
    val surface: String,
    val start: Int,
    val end: Int,
) {
    /** 命中跨度（UTF-16 code unit 数）；区间倒置时为负，归并阶段按非法命中跳过。 */
    val length: Int get() = end - start
}

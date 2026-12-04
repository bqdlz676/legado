package io.legado.app.core.text.layout.orphan

import kotlin.math.max

/**
 * 规格裁决状态：页行数坏配置 / 下限被钳 / 两下限之和超页行 / 正常。
 *
 * 〔为什么分四态〕坏配置不能抛异常拖垮分页链路（古籍长章不允许一次坏配置整书打不开），
 * 落有效兜底档并把状态回贴给上层排障；三态与统计计数一一对应，不另立布尔位。
 */
enum class SpecStatus {

    /** 两下限与页行数均有效，未钳制、未超页。 */
    VALID,

    /** pageLines ≤0：页行数无效，回落默认档。 */
    INVALID,

    /** minHeadLines / minTailLines 任一 <1：钳到 1。 */
    CLAMPED,

    /** 两下限之和 > pageLines：整页都放不下下限，各降半取可行解。 */
    IMPOSSIBLE,
}

/**
 * 孤行寡行规格：段首至少留几行才许落页尾、段末至少留几行才许落下一页、整页行数。
 *
 * 〔钳制口径〕head / tail 小于 1 钳到 1；零与负值是坏配置，本层不抛异常，按最小有效档落版。
 * 〔超页口径〕head + tail > pageLines 时整页塞不下两组下限，唯一可行解是各取
 * floor(pageLines / 2)，至少 1；降半后两侧都不越界，不再二次判 impossible。
 * 〔无效口径〕pageLines ≤0 时页容量不可信，直接回落默认档，不再校验下限。
 *
 * @property minHeadLines 段首跟随行数下限；裁决后 ≥1。
 * @property minTailLines 段末跟随行数下限；裁决后 ≥1。
 * @property pageLines 整页可排行数；无效时回落到 [DEFAULT_PAGE_LINES]。
 * @property status 裁决状态；统计与回执按此计数。
 */
data class OrphanSpec(
    val minHeadLines: Int,
    val minTailLines: Int,
    val pageLines: Int,
    val status: SpecStatus,
) {

    companion object {

        /** 默认页行数：坏配置回落档，取古籍常见满版行数。 */
        const val DEFAULT_PAGE_LINES: Int = 20

        /** 默认段首下限：段首后至少跟两行才许落页尾。 */
        const val DEFAULT_MIN_HEAD: Int = 2

        /** 默认段末下限：段末行上面至少留两行才许落下一页。 */
        const val DEFAULT_MIN_TAIL: Int = 2

        /**
         * 由原始规格裁决构造；坏配置一律兜底，不抛异常。
         *
         * 判级顺序：先判页行数无效，再钳下限，最后判两下限之和超页。
         */
        fun of(minHeadLines: Int, minTailLines: Int, pageLines: Int): OrphanSpec {
            if (pageLines <= 0) {
                return OrphanSpec(DEFAULT_MIN_HEAD, DEFAULT_MIN_TAIL, DEFAULT_PAGE_LINES, SpecStatus.INVALID)
            }
            val head = minHeadLines.coerceAtLeast(1)
            val tail = minTailLines.coerceAtLeast(1)
            val clamped = head != minHeadLines || tail != minTailLines

            if (head + tail > pageLines) {
                // 整页放不下两组下限：各降半（向下取整，至少 1），这是页内唯一能同时
                // 保住两侧下限的拆分比例；再小就把下限砍到 0，等于不防孤行。
                val half = max(1, pageLines / 2)
                return OrphanSpec(minHeadLines = half, minTailLines = half, pageLines = pageLines, status = SpecStatus.IMPOSSIBLE)
            }

            return OrphanSpec(
                minHeadLines = head,
                minTailLines = tail,
                pageLines = pageLines,
                status = if (clamped) SpecStatus.CLAMPED else SpecStatus.VALID,
            )
        }
    }
}

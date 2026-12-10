package io.legado.app.ui.epub

/**
 * WB332 · EPUB 章节内跳转锚点定位与滚动偏移裁决封闭状态族（纯 Kotlin，零平台依赖，普通
 * JVM 单测可直接驱动）。
 *
 * 为什么存在：EPUB 章节内部按锚点 id 跳转时，接线层需要先回答两件事——目标锚点是否在
 * 本章锚点表内命中、命中后期望滚动偏移落在合法区间的哪一档；命中、回顶层、偏移夹取、脏
 * 数据拒绝全部收成封闭 sealed 分支，不依赖 Android 控件、不读时钟、不碰全局状态，边界
 * 禁 `null` 兜底、禁静默降级。
 *
 * 〔口径冻结〕
 * - 锚点位置与滚动偏移均为 0 起始的章节内偏移；章节长度按半开区间 `[0, chapterLength)`
 *   计，合法落点为 `0 .. chapterLength - 1`。
 * - 锚点表内同一 id 重复出现时，按表内出现顺序取首现，确定序，不并列交人工。
 * - 锚点未命中回退章节顶层（偏移 0）；锚点表整体为空、章长非法、锚点基准偏移越界属脏
 *   数据，走拒绝分支，不就近猜落点。
 * - 同一输入两次裁决逐字段一致；本件不 import `android.*` / `androidx.*`。
 */

/**
 * 锚点匹配口径：记录命中锚点是唯一出现还是重复 id 取首现，供接线层区分提示。
 */
enum class AnchorMatch {

    /** 锚点表内该 id 唯一命中。 */
    UNIQUE,

    /** 锚点表内该 id 重复出现，按表内出现顺序取首个。 */
    DUPLICATE_FIRST,
}

/**
 * 滚动偏移夹取口径：记录请求偏移是否被压进合法区间，压在哪一侧，留痕给上层核对。
 */
enum class OffsetClamp {

    /** 请求偏移在合法区间内，原样保留。 */
    NONE,

    /** 请求偏移为负，夹到章节起点 0。 */
    TO_ZERO,

    /** 请求偏移越过章长，夹到章节末尾（chapterLength - 1）。 */
    TO_TAIL,
}

/**
 * 输入拒绝原因码：脏数据整案拒绝，不解释为「已定位到某处」，待数据补齐后可重试。
 */
enum class AnchorRejectReason {

    /** 目标锚点 id 为空白串（含纯空白字符），无身份线索可匹配。 */
    BLANK_ANCHOR_ID,

    /** 锚点表为空，章节内无任何锚点可定位。 */
    EMPTY_ANCHOR_TABLE,

    /** 章长为 0，章节无内容、无合法偏移区间。 */
    EMPTY_CHAPTER,

    /** 章长为负值，章节长度记录不可用。 */
    INVALID_CHAPTER_LENGTH,

    /** 命中锚点记录的基准偏移落在章节区间之外，锚点表数据脏。 */
    DIRTY_ANCHOR_POSITION,
}

/**
 * 锚点表内单条记录（不可变纯数据；解析层摘平后传入，本件不改写任何字段）。
 *
 * @param id 锚点身份键，与章节内元素 id 对应
 * @param position 锚点在章节内的基准偏移（0 起始，应落在 `[0, chapterLength)`）
 */
data class AnchorEntry(
    val id: String,
    val position: Int,
)

/**
 * 锚点定位与偏移裁决封闭结果：已定位 / 回退顶层 / 拒绝 三态互斥；全部可空判断在类型层
 * 显式表达，禁 `null`。
 */
sealed interface EpubAnchorState {

    /**
     * 已定位：目标锚点在本章锚点表内命中，偏移经夹取裁决后给出最终滚动落点。
     *
     * @param anchorId 命中的锚点身份键（原样带出，未做归一改写）
     * @param anchorPosition 命中锚点在章节内的基准偏移（首现记录的位置）
     * @param match 匹配口径：唯一命中 / 重复 id 取首现
     * @param occurrenceCount 该 id 在锚点表内的出现条数；重复时 ≥ 2 留痕
     * @param finalOffset 裁决后的最终滚动偏移（0 起始，落在 `[0, chapterLength - 1]`）
     * @param clamp 偏移夹取口径
     * @param message 裁决原因短句，可直接展示核对
     */
    data class Located(
        val anchorId: String,
        val anchorPosition: Int,
        val match: AnchorMatch,
        val occurrenceCount: Int,
        val finalOffset: Int,
        val clamp: OffsetClamp,
        val message: String,
    ) : EpubAnchorState

    /**
     * 回退顶层：锚点 id 在表内未命中，不就近猜相邻锚点，回退章节顶层偏移 0。
     *
     * @param anchorId 未命中的目标锚点 id（原样带出备查）
     * @param finalOffset 固定为章节顶层偏移 0
     * @param message 回退原因短句
     */
    data class FallbackTop(
        val anchorId: String,
        val finalOffset: Int,
        val message: String,
    ) : EpubAnchorState

    /**
     * 输入拒绝：脏数据整案拒绝；不就近取相邻锚点 / 默认偏移兜底。
     *
     * @param reason 拒绝原因码
     * @param message 拒绝原因短句
     */
    data class Rejected(
        val reason: AnchorRejectReason,
        val message: String,
    ) : EpubAnchorState
}

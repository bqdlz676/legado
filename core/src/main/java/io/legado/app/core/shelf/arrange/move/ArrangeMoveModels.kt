package io.legado.app.core.shelf.arrange.move

/**
 * 批量移动分组 · 结果模型（不可变纯数据）。
 *
 * 为什么结果必须带 outcome 与计数：移动是跨组有损操作，须区分「真移走 / 本就在目标组 / 找不到书」，
 * 混为一个移动数会掩盖重复移动与请求错 id 的问题；本件只载结果形态，移动规则在 [ArrangeMoveMover]。
 */

/** 单书移动去向：真移走 / 本就在目标组（幂等命中）/ 请求 id 找不到。三类互斥。 */
enum class ArrangeMoveOutcome {
    /** 跨组移走：从原组摘除并追加到目标组末尾。 */
    MOVED,

    /** 幂等命中：该书本就在目标组，不再重复摘除追加，状态保持不变。 */
    ALREADY_IN_TARGET,

    /** 请求落空：bookIds 中的 id 在架上找不到，不产空壳条目。 */
    NOT_FOUND,
}

/**
 * 单书移动留痕（不可变）。
 * @param bookId 请求移动的条目 id；[ArrangeMoveOutcome.NOT_FOUND] 时为请求原文 id。
 * @param outcome 去向类别，见 [ArrangeMoveOutcome]。
 * @param fromGroup 原组规范化名；找不到书时为空串。
 * @param toGroup 目标组规范化名。
 */
data class ArrangeMoveTrace(
    val bookId: String,
    val outcome: ArrangeMoveOutcome,
    val fromGroup: String,
    val toGroup: String,
)

/**
 * 移动后一个分组（不可变）。
 * @param name 规范化组名；恒非空，空白名已回落 [ArrangeMoveConstants.FALLBACK_GROUP_NAME]。
 * @param books 组内书籍，保组内既有次序；被移空的源组不出现在最终序列。
 */
data class ArrangeMoveBucket(
    val name: String,
    val books: List<ArrangeMoveBook>,
)

/**
 * 移动总报告（不可变）。
 * @param buckets 移动后全部分组，按组名首次出现顺序收录。
 * @param movedCount 真移走条目数；与 outcome 为 MOVED 的留痕条数一致。
 * @param alreadyCount 本就在目标组的幂等命中数；重复移动不重复计数为 moved。
 * @param notFoundCount 请求落空条目数。
 * @param targetCreated 目标组是否本次新建；仅当真有书移入一个原本不存在的组时为 true。
 * @param traces 逐条移动留痕，按请求先后收录。
 * @param snapshotAt 本次移动快照时间戳（毫秒）；由调用方经 nowMs 注入，本层不读系统钟。
 */
data class ArrangeMoveReport(
    val buckets: List<ArrangeMoveBucket>,
    val movedCount: Int,
    val alreadyCount: Int,
    val notFoundCount: Int,
    val targetCreated: Boolean,
    val traces: List<ArrangeMoveTrace>,
    val snapshotAt: Long,
)

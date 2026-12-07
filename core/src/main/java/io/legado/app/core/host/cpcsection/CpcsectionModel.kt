package io.legado.app.core.host.cpcsection

/**
 * 长征 17 段分段模型（纯 JVM 纯数据，全程整数；不持有 UI / 平台类型，不引用其他 host 包）。
 *
 * 数据回源：long_march.json 的 segments[] 条目，序号口径取 `segIndex`，起讫地名取
 * `fromPlace` / `toPlace`，途经点取 `viaPoints`，纪年取 `year`；段内节点数由上游把
 * 两端点与 `viaPoints` 解析成整数后传入。本层不读 JSON、不引 java.time。
 */

/**
 * 分段定位输入。
 *
 * @property segIndex 段序号，0..16（对应数据层 `segIndex` 1..17 的零基平移）。
 * @property nodeCount 段内节点数（两端点 + 途经点，上游已解析的整数）；负值判非法，零落 Empty。
 * @property totalLength 全线总长（整数里程/像素口径）；负值判非法，零落 Empty。
 * @property viewLength 可视长；非正数判非法。
 * @property nowMs 调用方下发的时刻戳（毫秒），本包不取系统钟。
 */
data class SectionQuery(
    val segIndex: Int,
    val nodeCount: Int,
    val totalLength: Int,
    val viewLength: Int,
    val nowMs: Long,
)

/**
 * 一段路线的定位快照（不可变，外部只读）。
 *
 * @property segIndex 入参段序号（原值回显）。
 * @property startOffset 段起点在全线中的偏移量（整数除法）。
 * @property endOffset 段终点在全线中的偏移量。
 * @property sectionLength 本段长度 = endOffset - startOffset。
 * @property nodeCount 段内节点数（入参原值）。
 * @property crossScreen 是否跨屏：本段长度大于可视长。
 * @property splitPoints 跨屏时的分段点（相对本段起点的偏移）；不跨屏为空表。
 */
data class SectionResult(
    val segIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val sectionLength: Int,
    val nodeCount: Int,
    val crossScreen: Boolean,
    val splitPoints: List<Int>,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CpcsectionHost]。 */
sealed interface CpcsectionEvent {

    /** 按段序号与几何输入定位本段。 */
    data class Locate(val query: SectionQuery) : CpcsectionEvent

    /** 复位：清空定位结论，累计统计不清零。 */
    data object Reset : CpcsectionEvent
}

/** 处置标记：PLAIN 单屏；CROSS 跨屏；EMPTY 无节点或全线长为零；INVALID 入参非法。 */
enum class SectionMark {
    PLAIN,
    CROSS,
    EMPTY,
    INVALID,
}

/**
 * 宿主四态（sealed，禁 null 兜底）：
 * [Ready] 本段单屏可容；[Degraded] 本段跨屏需分段翻页；[Empty] 无节点或全线长为零；
 * [Failed] 序号越界 / 长度非法 / 可视长非法，携带可读原因码与时刻戳。
 */
sealed interface SectionStage {

    /** 单屏可容，携带不可变快照。 */
    data class Ready(val result: SectionResult) : SectionStage

    /** 跨屏降级，携带不可变快照。 */
    data class Degraded(val result: SectionResult) : SectionStage

    /** 空态，无负载。 */
    data object Empty : SectionStage

    /** 非法入参；reason 为原因码，nowMs 为下发时刻戳。 */
    data class Failed(val reason: String, val nowMs: Long) : SectionStage
}

package io.legado.app.core.host.tocdepth2

/**
 * 章节层级标记归一化（第二批 · tocdepth2）。纯 JVM 纯数据：只含整数、List 与字符串，
 * 不持有任何 UI / 平台类型；本包独立声明标记与状态枚举，不引用其他 host 包。
 *
 * 口径：原始层级允许 1..4；越界记异常级数并夹住；相邻行跳级（父级缺失）时向下补一级，
 * 修补后的层级不再高于上一行加一；缩进级 = 归一化层级 - 1。
 */

/** 标题层级行：rawLevel 为解析出的原始层级标记，可能越界。 */
data class Depth2Row(
    val id: String,
    val title: String,
    val rawLevel: Int,
)

/**
 * 归一化后的层级行。
 *
 * @property level 归一化层级，1..4。
 * @property indent 0 起缩进级，等于 level - 1。
 * @property repaired 本行是否因跳级被修补（父级缺失补一级）。
 * @property abnormal 原始层级是否越界（小于 1 或大于 4）。
 */
data class Depth2Normalized(
    val id: String,
    val title: String,
    val level: Int,
    val indent: Int,
    val repaired: Boolean,
    val abnormal: Boolean,
)

/** 归一化快照（不可变，外部只读）。 */
data class Depth2State(
    val rows: List<Depth2Row>,
    val normalized: List<Depth2Normalized>,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocDepth2Host]。 */
sealed interface Depth2Event {
    /** 层级数据就绪（全量替换）；nowMs 为入参时间戳，宿主不读系统时钟。 */
    data class DataReady(val rows: List<Depth2Row>, val nowMs: Long) : Depth2Event

    /** 层级数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, val nowMs: Long) : Depth2Event

    /** 复位：清空行与归一化结果，回 Empty。 */
    data object Reset : Depth2Event
}

/** 本包内收口标记。PLAIN 常规；INVALID 数据不可解释；DEGRADED 存在异常或修补。 */
enum class Depth2Mark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：Ready 常规；Degraded 存在异常级数或跳级修补；Empty 零行；Failed。 */
enum class Depth2Stage { Ready, Degraded, Empty, Failed }

package io.legado.app.core.host.dictblank2

/**
 * 词典空态文案层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的空态种类与文案结果，不引用其他 host 包）。
 *
 * 为什么独立：空态只做归类与文案键 / 建议收口，取词、卡片、合并都在别的包。
 */

/** 空态种类：None 尚未判定；NoWord 未取到词；NoSense 无释义；SenseBlank 释义全为空白。 */
enum class Blank2Kind {

    None,
    NoWord,
    NoSense,
    SenseBlank,
}

/**
 * 一次空态判定的只读结果：文案键、用户建议、空态种类与判定标记。
 *
 * @property copyKey 上屏文案键，观测层按键取本地文案。
 * @property suggestion 空态下给用户的下一步建议。
 * @property kind 归类出的空态种类。
 * @property mark 判定标记。
 */
data class Blank2Copy(
    val copyKey: String,
    val suggestion: String,
    val kind: Blank2Kind,
    val mark: Blank2Mark,
)

/** 判定标记：Ready 有内容；NoWord 未取到词；NoSense 无释义；SenseBlank 释义全空白；Invalid 入参非法。 */
enum class Blank2Mark {

    Ready,
    NoWord,
    NoSense,
    SenseBlank,
    Invalid,
}

/**
 * 空态判定状态机输入事件封闭集合。
 *
 * 视觉层把「待查词面 + 释义列表 + 调用时刻」翻译成事件；归类与文案规则全部收口在
 * [Dictblank2Host]，外部不得就地改文案键。
 */
sealed interface Blank2Event {

    /** 判定词面 [text] 与释义 [senses]；[nowMs] 为调用时刻入参，宿主不读系统时钟。 */
    data class Assess(
        val text: String,
        val senses: List<String>,
        val nowMs: Long,
    ) : Blank2Event

    /** 复位：回到无结果初始态；累计统计不清零。 */
    data object Reset : Blank2Event
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Blank2Stage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

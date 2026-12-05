package io.legado.app.core.host.dictetymon

/**
 * 词源链纯数据契约：查词面板下沿把「本义→引申」按代际串成可折叠链条；本包独立声明标记与状态，
 * 不引用 host 其他兄弟包，Host 之外不持有任何 UI / 平台类型。
 */

/**
 * 单个词源代际节点：[era] 为代际标签，[gloss] 为本义 / 释义；空白释义由 Host 过滤，不进快照。
 *
 * @property era 代际标签，白名单见 [DictetymonHost]；非法标签在 Host 侧回落「引申」。
 * @property gloss 释义原文；trim 后为空的节点按丢弃处理。
 */
data class EtymonStep(
    val era: String,
    val gloss: String,
)

/**
 * 词源链快照：[word] 为查词条目，[steps] 为归一后的代际链，[collapsed] 为折叠态。
 * 不可变，外部只读；链上节点顺序即代际先后，Host 不重排。
 */
data class EtymonState(
    val word: String,
    val steps: List<EtymonStep>,
    val collapsed: Boolean,
)

/** 事件封闭集合：查词侧发动作，代际归一与折叠收口在 [DictetymonHost]。 */
sealed interface EtymonEvent {
    /** 载入词条与原始代际链；代际标签归一、空白释义过滤的规则见 Host。 */
    data class Load(val word: String, val steps: List<EtymonStep>) : EtymonEvent

    /** 折叠 / 展开切换；无词条时被拒，不改动快照。 */
    data object ToggleCollapse : EtymonEvent

    /** 回到初始空链；累计统计不清零，避免复位后观测打点丢失。 */
    data object Reset : EtymonEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规接受；[REJECTED] 无词条时切换折叠被拒；[DROPPED] 空白释义节点被过滤；
 * [INVALID] 代际标签非法回落「引申」；[TOGGLED] 折叠态已成功翻转。
 */
enum class EtymonMark {
    PLAIN,
    REJECTED,
    DROPPED,
    INVALID,
    TOGGLED,
}

/** 宿主四态：Ready / Degraded（有 dropped/invalid）/ Empty（无词条）/ Failed（契约对称预留）。 */
enum class EtymonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

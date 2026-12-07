package io.legado.app.core.host.clipblank

/**
 * 摘录空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 */

/**
 * 空态判定后的只读文案结果：文案键、面向读者的说明、修复建议与命中原因。
 *
 * @property key 文案键，观测层按键取本地化文案，本包只给固定键名。
 * @property message 面向读者的一句说明。
 * @property suggestion 给出的下一步修复建议。
 * @property reason 命中原因：body / selection / limit / ok。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class BlankOut(
    val key: String,
    val message: String,
    val suggestion: String,
    val reason: String,
    val nowMs: Long,
)

/**
 * 空态判定状态机输入事件封闭集合。
 *
 * 视觉层只把正文、选区与字数上限翻译成这些事件；判定口径与文案键收口在
 * [ClipblankHost]，渲染层不得自行拼空态提示。
 */
sealed interface BlankEvent {

    /** 上报一次空态探测：正文、选区起止、正文长度、字数上限。 */
    data class Probe(
        val body: String,
        val selectionStart: Int,
        val selectionEnd: Int,
        val bodyLength: Int,
        val limit: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

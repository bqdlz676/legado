package io.legado.app.core.host.trimblank

/**
 * 裁边空态模型（纯 JVM 纯数据；本包独立声明输入、输出与状态，
 * 不引用其他 host 包，不持有任何 UI / 平台类型）。
 */

/**
 * 空态判定后的只读文案结果：文案键、面向读者的说明、修复建议与命中原因。
 *
 * @property key 文案键，观测层按键取本地化文案，本包只给固定键名。
 * @property message 面向读者的一句说明。
 * @property suggestion 给出的下一步修复建议。
 * @property reason 命中原因：ok / zeroPage / trimOversize / cornerOverflow / illegal。
 * @property nowMs 探测时刻入参；本包不读系统钟，只原样留痕。
 */
data class TrimBlankOut(
    val key: String,
    val message: String,
    val suggestion: String,
    val reason: String,
    val nowMs: Long,
)

/**
 * 裁边空态状态机输入事件封闭集合。
 *
 * 视觉层只把页宽、页高、裁边宽与圆角半径翻译成这些事件；判定口径与
 * 文案键收口在 [TrimblankHost]，渲染层不得自行拼空态提示。
 */
sealed interface TrimBlankEvent {

    /** 上报一次空态探测：页宽、页高、裁边宽、圆角半径、时刻。 */
    data class Probe(
        val pageWidth: Int,
        val pageHeight: Int,
        val trim: Int,
        val radius: Int,
        val nowMs: Long,
    ) : TrimBlankEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : TrimBlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TrimBlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

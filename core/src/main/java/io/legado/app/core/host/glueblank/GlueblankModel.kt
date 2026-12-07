package io.legado.app.core.host.glueblank

/**
 * 胶装空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的输入、输出与事件，不引用其他 host 包）。
 */

/**
 * 空态判定后的只读结果：文案键、面向工序的说明、修复建议与命中原因。
 *
 * @property spineHeight 书脊高（毫米，整数）。
 * @property glueThickness 上胶厚（毫米，整数）。
 * @property pageCount 页数（整数）。
 * @property key 文案键，观测层按键取本地化文案，本包只给固定键名。
 * @property message 面向装订工序的一句说明。
 * @property suggestion 给出的下一步修复建议。
 * @property reason 命中原因：ok / height / thickness / thicknesszero / pages。
 */
data class GlueblankOut(
    val spineHeight: Int,
    val glueThickness: Int,
    val pageCount: Int,
    val key: String,
    val message: String,
    val suggestion: String,
    val reason: String,
)

/**
 * 胶装空态状态机输入事件封闭集合。
 *
 * 装订层只把书脊高、上胶厚与页数翻译成这些事件；判定口径与文案键收口在
 * [GlueblankHost]，渲染层不得自行拼空态提示。
 */
sealed interface GlueBlankEvent {

    /** 上报一次空态探测：书脊高、上胶厚、页数。 */
    data class Probe(
        val spineHeight: Int,
        val glueThickness: Int,
        val pageCount: Int,
    ) : GlueBlankEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : GlueBlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GlueBlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

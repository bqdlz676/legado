package io.legado.app.core.port

/**
 * 笔迹宿主端口（FU-219）。
 *
 * 为什么需要它：画板 / 阅读页笔迹需要把「当前笔迹集合 + 所用工具 + 撤销深度」作为
 * 不可变状态快照交给功能侧；直写平台画板对象会让纯 JVM 单测起图形环境。本端口
 * 只暴露状态快照与工具 / 撤销操作，笔迹持久化另见 [InkStore]。
 *
 * 撤销栈上限（防内存峰）：撤销步数固定受 [Companion.MAX_UNDO_DEPTH] 约束，
 * 超出上限后最旧一步被丢弃，不允许无界堆积；上限常量在端口层冻结，实现与测试共用。
 *
 * 损坏口径：状态读取到不一致数据时，[snapshot] 返回收敛后的空态，[alertCode]
 * 留非空告警码，不向调用方抛异常。
 *
 * 单位与参数顺序：
 *  - [applyTool] 入参顺序固定为 `tool`；
 *  - [InkHostState.strokes] 复用 [InkStroke]，坐标见 [InkDot]；
 *  - [InkHostState.undoDepth] 为当前可撤销步数，非负且不超过 [Companion.MAX_UNDO_DEPTH]。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface InkHostPort {

    /** 当前笔迹宿主状态快照；不一致时返回收敛空态。 */
    fun snapshot(): InkHostState

    /** 选用工具；入参顺序固定为 `tool`。 */
    fun applyTool(tool: InkHostTool)

    /** 撤销一步；返回撤销后的新状态；无可撤销步时状态不变。 */
    fun undo(): InkHostState

    /** 最近一次状态读取留下的告警码；健康返回 `null`。 */
    fun alertCode(): String?

    /** 告警码与上限约定：端口与实现 / 测试共用同一套字面量。 */
    companion object {
        /** 撤销栈上限：固定 50 步，防长会话笔迹 / 撤销记录无界堆积撑内存峰。 */
        const val MAX_UNDO_DEPTH: Int = 50

        /** 撤销记录超出上限，最旧一步被丢弃。 */
        const val ALERT_UNDO_CAPPED: String = "INK_UNDO_CAPPED"

        /** 状态数据不一致，已收敛为空态。 */
        const val ALERT_STATE_CORRUPT: String = "INK_STATE_CORRUPT"
    }
}

/**
 * 笔迹工具描述；平台画笔类型由实现层解释，端口不绑定平台对象。
 *
 * @property id 工具唯一标识（如画笔 / 直线 / 箭头 / 橡皮）。
 * @property label 工具展示名，仅供记录与调试。
 */
data class InkHostTool(
    val id: String,
    val label: String,
)

/**
 * 笔迹宿主不可变状态。
 *
 * @property strokes 当前笔迹集合，复用 [InkStroke]。
 * @property tool 当前选用工具。
 * @property undoDepth 当前可撤销步数；非负，上限 [InkHostPort.MAX_UNDO_DEPTH]。
 */
data class InkHostState(
    val strokes: List<InkStroke>,
    val tool: InkHostTool,
    val undoDepth: Int,
)

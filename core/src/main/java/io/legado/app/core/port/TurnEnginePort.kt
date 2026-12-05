package io.legado.app.core.port

/**
 * FU-226 翻页 / 回合引擎推进端口（core 纯 JVM 接缝；纯函数契约）。
 *
 * 为什么需要它：引擎一帧推进此前散在弹簧积分、翻页手势分类、战役回合推进各自内部，
 * 编排一旦直调具体实现类，换引擎、打桩空转都做不到，也无法在纯 JVM 单测里断言
 * 「同一输入两次推进结果一致」的纯函数性。本端口把「给定当前状态 + 一步输入，
 * 推出下一状态结果」抽象出去；生产装配接既有推进件，测试装配接内存假件。
 *
 * 编排锚点（grep 命中的既有真实件；本端口只做推进接缝，禁重写被调实现，R3）：
 *  - `core/src/main/java/io/legado/app/core/text/layout/spring/SpringStep.kt:32`
 *    `fun step(state: SpringState, spec: SpringSpec, dtMs: Double): Result` —— 单帧积分纯推进缝。
 *  - `core/src/main/java/io/legado/app/core/text/layout/spring/Converge.kt:51`
 *    `val stepResult = SpringStep.step(current, spec, dtMs)` —— 既有推进调用点。
 *  - `core/src/main/java/io/legado/app/core/gesture/PageTurnGestureClassifier.kt:28`
 *    `object PageTurnGestureClassifier` —— 触摸序列 → 手势结论分类器。
 *  - `core/src/main/java/io/legado/app/core/render/PageTurnMotionContract.kt:80`
 *    `data class MotionFrame(phase, direction, progress, velocity)` —— 相位 / 进度口径对照。
 *  - `core/src/main/java/io/legado/app/core/campaign/TurnAdvanceContract.kt`
 *    `interface TurnAdvanceContract` —— 回合推进与终局判定内核。
 *
 * 边界：
 *  - 必须纯：相同 [TurnEngineState] + 相同 [TurnEngineInput] 必得 equals 的 [TurnResult]；
 *    实现不读系统时钟 / 随机数，不藏样本外可变状态，时间增量由参数传入。
 *  - 只出推进结果快照；动画时钟、手势采集、终局裁决归既有件，本层不补第二套判据。
 *  - 失败以 moved=false + reason 留痕表达，不抛异常穿透。
 *  - 零平台包 / ui 包依赖。
 */
interface TurnEnginePort {

    /**
     * 推进一步。
     *
     * @param state 当前引擎状态快照。
     * @param input 一步输入（指令 + 参数）。
     * @return 推进结果；同输入同输出（纯函数）。
     */
    fun step(state: TurnEngineState, input: TurnEngineInput): TurnResult
}

/** 推进指令（中性口径；左右 / 上下归接线层解释）。 */
enum class TurnCommand {
    /** 朝下一目标推进。 */
    NEXT,

    /** 退回上一目标。 */
    PREV,

    /** 原地不推进。 */
    STAY,
}

/**
 * 引擎状态快照（纯 DTO，不携平台句柄）。
 *
 * @param turn 回合 / 帧序号；单调不减，由推进层维护。
 * @param cursor 当前目标游标；下标口径非负。
 */
data class TurnEngineState(
    val turn: Int,
    val cursor: Int,
)

/**
 * 一步输入（纯 DTO）。
 *
 * @param command 推进指令；见 [TurnCommand]。
 * @param arg 附带参数（目标标识 / 步长串等）；null = 无附带参数。
 */
data class TurnEngineInput(
    val command: TurnCommand,
    val arg: String? = null,
)

/**
 * 推进结果（纯 DTO）。
 *
 * @param state 推进后的状态快照。
 * @param moved 是否发生有效推进；false = 原地 / 边界未动。
 * @param reason 未动 / 裁决理由；null = 无理由留痕。
 */
data class TurnResult(
    val state: TurnEngineState,
    val moved: Boolean,
    val reason: String?,
)

/**
 * 内存假件：按指令确定性推演 NEXT / PREV / STAY；无时钟、无随机，非生产实现。
 * 游标下界 0；PREV 到 0 不再回退。
 */
class FakeTurnEnginePort : TurnEnginePort {

    override fun step(state: TurnEngineState, input: TurnEngineInput): TurnResult {
        val nextCursor = when (input.command) {
            TurnCommand.NEXT -> state.cursor + 1
            TurnCommand.PREV -> (state.cursor - 1).coerceAtLeast(0)
            TurnCommand.STAY -> state.cursor
        }
        val moved = nextCursor != state.cursor
        val nextTurn = state.turn + if (moved) 1 else 0
        return TurnResult(
            state = TurnEngineState(turn = nextTurn, cursor = nextCursor),
            moved = moved,
            reason = if (moved) null else "原地未推进",
        )
    }
}

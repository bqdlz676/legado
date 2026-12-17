package io.legado.app.core.port

/**
 * 翻页宿主状态端口（FU-213，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕翻页动画参数（方向 / 进度 / 边界回弹口径）若散在视觉件里自判阈值，
 * 翻页与掀角两套判定会打架。既有翻页通道：
 * `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:270`
 * `override fun turnPage(direction: EdgeDirection)`，`:272` 动画中屏蔽新翻页；
 * 门禁裁决在 `app/src/main/java/io/legado/app/ui/book/read/ink/PageTurnGate.kt:75`
 * `evaluate(direction)`；运动相位 / 进度口径对照
 * `core/src/main/java/io/legado/app/core/render/PageTurnMotionContract.kt:80`
 * `MotionFrame(phase, direction, progress, velocity)`。本端口把「Host 给动画参数、
 * 视觉侧只消费快照」收口：方向与进度由 Host 灌入，视觉侧不自行比较阈值；页面越界必须
 * 回弹，进度回 0，不出白页。
 *
 * 〔职责边界〕
 * - 本件：[TurnHostState] 快照（方向 + 进度 + 回弹标志）+ 边界回弹裁决 + 内存假件；
 *   不画纸角、不起动画时钟、不调引擎 prev()/next()。
 * - 对照组：`core/render/PageTurnMotionContract.kt:23` 是相位 / 弹簧曲线求解契约；
 *   `app/.../PageTurnGate.kt:53` `class PageTurnGate` 是动画态 / 边界门禁状态机；
 *   本端口只承 Host 态快照，不吞并上述两件。
 *
 * 〔查重留痕〕全仓无既有 `*TurnHostPort`；`core/gesture/PageTurnGestureClassifier.kt:28`
 * 是触摸序列 → 手势结论分类器（不同层），不并入。按 R5 不挂 2 后缀。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface TurnHostPort {

    /** 当前翻页宿主快照；不可变，视觉侧只读它消费。 */
    fun snapshot(): TurnHostState

    /**
     * Host 灌入一次方向与进度采样；返回消费态快照。进度由 Host 侧给定，视觉侧不判阈值。
     *
     * @param direction 翻页方向；见 [TurnDirectionHost]。
     * @param progress 翻页进度，闭区间 [0, 1]；0 = 原页，1 = 下一页。
     */
    fun present(direction: TurnDirectionHost, progress: Float): TurnHostState

    /**
     * 越界裁决：目标方向侧不可翻时回弹，进度回 0、[TurnHostState.rebounded] 置真，
     * 不出白页；可翻时按给定进度落态。
     *
     * @param direction 翻页方向。
     * @param canGo 该方向侧是否还有可翻页（Host 从引擎 / 页面通道灌入）。
     */
    fun settleBoundary(direction: TurnDirectionHost, canGo: Boolean): TurnHostState
}

/** 翻页方向（Host 口径，中性化左右；镜像归接线层解释）。 */
enum class TurnDirectionHost {
    /** 下翻：朝下一页推进。 */
    Next,

    /** 上翻：回上一页。 */
    Prev,

    /** 中性：尚未起拖 / 方向未定。 */
    Neutral,
}

/**
 * 翻页宿主快照（纯数据，不携平台句柄）。
 *
 * @param direction 翻页方向；见 [TurnDirectionHost]。
 * @param progress 翻页进度，闭区间 [0, 1]；越界夹取到端点。
 * @param rebounded 是否越界回弹态；`true` = 本帧由边界回弹落回原页。
 */
data class TurnHostState(
    val direction: TurnDirectionHost,
    val progress: Float,
    val rebounded: Boolean,
)

/**
 * 内存假件：进度夹取 [0,1]，越界按注入的可翻标志回弹；纯函数式推演，非生产实现。
 *
 * @param initial 初始快照。
 */
class FakeTurnHostPort(initial: TurnHostState) : TurnHostPort {

    private var state: TurnHostState = initial

    override fun snapshot(): TurnHostState = state

    override fun present(direction: TurnDirectionHost, progress: Float): TurnHostState {
        val clamped = progress.coerceIn(PROGRESS_MIN, PROGRESS_MAX)
        state = TurnHostState(direction = direction, progress = clamped, rebounded = false)
        return state
    }

    override fun settleBoundary(direction: TurnDirectionHost, canGo: Boolean): TurnHostState {
        state = if (canGo) {
            TurnHostState(direction = direction, progress = PROGRESS_MAX, rebounded = false)
        } else {
            // 越界回弹：进度回 0，不出白页。
            TurnHostState(direction = direction, progress = PROGRESS_MIN, rebounded = true)
        }
        return state
    }

    private companion object {
        const val PROGRESS_MIN: Float = 0f
        const val PROGRESS_MAX: Float = 1f
    }
}

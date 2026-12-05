package io.legado.app.core.port

/**
 * 掀角宿主状态端口（FU-214，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕纸角掀起的角点与掀起幅度若由视觉件另立一套手势判定，会与 FU-213
 * 翻页手势流打架。既有掀角件：
 * `app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt:100`
 * `peelSpring = PeelSpring(...)` 弹簧装配；`:389`
 * `corner = w * InkTokens.PEEL_CORNER_FRACTION` 角点折起量；`:391`
 * `peel = corner * progress`；`:470` 帧回调 `peelSpring.update(dtSec)` 推进；
 * 积分器本体 `app/src/main/java/io/legado/app/ui/book/read/ink/PeelSpring.kt:31`
 * `class PeelSpring`。本端口把「角点 + 掀起幅度」收口到可换接缝，并要求与 [TurnHostPort]
 * 共用同一次手势流：以同一手势流标识 [FoldHostState.flowId] 互相关联，禁两套判定各自为政。
 *
 * 〔职责边界〕
 * - 本件：[FoldHostState] 快照（角点 + 掀起幅度 + 手势流标识）+ 幅度夹取 + 内存假件；
 *   不画折痕 / 阴影、不起帧循环、不读手势采样原始坐标。
 * - 对照组：`app/.../PeelSpring.kt:31` 是二阶弹簧物理积分器（速度 / 过冲求解）；
 *   `core/render/PageTurnMotionContract.kt` 是翻页运动相位契约；本端口只承掀角态快照，
 *   不吞并积分器与曲线求解。
 *
 * 〔查重留痕〕全仓无既有 `*FoldHostPort`；`core/compute/CatalogFoldState.kt` 是目录
 * 折叠态、`core/text/layout/fold/FoldLine.kt` 是排版折行，均不同域，不并入。按 R5 不挂 2 后缀。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface FoldHostPort {

    /** 当前掀角宿主快照；不可变，视觉侧只读它消费。 */
    fun snapshot(): FoldHostState

    /**
     * Host 灌入角点与掀起幅度，并绑定共享手势流标识；返回消费态快照。
     *
     * @param corner 掀起角点；见 [FoldCorner]。
     * @param lift 掀起幅度，闭区间 [0, 1]；0 = 未掀起，1 = 角完全掀起。
     * @param flowId 与 FU-213 翻页共用的手势流标识；同一触摸序列两端必须一致。
     */
    fun present(corner: FoldCorner, lift: Float, flowId: String): FoldHostState
}

/** 掀起角点封闭集合；既有实现自右下角掀起，其余角点为封闭预留。 */
enum class FoldCorner {
    /** 右下角（既有 PeelSpring 起手角）。 */
    BottomRight,

    /** 右上角。 */
    TopRight,

    /** 左下角。 */
    BottomLeft,

    /** 左上角。 */
    TopLeft,
}

/**
 * 掀角宿主快照（纯数据，不携平台句柄）。
 *
 * @param corner 掀起角点；见 [FoldCorner]。
 * @param lift 掀起幅度 [0, 1]；越界夹取到端点。
 * @param flowId 共享手势流标识；与翻页端口同一触摸序列取值一致。
 */
data class FoldHostState(
    val corner: FoldCorner,
    val lift: Float,
    val flowId: String,
)

/**
 * 内存假件：幅度夹取 [0,1]，手势流标识原样留痕；纯函数式推演，非生产实现。
 *
 * @param initial 初始快照。
 */
class FakeFoldHostPort(initial: FoldHostState) : FoldHostPort {

    private var state: FoldHostState = initial

    override fun snapshot(): FoldHostState = state

    override fun present(corner: FoldCorner, lift: Float, flowId: String): FoldHostState {
        val safeFlow = flowId.ifBlank { "<anonymous-flow>" }
        state = FoldHostState(
            corner = corner,
            lift = lift.coerceIn(LIFT_MIN, LIFT_MAX),
            flowId = safeFlow,
        )
        return state
    }

    private companion object {
        const val LIFT_MIN: Float = 0f
        const val LIFT_MAX: Float = 1f
    }
}

package io.legado.app.ui.book.read.ink

/**
 * 阅读页宿主纯裁决（阶段三 W78，纯 JVM 纯函数，不触 Compose / Android / ReadBook / 控制器）。
 *
 * 背景：[InkReaderBook] 此前是 0 覆盖 Composable（W76：1 声明 0 引用）——动作 / 候选 /
 * 兜底回调的缺省回落、安全区可空链式取值都内联在 Composable 里，离线 JVM 无法构造。
 * 本件把可剥的裁决收成纯函数：输入纯数据 → 枚举 / 纯数据结构，宿主只做装配接线。
 *
 * 抽出的裁决（逐条对应宿主源文件）：
 *  1. 回调覆盖裁决（宿主传入优先，缺省回落默认通路）；
 *  2. 动作码 → 目标页分类（未接通落 [ActionTarget.Unsupported] 兜底，置灰不抛）；
 *  3. 候选列表循环裁决（到头 / 到尾阻断，不回绕；空列表无有效项）；
 *  4. 安全区可空链裁决（null inset 各路落 0，顶 / 底分别取 max，px 经 density 转 dp）。
 *
 * 本件不持 View / Context / 控制器 / 配置句柄；同入参幂等，可离线单测。
 */
internal object InkReaderBookDecide {

    // ── 1. 回调覆盖裁决（宿主传入优先，缺省回落默认通路）──────────────────

    /** 动作回调路由：宿主接管 or 缺省走共享时空锚点的分发器单一出口。 */
    enum class ActionRoute { HostHandler, DefaultDispatcher }

    /** 候选回调路由：宿主接管 or 缺省走控制器整词解析重查回填。 */
    enum class CandidateRoute { HostHandler, ControllerSwitch }

    /** 兜底入口路由：宿主接管 or 缺省空操作。 */
    enum class FallbackRoute { HostHandler, Noop }

    /**
     * 动作回调路由裁决：宿主传入回调（[hasHostHandler] = true）→ [ActionRoute.HostHandler]；
     * 未传入 → [ActionRoute.DefaultDispatcher]，回落 [InkActionDispatcher] 分发出口。
     */
    fun routeAction(hasHostHandler: Boolean): ActionRoute =
        if (hasHostHandler) ActionRoute.HostHandler else ActionRoute.DefaultDispatcher

    /**
     * 候选回调路由裁决：宿主传入 → [CandidateRoute.HostHandler]；未传入 →
     * [CandidateRoute.ControllerSwitch]，回落控制器 `switchCandidate` 回填。
     */
    fun routeCandidate(hasHostHandler: Boolean): CandidateRoute =
        if (hasHostHandler) CandidateRoute.HostHandler else CandidateRoute.ControllerSwitch

    /**
     * 兜底入口路由裁决：宿主传入 → [FallbackRoute.HostHandler]；未传入 →
     * [FallbackRoute.Noop]，回落空操作回调。
     */
    fun routeFallback(hasHostHandler: Boolean): FallbackRoute =
        if (hasHostHandler) FallbackRoute.HostHandler else FallbackRoute.Noop

    // ── 2. 动作码 → 目标页分类（未接通落 Unsupported 兜底）────────────────

    /** 动作目标页；[Unsupported] = 未接通 / 未知动作，chip 置灰，不跳转不抛。 */
    enum class ActionTarget { Map, Person, Era, Relation, Unsupported }

    /** 动作码：地图页。 */
    const val ACTION_CODE_MAP: Int = 1

    /** 动作码：人物页。 */
    const val ACTION_CODE_PERSON: Int = 2

    /** 动作码：纪年页。 */
    const val ACTION_CODE_ERA: Int = 3

    /** 动作码：关系页。 */
    const val ACTION_CODE_RELATION: Int = 4

    /** 非法 / 越界候选下标（空列表 / 越界裁决结果）。 */
    internal const val INVALID_INDEX: Int = -1

    /**
     * 动作码分类裁决：已知码逐条落到对应目标页；其余一切（0、负数、≥5、Int 边界值）
     * 一律落 [ActionTarget.Unsupported] 兜底，不抛异常。
     */
    fun classifyActionCode(code: Int): ActionTarget = when (code) {
        ACTION_CODE_MAP -> ActionTarget.Map
        ACTION_CODE_PERSON -> ActionTarget.Person
        ACTION_CODE_ERA -> ActionTarget.Era
        ACTION_CODE_RELATION -> ActionTarget.Relation
        else -> ActionTarget.Unsupported
    }

    // ── 3. 候选列表循环裁决（到头 / 到尾阻断，不回绕）─────────────────────

    /** 候选切换方向：上一个 / 下一个。 */
    enum class CandidateDirection { Prev, Next }

    /** 候选循环裁决结果：[index] 为切换后下标；[atBoundary] 表示本次是否被边界阻断。 */
    data class CycleResult(val index: Int, val atBoundary: Boolean)

    /**
     * 候选下标循环裁决：
     *  - 空列表（[size] ≤ 0）→ 非法下标 [INVALID_INDEX]，[CycleResult.atBoundary] = true；
     *  - [CandidateDirection.Prev]：首项（下标 0）再往前 → 阻断在首项，不回绕到尾；
     *  - [CandidateDirection.Next]：末项（下标 size-1）再往后 → 阻断在末项，不回绕到头；
     *  - 单元素列表：上 / 下都留在唯一下标 0，[atBoundary] = true；
     *  - 入参下标越界先夹到 [0, size-1] 再裁决。
     */
    fun cycleCandidate(
        currentIndex: Int,
        size: Int,
        direction: CandidateDirection,
    ): CycleResult {
        if (size <= 0) return CycleResult(INVALID_INDEX, atBoundary = true)
        val clamped = currentIndex.coerceIn(0, size - 1)
        val next = when (direction) {
            CandidateDirection.Prev -> (clamped - 1).coerceAtLeast(0)
            CandidateDirection.Next -> (clamped + 1).coerceAtMost(size - 1)
        }
        return CycleResult(next, atBoundary = next == clamped)
    }

    // ── 4. 安全区可空链裁决（null 各路落 0，顶 / 底分别取 max）────────────

    /** 单路窗口 inset 的可空快照；null 字段表示该轴向 inset 取不到。 */
    data class NullableInsets(val top: Int?, val bottom: Int?)

    /** 顶 / 底安全区 dp 裁决结果（均为非负 dp）。 */
    data class SafeInsetsDp(val topDp: Float, val bottomDp: Float)

    /**
     * 安全区可空链裁决（口径对齐宿主原内联链）：
     *  - [systemBars] / [cutout] 为 null → 对应轴向两路 px 都落 0；
     *  - 单路字段（top / bottom）为 null → 该轴向落 0；
     *  - 顶 = max(状态栏 px, cutout.top px)；底 = max(导航条 px, cutout.bottom px)，
     *    负值先夹 0，再除以 density 转 dp；density ≤ 0 两路兜底落 0f；
     *  - 具体 max / px→dp 口径委托 [InkChromeMetrics.safeInsetsDp]（既有纯函数，口径不变）。
     */
    fun resolveSafeInsets(
        systemBars: NullableInsets?,
        cutout: NullableInsets?,
        density: Float,
    ): SafeInsetsDp {
        val topSystemPx = systemBars?.top ?: 0
        val topCutoutPx = cutout?.top ?: 0
        val bottomSystemPx = systemBars?.bottom ?: 0
        val bottomCutoutPx = cutout?.bottom ?: 0
        val safeDp = InkChromeMetrics.safeInsetsDp(
            topSystemPx = topSystemPx,
            topCutoutPx = topCutoutPx,
            bottomSystemPx = bottomSystemPx,
            bottomCutoutPx = bottomCutoutPx,
            density = density,
        )
        return SafeInsetsDp(safeDp.first, safeDp.second)
    }
}

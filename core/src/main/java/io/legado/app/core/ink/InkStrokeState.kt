package io.legado.app.core.ink

/**
 * 落墨笔迹「轨迹采样」状态机冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕把画板上报的原始触点流（坐标 + 时间戳 + 压感）按最小间距 / 最小时间间隔两道抽稀，
 * 推导出一笔落墨从「起笔 → 采样中 → 抬笔完成」的封闭状态；速度反比笔宽只算数值标量，
 * 不碰 `Canvas`、不建 `Path`、不读时钟、不接平台随机源，着色与路径绘制接线另单。
 *
 * 〔分工划界〕几何 RDP 抽稀与贝塞尔骨架归 [StrokeSmoother]（只取坐标压感、不读时间戳）；
 * 单笔画形态剖面（起收笔锋、转折顿笔、抖动）归 render 侧 `InkStrokeSnapshot`；本件只承担
 * 逐触点的准入判定、双阈值抽稀、速度派生笔宽与状态收敛，两套时间 / 几何口径互不污染。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；时间倒退、非有限值、压感越界、超点数、抬笔后追加
 * 各落显式分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在 [StrokeConfig]，
 * 改口径只动这一处。core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 采样阈值与笔宽系数集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到既有件 / 规格的逐条标路径行号；规格未给的写兜底取值理由，B 段接线补口径时只改本类。
 */
data class StrokeConfig(
    /** 相邻保留点的最小间距（坐标单位）；小于此距离的新点被间距抽稀。 */
    val minSpacing: Float = DEFAULT_MIN_SPACING,
    /** 相邻保留点的最小时间间隔（毫秒）；小于此间隔的新点被时间抽稀。 */
    val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    /** 单笔保留点列上限；达到上限后再来合格点落超点数拒绝态，已采点原样保留。 */
    val maxPoints: Int = DEFAULT_MAX_POINTS,
    /** 停顿超时间隙（毫秒）：相邻触点间隔超过此值判该笔已停顿结束，落超时结束态。 */
    val timeoutGapMs: Long = DEFAULT_TIMEOUT_GAP_MS,
    /** 基准笔宽（直径语义，坐标单位）；速度为零 / 最慢时取此宽度。 */
    val baseWidth: Double = DEFAULT_BASE_WIDTH,
    /** 速度收窄敏感度：满速时笔宽相对基准收窄的比例，∈ [0,1]。 */
    val speedScale: Double = DEFAULT_SPEED_SCALE,
    /** 笔宽残余比例：再快也不细于此比例 × 基准宽，保证宽度恒正。 */
    val tipWidthRatio: Double = DEFAULT_TIP_RATIO,
    /** 速度归一化参考档（坐标单位 / 毫秒）；快于此档按满速收窄。 */
    val referenceSpeed: Double = DEFAULT_REFERENCE_SPEED,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: StrokeConfig = StrokeConfig()

        /**
         * 最小间距兜底 2.0 坐标单位：切片-12 未给坐标抽稀间距，取与 [StrokeSmoother.DEFAULT_TOLERANCE]
         * （`StrokeSmoother.kt:30`，1.5f）同档略宽的值，压住平直段重复落点又不丢小折点。
         */
        const val DEFAULT_MIN_SPACING: Float = 2.0f

        /**
         * 最小时间间隔 16ms：锚 `docs/落文-规格切片/切片-08-性能红线.md:9`「翻页全程 16ms/帧」，
         * 采样间隔对齐一帧，帧内重复上报的触点按时间抽稀。
         */
        const val DEFAULT_MIN_INTERVAL_MS: Long = 16L

        /**
         * 单笔保留点上限 256：对齐 render 侧 `InkStrokeProfile.kt:421` `DEFAULT_MAX_SAMPLES = 256`，
         * 避免上游先溢出、下游剖面再二次均匀抽稀，两道上限取齐。
         */
        const val DEFAULT_MAX_POINTS: Int = 256

        /**
         * 停顿超时间隙兜底 2000ms：规格未给落墨停顿超时口径；取 2000ms，超过即认为该笔悬停结束。
         * 〔P3 声明〕本件不算动画时长，仅采样停顿判定阈值；若后续 motion 单补停顿口径，只改本常量。
         */
        const val DEFAULT_TIMEOUT_GAP_MS: Long = 2_000L

        /** 基准笔宽 8.0：对齐 render 侧 `InkStrokeProfile.kt:420` `DEFAULT_BASE_WIDTH = 8.0`。 */
        const val DEFAULT_BASE_WIDTH: Double = 8.0

        /** 速度收窄系数 0.3：对齐 `InkStrokeProfile.kt:429` `DEFAULT_SPEED_SCALE = 0.3`（规格 §7.4 speed × 0.3）。 */
        const val DEFAULT_SPEED_SCALE: Double = 0.3

        /** 笔宽残余比例 0.04：对齐 `InkStrokeProfile.kt:428` `DEFAULT_TIP_RATIO = 0.04`。 */
        const val DEFAULT_TIP_RATIO: Double = 0.04

        /**
         * 速度参考档兜底 2.0 坐标单位 / 毫秒：规格未给速度归一化基准；取一笔快速横移的典型档速，
         * 慢于该档按近基准宽出笔，快于该档按满速收窄。
         */
        const val DEFAULT_REFERENCE_SPEED: Double = 2.0
    }
}

/**
 * 一个已保留的采样点：坐标、时间戳、压感与派生笔宽均为不可变标量。
 *
 * 〔为什么存在〕把「位置 + 时刻 + 压感 + 数值笔宽」绑成不可变值，状态机只在本类型上传递，
 * 不泄露可变列表；笔宽只算数值，绘制由渲染层接线。
 */
data class InkStrokeSample(
    /** 横坐标（坐标单位）；必为有限值，非有限点不进入本类型。 */
    val x: Float,
    /** 纵坐标（坐标单位）；必为有限值。 */
    val y: Float,
    /** 触点时间戳（毫秒，单调不减）；由调用方给时钟口径，本件不读系统时钟。 */
    val timestampMs: Long,
    /** 压感 ∈ [0,1]；越界点不进入本类型。 */
    val pressure: Float,
    /** 派生笔宽（直径语义，坐标单位）；按与上一保留点的速度反比算出，恒正有限。 */
    val width: Double,
)

/** 失败态原因码；每一条对应一条独立准入 / 迁移分支，不共用一条笼统失败。 */
enum class StrokeFailureReason {

    /** 尚未起笔（Begin）就收到移动 / 抬笔事件。 */
    NOT_STARTED,

    /** 坐标 / 压感为 NaN 或 ±Infinity 等非有限值；时间戳非法。 */
    NON_FINITE_INPUT,

    /** 时间戳早于上一保留点，轨迹时间倒退；本件要求单调不减。 */
    TIME_REGRESSED,

    /** 压感落在 [0,1] 区间之外。 */
    PRESSURE_OUT_OF_RANGE,

    /** 抬笔完成后又收到移动事件；一笔落墨收口后禁止追加。 */
    AFTER_LIFT,

    /** 传入配置非法：间距 / 间隔 / 上限 / 笔宽 / 系数越界或非有限。 */
    CONFIG_INVALID,
}

/**
 * 状态机事件；封闭分支，上层按事件驱动 [InkStrokeSampler] 推进状态。
 */
sealed class StrokeEvent {

    /** 起笔事件：一笔落墨开始，进入采样中态。 */
    object Begin : StrokeEvent()

    /**
     * 触点移动事件：上报一个原始触点，由采样器做准入判定与双阈值抽稀。
     *
     * @param x 横坐标；非有限值落失败态。
     * @param y 纵坐标；非有限值落失败态。
     * @param timestampMs 触点时间戳（毫秒）；须不早于上一保留点。
     * @param pressure 压感；须 ∈ [0,1]。
     */
    data class Move(
        val x: Float,
        val y: Float,
        val timestampMs: Long,
        val pressure: Float,
    ) : StrokeEvent()

    /** 抬笔事件：收口当前笔；重复抬笔幂等，不二次包装。 */
    object Lift : StrokeEvent()

    /**
     * 超时事件：上层判定该笔悬停超时后注入；采样中态据此落超时结束态，已采点原样保留。
     *
     * @param timestampMs 判定时刻（毫秒）；仅用于回显，本件不读系统时钟。
     */
    data class Timeout(val timestampMs: Long) : StrokeEvent()
}

/**
 * 采样状态机结论（sealed 六分支；每个边界态都带非空原因码或已采点列，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽六分支，不允许把任一结论读成默认空列表或空占位。
 */
sealed class StrokeState {

    /** 未开始态：尚未收到起笔事件，不持有任何点列。 */
    object Idle : StrokeState()

    /**
     * 采样中态：已起笔、未抬笔，[points] 为截至当前的保留点列（只读）。
     *
     * @param points 已通过准入与双阈值抽稀的保留点列；顺序与触点顺序一致。
     */
    data class Sampling(val points: List<InkStrokeSample>) : StrokeState()

    /**
     * 抬笔完成态：一笔落墨收口，[points] 为最终保留点列；收口后再追加落失败态。
     *
     * @param points 最终保留点列；单点笔也允许收口，点列为单点。
     */
    data class Completed(val points: List<InkStrokeSample>) : StrokeState()

    /**
     * 超时结束态：相邻触点停顿超过配置间隙，该笔悬停结束；[points] 保留超时前已采点列。
     *
     * @param points 超时前已采点列。
     * @param lastTimestampMs 最后一个保留点的时间戳。
     * @param gapMs 触发超时的停顿间隙（毫秒）。
     */
    data class TimedOut(
        val points: List<InkStrokeSample>,
        val lastTimestampMs: Long,
        val gapMs: Long,
    ) : StrokeState()

    /**
     * 点过多拒绝态：保留点列已达上限，再来合格点不再追加；[retained] 保留已采点列。
     *
     * @param retained 上限内已采点列。
     * @param attemptedCount 到达上限后被拒绝计入的触点个数（含本次触发点）。
     */
    data class OverLimit(
        val retained: List<InkStrokeSample>,
        val attemptedCount: Int,
    ) : StrokeState()

    /**
     * 失败态：准入 / 迁移非法；[retained] 保留失败前已采点列，[detail] 非空带定位说明。
     *
     * @param reason 失败原因码。
     * @param detail 非空定位说明，带非法值或原状态，供上层留痕。
     * @param retained 失败前已采点列；无已采点时为空表。
     */
    data class Failed(
        val reason: StrokeFailureReason,
        val detail: String,
        val retained: List<InkStrokeSample>,
    ) : StrokeState()
}

package io.legado.app.core.ink

/**
 * 落墨笔迹「起笔方向校验与折返抑制」冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕对一笔触点流做相邻采样点的方向夹角与步长判定：夹角达到 / 超过折返阈值判折返并
 * 剔除，原地抖动点按半径合并，首点与末点永不剔除；只出坐标 / 里程 / 剔除计数标量，不碰
 * `Canvas`、不建 `Path`、不读时钟、不接平台随机源，着色与路径绘制接线另单。
 *
 * 〔分工划界〕几何 RDP 抽稀与贝塞尔骨架归 [StrokeSmoother]（只取坐标压感、不读时间戳）；
 * 双阈值采样抽稀与速度派生笔宽归 [InkStrokeSampler]；本件只承担方向一致性校验、折返点剔除
 * 与原地抖动合并，两套抽稀 / 平滑口径互不污染。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；点数不足、坐标非有限、时间戳倒序、配置非法
 * 各落显式分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在 [DirectionConfig]，
 * 改口径只动这一处。core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 方向校验阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到既有件 / 规格的逐条标路径行号；规格未给的写兜底取值理由，B 段接线补口径时
 * 只改本类。
 */
data class DirectionConfig(
    /** 折返夹角阈值（度，闭区间）：相邻两段向量夹角 ≥ 此值判折返并剔除中间移步点。 */
    val turnaroundAngleDeg: Float = DEFAULT_TURNAROUND_ANGLE_DEG,
    /** 最小步长（坐标单位）：相邻移步长度小于此值才进入抖动合并判定。 */
    val minStep: Float = DEFAULT_MIN_STEP,
    /** 抖动半径（坐标单位）：步长小于最小步长且落在上一保留点此半径内，按原地抖动合并。 */
    val jitterRadius: Float = DEFAULT_JITTER_RADIUS,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: DirectionConfig = DirectionConfig()

        /**
         * 兜底折返角 150°：`docs/落文-规格切片/切片-12-画板InkSlate.md` 与
         * `docs/落文-设计规格.md` §7.4 笔锋条目均未给方向夹角口径；取两方向反向程度
         * ≥150° 才判折返，平直小转折（<150°）保留，避免把正常顿笔弯转误剔。
         */
        const val DEFAULT_TURNAROUND_ANGLE_DEG: Float = 150f

        /**
         * 兜底最小步长 1.0 坐标单位：对齐 [StrokeSmoother.DEFAULT_TOLERANCE]
         * （`StrokeSmoother.kt:30`，1.5f）同档略小，压住平直段重复落点又不丢小折点。
         */
        const val DEFAULT_MIN_STEP: Float = 1.0f

        /**
         * 兜底抖动半径 1.5 坐标单位：规格未给原地抖动合并半径；取与抽稀容差同档值，
         * 半径内贴近上一保留点的短移步按抖动合并，半径外的短移步保留。
         */
        const val DEFAULT_JITTER_RADIUS: Float = 1.5f
    }
}

/**
 * 一个待校验的采样点：坐标必为有限值，压感与时间戳可缺省。
 *
 * 〔为什么存在〕把「位置 + 可选压感 + 可选时刻」绑成不可变值，状态机只在本类型上传递，
 * 不泄露可变列表；压感缺省时本件不做区间校验，时间戳缺省时跳过时间倒序判定。
 */
data class DirectionSample(
    /** 横坐标（坐标单位）；必为有限值，非有限点不进入通过态。 */
    val x: Float,
    /** 纵坐标（坐标单位）；必为有限值。 */
    val y: Float,
    /** 压感 ∈ [0,1]，可缺省；本件不钳位、不校验区间，压感口径归曲线映射件。 */
    val pressure: Float? = null,
    /** 触点时间戳（毫秒），可缺省；给出时须单调不减，倒序落拒绝态。 */
    val timestampMs: Long? = null,
)

/** 剔除原因码；折返与抖动合并各占一条独立计数，剔除禁静默、必须带原因。 */
enum class RemovalReason {

    /** 相邻两段向量夹角达到 / 超过折返阈值，判该移步点为折返点剔除。 */
    TURNAROUND,

    /** 步长小于最小步长且落在抖动半径内，按原地抖动合并剔除。 */
    JITTER_MERGED,
}

/** 拒绝态原因码；每一条对应一条独立准入 / 校验分支，不共用一条笼统失败。 */
enum class DirectionRejectionReason {

    /** 点数 < 2，无法构成线段做方向夹角判定。 */
    TOO_FEW_POINTS,

    /** 坐标为 NaN 或 ±Infinity 等非有限值；夹角与步长无法在其上保持确定性。 */
    NON_FINITE_COORD,

    /** 时间戳早于上一非空时间戳，轨迹时间倒退；本件要求单调不减。 */
    TIME_REGRESSED,

    /** 传入配置非法：角度越界 [0,180]、步长 / 半径为负或非有限。 */
    CONFIG_INVALID,
}

/**
 * 方向校验状态机事件；封闭分支，上层按事件驱动 [StrokeDirectionFilter] 推进状态。
 */
sealed class DirectionEvent {

    /** 起笔事件：一笔落墨开始，进入校验中态。 */
    object Begin : DirectionEvent()

    /**
     * 触点移动事件：上报一个原始触点，由过滤器做方向夹角与步长判定。
     *
     * @param x 横坐标；非有限值落拒绝态。
     * @param y 纵坐标；非有限值落拒绝态。
     * @param pressure 可选压感；缺省不参与本件判定。
     * @param timestampMs 可选时间戳（毫秒）；给出时须不早于上一非空时间戳。
     */
    data class Move(
        val x: Float,
        val y: Float,
        val pressure: Float? = null,
        val timestampMs: Long? = null,
    ) : DirectionEvent()

    /** 抬笔事件：收口当前笔；重复抬笔幂等，不二次包装。 */
    object Lift : DirectionEvent()
}

/**
 * 方向校验结论（sealed 三分支；每个边界态都带非空原因码或保留点列，禁 `null` 兜底）。
 *
 * 上层 `when(result)` 须穷尽三分支，不允许把任一结论读成默认空列表或空占位。
 */
sealed class DirectionResult {

    /**
     * 已接受态：整笔通过方向校验，无任何点被剔除。
     *
     * @param points 保留点列；顺序与触点顺序一致，首末点必在列。
     * @param retainedCount 保留点数，与 [points] 长度一致。
     * @param totalTravel 保留折线累计里程（坐标单位，各保留段长度之和）。
     */
    data class Accepted(
        val points: List<DirectionSample>,
        val retainedCount: Int,
        val totalTravel: Double,
    ) : DirectionResult()

    /**
     * 已剔除态：整笔通过校验但有折返点 / 抖动点被剔除；剔除禁静默，必带剔除点数与原因计数。
     *
     * @param points 剔除后的保留点列；顺序与触点顺序一致，首末点必在列。
     * @param retainedCount 保留点数，与 [points] 长度一致。
     * @param totalTravel 保留折线累计里程（坐标单位）。
     * @param removedCount 被剔除点总数；等于折返剔除数与抖动合并数之和。
     * @param reasons 剔除原因计数表；键为原因码，值为该类剔除点数；未出现的原因不计入。
     */
    data class Filtered(
        val points: List<DirectionSample>,
        val retainedCount: Int,
        val totalTravel: Double,
        val removedCount: Int,
        val reasons: Map<RemovalReason, Int>,
    ) : DirectionResult()

    /**
     * 拒绝态：准入 / 校验非法；[retained] 保留拒绝前已通过校验的点列，[detail] 非空带定位说明。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带非法值或下标，供上层留痕。
     * @param index 首处非法下标；配置非法回显 -1。
     * @param retained 拒绝前已通过校验的点列；无已通过点时为空表。
     */
    data class Rejected(
        val reason: DirectionRejectionReason,
        val detail: String,
        val index: Int,
        val retained: List<DirectionSample>,
    ) : DirectionResult()
}

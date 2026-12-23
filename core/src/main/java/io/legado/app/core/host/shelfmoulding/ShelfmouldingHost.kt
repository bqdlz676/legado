package io.legado.app.core.host.shelfmoulding

import kotlin.math.min

/**
 * 线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度 / 道数钳制、
 * 起伏折算与成线脚判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型、不启协程、不做 IO、不记日志、不取随机数）。
 *
 * 迁移要点（对应派单判据）：
 * - ① profileDepth 钳到 [0, 1]，越界计 clamped。
 * - ② courseCount 钳到 [1, 8]，越界计 clamped。
 * - ③ relief = min(1, depth×0.7 + courses×0.03)，钳到 [0, 1]。
 * - ④ Plane 后 relief > 0.6 判 Profiled（严格大于）；未越过判 Planed。
 * - ⑤ 同深度同道数同阶段再入幂等，relief 不变。
 * - ⑥ 四态 Rough / Planed / Profiled / Reset 穷尽。
 *
 * @param initial 构造入参规格；两维越界在构造时先钳到合法区间作为基线，Reset 回到该基线。
 */
class ShelfmouldingHost(initial: MouldingSpec) {

    private companion object {
        /** 起线深度下限（判据①）。 */
        const val DEPTH_MIN = 0f

        /** 起线深度上限（判据①）。 */
        const val DEPTH_MAX = 1f

        /** 线脚道数下限（判据②）。 */
        const val COURSE_MIN = 1

        /** 线脚道数上限（判据②）。 */
        const val COURSE_MAX = 8

        /** 深度权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.7f

        /** 单道道数贡献（判据③）。 */
        const val COURSE_UNIT = 0.03f

        /** 起伏归一上限（判据③）。 */
        const val RELIEF_MAX = 1f

        /** 成线脚闸门：relief 严格大于该值判 Profiled（判据④，不含等号）。 */
        const val PROFILED_GATE = 0.6f
    }

    /** 构造基线深度（钳制后），Reset 回到该值。 */
    private val baseDepth: Float = initial.profileDepth.coerceIn(DEPTH_MIN, DEPTH_MAX)

    /** 构造基线道数（钳制后），Reset 回到该值。 */
    private val baseCourses: Int = initial.courseCount.coerceIn(COURSE_MIN, COURSE_MAX)

    /** 当前深度（钳制后）。 */
    private var depth: Float = baseDepth

    /** 当前道数（钳制后）。 */
    private var courses: Int = baseCourses

    /** 当前起伏度（判据③折算结果）。 */
    private var relief: Float = 0f

    /** 是否已刨平；下一次 Set 事件清除（判据⑥ Planed）。 */
    private var planedFlag: Boolean = false

    /** 是否已成线脚；下一次 Set 事件清除（判据⑥ Profiled）。 */
    private var profiledFlag: Boolean = false

    /** 是否处于复位态；Reset 后置位，下一条非复位事件清除（判据⑥ Reset）。 */
    private var resetFlag: Boolean = false

    /** 上一条原始深度；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 上一条原始道数；用于判据⑤幂等比对。 */
    private var lastRawCourses: Int? = null

    /** 上一条事件处置落定后的阶段；用于判据⑤「同阶段再入」比对。 */
    private var lastStage: MouldingStage? = null

    /** 当前线脚快照（不可变，外部只读）。 */
    var state: MouldingState = MouldingState(
        spec = MouldingSpec(profileDepth = depth, courseCount = courses),
        relief = relief,
        courses = courses,
    )
        private set

    init {
        // 构造入参即基线规格：初始化时先按判据③折起伏，避免快照 relief 停在零值。
        recomputeRelief()
        state = MouldingState(
            spec = MouldingSpec(profileDepth = depth, courseCount = courses),
            relief = relief,
            courses = courses,
        )
    }

    /** 宿主显式阶段：Rough / Planed / Profiled / Reset。 */
    var stage: MouldingStage = MouldingStage.Rough
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MouldingMark = MouldingMark.PLAIN
        private set

    /** 非法输入携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmouldingStats = ShelfmouldingStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: MouldingEvent): MouldingState {
        stats = stats.bump(ShelfmouldingStats.Kind.EVENT)
        return when (event) {
            is MouldingEvent.SetProfile -> onSetProfile(event.d)
            is MouldingEvent.SetCourses -> onSetCourses(event.n)
            MouldingEvent.Plane -> onPlane()
            MouldingEvent.Reset -> onReset()
        }
    }

    /** 只读快照：等价于 [state]，供接线侧一次性取走不可变视图。 */
    fun snapshot(): MouldingState = state

    private fun onSetProfile(d: Float): MouldingState {
        if (d.isNaN() || d.isInfinite()) {
            invalidate("起线深度非有限值：$d")
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        val idempotent = isIdempotent()
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        resetFlag = false
        planedFlag = false
        profiledFlag = false

        recomputeRelief()

        when {
            clamped -> {
                lastMark = MouldingMark.CLAMPED
                stats = stats.bump(ShelfmouldingStats.Kind.CLAMPED)
            }
            idempotent -> {
                lastMark = MouldingMark.IDEMPOTENT
                stats = stats.bump(ShelfmouldingStats.Kind.IDEMPOTENT)
            }
            else -> lastMark = MouldingMark.PLAIN
        }
        stats = stats.bump(ShelfmouldingStats.Kind.SUCCESS)
        refreshStage()
        rememberRaw()
        return publish()
    }

    private fun onSetCourses(n: Int): MouldingState {
        val clamped = n < COURSE_MIN || n > COURSE_MAX
        val idempotent = isIdempotent()
        courses = n.coerceIn(COURSE_MIN, COURSE_MAX)
        resetFlag = false
        planedFlag = false
        profiledFlag = false

        recomputeRelief()

        when {
            clamped -> {
                lastMark = MouldingMark.CLAMPED
                stats = stats.bump(ShelfmouldingStats.Kind.CLAMPED)
            }
            idempotent -> {
                lastMark = MouldingMark.IDEMPOTENT
                stats = stats.bump(ShelfmouldingStats.Kind.IDEMPOTENT)
            }
            else -> lastMark = MouldingMark.PLAIN
        }
        stats = stats.bump(ShelfmouldingStats.Kind.SUCCESS)
        refreshStage()
        rememberRaw()
        return publish()
    }

    private fun onPlane(): MouldingState {
        resetFlag = false
        planedFlag = true
        profiledFlag = relief > PROFILED_GATE

        when {
            profiledFlag -> {
                lastMark = MouldingMark.PROFILED
                stats = stats.bump(ShelfmouldingStats.Kind.PROFILED)
            }
            else -> lastMark = MouldingMark.PLANED
        }
        stats = stats.bump(ShelfmouldingStats.Kind.SUCCESS)
        refreshStage()
        return publish()
    }

    private fun onReset(): MouldingState {
        depth = baseDepth
        courses = baseCourses
        planedFlag = false
        profiledFlag = false
        resetFlag = true
        lastRawDepth = null
        lastRawCourses = null
        lastStage = null
        reason = null
        recomputeRelief()
        stage = MouldingStage.Reset
        lastMark = MouldingMark.PLAIN
        return publish()
    }

    /** 判据③：relief = min(1, depth×0.7 + courses×0.03)，再钳到 [0, 1]。 */
    private fun recomputeRelief() {
        val raw = depth * DEPTH_WEIGHT + courses * COURSE_UNIT
        relief = min(RELIEF_MAX, raw.coerceIn(0f, RELIEF_MAX))
    }

    /** 判据⑤幂等：原始深度、原始道数与处置落定阶段全等再入。 */
    private fun isIdempotent(): Boolean {
        if (lastRawDepth == null || lastRawCourses == null || lastStage == null) {
            return false
        }
        return lastRawDepth == depth && lastRawCourses == courses && lastStage == stage
    }

    private fun rememberRaw() {
        lastRawDepth = depth
        lastRawCourses = courses
        lastStage = stage
    }

    private fun refreshStage() {
        stage = when {
            resetFlag -> MouldingStage.Reset
            profiledFlag -> MouldingStage.Profiled
            planedFlag -> MouldingStage.Planed
            else -> MouldingStage.Rough
        }
    }

    private fun invalidate(reasonText: String) {
        reason = reasonText
        lastMark = MouldingMark.INVALID
        stats = stats.bump(ShelfmouldingStats.Kind.REJECTED)
    }

    private fun publish(): MouldingState {
        state = MouldingState(
            spec = MouldingSpec(profileDepth = depth, courseCount = courses),
            relief = relief,
            courses = courses,
        )
        return state
    }
}

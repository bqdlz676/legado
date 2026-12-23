package io.legado.app.core.host.springmotion

/**
 * 弹簧动效状态机模型（包 A · springmotion）。
 *
 * 解决什么：上层动效（浮层收合、卡片隆起、进度回弹）统一走弹簧积分而非线性缓动，
 * 取「绸缎落下」的欠阻尼手感——有轻微牵引回弹，但不飘不抖。本件只收数据契约、
 * 事件封闭集合与显式状态枚举；积分迁移收口在 [SpringMotionHost]。
 *
 * 审美口径：默认参数对应绢帛垂落的惯性，刚度 180、阻尼 22、质量 1.0；
 * 不读系统时钟，帧间隔 dtMs 由外部逐帧事件携带，纯 JVM 纯数据，可离线单测。
 *
 * 判据对齐：
 * - 默认 spec 取绸缎落下手感 stiffness=180 / damping=22 / mass=1.0（判据①）；
 * - stiffness 钳 [20,600]、damping 钳 [2,60]、mass 钳 [0.5,5.0]，越界计 clamped（判据②）；
 * - [SpringMotionEvent.Step] 半隐式欧拉积分，dtMs ≤0 拒绝（判据③）；
 * - |x-to|<0.5 且 |v|<2 判 settled 并归位到 to、v=0（判据④）；
 * - [SpringMotionEvent.To] 中途改目标保留当前 x 与 v，不归零防顿挫（判据⑤）；
 * - 宿主四态 Ready / Degraded(有 clamped) / Empty(未配置) / Failed（判据⑥）。
 */

/**
 * 弹簧参数：刚度 [stiffness]、阻尼 [damping]、质量 [mass]。
 *
 * 纯数据容器，不做钳制；越界钳制由 Host 在 [SpringMotionEvent.Configure] 时完成，
 * 避免参数自身携带「被改过」的痕迹。
 */
data class SpringSpec(
    val stiffness: Float,
    val damping: Float,
    val mass: Float,
) {

    companion object {
        /** 默认刚度：绸缎垂落的牵引力度，保证有限帧内收敛。 */
        const val DEFAULT_STIFFNESS: Float = 180f

        /** 默认阻尼：略低于临界阻尼，留一丝轻微回弹，避免直落太硬。 */
        const val DEFAULT_DAMPING: Float = 22f

        /** 默认质量：归一质量 1，上层只调刚度与阻尼即可。 */
        const val DEFAULT_MASS: Float = 1.0f

        /** 刚度下限：低于此值牵引过弱，会飘成漂移动画。 */
        const val STIFFNESS_MIN: Float = 20f

        /** 刚度上限：高于此值硬如弹簧钢，丢失绢帛柔感。 */
        const val STIFFNESS_MAX: Float = 600f

        /** 阻尼下限：低于此值回弹不收口，来回振荡。 */
        const val DAMPING_MIN: Float = 2f

        /** 阻尼上限：高于此值变成过阻尼慢拖，没有落下的速度感。 */
        const val DAMPING_MAX: Float = 60f

        /** 质量下限：惯性过小会一触即停。 */
        const val MASS_MIN: Float = 0.5f

        /** 质量上限：惯性过大拖泥带水。 */
        const val MASS_MAX: Float = 5.0f

        /** 默认弹簧：绸缎落下手感，供缺省取用。 */
        val Default: SpringSpec = SpringSpec(
            stiffness = DEFAULT_STIFFNESS,
            damping = DEFAULT_DAMPING,
            mass = DEFAULT_MASS,
        )
    }
}

/**
 * 弹簧运动快照（不可变，外部只读）。
 *
 * @property spec 当前生效弹簧参数。
 * @property from 上一次目标变更时的起点位置（视觉上的牵引起点）。
 * @property to 当前目标位置。
 * @property position 当前位置。
 * @property velocity 当前速度（单位 / 秒）。
 * @property settled 是否已收口停在目标上。
 */
data class SpringState(
    val spec: SpringSpec,
    val from: Float,
    val to: Float,
    val position: Float,
    val velocity: Float,
    val settled: Boolean,
) {

    companion object {
        /** 空快照：默认参数、位置速度归零、未收口。 */
        val Empty: SpringState = SpringState(
            spec = SpringSpec.Default,
            from = 0f,
            to = 0f,
            position = 0f,
            velocity = 0f,
            settled = false,
        )
    }
}

/** 弹簧事件封闭集合：迁移规则收口在 [SpringMotionHost]。 */
sealed interface SpringMotionEvent {

    /** 配置弹簧参数；Host 对越界值双向钳制，任一参数被钳即计 clamped。 */
    data class Configure(val spec: SpringSpec) : SpringMotionEvent

    /** 变更目标位置；保留当前 position 与 velocity，不做归零跳变（判据⑤）。 */
    data class To(val target: Float) : SpringMotionEvent

    /** 推进一帧；dtMs 为帧间隔毫秒，≤0 拒绝不积分（判据③）。 */
    data class Step(val dtMs: Float) : SpringMotionEvent

    /** 瞬时吸附到当前目标：position=to、velocity=0、settled=true，不经过积分。 */
    data object Snap : SpringMotionEvent

    /** 全量复位：参数回默认、位置速度归零、回到未配置态；统计累计值不清零。 */
    data object Reset : SpringMotionEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class SpringMotionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 参数越界被钳制。 */
    CLAMPED,

    /** 事件被拒（非法帧间隔 / 非法目标）。 */
    REJECTED,

    /** 本帧收口停在目标。 */
    SETTLED,

    /** 运动中途重新定向。 */
    RETARGET,
}

/**
 * 宿主显式状态。
 * [Ready] 正常积分；[Degraded] 出现过参数钳制；[Empty] 尚未配置参数；[Failed] 收到非法非有限输入。
 */
enum class SpringMotionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

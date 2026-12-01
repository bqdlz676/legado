package io.legado.app.core.render

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 竖排翻页（卷轴 / 翻纸）动画相位与曲线决策契约（功能侧冻结项，纯 JVM，无绘制）。
 *
 * 本契约只做「相位推进 + 进度 / 速度求解 + 吸附 / 回弹裁决」：输入手势相位、位移增量、
 * 弹簧参数（刚度 / 阻尼比 / 初速）与时刻 t，输出每帧进度、速度与下一相位；Compose
 * 绘制、手势采集、帧率节流归视觉层另单，core 零 `android.*` / `io.legado.app.ui.*`
 * import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔相位口径〕REST → PRESSING → DRAGGING → SETTLING → COMPLETED / CANCELLED；非法
 * 跃迁落 [MotionOutcome.Rejected] 带理由，不静默回退默认态。〔曲线口径〕整定段用归一化
 * 二阶阻尼弹簧 x'' + 2ζω₀ x' + ω₀² x = 0（ω₀ = √刚度），按 ζ = 0 / <1 / =1 / >1
 * 四支闭式求解，不做数值步进，同输入两次求解逐位相等。〔边界口径·冻结〕时间倒流、时刻
 * 非有限、初速非有限、刚度 ≤ 0、阻尼比 < 0、非法相位转移均落 Rejected；位移超页夹取
 * 到 [0,1]；不抛异常、不猜默认参数、不读时钟与平台状态、不分配绘制对象。
 */
interface PageTurnMotionContract {

    /**
     * 翻页动画相位：状态机唯一合法状态集合；跃迁表见 [Contract.TRANSITIONS]。
     * 〔为什么分立 PRESSING 与 DRAGGING〕按下未落位移与已起拖是两条手势路径：前者松开
     * 原样回 REST，后者才进弹簧吸附 / 回弹；合并会把「点按未拖」误判成翻页意图。
     */
    enum class Phase {
        /** 静止：页未起拖，进度 0、速度 0；唯一可按下进入拖拽的起点。 */
        REST,
        /** 按下：手指已落页但尚未位移；可转拖拽，或松开回 REST。 */
        PRESSING,
        /** 拖拽：位移由手势驱动，进度夹在 [0,1]；可松手吸附 / 回弹，或被取消。 */
        DRAGGING,
        /** 整定：松手后弹簧向目标进度收敛；收敛后转 COMPLETED 或 CANCELLED。 */
        SETTLING,
        /** 完成：收敛到下一页（进度 1）；终态，只允许复位回 REST。 */
        COMPLETED,
        /** 取消：回弹到原页（进度 0）或手势被显式取消；终态，只允许复位回 REST。 */
        CANCELLED,
    }

    /**
     * 翻页方向：由位移 / 速度符号决定，与书种、排版方向解耦。〔为什么中性化〕竖排右起
     * 左行与横排左右镜像相反，core 不把左右写死；FORWARD / BACKWARD 只表「朝下一页」
     * 与「回上一页」，镜像归接线层解释。
     */
    enum class TurnDirection {
        /** 下翻：进度朝 1 推进，翻到下一页（速度为正）。 */
        FORWARD,
        /** 上翻：进度朝 0 回退，回到上一页（速度为负）。 */
        BACKWARD,
        /** 中性：尚未起拖或位移 / 速度为零，方向未定。 */
        NEUTRAL,
    }

    /**
     * 弹簧参数（不可变纯数据；判定函数只读它，不就地改字段）。
     *
     * @param stiffness 刚度 k，必须 > 0；自然频率 ω₀ = √k，越大回复越快。
     * @param dampingRatio 阻尼比 ζ，必须 ≥ 0；=0 无阻尼，<1 欠阻尼，=1 临界阻尼，>1 过阻尼。
     * @param initialVelocity 松手瞬间初速（进度 / 秒）；必须有限（非 NaN / ±Infinity）。
     */
    data class SpringParams(
        val stiffness: Double,
        val dampingRatio: Double,
        val initialVelocity: Double,
    )

    /**
     * 每帧运动快照（相位 / 方向 / 进度 / 速度）；供接线层逐帧读取，core 不绑定帧时钟。
     *
     * @param phase 当前相位
     * @param direction 翻页方向；由速度符号裁决，未起拖为 NEUTRAL
     * @param progress 翻页进度，闭区间 [0, 1]；0 = 原页，1 = 下一页
     * @param velocity 进度变化速率（进度 / 秒）；正值推进，负值回退
     */
    data class MotionFrame(
        val phase: Phase,
        val direction: TurnDirection,
        val progress: Double,
        val velocity: Double,
    )

    /**
     * 翻页运动封闭结果四态，禁 null 兜底；每个边界态都带可读理由。
     * [Advanced] 逐帧活动态（相位 / 进度 / 速度）；[Settled] 吸附完成到 [to]；
     * [Rebounded] 回弹回 [back]；[Rejected] 规格外输入 / 非法转移，[reason] 带处置方向。
     */
    sealed interface MotionOutcome {

        /** 逐帧推进成功：相位 [phase]、进度 [progress]、速度 [velocity]。 */
        data class Advanced(
            val phase: Phase,
            val progress: Double,
            val velocity: Double,
        ) : MotionOutcome

        /** 吸附完成：整定收敛到 [to]（恒为 [Phase.COMPLETED]）。 */
        data class Settled(val to: Phase) : MotionOutcome

        /** 回弹回退：整定收敛回 [back]（恒为 [Phase.CANCELLED]）。 */
        data class Rebounded(val back: Phase) : MotionOutcome

        /** 不可受理：输入非有限、参数越界、相位非法转移；[reason] 带数值与处置方向。 */
        data class Rejected(val reason: String) : MotionOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 松手吸附阈值：进度 ≥ 此值判完成，不足回弹；集中一处，禁散落魔法数。 */
        const val SNAP_THRESHOLD = 0.5

        /** 进度合法区间下界（0.0 = 原页）。 */
        const val PROGRESS_MIN = 0.0

        /** 进度合法区间上界（1.0 = 下一页）。 */
        const val PROGRESS_MAX = 1.0

        /** 整定收敛判据：位移余量与速度绝对值均小于此值视为收敛；1e-4 对应单帧肉眼不可察。 */
        const val SETTLE_EPSILON = 1e-4

        /** 合法相位跃迁表：键为当前相位，值为允许迁入的下一相位。 */
        val TRANSITIONS: Map<Phase, Set<Phase>> = mapOf(
            Phase.REST to setOf(Phase.PRESSING),
            Phase.PRESSING to setOf(Phase.DRAGGING, Phase.REST, Phase.CANCELLED),
            Phase.DRAGGING to setOf(Phase.SETTLING, Phase.CANCELLED),
            Phase.SETTLING to setOf(Phase.COMPLETED, Phase.CANCELLED),
            Phase.COMPLETED to setOf(Phase.REST),
            Phase.CANCELLED to setOf(Phase.REST),
        )

        /** 静止快照：初始相位 REST，进度 / 速度为 0，方向中性。 */
        fun initialFrame(): MotionFrame = MotionFrame(
            phase = Phase.REST,
            direction = TurnDirection.NEUTRAL,
            progress = PROGRESS_MIN,
            velocity = 0.0,
        )

        /** 方向裁决：速度为正取下翻 FORWARD，为负取上翻 BACKWARD，零速保持中性。 */
        fun directionOf(velocity: Double): TurnDirection = when {
            velocity > 0.0 -> TurnDirection.FORWARD
            velocity < 0.0 -> TurnDirection.BACKWARD
            else -> TurnDirection.NEUTRAL
        }

        /** 按下：仅 REST 可迁入 PRESSING；其余相位按非法转移落 [MotionOutcome.Rejected]。 */
        fun press(frame: MotionFrame): MotionOutcome {
            if (!canTransition(frame.phase, Phase.PRESSING)) {
                return rejectIllegalTransition(frame.phase, Phase.PRESSING)
            }
            return MotionOutcome.Advanced(
                phase = Phase.PRESSING,
                progress = frame.progress,
                velocity = 0.0,
            )
        }

        /**
         * 拖拽：在 PRESSING / DRAGGING 相位叠加位移增量；进度越出 [0,1] 夹取到端点
         * （拖过页缘是手势常态，夹取即边界处置）。校验顺序：相位闸 → 增量非有限闸 → 速度闸。
         *
         * @param deltaProgress 本次手势位移增量（进度单位，可正可负）
         * @param velocity 本次手势采样速度（进度 / 秒）；用于松手时弹簧初速
         */
        fun drag(
            frame: MotionFrame,
            deltaProgress: Double,
            velocity: Double,
        ): MotionOutcome {
            if (frame.phase != Phase.PRESSING && frame.phase != Phase.DRAGGING) {
                return rejectIllegalTransition(frame.phase, Phase.DRAGGING)
            }
            if (!deltaProgress.isFinite()) {
                return MotionOutcome.Rejected(
                    "位移增量非有限（NaN / ±Infinity）：$deltaProgress，无法参与进度计算；须上层补有效采样",
                )
            }
            if (!velocity.isFinite()) {
                return MotionOutcome.Rejected(
                    "拖拽速度非有限（NaN / ±Infinity）：$velocity；须上层补有效速度采样",
                )
            }
            val nextProgress = (frame.progress + deltaProgress)
                .coerceIn(PROGRESS_MIN, PROGRESS_MAX)
            val nextPhase = if (nextProgress != PROGRESS_MIN || frame.phase == Phase.DRAGGING) {
                Phase.DRAGGING
            } else {
                Phase.PRESSING
            }
            return MotionOutcome.Advanced(
                phase = nextPhase,
                progress = nextProgress,
                velocity = velocity,
            )
        }

        /**
         * 松手裁决：按 [SNAP_THRESHOLD] 分吸附完成与回弹回退两支。仅 DRAGGING / PRESSING
         * 可松手；REST / 终态 / 整定中再松手属非法转移。
         */
        fun release(frame: MotionFrame): MotionOutcome {
            if (frame.phase != Phase.DRAGGING && frame.phase != Phase.PRESSING) {
                return rejectIllegalTransition(frame.phase, Phase.SETTLING)
            }
            if (!frame.progress.isFinite()) {
                return MotionOutcome.Rejected(
                    "松手进度非有限（NaN / ±Infinity）：${frame.progress}；不得进入整定",
                )
            }
            return if (frame.progress >= SNAP_THRESHOLD) {
                MotionOutcome.Settled(Phase.COMPLETED)
            } else {
                MotionOutcome.Rebounded(Phase.CANCELLED)
            }
        }

        /**
         * 显式取消：PRESSING / DRAGGING / SETTLING 可取消回原页；其余相位落 Rejected。
         * 〔与回弹的区别〕回弹是松手阈值裁决的自然结果；取消是手势中途被打断（翻页被接管、
         * 章节边界拦截等），轨迹同样回 CANCELLED，但相位来源不同。
         */
        fun cancel(frame: MotionFrame): MotionOutcome {
            if (frame.phase != Phase.PRESSING &&
                frame.phase != Phase.DRAGGING &&
                frame.phase != Phase.SETTLING
            ) {
                return rejectIllegalTransition(frame.phase, Phase.CANCELLED)
            }
            return MotionOutcome.Rebounded(Phase.CANCELLED)
        }

        /**
         * 整定推进：给定弹簧参数与时刻 t，求解从当前进度向目标相位收敛的位置与速度。
         * 校验顺序：时刻非有限 → 时刻倒流 → 相位闸 → 刚度闸 → 阻尼比闸 → 初速闸；任一不
         * 合法落 Rejected，不猜默认参数。收敛判据为 |余量| 与 |速度| 同时小于
         * [SETTLE_EPSILON]：达 COMPLETED 返 [MotionOutcome.Settled]，达 CANCELLED 返
         * [MotionOutcome.Rebounded]，否则返 [MotionOutcome.Advanced]。
         *
         * @param frame 当前整定帧；相位须为 SETTLING
         * @param params 弹簧刚度 / 阻尼比 / 初速
         * @param target COMPLETED → 目标进度 1.0；CANCELLED → 目标进度 0.0
         * @param t 自松手起算的时刻（秒），必须 ≥ 0 且有限
         */
        fun settle(
            frame: MotionFrame,
            params: SpringParams,
            target: Phase,
            t: Double,
        ): MotionOutcome {
            if (!t.isFinite()) {
                return MotionOutcome.Rejected(
                    "时刻非有限（NaN / ±Infinity）：$t；弹簧轨迹在非有限时间上无解",
                )
            }
            if (t < 0.0) {
                return MotionOutcome.Rejected(
                    "时间倒流：t = $t（< 0）；轨迹只能沿松手时刻向前推演，不回拨已完成帧",
                )
            }
            if (frame.phase != Phase.SETTLING) {
                return rejectIllegalTransition(frame.phase, Phase.SETTLING)
            }
            if (!params.stiffness.isFinite() || params.stiffness <= 0.0) {
                return MotionOutcome.Rejected(
                    "刚度非法：${params.stiffness}（须有限且 > 0）；刚度 ≤ 0 时无回复力或方程发散",
                )
            }
            if (!params.dampingRatio.isFinite() || params.dampingRatio < 0.0) {
                return MotionOutcome.Rejected(
                    "阻尼比非法：${params.dampingRatio}（须有限且 ≥ 0）；负阻尼向系统注能，轨迹发散",
                )
            }
            if (!params.initialVelocity.isFinite()) {
                return MotionOutcome.Rejected(
                    "初速非有限（NaN / ±Infinity）：${params.initialVelocity}；须上层补有效采样",
                )
            }
            val targetProgress = targetProgressOf(target)
                ?: return MotionOutcome.Rejected(
                    "整定目标相位非法：$target；只接受 COMPLETED（→1）或 CANCELLED（→0）",
                )

            val solved = solveSpring(
                offset0 = frame.progress - targetProgress,
                velocity0 = params.initialVelocity,
                stiffness = params.stiffness,
                dampingRatio = params.dampingRatio,
                t = t,
            )
            val nextProgress = (targetProgress + solved.offset)
                .coerceIn(PROGRESS_MIN, PROGRESS_MAX)
            val converged = kotlin.math.abs(solved.offset) < SETTLE_EPSILON &&
                kotlin.math.abs(solved.velocity) < SETTLE_EPSILON
            return when {
                converged && target == Phase.COMPLETED -> MotionOutcome.Settled(Phase.COMPLETED)
                converged && target == Phase.CANCELLED -> MotionOutcome.Rebounded(Phase.CANCELLED)
                else -> MotionOutcome.Advanced(
                    phase = Phase.SETTLING,
                    progress = nextProgress,
                    velocity = solved.velocity,
                )
            }
        }

        /** 复位：COMPLETED / CANCELLED 终态回 REST；活动相位复位属非法转移。 */
        fun dismiss(frame: MotionFrame): MotionOutcome {
            if (!canTransition(frame.phase, Phase.REST)) {
                return rejectIllegalTransition(frame.phase, Phase.REST)
            }
            return MotionOutcome.Advanced(
                phase = Phase.REST,
                progress = PROGRESS_MIN,
                velocity = 0.0,
            )
        }

        /** 相位跃迁合法性查表；表外转移一律非法。 */
        fun canTransition(from: Phase, to: Phase): Boolean =
            TRANSITIONS[from]?.contains(to) == true

        /** 目标相位 → 目标进度；非终态相位返回 null，交调用方落 Rejected。 */
        private fun targetProgressOf(target: Phase): Double? = when (target) {
            Phase.COMPLETED -> PROGRESS_MAX
            Phase.CANCELLED -> PROGRESS_MIN
            else -> null
        }

        /** 非法跃迁统一理由：写明源相位、目标相位与处置方向。 */
        private fun rejectIllegalTransition(from: Phase, to: Phase): MotionOutcome.Rejected =
            MotionOutcome.Rejected(
                "相位非法转移：$from → $to；合法出路为 ${TRANSITIONS[from].orEmpty()}；" +
                    "须上层按状态机回退到合法相位后再发起动作",
            )

        /** 弹簧求解结果：相对目标的偏移量 offset 与速度 velocity。 */
        private data class SpringState(val offset: Double, val velocity: Double)

        /**
         * 归一化阻尼弹簧解析解：x(t) 相对目标偏移，v(t) 为速度；四支按阻尼比分流。
         * 〔参数口径〕单位质量，ω₀ = √k；闭式解避免逐帧数值积分累积误差。
         */
        private fun solveSpring(
            offset0: Double,
            velocity0: Double,
            stiffness: Double,
            dampingRatio: Double,
            t: Double,
        ): SpringState {
            val omega0 = sqrt(stiffness)
            val x0 = offset0
            val v0 = velocity0

            if (dampingRatio == 0.0) {
                // 无阻尼：等幅振荡；ζ = 0 时方程退化为 x'' + ω₀² x = 0。
                val offset = x0 * cos(omega0 * t) + v0 / omega0 * sin(omega0 * t)
                val velocity = -x0 * omega0 * sin(omega0 * t) + v0 * cos(omega0 * t)
                return SpringState(offset, velocity)
            }

            if (dampingRatio < 1.0) {
                // 欠阻尼：衰减振荡，ωd = ω₀√(1-ζ²)；包络 e^{-ζω₀t} 控制晃幅衰减。
                val gamma = dampingRatio * omega0
                val omegaD = omega0 * sqrt(1.0 - dampingRatio * dampingRatio)
                val envelope = exp(-gamma * t)
                val a = x0
                val b = (v0 + gamma * x0) / omegaD
                val cosD = cos(omegaD * t)
                val sinD = sin(omegaD * t)
                val offset = envelope * (a * cosD + b * sinD)
                val velocity = envelope * (
                    (-gamma * a + omegaD * b) * cosD +
                        (-gamma * b - omegaD * a) * sinD
                    )
                return SpringState(offset, velocity)
            }

            if (dampingRatio == 1.0) {
                // 临界阻尼：最快收敛且不越过目标；解为 (x0 + C t) e^{-ω₀t}，C = v0 + ω₀x0。
                val c = v0 + omega0 * x0
                val envelope = exp(-omega0 * t)
                val offset = (x0 + c * t) * envelope
                val velocity = (c - omega0 * (x0 + c * t)) * envelope
                return SpringState(offset, velocity)
            }

            // 过阻尼：两个实根 λ₁ / λ₂，回复拖沓；A、B 由初值联立定出。
            val root = sqrt(dampingRatio * dampingRatio - 1.0)
            val lambda1 = omega0 * (-dampingRatio + root)
            val lambda2 = omega0 * (-dampingRatio - root)
            val a = (v0 - lambda2 * x0) / (lambda1 - lambda2)
            val b = x0 - a
            val e1 = exp(lambda1 * t)
            val e2 = exp(lambda2 * t)
            val offset = a * e1 + b * e2
            val velocity = a * lambda1 * e1 + b * lambda2 * e2
            return SpringState(offset, velocity)
        }
    }
}

/**
 * 翻页运动纯函数门面（归功能侧）：规则全部收口在 [PageTurnMotionContract.Contract]，
 * 本对象只做转发，供壳层按同一口径调用。〔写法口径〕object 实现接口时实现体内一律用
 * 全限定名 [PageTurnMotionContract.MotionOutcome]，不裸写嵌套类型。
 */
object PageTurnMotionResolver : PageTurnMotionContract {

    /** 静止快照门面：委托 [PageTurnMotionContract.Contract.initialFrame]。 */
    fun initialFrame(): PageTurnMotionContract.MotionFrame =
        PageTurnMotionContract.Contract.initialFrame()

    /** 按下门面：委托 [PageTurnMotionContract.Contract.press]。 */
    fun press(frame: PageTurnMotionContract.MotionFrame): PageTurnMotionContract.MotionOutcome =
        PageTurnMotionContract.Contract.press(frame)

    /** 拖拽门面：委托 [PageTurnMotionContract.Contract.drag]。 */
    fun drag(
        frame: PageTurnMotionContract.MotionFrame,
        deltaProgress: Double,
        velocity: Double,
    ): PageTurnMotionContract.MotionOutcome =
        PageTurnMotionContract.Contract.drag(frame, deltaProgress, velocity)

    /** 松手裁决门面：委托 [PageTurnMotionContract.Contract.release]。 */
    fun release(frame: PageTurnMotionContract.MotionFrame): PageTurnMotionContract.MotionOutcome =
        PageTurnMotionContract.Contract.release(frame)

    /** 显式取消门面：委托 [PageTurnMotionContract.Contract.cancel]。 */
    fun cancel(frame: PageTurnMotionContract.MotionFrame): PageTurnMotionContract.MotionOutcome =
        PageTurnMotionContract.Contract.cancel(frame)

    /** 整定推进门面：委托 [PageTurnMotionContract.Contract.settle]。 */
    fun settle(
        frame: PageTurnMotionContract.MotionFrame,
        params: PageTurnMotionContract.SpringParams,
        target: PageTurnMotionContract.Phase,
        t: Double,
    ): PageTurnMotionContract.MotionOutcome =
        PageTurnMotionContract.Contract.settle(frame, params, target, t)

    /** 复位门面：委托 [PageTurnMotionContract.Contract.dismiss]。 */
    fun dismiss(frame: PageTurnMotionContract.MotionFrame): PageTurnMotionContract.MotionOutcome =
        PageTurnMotionContract.Contract.dismiss(frame)
}

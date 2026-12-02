package io.legado.app.core.relativity

/**
 * 相对论四段演化「状态机 + 帧产物」纯 JVM 内核件（W24 交互内核 · 段一）。
 *
 * ## 定位
 *
 * 承接数据层 R1：satellites.json 的 clock 四值（狭义 / 广义 / 净差 / 偏心项）与
 * derivation.json 的四段讲法。本件只做「地面参考钟 → 轨道速度（SR）→ 引力势（GR）→
 * 净钟差」四段状态机推进 / 回退，每段产出一帧可直接播出的 [StageFrame]。本件不绘制、
 * 不读时钟 / 网络 / 文件、不绑界面框架与图形栈；utcMillis 由调用方传入，本件不取系统钟。
 *
 * ## 数值红线（与 R2 交接单口径红线一致）
 *
 * - 帧内 μs/日 数值全部取自传入的 [SatelliteClock]，本件**不内置物理公式、不重算第二套数**；
 *   唯一的纯计算是「本段值 − 上段值」的相邻差 [StageFrame.deltaFromPrevUsPerDay]。
 * - 文案只出键（`relativity.stage.<段>` / `.explain`），不内置展示句；展示文案归 i18n 层。
 * - 缺数据（卫星 id 在数据包里查不到、clock 为 null）走兜底帧：数值置零、[StageFrame.missing]
 *   置 true，绝不抛空指针；上层据此走「待补数据」分支，不出空白态。
 *
 * ## 确定性
 *
 * 纯函数：同一 [DirectorState] 两次出帧逐字段相等；无随机、无时钟、无可变全局态。
 * 状态由不可变 [DirectorState] 携带，[advance] / [retreat] 返回新状态，不在原地改。
 */
object RelativityStageDirector {

    /** 自洽校验相对容差 0.1%（数据层门禁同口径；R1 实测自洽误差 0.0004%）。 */
    const val REL_TOLERANCE: Double = 0.001

    /** 净差近零时的绝对残差兜底（μs/日）：净差本身接近 0 时除以 |net| 会放大误差，故并走绝对线。 */
    private const val ABS_FLOOR_US_PER_DAY: Double = 0.01

    /** 相邻差计算的参照零值：地面参考钟为基准，狭义 / 广义效应都取零。 */
    private const val GROUND_VALUE_US_PER_DAY: Double = 0.0

    // ── 入参 DTO ──

    /**
     * 一颗卫星的钟差四值，逐字段对应 satellites.json 的 `clock` 块。
     * 由接线层（app 侧，可碰 gson）解析后注入；core 不读盘、不解析 JSON。
     */
    data class SatelliteClock(
        val refSrUsPerDay: Double,       // 狭义相对论动钟变慢（负），SR
        val refGrUsPerDay: Double,       // 广义相对论引力势升高变快（正），GR
        val refNetUsPerDay: Double,      // 净钟差（SR + GR + 偏心项），net
        val refEccTermUsPerDay: Double,  // 偏心率周期起伏幅度；本批圆轨道 e=0，取 0
    )

    // ── 四段枚举 ──

    /**
     * 四段演化次序；[index] 1 起对应 derivation.json 的 stages[].index。
     * [titleKey] / [explainKey] 为 i18n 文案键，本件不带展示句。
     */
    enum class Stage(val index: Int, val titleKey: String, val explainKey: String) {
        /** 地面参考钟：观测者手机系统钟，基准零点。 */
        GROUND(1, "relativity.stage.ground", "relativity.stage.ground.explain"),

        /** 轨道速度 → 狭义相对论变慢。 */
        ORBITAL_SPEED(2, "relativity.stage.orbital_speed", "relativity.stage.orbital_speed.explain"),

        /** 引力势升高 → 广义相对论变快。 */
        POTENTIAL(3, "relativity.stage.potential", "relativity.stage.potential.explain"),

        /** 净钟差与偏心率周期项。 */
        NET(4, "relativity.stage.net", "relativity.stage.net.explain");

        companion object {
            /** 按下标取段；越界返回 null（调用方走兜底帧分支）。 */
            fun at(index: Int): Stage? = entries.firstOrNull { it.index == index }
        }
    }

    // ── 出参 DTO ──

    /**
     * 一帧演化产物。[valueUsPerDay] 为该段对应的累计日差；[deltaFromPrevUsPerDay] 为本段相对
     * 上段的增量（地面段恒为 0）。[anchoredSatelliteId] 回带被锚定的卫星 id，供 UI 高亮同源。
     */
    data class StageFrame(
        val stage: Stage,
        val stageIndex: Int,
        val titleKey: String,
        val valueUsPerDay: Double,
        val deltaFromPrevUsPerDay: Double,
        val explainKey: String,
        val anchoredSatelliteId: String?,
        /** true = 缺数据兜底帧：clock 缺失，数值置零，上层不得把它当成实测相对论读数。 */
        val missing: Boolean,
    )

    /**
     * 不可变状态载体：锚定的卫星 id 与钟差值 + 当前段下标。
     * [stageIndex] 合法区间 1..4；构造侧保证越界收敛到端点。
     */
    data class DirectorState(
        val satelliteId: String?,
        val clock: SatelliteClock?,
        val stageIndex: Int,
    )

    // ── 自洽校验结果 ──

    /** 自洽校验结论 sealed：通过附残差与相对误差；不通过附残差、相对误差与说明。 */
    sealed class ConsistencyResult {
        data class Consistent(
            val residualUsPerDay: Double,
            val relativeError: Double,
        ) : ConsistencyResult()

        data class Inconsistent(
            val residualUsPerDay: Double,
            val relativeError: Double,
            val detail: String,
        ) : ConsistencyResult()
    }

    // ── 状态机入口 ──

    /** 初始状态：停在第一段（地面参考钟）。[clock] 为 null 时进入缺数据兜底态。 */
    fun initial(satelliteId: String?, clock: SatelliteClock?): DirectorState =
        DirectorState(satelliteId = satelliteId, clock = clock, stageIndex = Stage.GROUND.index)

    /** 推进一段；已在末段则停在末段（不越界）。返回新状态，不在原地改。 */
    fun advance(state: DirectorState): DirectorState =
        state.copy(stageIndex = (state.stageIndex + 1).coerceAtMost(Stage.NET.index))

    /** 回退一段；已在首段则停在首段（不越界）。返回新状态，不在原地改。 */
    fun retreat(state: DirectorState): DirectorState =
        state.copy(stageIndex = (state.stageIndex - 1).coerceAtLeast(Stage.GROUND.index))

    /** 出当前段帧；段下标越界或 clock 缺失时落兜底帧，不崩溃。 */
    fun frame(state: DirectorState): StageFrame {
        val stage = Stage.at(state.stageIndex) ?: Stage.GROUND
        val clock = state.clock
        if (clock == null) {
            return StageFrame(
                stage = stage,
                stageIndex = stage.index,
                titleKey = stage.titleKey,
                valueUsPerDay = GROUND_VALUE_US_PER_DAY,
                deltaFromPrevUsPerDay = GROUND_VALUE_US_PER_DAY,
                explainKey = stage.explainKey,
                anchoredSatelliteId = state.satelliteId,
                missing = true,
            )
        }
        return buildFrame(stage, clock, state.satelliteId, missing = false)
    }

    /** 出同一锚定卫星的完整四段帧（地面 → 净差），供 UI 一次性铺时间轴或逐段播出。 */
    fun frames(state: DirectorState): List<StageFrame> =
        Stage.entries.map { stage ->
            val clock = state.clock
            if (clock == null) {
                StageFrame(
                    stage = stage,
                    stageIndex = stage.index,
                    titleKey = stage.titleKey,
                    valueUsPerDay = GROUND_VALUE_US_PER_DAY,
                    deltaFromPrevUsPerDay = GROUND_VALUE_US_PER_DAY,
                    explainKey = stage.explainKey,
                    anchoredSatelliteId = state.satelliteId,
                    missing = true,
                )
            } else {
                buildFrame(stage, clock, state.satelliteId, missing = false)
            }
        }

    // ── 内部 ──

    /** 按段取数：数值只从 [clock] 搬，相邻差为本段值减上段值；不做任何物理重算。 */
    private fun buildFrame(
        stage: Stage,
        clock: SatelliteClock,
        satelliteId: String?,
        missing: Boolean,
    ): StageFrame {
        val value = when (stage) {
            Stage.GROUND -> GROUND_VALUE_US_PER_DAY
            Stage.ORBITAL_SPEED -> clock.refSrUsPerDay
            Stage.POTENTIAL -> clock.refGrUsPerDay
            Stage.NET -> clock.refNetUsPerDay
        }
        val prev = when (stage) {
            Stage.GROUND -> GROUND_VALUE_US_PER_DAY
            Stage.ORBITAL_SPEED -> GROUND_VALUE_US_PER_DAY
            Stage.POTENTIAL -> clock.refSrUsPerDay
            Stage.NET -> clock.refGrUsPerDay
        }
        return StageFrame(
            stage = stage,
            stageIndex = stage.index,
            titleKey = stage.titleKey,
            valueUsPerDay = value,
            deltaFromPrevUsPerDay = value - prev,
            explainKey = stage.explainKey,
            anchoredSatelliteId = satelliteId,
            missing = missing,
        )
    }

    /**
     * 自洽校验：SR + GR + 偏心项 ≈ net。残差 = sr + gr + ecc − net；
     * 相对误差按 |残差| / max(|net|, 1e-9)，并与 [ABS_FLOOR_US_PER_DAY] 绝对线并走。
     * 阈值 [REL_TOLERANCE]（0.1%）；不一致返回 [ConsistencyResult.Inconsistent]，不静默放过。
     */
    fun verifySelfConsistency(clock: SatelliteClock): ConsistencyResult {
        val composed = clock.refSrUsPerDay + clock.refGrUsPerDay + clock.refEccTermUsPerDay
        val residual = composed - clock.refNetUsPerDay
        val denom = kotlin.math.max(kotlin.math.abs(clock.refNetUsPerDay), 1e-9)
        val relativeError = kotlin.math.abs(residual) / denom
        val withinRel = relativeError <= REL_TOLERANCE
        val withinAbs = kotlin.math.abs(residual) <= ABS_FLOOR_US_PER_DAY
        return if (withinRel || withinAbs) {
            ConsistencyResult.Consistent(residual, relativeError)
        } else {
            ConsistencyResult.Inconsistent(
                residualUsPerDay = residual,
                relativeError = relativeError,
                detail = "SR+GR+偏心项=${composed} 与 net=${clock.refNetUsPerDay} 残差 ${residual} μs/日，超出 0.1% 容差",
            )
        }
    }
}

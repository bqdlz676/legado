package io.legado.app.core.text.layout.spring

/**
 * 弹簧链路运行统计：推进帧数、invalid / clamped / timeout / snapped 次数、最大超调量、稳态误差。
 *
 * 〔记账口径〕四类标记分开记账：invalid 来自参数合法性，clamped 来自 dt 钳制或步数上限兜底，
 * timeout 来自步数用尽，snapped 来自兜底吸到目标；对外只暴露只读快照，回执不得就地改计数。
 *
 * 〔帧数口径〕[recordStep] 每帧记 1 帧；[recordConverge] 按结果的 steps 整段入账。
 * 两条入口不要对同一段动效重复喂，否则帧数翻倍；超调量取历次最大值，稳态误差取最后一次记录。
 *
 * 〔纯度承诺〕可变计数器仅在本类内部，快照为不可变数据；无 IO、无 clock、无随机；
 * 不 import 平台与 ui 包。
 */
class SpringStats {

    private var _frames = 0
    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _timeoutCount = 0
    private var _snappedCount = 0
    private var _maxOvershoot = 0.0
    private var _steadyError = 0.0

    /** 记录一次参数取用：非法参数累加 invalid 次数。 */
    fun recordSpec(spec: SpringSpec) {
        if (!spec.valid) _invalidCount += 1
    }

    /** 记录一帧推进：帧数 +1；dt 被钳制累加 clamped 次数。 */
    fun recordStep(result: SpringStep.Result) {
        _frames += 1
        if (result.dtClamped) _clampedCount += 1
    }

    /** 记录一段收敛结果：步数入账，timeout / snapped / clamped 分别累加，超调取最大，误差取末次。 */
    fun recordConverge(result: Converge.Result) {
        _frames += result.steps
        if (result.clamped) _clampedCount += 1
        if (result.timedOut) _timeoutCount += 1
        if (result.snapped) _snappedCount += 1
        if (result.maxOvershoot > _maxOvershoot) _maxOvershoot = result.maxOvershoot
        _steadyError = result.steadyError
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): SpringStatsSnapshot =
        SpringStatsSnapshot(
            frames = _frames,
            invalidCount = _invalidCount,
            clampedCount = _clampedCount,
            timeoutCount = _timeoutCount,
            snappedCount = _snappedCount,
            maxOvershoot = _maxOvershoot,
            steadyError = _steadyError,
        )

    companion object {
        /** 空统计：帧数与四类次数归零，超调量与稳态误差为 0。 */
        val Empty: SpringStatsSnapshot =
            SpringStatsSnapshot(
                frames = 0,
                invalidCount = 0,
                clampedCount = 0,
                timeoutCount = 0,
                snappedCount = 0,
                maxOvershoot = 0.0,
                steadyError = 0.0,
            )
    }
}

/**
 * 只读统计快照：口径与 [SpringStats] 一一对应。
 *
 * @property frames 累计推进帧数
 * @property invalidCount 非法参数（回落默认）次数
 * @property clampedCount dt 钳制或步数上限兜底次数
 * @property timeoutCount 步数用尽未自然收敛次数
 * @property snappedCount 兜底吸到目标次数
 * @property maxOvershoot 历次推进最大超调量
 * @property steadyError 末次记录的稳态位置误差
 */
data class SpringStatsSnapshot(
    val frames: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val timeoutCount: Int,
    val snappedCount: Int,
    val maxOvershoot: Double,
    val steadyError: Double,
)

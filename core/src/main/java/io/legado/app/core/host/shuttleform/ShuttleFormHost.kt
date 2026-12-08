package io.legado.app.core.host.shuttleform

/** 宿主动作：形制分析 / 复位统计。宿主只出 State 与 HostAction，不对外暴露计算细节。 */
sealed interface ShuttleFormHostAction {
    object Analyze : ShuttleFormHostAction
    object Reset : ShuttleFormHostAction
}

/**
 * 形制宿主：串起校验、推算与统计。
 * 幂等约定：同一入参重复 analyze 得到同样的 State；统计计数按调用次数累加，不随结果回退。
 * 时间一律 nowMs 入参，宿主内部不读系统钟，保证纯 JVM 可测。
 */
class ShuttleFormHost(private var stats: ShuttleFormStats = ShuttleFormStats.Empty) {

    /** 当前最近一次形制状态；初始为空态，未分析前不给出默认结果。 */
    var lastState: ShuttleFormState = ShuttleFormState.Empty
        private set

    /** 便捷入口：三个外形量直传，纱径走默认值。 */
    fun analyze(
        lengthMm: Double,
        widthMm: Double,
        boreDiameterMm: Double,
        nowMs: Long
    ): ShuttleFormState = analyze(ShuttleFormSpec(lengthMm, widthMm, boreDiameterMm), nowMs)

    /** 主入口：先校验再推算，按四态封装，失败不抛异常。 */
    fun analyze(spec: ShuttleFormSpec, nowMs: Long): ShuttleFormState {
        val (code, result) = ShuttleFormMath.evaluate(spec)
        val next: ShuttleFormState = when (code) {
            FormErrorCode.OK -> {
                if (result != null) {
                    // 膛径贴近下限不算非法，但工艺余量偏小，降为 Degraded 保留结果供参考。
                    val nearFloor = spec.boreDiameterMm <= ShuttleFormBounds.MIN_BORE_MM + 1.0
                    if (nearFloor) {
                        ShuttleFormState.Degraded(spec, "膛径贴近下限，掏膛余量偏小，结果仅供参考")
                    } else {
                        ShuttleFormState.Ready(spec, result)
                    }
                } else {
                    ShuttleFormState.Failed(FormErrorCode.ERR_NAN, "OK 分支结果缺失，按失败兜底")
                }
            }
            else -> ShuttleFormState.Failed(code, ShuttleFormMath.describeFailure(code))
        }
        lastState = next
        stats = stats.record(next, nowMs)
        return next
    }

    /** 默认形制透传：缺省入口取居中尺寸，口径与纯计算层一致。 */
    fun defaultSpec(): ShuttleFormSpec = ShuttleFormMath.defaultSpec()

    /** 逐项审计透传：宿主不重做校验，直接返回纯计算层的审计清单。 */
    fun audit(spec: ShuttleFormSpec): FormAudit = ShuttleFormMath.audit(spec)

    /** 结果文案透传：供工艺注记落盘引用，不在宿主内拼格式。 */
    fun describe(result: ShuttleFormResult): List<String> = ShuttleFormMath.describe(result)

    /** 区间文案透传：展示合法量度范围，口径与纯计算层一致。 */
    fun boundsSummary(): List<String> = ShuttleFormMath.boundsSummary()

    /** 取当前统计快照：只读副本，外部改不动内部计数。 */
    fun snapshot(): ShuttleFormStats = stats

    /** 复位统计与状态；复位回到空态基线，时间戳用入参 nowMs。 */
    fun reset(nowMs: Long) {
        lastState = ShuttleFormState.Empty
        stats = ShuttleFormStats.Empty.withUpdate(nowMs)
    }
}

package io.legado.app.core.host.tipcrackblank

/** 宿主动作：兜底解析 / 复位统计。宿主只出 State 与 HostAction，不对外暴露修复细节。 */
sealed interface TipCrackBlankHostAction {
    object Resolve : TipCrackBlankHostAction
    object Reset : TipCrackBlankHostAction
}

/**
 * 兜底宿主：把脏参数修成确定对象并归类到四态。
 * 幂等约定：同一请求重复 resolve 得到同样的 State；计数按调用次数累加，不随结果回退。
 * 时间一律 nowMs 入参，宿主内部不读系统钟，保证纯 JVM 可测。
 */
class TipCrackBlankHost(private var stats: TipCrackBlankStats = TipCrackBlankStats.Empty) {

    /** 当前最近一次兜底状态；初始为空态，未解析前不出默认对象。 */
    var lastState: TipCrackBlankState = TipCrackBlankState.Empty
        private set

    /** 主入口：按情形标签直接解析；任何分支都带确定修复对象，不出 null。 */
    fun resolve(request: BlankRequest, nowMs: Long): TipCrackBlankState {
        val resolution = TipCrackBlankMath.resolve(request)
        val next = toState(resolution)
        lastState = next
        stats = stats.record(next, nowMs)
        return next
    }

    /** 便捷入口：从原始三量推断情形再解析；合法入参走 Ready，脏参数走对应兜底。 */
    fun resolveRaw(lengthMm: Double, widthMm: Double, boreMm: Double, nowMs: Long): TipCrackBlankState {
        val kind = TipCrackBlankMath.inferKind(lengthMm, widthMm, boreMm)
        val resolution = if (kind == BlankKind.UNKNOWN) {
            val (len, wid, bore) = TipCrackBlankMath.clampAll(lengthMm, widthMm, boreMm)
            BlankResolution(
                kind = kind,
                repairedLengthMm = len,
                repairedWidthMm = wid,
                repairedBoreMm = bore,
                code = BlankCode.OK,
                note = "参数合法，原样钳制入参"
            )
        } else {
            TipCrackBlankMath.resolve(BlankRequest(kind, lengthMm, widthMm, boreMm))
        }
        val next = toState(resolution)
        lastState = next
        stats = stats.record(next, nowMs)
        return next
    }

    /** 修复码到四态的映射：失败码进 Failed，其余修复进 Degraded，合法进 Ready。 */
    private fun toState(resolution: BlankResolution): TipCrackBlankState = when (resolution.code) {
        BlankCode.FAILED_NAN -> TipCrackBlankState.Failed(
            code = resolution.code,
            reason = resolution.note,
            resolution = resolution
        )
        BlankCode.OK -> TipCrackBlankState.Ready(resolution)
        else -> TipCrackBlankState.Degraded(resolution, resolution.note)
    }

    /** 取当前统计快照：只读副本。 */
    fun snapshot(): TipCrackBlankStats = stats

    /** 复位统计与状态；回到空态基线，时间戳用入参 nowMs。 */
    fun reset(nowMs: Long) {
        lastState = TipCrackBlankState.Empty
        stats = TipCrackBlankStats.Empty.withUpdate(nowMs)
    }
}

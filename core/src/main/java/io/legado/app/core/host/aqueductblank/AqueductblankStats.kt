package io.legado.app.core.host.aqueductblank

/**
 * 空态统计件：按场景分栏累计检查次数，另记正常档、兜底恢复数、致命次数与有限值总量。
 * data class 不手写 equals/hashCode；Empty 为零档起点。
 */
data class AqueductblankStats(
    /** 累计检查请求数 */
    val inspected: Int = 0,

    /** 正常档次数 */
    val ok: Int = 0,

    /** 空井次数 */
    val emptyWell: Int = 0,

    /** 零井深次数 */
    val zeroDepth: Int = 0,

    /** 负桶容次数 */
    val negativeCapacity: Int = 0,

    /** 全 NaN 次数 */
    val allNaN: Int = 0,

    /** 极巨次数 */
    val extremeHuge: Int = 0,

    /** 极微次数 */
    val extremeMicro: Int = 0,

    /** 洗出可用有限值的次数 */
    val recovered: Int = 0,

    /** 致命档（全 NaN）累计次数，单列便于盯缺测链路 */
    val fatalCount: Int = 0,

    /** 累计有限入参个数，反映整批数据完整度 */
    val totalFiniteFields: Int = 0,

    /** 最近一次严重度序数（Info 0 至 Fatal 3） */
    val lastSeverityCode: Int = 0
) {

    /** 快照：回显当前累计 */
    fun snapshot(): AqueductblankStats = this

    /**
     * 按一次兜底状态追加累计。
     * 分栏目的：一眼看出脏数据集中在哪一档，优先修最高频场景。
     */
    fun record(state: AqueductblankState): AqueductblankStats {
        return when (state) {
            is AqueductblankState.Ready -> recordReady(state)
            AqueductblankState.Empty -> copy(inspected = inspected + 1)
            is AqueductblankState.Failed -> copy(inspected = inspected + 1)
            AqueductblankState.Degraded -> copy(inspected = inspected + 1)
        }
    }

    /**
     * 成功态分栏落账：场景归栏，恢复数、有限值总量与严重度序数分别累计。
     */
    private fun recordReady(state: AqueductblankState.Ready): AqueductblankStats {
        val report = state.report
        val byScenario = when (state.scenario) {
            AqueductblankScenario.Ok -> copy(ok = ok + 1)
            AqueductblankScenario.EmptyWell -> copy(emptyWell = emptyWell + 1)
            AqueductblankScenario.ZeroDepth -> copy(zeroDepth = zeroDepth + 1)
            AqueductblankScenario.NegativeCapacity -> copy(negativeCapacity = negativeCapacity + 1)
            AqueductblankScenario.AllNaN -> copy(allNaN = allNaN + 1, fatalCount = fatalCount + 1)
            AqueductblankScenario.ExtremeHuge -> copy(extremeHuge = extremeHuge + 1)
            AqueductblankScenario.ExtremeMicro -> copy(extremeMicro = extremeMicro + 1)
        }
        val recoveredDelta = if (report.recovered) byScenario.copy(recovered = recovered + 1) else byScenario
        return recoveredDelta.copy(
            inspected = inspected + 1,
            totalFiniteFields = totalFiniteFields + report.finiteFields,
            lastSeverityCode = report.severityCode
        )
    }

    companion object {
        /** 零档起点 */
        val Empty = AqueductblankStats()
    }
}

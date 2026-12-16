package io.legado.app.core.text.layout.duotone

/**
 * 双色套印链路运行统计：各角色计数、回落 / 调整 / 强制次数、最低对比度及其所属角色。
 *
 * 〔记账口径〕解析回落与复核修正分开记账：defaulted 来自色表回落，adjusted / forced 来自对比度复核；
 * 对外只暴露只读快照，调试回执不得就地改计数。
 * 〔最低对比口径〕记复核前原始前景对底色的比值（beforeRatio），用于定位可读性风险最高的角色；
 * 同值取先到者，不重排。
 */
class DuotoneStats {

    private val _byRole = mutableMapOf<TextRole, Int>()
    private var _defaultedCount = 0
    private var _adjustedCount = 0
    private var _forcedCount = 0
    private var _minRatio: Double? = null
    private var _minRole: TextRole? = null

    /** 记录一次色表解析；[defaulted] 为真时累加回落次数。 */
    fun recordResolved(role: TextRole, defaulted: Boolean) {
        _byRole[role] = (_byRole[role] ?: 0) + 1
        if (defaulted) _defaultedCount += 1
    }

    /** 记录一次复核结果：按状态累加 adjusted / forced，并维护最低对比角色。 */
    fun recordGuard(result: ContrastGuard.ContrastResult) {
        when (result.status) {
            ContrastGuard.Status.ADJUSTED -> _adjustedCount += 1
            ContrastGuard.Status.FORCED -> _forcedCount += 1
            ContrastGuard.Status.OK -> Unit
        }
        val current = _minRatio
        if (current == null || result.beforeRatio < current) {
            _minRatio = result.beforeRatio
            _minRole = result.role
        }
    }

    /** 某角色已记条数；未出现过为 0。 */
    fun countOf(role: TextRole): Int = _byRole[role] ?: 0

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): DuotoneStatsSnapshot =
        DuotoneStatsSnapshot(
            byRole = _byRole.toMap(),
            defaultedCount = _defaultedCount,
            adjustedCount = _adjustedCount,
            forcedCount = _forcedCount,
            minRatio = _minRatio,
            minRole = _minRole,
        )

    companion object {
        /** 空统计：全部口径归零，最低对比为空。 */
        val Empty: DuotoneStatsSnapshot =
            DuotoneStatsSnapshot(
                byRole = emptyMap(),
                defaultedCount = 0,
                adjustedCount = 0,
                forcedCount = 0,
                minRatio = null,
                minRole = null,
            )
    }
}

/**
 * 只读统计快照：口径与 [DuotoneStats] 一一对应。
 *
 * @property byRole 各角色条数；未出现角色不在表内，取 0 用 [countOf] 口径。
 * @property defaultedCount 色表回落正文色的次数。
 * @property adjustedCount 被档1 / 档2 调整的次数。
 * @property forcedCount 被强制墨 / 白端点的次数。
 * @property minRatio 最低复核前比值；无记录为 null。
 * @property minRole 最低比值所属角色；无记录为 null。
 */
data class DuotoneStatsSnapshot(
    val byRole: Map<TextRole, Int>,
    val defaultedCount: Int,
    val adjustedCount: Int,
    val forcedCount: Int,
    val minRatio: Double?,
    val minRole: TextRole?,
) {
    /** 某角色条数；未出现为 0。 */
    fun countOf(role: TextRole): Int = byRole[role] ?: 0
}

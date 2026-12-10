package io.legado.app.core.a2.themeuse2

/**
 * 主题画像只读快照：取色次数、missing/lowContrast 计数、平均对比度。
 *
 * 为什么用不可变快照：计数在取色与复核链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param roleLookups 取色（角色查询）次数
 * @param missing 缺输入回落中性的角色条数
 * @param lowContrast 对比度未达门槛条数
 * @param contrastChecked 有效对比度复核条数（非法输入不计入分母）
 * @param averageContrast 有效复核的平均对比度比值；无复核为 0，不除零
 */
data class ThemeUseStats(
    val roleLookups: Long,
    val missing: Long,
    val lowContrast: Long,
    val contrastChecked: Long,
    val averageContrast: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: ThemeUseStats = ThemeUseStats(0, 0, 0, 0, 0.0)
    }

    /** 达标的复核条数 = 有效复核 − 低对比；非法输入不占达标分母。 */
    val contrastPassed: Long get() = contrastChecked - lowContrast
}

/**
 * 可变累加器：角色取色结果与对比度复核结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，角色回落归 [Roles]、对比度判定归 [Dark]。
 */
class ThemeUseStatsRecorder {

    private var lookups = 0L
    private var missing = 0L
    private var low = 0L
    private var checked = 0L
    private var ratioSum = 0.0

    /** 上报一次角色取色；missing 支路单独计数。 */
    fun recordRole(role: RoleColor) {
        lookups++
        if (role.missing) missing++
    }

    /** 上报一整套角色色：逐槽记取色次数，对账与 [Roles.missingCount] 一致。 */
    fun recordRoles(roles: Roles) {
        Role.entries.forEach { recordRole(roles.role(it)) }
    }

    /**
     * 上报一次对比度复核。
     * 非法输入只进 invalid 支路，不计入复核分母与平均对比度——脏数据不进画像。
     */
    fun recordCheck(c: DarkCheck) {
        if (c.invalid) return
        checked++
        ratioSum += c.ratio
        if (c.lowContrast) low++
    }

    /** 取当前计数只读快照；平均对比度按有效复核条数摊，无复核返 0 不除零。 */
    fun snapshot(): ThemeUseStats {
        val avg = if (checked == 0L) 0.0 else ratioSum / checked
        return ThemeUseStats(
            roleLookups = lookups,
            missing = missing,
            lowContrast = low,
            contrastChecked = checked,
            averageContrast = avg,
        )
    }
}

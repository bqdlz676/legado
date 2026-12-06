package io.legado.app.ui2.shelf.terrain

import io.legado.app.ui2.skin.model.SkinMotion

/**
 * 地形精度档。
 *
 * - level 0：全精度，逐格采样，深度阴影开启。
 * - level 1：降精度——格子步长翻倍（[step] = 2）、深度阴影关闭（[shadowsEnabled] = false）。
 *
 * 降级只降采样精度与阴影，不删地形面本身；低帧率 / 低端预算迂回保帧，不留空白地形。
 */
data class TerrainLod(val level: Int) {

    /** 采样步长：全精度 1 格一采；降级档 2 格一采，减少绘制层格子数。 */
    val step: Int get() = if (level >= 1) 2 else 1

    /** 降级档关闭深度阴影；地形隆起与分层着色保留。 */
    val shadowsEnabled: Boolean get() = level < 1
}

/**
 * 按实时帧率与动效预算定档。
 *
 * 降级触发（任一成立即降一档）：
 *  - 实时帧率 fps 低于 [FPS_THRESHOLD]（50fps）；
 *  - 动效 `reduced` 开关在位，或低端模糊标记 `blurBudgetLowEnd` 在位；
 *  - 低端粒子预算被压到常规预算 [LOW_END_BUDGET_RATIO]（0.25）以下，视为极端低端配置。
 *
 * 阈值：fps 50；预算比 0.25。预算字段口径见 [SkinMotion]；实时降档状态由
 * `ui2.fx.budget.BudgetGuard` 维护，本函数只做静态分类，不持有帧间状态。
 */
fun legFor(fps: Float, motion: SkinMotion): TerrainLod {
    val lowBudget = motion.reduced || motion.blurBudgetLowEnd ||
        motion.particleBudgetLowEnd <= motion.particleBudget * LOW_END_BUDGET_RATIO
    val degraded = fps < FPS_THRESHOLD || lowBudget
    return TerrainLod(if (degraded) 1 else 0)
}

private const val FPS_THRESHOLD = 50f
private const val LOW_END_BUDGET_RATIO = 0.25f

package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.RiskPreview
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.terrain.GeoProjection

/**
 * GOTY-37 接线层：把 crossing 长按面板选中军接给 [RiskPreview] 做下令前风险预演，并把结论
 * 折叠成只读展示文案。
 *
 * 为什么单独一层：RiskPreview 消费的是 crossing `CorpsView` 列表，与 sandbox 域
 * `OrderPreview`/`LatLng`/`OrderIntent` 模型不互通（接线图谱 §3 风险项 4）；本接线点落在
 * crossing 长按面板，入参本身就是 `CorpsView`，不需要做跨域模型适配，只在壳层把「选中军 +
 * 其余军队」的选口口径固定下来，避免每个面板各写一份敌军拆分规则。
 *
 * 口径边界（与 RiskPreview 一致，不在此层新增判断）：
 *  - 只读估算：不写运行态、不推进回合、无时钟、无随机；盲区敌军只经计数展示，不下发姓名 / 坐标。
 *  - 天候标签 / 投影可空：null 由 RiskPreview 按晴朗基准与跳过距离核验兜底，本层不补默认值。
 *  - 本对象全部为纯函数，可在纯 JVM 单测中直接调用，不依赖 Compose 运行时。
 */
internal object RiskPreviewWire {

    /**
     * 选定一支军做预演：其余在册军队一律视为当面之敌交 RiskPreview 自行区分已观测 / 盲区。
     *
     * @param selected 选中军快照；null / 未存活 / 投降 / 无兵力由 RiskPreview 回落安全档。
     * @param all 本回合快照内全部军队视图；按 id 排除选中军后作为敌军表。
     * @param weatherCondition 天候定性标签（`WeatherDef.condition`）；null 按晴朗基准。
     * @param projection 投影口径；null 时距离接触判定跳过，只按意图信号提示。
     */
    fun assessSelection(
        selected: CorpsView?,
        all: List<CorpsView>,
        weatherCondition: String?,
        projection: GeoProjection?,
    ): RiskPreview.RiskPreviewResult {
        // 敌军拆分只按 id 排除选中军；盟友 / 敌军的情报掩码口径沿用数据层 toView，壳层不另建视野判断。
        val enemies = if (selected == null) all else all.filter { it.id != selected.id }
        return RiskPreview.preview(selected, enemies, weatherCondition, projection)
    }

    /** 三档风险档位的面板短标签；档位口径取自 RiskPreview.M6，不在壳层另立分档。 */
    fun tierLabel(tier: RiskPreview.RiskTier): String = when (tier) {
        RiskPreview.RiskTier.SAFE -> "安全"
        RiskPreview.RiskTier.CONTACT -> "可能接战"
        RiskPreview.RiskTier.HAZARDOUS -> "高危冒进"
    }

    /** 疲劳走向短标签；与 RiskPreview.FatigueTrend 一一对应。 */
    private fun fatigueLabel(trend: RiskPreview.FatigueTrend): String = when (trend) {
        RiskPreview.FatigueTrend.STABLE -> "平稳"
        RiskPreview.FatigueTrend.RISING -> "偏高"
        RiskPreview.FatigueTrend.CRITICAL -> "临界"
    }

    /** 风险旗标 → 面板短标签；只做语义标签映射，不映射纯色块。未收录旗标按原标签兜底。 */
    private fun flagLabel(flag: String): String = when (flag) {
        RiskPreview.FLAG_DEGRADED -> "退化"
        RiskPreview.FLAG_FATIGUE_HIGH -> "疲劳偏高"
        RiskPreview.FLAG_FATIGUE_MAX -> "疲劳临界"
        RiskPreview.FLAG_MORALE_WAVERING -> "士气动摇"
        RiskPreview.FLAG_MORALE_BROKEN -> "士气溃散"
        RiskPreview.FLAG_CONTACT -> "可能接战"
        RiskPreview.FLAG_EXPOSED -> "暴露姿态"
        RiskPreview.FLAG_ROUTE_DEGRADED -> "路线降级"
        RiskPreview.FLAG_INTEL_BLIND -> "情报盲区"
        RiskPreview.FLAG_TARGET_MISSING -> "缺目标点"
        RiskPreview.FLAG_CONTACT_UNVERIFIABLE -> "接触未核验"
        else -> flag
    }

    /**
     * 把预演结论折叠成一行只读面板文案：档位 / 疲劳走向 / 日行预算 / 敌我观测计数，附旗标短标签。
     *
     * 文案只引用结论内的数值与语义标签，不回带任何敌军姓名 / 坐标；盲区规模仅以计数呈现。
     */
    fun summarize(result: RiskPreview.RiskPreviewResult): String {
        val flags = result.hazardFlags.joinToString("、") { flagLabel(it) }
        val base = "风险预演：${tierLabel(result.tier)}｜疲劳${fatigueLabel(result.fatigueTrend)}" +
            "｜日行约 ${result.reachBudgetCells} 格｜当面 ${result.observedEnemyCount}·盲区 ${result.blindEnemyCount}"
        return if (flags.isEmpty()) base else "$base｜$flags"
    }
}

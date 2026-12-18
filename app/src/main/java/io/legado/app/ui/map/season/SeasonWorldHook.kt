package io.legado.app.ui.map.season

import io.legado.app.core.world.Season

/**
 * 冰面判定单一来源（规格 MAP-SEASON-01 断言：冰面渲染与通行判定同源）。
 *
 * 为什么单函数收口：渲染侧要材质、通行侧要布尔，历史上最容易各写一套判定
 * （画成冰面规则还按水面挡人）。本对象是唯一结冰口径，渲染查询与通行查询都必须
 * 读 [SeasonSnapshot] 上由本函数推出的同一字段，不允许各自再判一次季节或气温。
 *
 * 结冰口径：冬季 或 气温不高于 0 摄氏度，水面结冰；气温 NaN 按未结冰处理。
 */
object IceGate {

    /** 唯一结冰判定纯函数；同输入恒同输出。 */
    fun isIce(season: Season, tempCelsius: Double): Boolean {
        if (tempCelsius.isNaN()) return false
        return season == Season.WINTER || tempCelsius <= 0.0
    }
}

/**
 * 全要素季节快照：一次 apply 推出天气帧、雾过渡、物候阶段、渲染绑定与冰面状态。
 *
 * 不可变：字段全 val；冰面状态在构造时由 [IceGate] 推导一次，渲染侧 [renderFrozen]
 * 与通行侧 [passableFrozen] 读同一个 [iceFrozen] 字段，结果必然一致。
 */
data class SeasonSnapshot(
    /** 当前季节；未知输入由 hook 回落到春季。 */
    val season: Season,
    /** 当前天气帧（天空盒 / 色调 / 太阳角 / 水面材质）。 */
    val frame: WeatherFrame,
    /** 当前雾过渡曲线。 */
    val fogTransition: SeasonFogTransition,
    /** 当前物候阶段（春桃 / 夏荷 / 秋菊 / 冬雪）。 */
    val bloomStage: BloomStage,
    /** 当前平台渲染绑定（五项特效开关）。 */
    val renderBinding: PlatformRenderBinding,
    /** 同源冰面状态：渲染与通行共用这一个结果。 */
    val iceFrozen: Boolean,
    /** 水面气温（摄氏度），冰面判定输入留痕。 */
    val waterTempCelsius: Double,
) {
    /** 渲染侧冰面查询：读同源字段，不另起判定。 */
    val renderFrozen: Boolean get() = iceFrozen

    /** 通行侧冰面查询：读同源字段，不另起判定。 */
    val passableFrozen: Boolean get() = iceFrozen
}

/**
 * 季节世界状态挂钩（纯模型，当前季节单一来源）。
 *
 * 口径（规格 MAP-SEASON-01 断言：改季节全要素联动）：当前季节只在此处持一份；
 * [applySeason] 返回的快照把天气帧、雾过渡、物候阶段、渲染绑定、冰面状态一次带齐，
 * 装配侧渲染、规则、卡片各消费同一快照，不缓存各自派生状态。
 *
 * kill switch：季节入参为 null 或认不出时回落 [Season.SPRING] 内置默认季，不留空态。
 */
class SeasonWorldHook(
    /** 天气混合器；缺省挂内置四季资产，装配侧可注入资产解析结果。 */
    private val mixer: WeatherLayerMixer = WeatherLayerMixer(),
    /** 平台渲染映射；缺省挂内置兜底绑定。 */
    private val platform: PlatformRenderMapping = PlatformRenderMapping.FALLBACK,
    /** 水面气温（摄氏度）；冰面判定输入，缺省 0 度。 */
    private val waterTempCelsius: Double = 0.0,
) {
    /** 当前季节：单一来源，外部只读，经 [applySeason] 单向更新。 */
    var current: Season = Season.SPRING
        private set

    /**
     * 切换季节并推出全要素快照。
     *
     * @param season 目标季节；null 回落春季。
     * @return 当季全要素快照；同一季节重复 apply 结果一致。
     */
    fun applySeason(season: Season?): SeasonSnapshot {
        val resolved = season ?: Season.SPRING
        current = resolved
        val frame = mixer.mix(resolved, resolved, 0f)
        val bloom = SolarTermBloom.stageFor(resolved)
        val binding = platform.resolve(null)
        val ice = IceGate.isIce(resolved, waterTempCelsius)
        return SeasonSnapshot(
            season = resolved,
            frame = frame,
            fogTransition = frame.fog,
            bloomStage = bloom,
            renderBinding = binding,
            iceFrozen = ice,
            waterTempCelsius = waterTempCelsius,
        )
    }
}

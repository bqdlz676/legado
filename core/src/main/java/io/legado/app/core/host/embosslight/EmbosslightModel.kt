package io.legado.app.core.host.embosslight

/** 光照角度与金属度包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 反光装配输入。
 *
 * @property angleDeg 光照角度 0–359 度；越界落 Failed。
 * @property metalness 金属度 0–1000；小于 0 落 Failed，大于 1000 夹紧到 1000 并记 Degraded。
 * @property nowMs 事件时间戳（外部传入毫秒数，本包不读系统时钟）。
 */
data class LightInput(
    val angleDeg: Int,
    val metalness: Int,
    val nowMs: Long,
)

/**
 * 反光装配结果（全部整数，禁 null）。
 *
 * @property highlightX 高光横向位置比例 0–999（千分比）。
 * @property highlightY 高光纵向位置比例 0–999（千分比）。
 * @property reflectIntensity 反光强度 0–1000。
 * @property doubleReflect 是否需二次反光。
 * @property reflectMargin 二次反光余量；未触阈恒为 0。
 * @property bandCode 反光带分组：0 非反光带，1 反光带。
 */
data class LightResult(
    val highlightX: Int,
    val highlightY: Int,
    val reflectIntensity: Int,
    val doubleReflect: Boolean,
    val reflectMargin: Int,
    val bandCode: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [EmbosslightHost]。 */
sealed interface LightEvent {

    /** 给定角度与金属度做一次反光装配；非法入参落 Failed。 */
    data class Define(
        val angleDeg: Int,
        val metalness: Int,
        val nowMs: Long,
    ) : LightEvent

    /** 复位：清空装配结果（累计统计不清零）。 */
    data object Reset : LightEvent
}

/** 本包内收口标记：PLAIN 无反光；BAND 落入反光带；HIGH 高强度；DOUBLE 需二次反光；METAL_CLAMP 金属度被夹紧；INVALID 参数非法。 */
enum class LightMark {
    PLAIN,
    BAND,
    HIGH,
    DOUBLE,
    METAL_CLAMP,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规装配；[Degraded] 发生过金属度夹紧；[Empty] 尚未装配；[Failed] 入参非法。
 */
sealed interface LightStage {

    data object Ready : LightStage

    data object Degraded : LightStage

    data object Empty : LightStage

    data object Failed : LightStage
}

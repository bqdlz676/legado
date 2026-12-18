package io.legado.app.ui.map.replay.timeline

/**
 * 演义回放 · 五类 cue 纯数据契约（MAP-REPLAY-01：复用镜头、天气、光照、标记与文字卡）。
 *
 * 本包只持数据与状态流转，不引 Android / Compose / 渲染类型；宿主回放层按 [ReplayCue]
 * 子类消费既有镜头、天气、光照、标记与文字卡组件。字段缺省用 null 表示沿用当前场景值，
 * 避免 cue 强行覆盖宿主既有状态。
 */

/** 天气种类（与季节天气单一世界状态层的分层天气参数对齐；本层只持枚举与强度）。 */
enum class ReplayWeatherKind {
    /** 晴。 */
    CLEAR,

    /** 阴。 */
    CLOUDY,

    /** 雨。 */
    RAIN,

    /** 雪。 */
    SNOW,

    /** 雾。 */
    FOG,

    /** 风。 */
    WIND,
}

/** 光照预设时段（timeOfDay 取值；渲染层据此绑定太阳角度 / 天空盒 / 阴影档位）。 */
enum class ReplayLightPreset {
    /** 破晓。 */
    DAWN,

    /** 白昼。 */
    DAY,

    /** 黄昏。 */
    DUSK,

    /** 夜晚。 */
    NIGHT,
}

/** 回放 cue 密封父类；消费侧 when 须逐一枚举五个子类，禁止 else 兜底吞掉未知 cue。 */
sealed class ReplayCue

/**
 * 镜头 cue：目标点 / 缩放 / 过渡时长。
 *
 * @param target 镜头目标，经纬度或场景锚点 id；null 表示沿用当前机位
 * @param zoom 缩放档位；null 表示沿用当前缩放
 * @param durationMs 镜头过渡时长，毫秒；0 表示硬切
 */
data class CameraCue(
    val target: String?,
    val zoom: Double?,
    val durationMs: Long,
) : ReplayCue()

/**
 * 天气 cue：天气枚举 + 强度。
 *
 * @param kind 天气种类
 * @param intensity 强度，0..1；越界由宿主渲染层钳制
 */
data class WeatherCue(
    val kind: ReplayWeatherKind,
    val intensity: Double,
) : ReplayCue()

/**
 * 光照 cue：时段预设或光照参数。
 *
 * @param preset 时段预设；null 表示不切换时段
 * @param light 光照强度参数，0..1；null 表示沿用当前光照
 */
data class LightCue(
    val preset: ReplayLightPreset?,
    val light: Double?,
) : ReplayCue()

/**
 * 标记 cue：高亮 / 取消高亮指定标记。
 *
 * @param markerId 标记标识
 * @param highlighted true 高亮，false 取消高亮
 */
data class MarkerCue(
    val markerId: String,
    val highlighted: Boolean,
) : ReplayCue()

/**
 * 文字卡 cue：标题 + 正文。
 *
 * @param title 卡片标题
 * @param body 卡片正文
 */
data class TextCardCue(
    val title: String,
    val body: String,
) : ReplayCue()

/**
 * 时间轴上的一条事件：毫秒时间戳 + 该时刻生效的 cue。
 *
 * @param timeMs 事件时刻，毫秒，相对回放起点
 * @param cue 该时刻生效的 cue
 */
data class ReplayEvent(
    val timeMs: Long,
    val cue: ReplayCue,
)

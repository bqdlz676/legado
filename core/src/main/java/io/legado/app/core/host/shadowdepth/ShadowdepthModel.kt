package io.legado.app.core.host.shadowdepth

/**
 * 书页层深投影契约：按层深 0–3 与光照方向推算阴影偏移、模糊半径与不透明度，
 * 纯 JVM 整数内核，不持有 UI / 平台类型；本包与其他 host 子目录互不 import。
 *
 * 口径：不透明度取值 0–1000（千分比）；暖金基调下整体再打八折，显得更淡；
 * 时间戳由调用方以 nowMs 入参传入，Host 不读系统时钟。
 */

/** 光照方向：四向加缺失位；缺失时偏移归零，交 Host 记降级。 */
enum class LightDirection {
    LeftTop,
    RightTop,
    LeftBottom,
    RightBottom,
    Missing,
}

/**
 * 单层阴影结果（不可变，外部只读）。
 *
 * @property depth 所属层深序号 1–3。
 * @property offsetX 横向偏移，左负右正。
 * @property offsetY 纵向偏移，上负下正。
 * @property blurRadius 模糊半径（整数像素口径）。
 * @property opacity 不透明度 0–1000。
 */
data class DepthShadow(
    val depth: Int,
    val offsetX: Int,
    val offsetY: Int,
    val blurRadius: Int,
    val opacity: Int,
)

/**
 * 层深投影快照（不可变，外部只读）。
 *
 * @property depth 当前层深 0–3。
 * @property direction 当前光照方向。
 * @property shadows 各层阴影，按层深升序。
 * @property lastMs 最近一次事件的调用方时间戳。
 */
data class DepthState(
    val depth: Int,
    val direction: LightDirection,
    val shadows: List<DepthShadow>,
    val lastMs: Long,
)

/** 事件封闭集合：设定层深与方向、压淡、复位；迁移规则收口在 [ShadowdepthHost]。 */
sealed interface DepthEvent {
    /** 设定层深（0–3）与光照方向，附带调用方时间戳。 */
    data class Profile(val depth: Int, val direction: LightDirection, val nowMs: Long) : DepthEvent

    /** 不透明度按增量压淡；delta ≤0 被拒。 */
    data class Fade(val delta: Int, val nowMs: Long) : DepthEvent

    /** 复位到无阴影、方向缺失的初始态。 */
    data class Reset(val nowMs: Long) : DepthEvent
}

/** 处置标记：常规 / 越界钳制 / 方向缺失降级 / 拒入 / 非法时间戳。 */
enum class DepthMark {
    PLAIN,

    /** 层深越界被钳回 [0,3]。 */
    CLAMPED,

    /** 光照方向缺失，按中性投影兜底。 */
    DEGRADED,

    /** 增量非正或 Failed 态下事件被挡回。 */
    REJECTED,

    /** 时间戳非法，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded / Empty / Failed，禁止 null 兜底。 */
enum class DepthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

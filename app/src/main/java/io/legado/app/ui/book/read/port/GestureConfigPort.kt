package io.legado.app.ui.book.read.port

/**
 * FU-213 手势配置端口（乙-2，供乙-1 手势分区侧对齐消费）。
 *
 * 口径：
 *  - 常规屏：左右竖带、上下横带按配置比例划分；
 *  - 极窄屏：中央区优先扩占，左右两侧各保底 [ZoneConfig.sideRatio]（默认 15%）宽度，
 *    其余宽度全部划入中央正文区；
 *  - 配置为纯数据、不可变；默认值由 [defaultZoneConfig] 给出。
 *
 * 三态落点：
 *  - 未就绪：[GestureConfigStore.isNotReady] —— 配置尚未附着，回退默认配置；
 *  - 就绪：[GestureConfigStore.isReady] —— 配置已附着并生效；
 *  - 失败：[GestureConfigStore.isFailed] —— 配置解析失败，登记原因并回退默认配置。
 */

/**
 * 手势分区配置（端口层）。
 *
 * @param minZonePx 手势竖带 / 横带保底宽度（px）；常规屏带区不低于此值
 * @param topBottomRatio 顶部 / 底部横带占视图高度比例（0..1）
 * @param sideRatio 极窄屏左右保底比例（0..0.5），默认 0.15（15%）
 */
data class ZoneConfig(
    val minZonePx: Int,
    val topBottomRatio: Float,
    val sideRatio: Float
) {

    companion object {
        /** 默认左右保底比例：15%。 */
        const val DEFAULT_SIDE_RATIO: Float = 0.15f

        /** 默认上下横带比例：12%。 */
        const val DEFAULT_TOP_BOTTOM_RATIO: Float = 0.12f

        /** 默认带区保底宽度：48 px。 */
        const val DEFAULT_MIN_ZONE_PX: Int = 48
    }

    /** 钳制后的有效左右保底比例（0..0.5）。 */
    fun sideRatioSafe(): Float = sideRatio.coerceIn(0f, 0.5f)

    /** 钳制后的有效上下横带比例（0..1）。 */
    fun topBottomRatioSafe(): Float = topBottomRatio.coerceIn(0f, 1f)
}

/** 默认手势配置：左右各保底 15%，上下各 12%，带区保底 48 px。 */
fun defaultZoneConfig(): ZoneConfig = ZoneConfig(
    minZonePx = ZoneConfig.DEFAULT_MIN_ZONE_PX,
    topBottomRatio = ZoneConfig.DEFAULT_TOP_BOTTOM_RATIO,
    sideRatio = ZoneConfig.DEFAULT_SIDE_RATIO
)

/** 手势配置三态。 */
enum class GestureConfigPhase { NOT_READY, READY, FAILED }

/**
 * 手势配置持有件：三态落点；不触 View、不触平台存储。
 *
 * @param fallback 未就绪 / 失败态下回退的配置；默认 [defaultZoneConfig]
 */
class GestureConfigStore(
    private var fallback: ZoneConfig = defaultZoneConfig()
) {

    /** 当前三态；外部只读。 */
    var phase: GestureConfigPhase = GestureConfigPhase.NOT_READY
        private set

    /** 失败原因；null 表示当前不处于失败态。 */
    var error: String? = null
        private set

    /** 配置附着：落地就绪态。 */
    fun attach(config: ZoneConfig) {
        fallback = config
        phase = GestureConfigPhase.READY
        error = null
    }

    /** 配置卸载：回到未就绪态。 */
    fun detach() {
        phase = GestureConfigPhase.NOT_READY
        error = null
    }

    /** 配置失败：登记原因，回退默认配置，进入失败态。 */
    fun markFailure(reason: String) {
        phase = GestureConfigPhase.FAILED
        error = reason.ifBlank { "手势配置失败" }
    }

    /** 当前生效配置：未就绪 / 失败态回退默认配置，不返回 null。 */
    fun currentConfig(): ZoneConfig = fallback

    fun isNotReady(): Boolean = phase == GestureConfigPhase.NOT_READY

    fun isReady(): Boolean = phase == GestureConfigPhase.READY

    fun isFailed(): Boolean = phase == GestureConfigPhase.FAILED
}

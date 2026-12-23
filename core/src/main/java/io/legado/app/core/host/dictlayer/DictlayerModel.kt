package io.legado.app.core.host.dictlayer

/**
 * 取词浮层定位层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的矩形、锚点与朝向，不引用其他 host 包）。
 */

/**
 * 选中矩形（屏幕整数坐标，左上到右下，半开区间口径）。
 *
 * @property left 选中区左缘 x 坐标，含。
 * @property top 选中区上缘 y 坐标，含。
 * @property right 选中区右缘 x 坐标，含。
 * @property bottom 选中区下缘 y 坐标，含。
 */
data class SelRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/** 浮层朝向：默认贴选中区下方；下方空间不足时翻转到上方。 */
enum class LayerOrientation {

    Above,
    Below,
}

/**
 * 浮层锚点坐标：浮层左上角在屏幕上的整数坐标，连同朝向与是否发生过翻转。
 *
 * @property x 浮层左缘 x 坐标，已夹到屏幕内。
 * @property y 浮层上缘 y 坐标，已夹到屏幕内。
 * @property orientation 最终朝向。
 * @property flipped true 表示因下方空间不足而翻转到上方。
 */
data class LayerAnchor(
    val x: Int,
    val y: Int,
    val orientation: LayerOrientation,
    val flipped: Boolean,
)

/** 定位判定标记：OK 原位放下；FLIPPED 空间不足翻转；CLAMPED 坐标被夹回边界；INVALID 输入非法。 */
enum class LayerMark {

    OK,
    FLIPPED,
    CLAMPED,
    INVALID,
}

/**
 * 一次定位的只读回执：锚点 + 标记 + 可读原因；非法时原因非空，锚点归零位。
 *
 * @property anchor 计算出的浮层锚点。
 * @property mark 判定标记。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class LayerPlacement(
    val anchor: LayerAnchor,
    val mark: LayerMark,
    val reason: String,
)

/**
 * 定位状态机输入事件封闭集合。
 *
 * 视觉层只把「选中区 + 屏参」翻译成这些事件；朝向与翻转规则全部收口在
 * [DictlayerHost]，外部不得就地改锚点。
 */
sealed interface LayerEvent {

    /** 喂入一次选中矩形与屏面、浮层尺寸，请求定位。 */
    data class Place(
        val rect: SelRect,
        val screenWidth: Int,
        val screenHeight: Int,
        val panelWidth: Int,
        val panelHeight: Int,
    ) : LayerEvent

    /** 复位：回到无选中区的初始态；累计统计不清零。 */
    data object Reset : LayerEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class LayerStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

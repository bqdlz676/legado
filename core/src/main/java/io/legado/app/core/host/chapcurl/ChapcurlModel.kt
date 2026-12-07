package io.legado.app.core.host.chapcurl

/** 章节卷曲过渡：纯 JVM 纯数据，本包独立声明记录、事件、标记与四态，不引用其他 host 包。 */

/** 卷曲方向：LEFT 从左缘卷起；RIGHT 从右缘卷起。 */
enum class CurlDirection {
    LEFT,
    RIGHT,
}

/**
 * 画布配置（宽高以像素入参，纯整数）。
 *
 * @property canvasWidth 画布宽度；必须 > 0。
 * @property canvasHeight 画布高度；必须 > 0。
 */
data class CurlConfig(
    val canvasWidth: Int,
    val canvasHeight: Int,
)

/**
 * 卷曲帧快照：卷曲宽度、阴影带宽与折角坐标均为整数，夹紧在画布范围内。
 *
 * @property curlWidth 已卷起宽度。
 * @property shadowBand 卷曲阴影带宽。
 * @property cornerX 折角横坐标。
 * @property cornerY 折角纵坐标。
 * @property configured 配置是否已登记。
 */
data class CurlFrame(
    val curlWidth: Int,
    val shadowBand: Int,
    val cornerX: Int,
    val cornerY: Int,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [ChapcurlHost]。 */
sealed interface CurlEvent {
    /** 登记画布宽高；任一维度非法落 Failed。 */
    data class Configure(
        val canvasWidth: Int,
        val canvasHeight: Int,
    ) : CurlEvent

    /** 按进度与方向取样卷曲量；进度越界夹紧。nowMs 为时刻入参，供接线侧打点。 */
    data class Probe(
        val progress: Int,
        val direction: CurlDirection,
        val nowMs: Long,
    ) : CurlEvent

    /** 复位：清空配置（累计统计不清零）。 */
    data object Reset : CurlEvent
}

/** 处置标记：PLAIN 常规；LEFT 左卷；RIGHT 右卷；CLAMPED 越界夹紧；INVALID 参数非法；OFF 未配置；EDGE 命中端点。 */
enum class CurlMark {
    PLAIN,
    LEFT,
    RIGHT,
    CLAMPED,
    INVALID,
    OFF,
    EDGE,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过进度越界夹紧；[Empty] 配置未登记；[Failed] 参数非法。
 */
sealed interface CurlStage {

    data object Ready : CurlStage

    data object Degraded : CurlStage

    data object Empty : CurlStage

    data object Failed : CurlStage
}

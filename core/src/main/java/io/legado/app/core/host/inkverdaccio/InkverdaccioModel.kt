package io.legado.app.core.host.inkverdaccio

/**
 * 底色打底与叠色混算模型：两层色按不透明度混合，输出 0–255 的 RGB 整数三元组。
 * 纯 JVM，包间互不 import；不读系统时钟，不取外部随机源。
 */

/**
 * 一层颜色：r/g/b 均为 0–255 的整数；混算在 Host 内按通道独立进行。
 */
data class ColorLayer(
    val r: Int,
    val g: Int,
    val b: Int,
)

/**
 * 混算快照：base 为底色（未打底为 null），overlay 为叠色，opacity 为叠色不透明度，
 * result 为按当前两层与不透明度算出的最终三元组；打底前 result 为黑色兜底。
 */
data class InkverdaccioState(
    val base: ColorLayer?,
    val overlay: ColorLayer?,
    val opacity: Float,
    val result: ColorLayer,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface InkverdaccioEvent {
    /** 打底：写入底层色。 */
    data class SetBase(val r: Int, val g: Int, val b: Int) : InkverdaccioEvent

    /** 叠色：写入上层色与不透明度（opacity 约定 0–1）。 */
    data class SetOverlay(val r: Int, val g: Int, val b: Int, val opacity: Float) :
        InkverdaccioEvent

    /** 复位：清掉两层与结果；累计统计不清零。 */
    data object Reset : InkverdaccioEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 非有限不透明度丢弃；[CLAMPED] 通道 / 不透明度越界被钳；
 * [CLEARED] 复位清空。
 */
enum class InkverdaccioMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    CLEARED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 曾有 rejected / clamped；[Empty] 未打底；
 * [Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class InkverdaccioStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

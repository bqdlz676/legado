package io.legado.app.core.host.coverfit

/**
 * 书封裁切参数模型（纯 JVM 整数度量，不碰图片解码与图形库）。
 *
 * 解决什么：给定源图宽高与目标框宽高，按居中裁切（COVER）或整图装入（CONTAIN）两条路径，
 * 给出源图上的裁切矩形与整数千分比缩放比；本件只做数据裁决，不读时钟、不联网、不加载位图。
 *
 * 口径（对齐派单判据）：
 * - COVER：按目标框宽高比裁掉源图较长一边，矩形水平 / 垂直居中（判据①）；
 * - 裁切边必须落在源图范围以内，宽高均 ≥1（判据②）；
 * - 缩放比 = 目标框短边 × 1000 / 裁切对应边，整数向下取整，千分比口径（判据③）；
 * - 缩放比 > 1000 即放大拉伸，画质降级，标记 upscaled（判据④）；
 * - 源图或目标框任一边非正、越上限判 Failed，不参与裁切（判据⑤）；
 * - 四态收口：Ready 常规 / Degraded 发生过放大 / Empty 尚无查询 / Failed 脏数据（判据⑥）。
 */

/** 适配模式：COVER 居中裁切填满；CONTAIN 整图装入、四周留边。 */
enum class FitMode {
    Cover,
    Contain,
}

/**
 * 单次裁切查询：源图与目标框均为整数像素；时间由 nowMs 入参携带，Host 不取系统时钟。
 */
data class CropQuery(
    val srcW: Int,
    val srcH: Int,
    val boxW: Int,
    val boxH: Int,
    val mode: FitMode,
    val nowMs: Long,
)

/** 中心裁切矩形（源图像素坐标，左上原点；宽高恒为正）。 */
data class CropRect(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
)

/**
 * 单次裁决回执：裁切矩形、千分比缩放比、是否放大。
 *
 * @property rect 源图上的裁切矩形；CONTAIN 模式下为整图矩形。
 * @property scalePerMille 缩放比千分比：目标框对应边 × 1000 / 裁切边。
 * @property upscaled true 表示缩放比超过 1000，源图被放大拉伸。
 */
data class CropResult(
    val rect: CropRect,
    val scalePerMille: Int,
    val upscaled: Boolean,
)

/** 宿主快照（不可变，外部只读）。 */
data class FitState(
    val result: CropResult?,
    val nowMs: Long,
) {
    companion object {
        /** 空快照：尚无任何一次裁切查询。 */
        val Empty: FitState = FitState(null, 0L)
    }
}

/** 事件封闭集合：裁切 / 复位，输入收口在 [CoverfitHost]。 */
sealed interface CoverfitEvent {

    /** 按查询参数裁决一次裁切。 */
    data class Fit(val query: CropQuery) : CoverfitEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : CoverfitEvent
}

/** 处置标记：COVER 裁切填满；CONTAIN 整图装入；PLAIN 常规；EMPTY 空快照；FAILED 脏数据。 */
enum class CoverfitMark {
    PLAIN,
    COVER,
    CONTAIN,
    EMPTY,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class CoverfitStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 边长下限：正整数。 */
const val MIN_SIDE: Int = 1

/** 边长上限：防御性钳位，越界按非法输入处理。 */
const val MAX_SIDE: Int = 100000

/** 千分比基数：缩放比 × 1000 的分母口径。 */
const val PER_MILLE: Int = 1000

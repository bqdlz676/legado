package io.legado.app.core.host.skeletonspec

/**
 * 骨架屏页面类型：详情 / 书架 / 搜索。
 *
 * 三类页面的块布局与圆角口径不同，视觉层按类型取固定块列表，不得混用。
 */
enum class SpecPageKind {

    Detail,
    Shelf,
    Search,
}

/**
 * 一块骨架占位：左上角坐标、宽高、圆角半径，全部为非负整数。
 *
 * @param x 块左上角横坐标（画布内整数像素）
 * @param y 块左上角纵坐标
 * @param w 块宽度；必须大于 0
 * @param h 块高度；必须大于 0
 * @param radius 圆角半径；0 表示直角
 */
data class SpecBlock(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val radius: Int,
)

/**
 * 骨架规格只读快照：页面类型码、块数、统一圆角、块列表、回执时刻。
 *
 * @param kindCode 页面类型码（detail / shelf / search）；空闲态为空串
 * @param blockCount 当前生效块数
 * @param cornerRadius 页面统一圆角半径
 * @param blocks 生效块的只读列表；坐标与尺寸全为整数
 * @param nowMs 回执时刻入参；本包不读系统钟，只原样留痕
 */
data class SpecState(
    val kindCode: String,
    val blockCount: Int,
    val cornerRadius: Int,
    val blocks: List<SpecBlock>,
    val nowMs: Long,
)

/**
 * 骨架规格装配状态机输入事件封闭集合。
 *
 * 视觉层只把页面类型与画布宽度翻译成这些事件；块坐标、圆角口径全部收口在
 * [SkeletonspecHost]，渲染层不得自行拼骨架块。
 */
sealed interface SpecEvent {

    /** 按枚举类型装配固定块列表。 */
    data class Configure(
        val kind: SpecPageKind,
        val nowMs: Long,
    ) : SpecEvent

    /** 按原始类型码装配；未登记的码进入 Failed。 */
    data class ConfigureRaw(
        val code: String,
        val nowMs: Long,
    ) : SpecEvent

    /** 窄屏裁剪：裁掉右边界超出画布宽度的块；裁掉块数大于 0 落 Degraded。 */
    data class Narrow(
        val width: Int,
        val nowMs: Long,
    ) : SpecEvent

    /** 复位：回到空闲态；累计统计不清零。 */
    data object Reset : SpecEvent
}

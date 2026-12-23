package io.legado.app.core.host.searchshelf

/**
 * 架上已归位书目：按入架顺序占格，坐标由顺序下标除以列数得出。
 *
 * @param bookId 书目唯一标识；归架与命中对账的主键
 * @param title 书目标题；仅留痕展示，不参与坐标计算
 */
data class ShelfPlacement(
    val bookId: String,
    val title: String,
)

/**
 * 一次搜索命中；未在架上时标题可由上游补全，缺省为空串。
 *
 * @param bookId 书目唯一标识
 * @param title 书目标题；未在架上时允许为空串
 */
data class ShelfHit(
    val bookId: String,
    val title: String,
)

/**
 * 归架坐标结果：命中书在书架上的行列位置，未在架上给负坐标与导入标记。
 *
 * @param bookId 书目唯一标识
 * @param title 书目标题
 * @param row 行下标；未在架上为 -1
 * @param col 列下标；未在架上为 -1
 * @param mounted 是否已在架上
 * @param needImport 未在架上时的「需先导入」标记
 */
data class ShelfAssign(
    val bookId: String,
    val title: String,
    val row: Int,
    val col: Int,
    val mounted: Boolean,
    val needImport: Boolean,
)

/**
 * 归架只读快照：列数、逐条坐标结果、在架数、待导入数。
 *
 * @param columns 书架每行列数；恒为正整数
 * @param assignments 命中书的坐标序列，顺序与命中回执一致
 * @param mountedCount 已在架条数
 * @param pendingCount 需先导入条数
 */
data class ShelfState(
    val columns: Int,
    val assignments: List<ShelfAssign>,
    val mountedCount: Int,
    val pendingCount: Int,
)

/**
 * 归架状态机输入事件封闭集合。
 *
 * 视觉层只把布局、架上清单与命中回执翻译成这些事件；行列坐标计算与导入标记
 * 全部收口在 [SearchshelfHost]，渲染层不得自行推算书架位置。
 */
sealed interface ShelfEvent {

    /** 设定每行列数；非正整数被拦截。 */
    data class Layout(
        val columns: Int,
    ) : ShelfEvent

    /** 装载架上已归位书目清单；重复 bookId 计重复并保留首次下标。 */
    data class Place(
        val placements: List<ShelfPlacement>,
    ) : ShelfEvent

    /** 装载本次搜索命中清单；逐条对账坐标。 */
    data class Hit(
        val hits: List<ShelfHit>,
    ) : ShelfEvent

    /** 清空布局、架上清单与命中结果。 */
    data object Clear : ShelfEvent

    /** 复位：回到初始空态；累计统计不清零。 */
    data object Reset : ShelfEvent
}

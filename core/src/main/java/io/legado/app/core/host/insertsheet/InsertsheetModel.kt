package io.legado.app.core.host.insertsheet

/**
 * 书中夹页定位模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 *
 * 几何口径全部为整数：纵向位置按书高比例取整，脊向槽宽按书厚均分取整，
 * 伸出宽度只比较封皮外沿，不引入浮点。
 */

/**
 * 一张夹页定位后的只读结果：夹紧后索引、脊向槽位、纵向位置与越封皮判定。
 *
 * @property index 夹紧后的夹页索引（0 起）。
 * @property edgeX 夹页在书脊方向的槽位起点（书厚均摊到各槽的整数累加）。
 * @property verticalY 夹页距书顶的纵向位置（按书高与索引比例取整）。
 * @property slotThickness 每槽分摊的脊向厚度（书厚 / 夹页数，整除）。
 * @property protrudeWidth 夹页越过封皮外沿的宽度；未越封皮记 0。
 * @property beyondCover 是否越过封皮外沿。
 * @property clamped 索引是否经过越界夹紧。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class SheetOut(
    val index: Int,
    val edgeX: Int,
    val verticalY: Int,
    val slotThickness: Int,
    val protrudeWidth: Int,
    val beyondCover: Boolean,
    val clamped: Boolean,
    val nowMs: Long,
)

/**
 * 夹页定位状态机输入事件封闭集合。
 *
 * 视觉层只把夹页索引、夹页数、书厚与封皮探出量翻译成这些事件；夹紧口径
 * 与几何计算收口在 [InsertsheetHost]，渲染层不得自行裁位置。
 */
sealed interface SheetEvent {

    /** 上报一次夹页定位：索引、夹页数、书厚、书高、夹页探出、封皮探出。 */
    data class Place(
        val index: Int,
        val totalSheets: Int,
        val bookThickness: Int,
        val bookHeight: Int,
        val sheetProtrude: Int,
        val coverOverhang: Int,
        val nowMs: Long,
    ) : SheetEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : SheetEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SheetStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

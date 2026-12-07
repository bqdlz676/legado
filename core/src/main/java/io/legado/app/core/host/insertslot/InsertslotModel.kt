package io.legado.app.core.host.insertslot

/**
 * 夹页槽位容限模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 *
 * 容限口径全部为整数：容量按书脊厚除以单页厚整除，均摊槽厚按书脊厚除以
 * 份数整除，抽出建议索引从容量位起向后排列。
 */

/**
 * 槽位容限只读结果：请求份数、可夹容量、均摊槽厚、是否同时夹入、溢出数与建议抽出索引。
 *
 * @property requested 请求夹入的夹页数量。
 * @property capacity 书脊厚按单页厚可容纳的份数（整除）。
 * @property slotThickness 书脊厚按请求份数均摊到每份的厚度（整除）。
 * @property fits 请求份数是否不超过容量。
 * @property overflow 超出容量的份数；未溢出记 0。
 * @property removable 建议抽出的末尾索引；未溢出为空表。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class SlotOut(
    val requested: Int,
    val capacity: Int,
    val slotThickness: Int,
    val fits: Boolean,
    val overflow: Int,
    val removable: List<Int>,
    val nowMs: Long,
)

/**
 * 槽位容限状态机输入事件封闭集合。
 *
 * 视觉层只把夹页数量、书脊厚与单页厚翻译成这些事件；容限口径与抽出建议
 * 收口在 [InsertslotHost]，渲染层不得自行估容量。
 */
sealed interface SlotEvent {

    /** 上报一次槽位规划：夹页数、书脊厚、单页厚。 */
    data class Plan(
        val sheetCount: Int,
        val spineThickness: Int,
        val sheetThickness: Int,
        val nowMs: Long,
    ) : SlotEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : SlotEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SlotStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

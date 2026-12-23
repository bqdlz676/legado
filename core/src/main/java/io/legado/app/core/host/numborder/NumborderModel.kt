package io.legado.app.core.host.numborder

/**
 * 编号排序边界模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：新编号与其排序键对照已排序列表，给出比较结果、是否需重排与建议插入位置；
 * 排序键与编号均须非负，非法进 Failed，不臆造顺序。
 */

/** 已在册条目：编号与其排序键，按键升序、同键按编号升序维护。 */
data class BorderEntry(
    val number: Int,
    val key: Int,
)

/**
 * 排序边界只读快照。
 *
 * @property number 新编号。
 * @property key 新排序键。
 * @property insertIndex 建议插入位置，0..在册条数。
 * @property relationCode 与前驱比较：-1 排在最前，0 同键或列表为空，1 跟在前驱之后。
 * @property needReorder 同键分组内编号次序是否倒挂、需重排。
 * @property neighborNumber 前驱编号；无前驱时为 0。
 * @property neighborKey 前驱排序键；无前驱时为 0。
 * @property existingCount 插入前在册条数。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class BorderState(
    val number: Int,
    val key: Int,
    val insertIndex: Int,
    val relationCode: Int,
    val needReorder: Boolean,
    val neighborNumber: Int,
    val neighborKey: Int,
    val existingCount: Int,
    val reason: String,
)

/** 处置标记：OK 顺序就位；TIE 同键且次序保持；REORDER 同键倒挂需重排；INVALID 入参非法。 */
enum class BorderMark {

    OK,
    TIE,
    REORDER,
    INVALID,
}

/**
 * 排序状态机输入事件封闭集合。
 *
 * 视觉层只把「新编号落册 / 复位」翻译成这些事件；比较与插入位置公式全部收口在
 * [NumborderHost]，外部不得就地排序。
 */
sealed interface BorderEvent {

    /** 登记一个新编号并给出边界结论；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Place(
        val number: Int,
        val key: Int,
        val nowMs: Long,
    ) : BorderEvent

    /** 复位：清空在册列表回到初始态；累计统计不清零。 */
    data object Reset : BorderEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BorderStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

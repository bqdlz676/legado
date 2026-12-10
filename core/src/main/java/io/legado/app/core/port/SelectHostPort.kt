package io.legado.app.core.port

/**
 * 选区宿主端口（FU-302）。
 *
 * 为什么需要它：阅读页文字选区需要把「选区范围 + 两端手柄位置」作为不可变状态交给
 * 功能侧；手柄是平台视图对象，直写会让纯 JVM 单测起图形环境。本端口只暴露选区状态
 * 与范围操作。
 *
 * 手势冲突裁决（优先级从高到低，冻结在 [Companion]）：
 *  **长按优先 > 掀角 > 缩放**。同一触点同时命中多类手势时，按该顺序取最高优先级者，
 *  低优先级手势本次不响应；[Companion.CONFLICT_ORDER] 即从高到低的优先级序列，
 *  测试据此断言顺序与常量大小关系。
 *
 * 损坏口径：选区状态读取到不一致数据时，[snapshot] 返回空选区态，[alertCode]
 * 留非空告警码，不外抛异常。
 *
 * 单位与参数顺序：
 *  - [selectRange] 入参顺序固定为 `range`；
 *  - [SelectHostRange.start] / [SelectHostRange.end] 为章节内字符下标，区间语义含两端；
 *  - [SelectHandle.x] / [SelectHandle.y] 为页面内坐标。
 *
 * 命名并存（R5）：同包 [NoteEntryPort] 已占用 `SelectionRange`（带 `crossPage`），
 * 另一包 `core.text.layout.selection` 已有 `SelectRange`；本端口选区范围件挂
 * `SelectHostRange` 名并存，不改动任何既有件。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface SelectHostPort {

    /** 当前选区状态快照；不一致时返回空选区态。 */
    fun snapshot(): SelectHostState

    /** 把选区设为 [range]；入参顺序固定为 `range`。 */
    fun selectRange(range: SelectHostRange)

    /** 清空选区；清空后 [snapshot] 返回空范围态。 */
    fun clearSelection()

    /** 最近一次状态读取留下的告警码；健康返回 `null`。 */
    fun alertCode(): String?

    /** 优先级与告警码约定：端口与实现 / 测试共用同一套字面量。 */
    companion object {
        /** 手势优先级：长按（最高）。 */
        const val PRIORITY_LONG_PRESS: Int = 3

        /** 手势优先级：掀角（次高）。 */
        const val PRIORITY_CORNER_LIFT: Int = 2

        /** 手势优先级：缩放（最低）。 */
        const val PRIORITY_ZOOM: Int = 1

        /** 冲突裁决顺序：下标 0 为最高优先级，即 长按 > 掀角 > 缩放。 */
        val CONFLICT_ORDER: List<Int> = listOf(
            PRIORITY_LONG_PRESS,
            PRIORITY_CORNER_LIFT,
            PRIORITY_ZOOM,
        )

        /** 选区范围与手柄位置不一致，已收敛为空选区。 */
        const val ALERT_RANGE_CORRUPT: String = "SELECT_RANGE_CORRUPT"
    }
}

/**
 * 文字选区范围。
 *
 * @property start 选区起始字符下标（章节内）。
 * @property end 选区结束字符下标（章节内）。
 */
data class SelectHostRange(
    val start: Int,
    val end: Int,
)

/**
 * 选区手柄位置。
 *
 * @property index 手柄序号：0 为起始端，1 为结束端。
 * @property x 页面内横向坐标。
 * @property y 页面内纵向坐标。
 */
data class SelectHandle(
    val index: Int,
    val x: Float,
    val y: Float,
)

/**
 * 选区宿主不可变状态。
 *
 * @property range 当前选区范围。
 * @property handles 两端手柄位置；空选区时可为空列表。
 */
data class SelectHostState(
    val range: SelectHostRange,
    val handles: List<SelectHandle>,
)

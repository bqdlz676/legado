package io.legado.app.core.a2.window2

/**
 * window2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「空窗补位、越界事件裁切、区间非法」这类兜底路径。
 */
enum class WindowMark2 {
    /** 正常落窗 / 计数，无兜底痕迹。 */
    PLAIN,

    /** 推定态：布局内无事件的空桶被补位进序列，空缺为推定而非实测。 */
    ASSUMED,

    /** 钳制态：事件落在整体布局区间之外被裁切丢弃；窗口跨度超硬顶夹回上限。 */
    CLAMPED,

    /** 非法输入态：起点晚于终点、跨度 / 步长非正、事件时刻为负；不出桶。 */
    INVALID,
}

/** 对齐口径：不对齐 / 按日对齐 / 按周对齐（周一起算）。 */
enum class WindowAlign2 {
    NONE,
    DAY,
    WEEK,
}

/** 窗口形态：固定窗等长平铺；滑动窗按步长平移、彼此可重叠。 */
enum class WindowMode2 {
    FIXED,
    SLIDING,
}

/**
 * 窗口半开区间回执 [start, end)。
 *
 * @param start 区间起（含）
 * @param end 区间止（不含）
 * @param mark 区间标记
 */
data class WindowSeg2(
    val start: Long,
    val end: Long,
    val mark: WindowMark2,
)

/**
 * 布局回执：一批相邻 / 滑动窗口区间 + 布局总态。
 *
 * @param segs 窗口区间序列
 * @param mark 布局总态：区间非法 INVALID；跨度兜底 CLAMPED；其余 PLAIN
 */
data class WindowLayout2(
    val segs: List<WindowSeg2>,
    val mark: WindowMark2,
)

/**
 * 聚合桶回执。
 *
 * @param index 桶序号（0 起）
 * @param start 桶起（含）
 * @param end 桶止（不含）
 * @param count 落入事件数
 * @param empty 是否为空桶（count=0，补位入列）
 * @param mark 桶标记
 */
data class WindowBucket2(
    val index: Int,
    val start: Long,
    val end: Long,
    val count: Int,
    val empty: Boolean,
    val mark: WindowMark2,
)

/**
 * 聚合批量回执。
 *
 * @param buckets 各窗口计数桶
 * @param paddedEmpty 补位空桶数
 * @param droppedCount 落在布局整体区间之外被裁切的事件数
 * @param mark 回执总态：输入非法 INVALID；含补位空桶 ASSUMED；含越界裁切 CLAMPED；其余 PLAIN
 */
data class WindowAggregate2(
    val buckets: List<WindowBucket2>,
    val paddedEmpty: Int,
    val droppedCount: Int,
    val mark: WindowMark2,
)

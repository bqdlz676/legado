package io.legado.app.core.timeline.compress

/**
 * 密度压缩结果数据模型（纯 JVM，封闭状态互斥，禁 `null` 出层）。
 *
 * 为什么独立成件：聚簇器与预算裁剪器共用同一套结果 / 留痕结构，避免两处各写一份压缩率
 * 口径。压缩率是可回源的留痕字段，不是顺手算的展示值。
 */

/**
 * 一个时间簇（不可变纯数据）。
 *
 * @param firstId 簇内最靠左（x 最小）点的 id，强制保留
 * @param lastId 簇内最靠右（x 最大）点的 id，强制保留
 * @param keptIds 簇内最终保留的点 id，按簇内 x 升序；含首尾与全部万众目事件
 * @param headlineIds 簇内万众目事件 id，按 x 升序，便于上层单独描出
 * @param memberCount 簇内原始成员点数（含被丢弃者），用于密度留痕
 */
data class TimelineCluster(
    val firstId: String,
    val lastId: String,
    val keptIds: List<String>,
    val headlineIds: List<String>,
    val memberCount: Int,
)

/**
 * 压缩留痕报表（不可变纯数据）。
 *
 * @param inputCount 原始点数
 * @param keptCount 全部簇保留点数（跨簇不重复计数）
 * @param droppedCount 被压缩掉的点数 = inputCount - keptCount
 * @param clusterCount 簇数
 * @param ratio 压缩率 = droppedCount / inputCount；inputCount 为 0 时恒 0.0，不除零
 */
data class CompressionReport(
    val inputCount: Int,
    val keptCount: Int,
    val droppedCount: Int,
    val clusterCount: Int,
    val ratio: Double,
)

/**
 * 压缩封闭结果：成功 / 空输入 / 非法参数，三态互斥。
 */
sealed interface CompressResult {

    /**
     * 成功：已聚簇并完成簇内取舍，报表与簇清单对应一致。
     *
     * @param clusters 簇清单，按各簇首点 x 升序
     * @param report 压缩留痕报表
     */
    data class Success(
        val clusters: List<TimelineCluster>,
        val report: CompressionReport,
    ) : CompressResult

    /**
     * 空输入：点表为空；出空结果而非崩溃。
     *
     * @param reason 原因短句（中文）
     */
    data class Empty(val reason: String) : CompressResult

    /**
     * 非法参数：空 id、重复 id、间距门槛负数等；逐条列出坏 id。
     *
     * @param reason 非法原因短句（中文）
     * @param badIds 命中问题的点 id 清单（去重后字典序；门槛非法时为空）
     */
    data class Invalid(val reason: String, val badIds: List<String>) : CompressResult
}

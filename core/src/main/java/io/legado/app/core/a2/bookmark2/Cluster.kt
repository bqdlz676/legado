package io.legado.app.core.a2.bookmark2

/**
 * 待聚类的书签点位。
 *
 * @param id 书签标识
 * @param offset 书签在全文中的偏移
 */
data class ClusterPoint(
    val id: String,
    val offset: Int,
)

/**
 * 聚类结果组。
 *
 * @param firstOffset 组内最靠前偏移
 * @param lastOffset 组内最靠后偏移
 * @param memberIds 组成员书签标识，按偏移次序排列
 * @param merged 组内多于一个书签；单点组不标合并
 */
data class ClusterGroup(
    val firstOffset: Int,
    val lastOffset: Int,
    val memberIds: List<String>,
    val merged: Boolean,
)

/**
 * 相邻书签聚类：间距小于阈值的书签并入同一组。
 *
 * 为什么按间距聚类而不是按章节：同一段落内打的多条批注往往指向同一关注点，
 * 翻页时应当收成一个入口；跨章节即使偏移数字接近，也是两处不同内容，
 * 不能合并。章节归属由上层传入点位，本层只看偏移间距。
 */
object Cluster {

    /**
     * 合并间距阈值（字数）：组内相邻书签间距小于此值即并入同组。
     *
     * 为什么取 120：一段中文正文通常 80–150 字，同一视觉段落内的多处批注
     * 多半指向同一关注点；间距超过一段，阅读位置已明显分开，强行合并会把
     * 两处不同批注糊成一条。阈值随排版段长口径调整时只改这里。
     */
    const val MERGE_DISTANCE: Int = 120

    /**
     * 对书签点位聚类。
     *
     * @param points 任意次序传入的点位；内部按偏移排序后再分组
     */
    fun cluster(points: List<ClusterPoint>): List<ClusterGroup> {
        val sorted = points.sortedBy { it.offset }
        val groups = mutableListOf<ClusterGroup>()
        var buffer = mutableListOf<ClusterPoint>()

        for (point in sorted) {
            if (buffer.isEmpty()) {
                buffer.add(point)
                continue
            }
            val gap = point.offset - buffer.last().offset
            if (gap < MERGE_DISTANCE) {
                buffer.add(point)
            } else {
                groups.add(toGroup(buffer))
                buffer = mutableListOf(point)
            }
        }
        if (buffer.isNotEmpty()) groups.add(toGroup(buffer))

        return groups
    }

    /** 把缓冲点位落成不可变组；单点位组 merged 为 false。 */
    private fun toGroup(buffer: List<ClusterPoint>): ClusterGroup {
        return ClusterGroup(
            firstOffset = buffer.first().offset,
            lastOffset = buffer.last().offset,
            memberIds = buffer.map { it.id },
            merged = buffer.size > 1,
        )
    }
}

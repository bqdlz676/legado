package io.legado.app.core.peoplegraph.labelrank

/**
 * 标签避让规则常量与纯判定（重叠矩形、优先级排序、避让方位集中一处）。
 *
 * 为什么规则单列：重叠口径与排序键在校验、处理器、测试三侧同引；
 * 散落各处会出现两处判定漂移，故收成单一来源。
 */
object LabelRule {

    /**
     * 重叠容差：矩形间距小于该值视为重叠。
     * 浮点容差 1e-3f：页面坐标单位下该间距肉眼不可辨，避免浮点尾差把贴边误判成重叠。
     */
    const val OVERLAP_EPSILON: Float = 1e-3f

    /** 避让方位间距：候选槽位相对原位的外推距离；不取随机偏移，方位固定可复现。 */
    private const val SLOT_GAP: Float = 2f

    /**
     * AABB 矩形相交判定：两矩形在 x、y 两轴投影都重叠即判重叠。
     * 为什么双向夹逼：单边比较会把贴边／反向矩形漏判；epsilon 收口浮点尾差。
     */
    fun overlaps(a: LabelEntry, b: LabelEntry, epsilon: Float = OVERLAP_EPSILON): Boolean {
        val overlapX = a.x < b.x + b.width - epsilon && a.x + a.width > b.x + epsilon
        val overlapY = a.y < b.y + b.height - epsilon && a.y + a.height > b.y + epsilon
        return overlapX && overlapY
    }

    /**
     * 避让排序键：优先级降序（大者先占位）；同优先级按标识字典序升序兜底。
     * 为什么加字典序兜底：纯优先级排序在并列时结果不稳，补一个确定次序保证可复现。
     */
    fun rankOrder(a: LabelEntry, b: LabelEntry): Int =
        when {
            a.priority != b.priority -> b.priority - a.priority
            else -> a.labelId.compareTo(b.labelId)
        }

    /**
     * 确定性避让槽位：原位之外依次试 上／下／左／右 四个方位外推。
     * 为什么固定四向：避让只需要一个不重叠的邻近位；随机方位会破坏可复现性，
     * 黄金角／螺旋偏移留给力导向包，本包不引入随机源。
     */
    fun shiftSlots(entry: LabelEntry): List<Pair<Float, Float>> = listOf(
        0f to -(entry.height + SLOT_GAP), // 上
        0f to (entry.height + SLOT_GAP), // 下
        -(entry.width + SLOT_GAP) to 0f, // 左
        (entry.width + SLOT_GAP) to 0f, // 右
    )
}

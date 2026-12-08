package io.legado.app.core.quoteshare.clip

/**
 * 选区重叠守卫：新选区与任一已占用区间重叠即拒绝。
 * 区间按左闭右开判定；不重叠则原样返回新区间。
 */
object ClipOverlapGuard {

    fun check(range: ClipRange, reserved: List<ClipRange>): ClipRange? {
        // 自身非法区间直接拒绝，避免后续切出空片段或反向区间。
        if (!range.isValid()) return null
        for (other in reserved) {
            if (!other.isValid()) continue
            // 左闭右开重叠判定：start < other.end && other.start < end；端点相接不算重叠。
            if (range.start < other.end && other.start < range.end) return null
        }
        return range
    }
}

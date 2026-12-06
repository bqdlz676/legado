package io.legado.app.core.lock.gesture.pattern

/**
 * 点序原始输入与归一化快照（W625）。
 *
 * 〔本件定位〕把界面层采到的原始编号列表收口成不可变快照：越界钳制、相邻重复折叠，
 * 并留痕钳制次数与折叠次数；规则校验只消费归一化结果，不重复清洗。
 */
data class PatternSequence(

    /** 归一化后的点号序列（1..9，相邻重复已折叠）。 */
    val dots: List<Int>,

    /** 原始输入中被钳制的点号个数；供结论留痕，不参与合法性裁决。 */
    val clampedCount: Int,

    /** 相邻重复被折叠掉的点号个数；供结论留痕。 */
    val collapsedCount: Int,
) {
    companion object {

        /**
         * 归一化：先逐点钳制到 1..9，再折叠与前一点相同的相邻重复。
         * 〔为何先钳后折〕若先折叠再钳制，越界值可能被误判为与合法值相邻重复而漏折；
         * 顺序固定为先钳后折，边界口径可回源。
         */
        fun normalize(raw: List<Int>): PatternSequence {
            var clamped = 0
            val clampedList = raw.map {
                val c = PatternPoint.clamp(it)
                if (c != it) clamped += 1
                c
            }
            var collapsed = 0
            val folded = mutableListOf<Int>()
            for (dot in clampedList) {
                if (folded.isNotEmpty() && folded.last() == dot) {
                    // 相邻重复：连线在同一点上不产生新节点，折叠而非判非法
                    collapsed += 1
                } else {
                    folded.add(dot)
                }
            }
            return PatternSequence(folded, clamped, collapsed)
        }
    }
}

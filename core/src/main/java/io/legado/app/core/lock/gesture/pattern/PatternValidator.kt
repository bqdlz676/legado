package io.legado.app.core.lock.gesture.pattern

/**
 * 手势点序校验器（W625 · 纯 JVM 纯函数）。
 *
 * 〔职责边界·冻结〕本件只判点序合法性与强度：不读系统时钟、不存已设手势、不做与
 * 已存手势的比对（比对归接线层）；不抛异常，边界输入走钳制与非法结论。
 *
 * 〔规则口径·冻结〕
 * 1. 空序列非法：没有任何节点构不成手势。
 * 2. 非相邻的重复点非法：九点手势一经离开不能回点；相邻重复已在归一化折叠。
 * 3. 跨点连线若穿过中间点，中间点必须已在前置序列中选中，否则非法。
 * 4. 点数 < [PatternPoint.MIN_STRONG_LENGTH] 判弱而非非法：
 *    〔为何不足 4 点判弱〕3×3 共九点，少于 4 点的组合空间仅 9×8×7=504 种，
 *    肩窥与穷举成本过低；但短手势本身不是错误操作，故落弱档提示补长，不按非法拒绝。
 */
object PatternValidator {

    /** 校验入口：原始编号列表 → 封闭结论；确定性，同输入两次结论一致。 */
    fun validate(raw: List<Int>): PatternVerdict {
        val seq = PatternSequence.normalize(raw)
        val dots = seq.dots

        if (dots.isEmpty()) {
            return PatternVerdict.Invalid(
                reason = "点序为空：没有任何节点，构不成手势",
                dots = emptyList(),
            )
        }

        // 规则 2：非相邻重复点——归一化已折叠相邻重复，此处再查出现两次及以上的点。
        val seen = mutableSetOf<Int>()
        for (dot in dots) {
            if (!seen.add(dot)) {
                return PatternVerdict.Invalid(
                    reason = "点 $dot 在序列中重复出现：九点手势离开后不能回点",
                    dots = dots,
                )
            }
        }

        // 规则 3：逐段检查跨点中间点是否已在前置序列选中。
        for (i in 1 until dots.size) {
            val prev = dots[i - 1]
            val curr = dots[i]
            val middle = PatternPoint.middleBetween(prev, curr)
            if (middle != null && middle !in dots.subList(0, i)) {
                return PatternVerdict.Invalid(
                    reason = "连线 $prev→$curr 穿过中间点 $middle，该点尚未选中，须先经过",
                    dots = dots,
                )
            }
        }

        // 规则 4：强度分档；不足 4 点判弱并留原因，合法但提示补长。
        return if (dots.size < PatternPoint.MIN_STRONG_LENGTH) {
            val weakReason = "点数 ${dots.size} 少于 ${PatternPoint.MIN_STRONG_LENGTH} 点：组合空间过小，判弱手势"
            PatternVerdict.Valid(
                reason = "点序合法，强度为弱：$weakReason",
                dots = dots,
                strength = PatternVerdict.Strength.WEAK,
                weakReason = weakReason,
                clampedCount = seq.clampedCount,
                collapsedCount = seq.collapsedCount,
            )
        } else {
            PatternVerdict.Valid(
                reason = "点序合法，强度为强",
                dots = dots,
                strength = PatternVerdict.Strength.STRONG,
                weakReason = null,
                clampedCount = seq.clampedCount,
                collapsedCount = seq.collapsedCount,
            )
        }
    }
}

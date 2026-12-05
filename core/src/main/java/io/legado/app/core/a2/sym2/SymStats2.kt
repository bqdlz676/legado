package io.legado.app.core.a2.sym2

/**
 * 符号表画像只读快照。
 *
 * 为什么按动作分项计数：上层要对账「压了几层、声明 / 引用各几次、遮蔽 / 重名 /
 * 未声明各几处」，混在一个符号总数里无法定位是哪一步兜底。
 *
 * @param scopeCount 压入作用域次数
 * @param declaredCount 声明调用次数
 * @param referenceCount 引用解析次数
 * @param shadowedCount 内层声明遮蔽外层同名符号的次数
 * @param redeclaredCount 同层重名冲突次数
 * @param unresolvedCount 引用未声明次数
 * @param assumedCount 推定态回执个数
 * @param clampedCount 钳制态回执个数
 * @param invalidCount 非法态回执个数
 */
data class SymStats2(
    val scopeCount: Int,
    val declaredCount: Int,
    val referenceCount: Int,
    val shadowedCount: Int,
    val redeclaredCount: Int,
    val unresolvedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: SymStats2 = SymStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            scopeCount: Int,
            declaredCount: Int,
            referenceCount: Int,
            shadowedCount: Int,
            redeclaredCount: Int,
            unresolvedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): SymStats2 = SymStats2(
            scopeCount = scopeCount,
            declaredCount = declaredCount,
            referenceCount = referenceCount,
            shadowedCount = shadowedCount,
            redeclaredCount = redeclaredCount,
            unresolvedCount = unresolvedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：声明与引用回执就地递增，取 [snapshot] 冻结一帧上报。
 * 仅符号表内核私有持有，不构成模块级可变全局。
 */
class SymStats2Recorder {

    private var scopeCount = 0
    private var declaredCount = 0
    private var referenceCount = 0
    private var shadowedCount = 0
    private var redeclaredCount = 0
    private var unresolvedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次压栈。 */
    fun recordPushScope() {
        scopeCount++
    }

    /** 上报一次声明回执。 */
    fun recordDeclare(mark: SymMark2, shadowed: Boolean, redeclared: Boolean) {
        declaredCount++
        if (shadowed) shadowedCount++
        if (redeclared) redeclaredCount++
        when (mark) {
            SymMark2.PLAIN -> Unit
            SymMark2.ASSUMED -> assumedCount++
            SymMark2.CLAMPED -> clampedCount++
            SymMark2.INVALID -> invalidCount++
        }
    }

    /** 上报一次引用解析回执。 */
    fun recordResolve(mark: SymMark2, unresolved: Boolean) {
        referenceCount++
        if (unresolved) unresolvedCount++
        when (mark) {
            SymMark2.PLAIN -> Unit
            SymMark2.ASSUMED -> assumedCount++
            SymMark2.CLAMPED -> clampedCount++
            SymMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SymStats2 = SymStats2.snapshot(
        scopeCount = scopeCount,
        declaredCount = declaredCount,
        referenceCount = referenceCount,
        shadowedCount = shadowedCount,
        redeclaredCount = redeclaredCount,
        unresolvedCount = unresolvedCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}

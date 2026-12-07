package io.legado.app.core.host.ashblank

/**
 * 兜底输入分类。
 * 六类边界各占一档：空容积、零孔、负孔数、全 NaN、极巨、极微；NORMAL 为正常入参。
 * 分类顺序在 Host 内写死，先判 NaN，再判量级，最后判符号与零值，避免一类输入被多档重复认领。
 */
enum class AshBlankKind {
    NORMAL,
    EMPTY_VOLUME,
    ZERO_HOLES,
    NEGATIVE_HOLES,
    ALL_NAN,
    HUGE,
    TINY
}

/** 兜底错误码：与分类一一对应，便于按档统计触发频次。 */
enum class AshBlankError {
    OK,
    FALLBACK_VOLUME,
    FALLBACK_HOLES_ZERO,
    FALLBACK_HOLES_NEG,
    FALLBACK_NAN,
    FALLBACK_HUGE,
    FALLBACK_TINY
}

/**
 * 恢复力度：标明兜底对原值的处置方式。
 * REPLACED 为整项换安全缺省；CLAMPED 为压到安全上限；LIFTED 为抬到下限；
 * KEPT 为原值保留（正常档与零孔这类只标记不改数值的情形）。
 */
enum class RecoveryLevel {
    KEPT,
    REPLACED,
    CLAMPED,
    LIFTED
}

/**
 * 兜底输入。孔数用 Double 承载，是为了识别 NaN 孔数；落快照时再收敛为非负整数。
 */
data class AshBlankInput(
    val volume: Double,
    val holeDiameter: Double,
    val holeCount: Double
)

/**
 * 兜底快照：所有字段恒为有限值，孔数恒为非负整数；
 * kind 标出命中的边界档，errorCode 给上层回退口径，level 标明恢复力度，
 * note 写明处置原因。对象本身恒为非空。
 */
data class AshBlankSnapshot(
    val volume: Double,
    val holeDiameter: Double,
    val holeCount: Int,
    val kind: AshBlankKind,
    val errorCode: AshBlankError,
    val level: RecoveryLevel,
    val note: String
)

/** 兜底常量：安全缺省与量级阈值集中在此，阈值注释标明适用条件。 */
internal object AshBlankConst {
    /** 非法容积回退缺省：取 1.0 立方当量，保证下游几何公式有正基准可算。 */
    const val VOLUME_SAFE = 1.0

    /** 非法孔径回退缺省。 */
    const val DIA_SAFE = 1.0

    /** 非法孔数回退缺省：单孔，避免零孔与负孔把计算压成空集。 */
    const val HOLES_SAFE = 1

    /** 极巨阈值：任一度量达到该量级即判 HUGE，钳到安全档。 */
    const val HUGE_LIMIT = 1.0e300

    /** 极巨钳制目标：保留大尺度语义，但远离双精度上溢区。 */
    const val HUGE_CLAMP = 1.0e6

    /** 极微阈值：正数小于该量级判 TINY，抬到下限，防止下溢成零。 */
    const val TINY_FLOOR = 1.0e-300
}

/** 分类与收敛的纯辅助函数，Host 只负责按序判定与组装快照。 */
internal object AshBlankMath {

    /** 三个度量中是否出现 NaN；NaN 优先级最高，先于量级与符号判定。 */
    fun anyNaN(input: AshBlankInput): Boolean =
        input.volume.isNaN() || input.holeDiameter.isNaN() || input.holeCount.isNaN()

    /** 是否出现无穷或超极巨阈值；无穷按极巨同档钳制处理。 */
    fun anyHuge(input: AshBlankInput): Boolean =
        !input.volume.isFinite() || !input.holeDiameter.isFinite() ||
                !input.holeCount.isFinite() ||
                input.volume >= AshBlankConst.HUGE_LIMIT ||
                input.holeDiameter >= AshBlankConst.HUGE_LIMIT ||
                input.holeCount >= AshBlankConst.HUGE_LIMIT

    /** 是否出现正而极微的度量；只抬正值，负值走符号分支。 */
    fun anyTiny(input: AshBlankInput): Boolean =
        inTinyRange(input.volume) || inTinyRange(input.holeDiameter)

    private fun inTinyRange(x: Double): Boolean = x.isFinite() && x > 0.0 && x < AshBlankConst.TINY_FLOOR

    /** 孔数收敛为非负整数：合法正值取整，负数与 NaN 回退缺省。 */
    fun clampHoles(raw: Double): Int {
        if (!raw.isFinite() || raw < 0.0) return AshBlankConst.HOLES_SAFE
        val rounded = raw.toInt()
        return rounded.coerceAtLeast(0)
    }

    /** 分类档对应的恢复力度：档位与力度一一绑定，Host 不再自行推断。 */
    fun levelOf(kind: AshBlankKind): RecoveryLevel = when (kind) {
        AshBlankKind.NORMAL -> RecoveryLevel.KEPT
        AshBlankKind.ZERO_HOLES -> RecoveryLevel.KEPT
        AshBlankKind.EMPTY_VOLUME -> RecoveryLevel.REPLACED
        AshBlankKind.NEGATIVE_HOLES -> RecoveryLevel.REPLACED
        AshBlankKind.ALL_NAN -> RecoveryLevel.REPLACED
        AshBlankKind.HUGE -> RecoveryLevel.CLAMPED
        AshBlankKind.TINY -> RecoveryLevel.LIFTED
    }

    /** 分类档可读说明；展示层直接取用，不在各处重复写中文文案。 */
    fun describe(kind: AshBlankKind): String = when (kind) {
        AshBlankKind.NORMAL -> "输入在合法区间内"
        AshBlankKind.EMPTY_VOLUME -> "容积为空或孔径非正"
        AshBlankKind.ZERO_HOLES -> "孔数为零"
        AshBlankKind.NEGATIVE_HOLES -> "孔数为负"
        AshBlankKind.ALL_NAN -> "存在 NaN 度量"
        AshBlankKind.HUGE -> "度量极巨或为无穷"
        AshBlankKind.TINY -> "度量极微"
    }
}

package io.legado.app.core.host.kilnfirestep

// 统计层：只读快照，五段计数拆成具名字段，避免调用方按下标抠数组。

/**
 * 火候落阶快照：边界原样回传，五段计数、占比与序列派生量齐备。
 * 失败路径字段取默认零值，阶段名取低温兜底，全字段非 null。
 */
data class KilnfireStepStats(
    /** 判定码：对应 Model 错误码。 */
    val code: KilnfireStepCode = KilnfireStepCode.EMPTY,

    /** 四道温度边界，顺序与 Spec 一致。 */
    val boundary1: Double = 0.0,
    val boundary2: Double = 0.0,
    val boundary3: Double = 0.0,
    val boundary4: Double = 0.0,

    /** 末次样本落阶下标 0..4；无样本记 -1。 */
    val stageIndex: Int = -1,

    /** 末次样本阶段名；无样本记空串。 */
    val stageName: String = "",

    /** 首次样本落阶下标；无样本记 -1。 */
    val firstStageIndex: Int = -1,

    /** 样本总数。 */
    val sampleCount: Int = 0,

    /** 五段各自落阶计数，顺序与枚举下标一致。 */
    val countLow: Int = 0,
    val countMid: Int = 0,
    val countHigh: Int = 0,
    val countReduction: Int = 0,
    val countCooling: Int = 0,

    /** 五段各自占样本总数百分比 0..100，按计数分摊。 */
    val shareLow: Double = 0.0,
    val shareMid: Double = 0.0,
    val shareHigh: Double = 0.0,
    val shareReduction: Double = 0.0,
    val shareCooling: Double = 0.0,

    /** 相邻样本阶段发生切换的次数；单样本记 0。 */
    val transitionCount: Int = 0,

    /** 连续段数：切换次数加一，反映烧成曲线折返了几趟。 */
    val runCount: Int = 0,

    /** 样本最低温；无有限样本记 0。 */
    val minTemp: Double = 0.0,

    /** 样本最高温；无有限样本记 0。 */
    val maxTemp: Double = 0.0,

    /** 温区跨度：最高温减最低温。 */
    val tempSpan: Double = 0.0,

    /** 越界样本数：低于首道边界或高于末道边界的记录条数。 */
    val outOfRangeCount: Int = 0,

    /** 落阶路径：阶段名按样本顺序用箭头拼接，便于回看曲线走向。 */
    val sequenceLabel: String = "",

    /** 首末温度走向：升温 / 降温 / 持平，按首末样本比较。 */
    val directionLabel: String = "",

    /** 是否进入过还原段。 */
    val reachedReduction: Boolean = false,

    /** 是否进入过冷却段。 */
    val reachedCooling: Boolean = false,

    /** 高温段保持条数：主控段停留多久的粗口径。 */
    val highHoldCount: Int = 0,

    /** 低温段中点温度：首道边界与下限零温的中值。 */
    val lowMidpoint: Double = 0.0,

    /** 中温段中点温度。 */
    val midMidpoint: Double = 0.0,

    /** 高温段中点温度。 */
    val highMidpoint: Double = 0.0,

    /** 还原段中点温度。 */
    val reductionMidpoint: Double = 0.0,

    /** 样本平均温度：有限样本算术平均，供曲线重心对照。 */
    val averageTemp: Double = 0.0,

    /** 首末样本温差：末温减首温，正为升温、负为降温。 */
    val firstLastDelta: Double = 0.0,

    /** 边界对照表：四道边界拼成可读串，随快照一并回传。 */
    val boundaryTable: String = "",

    /** 落阶去重段数：样本经过几个不同阶段，折返重复不累计。 */
    val distinctStageCount: Int = 0,

    /** 是否到达过高温段。 */
    val reachedHigh: Boolean = false,

    /** 首末走向是否非降：末温不低于首温记 true。 */
    val isAscending: Boolean = false
) {

    /** 只读快照：自身不可变，直接回传保证幂等。 */
    fun snapshot(): KilnfireStepStats = this

    companion object {
        /** 空态默认件：供 Failed/Empty 路径回传，杜绝 null。 */
        val Empty: KilnfireStepStats = KilnfireStepStats()
    }
}

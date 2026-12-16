package io.legado.app.core.text.layout.thumb

/**
 * 缩略降级运行统计：四类标记次数、各档位生成数、条带总数、缓存键去重条数。
 *
 * 为什么统计与各计算器分离：记账点散在规格、切档、条带、缓存四处，集中收口避免
 * 各模块自报口径漂移；计数由对应回执回写，对外只暴露只读快照，回执不得就地改计数。
 */
class ThumbStats {

    private var _invalid = 0
    private var _clamped = 0
    private var _merged = 0
    private var _empty = 0
    private val _tierCounts = mutableMapOf<ThumbTier, Int>()
    private var _bandTotal = 0
    private val _keys = mutableSetOf<String>()

    /** 记录一笔规格：非法记 invalid，过小钳制记 clamped。 */
    fun recordSpec(spec: ThumbSpec) {
        if (spec.invalid) _invalid += 1
        if (spec.clamped) _clamped += 1
    }

    /** 记录一次切档：对应档位生成数 +1。 */
    fun recordTier(result: ThumbTierResult) {
        _tierCounts[result.tier] = (_tierCounts[result.tier] ?: 0) + 1
    }

    /** 记录一组条带：空页记 empty，发生合并记 merged，累计条带总数。 */
    fun recordBands(result: BandsResult) {
        if (result.empty) _empty += 1
        if (result.merged) _merged += 1
        _bandTotal += result.bands.size
    }

    /** 记录一条缓存键：null（非法）不入集合；同键重复只计一次。 */
    fun recordKey(key: String?) {
        if (key != null) _keys.add(key)
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): ThumbStatsSnapshot =
        ThumbStatsSnapshot(
            invalid = _invalid,
            clamped = _clamped,
            merged = _merged,
            empty = _empty,
            stripe = _tierCounts[ThumbTier.STRIPE] ?: 0,
            block = _tierCounts[ThumbTier.BLOCK] ?: 0,
            detail = _tierCounts[ThumbTier.DETAIL] ?: 0,
            bandTotal = _bandTotal,
            uniqueKeys = _keys.size,
        )
}

/**
 * 只读统计快照：口径与 [ThumbStats] 一一对应。
 *
 * @property invalid 规格非法次数
 * @property clamped 比例被下限钳制次数
 * @property merged 发生最小带合并的条带组数
 * @property empty 空页结构次数
 * @property stripe STRIPE 档生成数
 * @property block BLOCK 档生成数
 * @property detail DETAIL 档生成数
 * @property bandTotal 累计条带条数
 * @property uniqueKeys 去重后缓存键条数
 */
data class ThumbStatsSnapshot(
    val invalid: Int,
    val clamped: Int,
    val merged: Int,
    val empty: Int,
    val stripe: Int,
    val block: Int,
    val detail: Int,
    val bandTotal: Int,
    val uniqueKeys: Int,
)

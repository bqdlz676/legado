package io.legado.app.core.a2.hash2

/**
 * 指纹内核画像只读快照。
 *
 * 为什么用不可变快照：散列调用与分段在链路里持续累加，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param fnvCount FNV 散列调用次数
 * @param murmurCount Murmur 散列调用次数
 * @param segmentCount 分段指纹条目数
 * @param groupCount 碰撞分组数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 越界钳制条数
 * @param invalidCount 非法条目条数
 */
data class HashStats2(
    val rounds: Int,
    val fnvCount: Int,
    val murmurCount: Int,
    val segmentCount: Int,
    val groupCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: HashStats2 = HashStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧；本层只计数，散列归 [Fnv1a2] / [Murmur2]。 */
class HashStats2Recorder {

    private var rounds = 0
    private var fnv = 0
    private var murmur = 0
    private var segments = 0
    private var groups = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次 FNV 散列调用。 */
    fun recordFnv() { rounds++; fnv++ }

    /** 上报一次 Murmur 散列调用。 */
    fun recordMurmur() { rounds++; murmur++ }

    /** 上报一袋分段指纹；空袋计 ASSUMED，段级三态就地上账。 */
    fun recordBag(bag: FingerprintBag2) {
        rounds++
        segments += bag.segments.size
        if (bag.emptyInput) assumed++
        bag.segments.forEach {
            when (it.mark) {
                Mark2.ASSUMED -> assumed++
                Mark2.CLAMPED -> clamped++
                Mark2.INVALID -> invalid++
                Mark2.PLAIN -> Unit
            }
        }
    }

    /** 上报一批碰撞分组。 */
    fun recordGroups(groups: List<CollisionGroup2>) {
        rounds++
        this.groups += groups.size
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HashStats2 = HashStats2(
        rounds = rounds,
        fnvCount = fnv,
        murmurCount = murmur,
        segmentCount = segments,
        groupCount = groups,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}

package io.legado.app.core.host.drumheadweight

/**
 * 舞队排序 Host 层：双权重打分、排序、TopK 截断与贡献分解的唯一收口。
 * 设计约束：非法成员剔出排名并单列；空队列返回空结果对象，不抛、不 null；
 * 平分时按拍数降序、再按编号升序兜底，保证同一份输入名次永远确定。
 */
class DrumheadWeightHost {

    /** 排序入口：默认取全量名次，TopK 由结果列表自然截断。 */
    fun rank(
        members: List<DrumheadWeightMember>,
        scheme: DrumheadWeightScheme
    ): DrumheadWeightResult = rank(members, scheme, members.size)

    /** 排序入口：k 为 TopK 人数，自动夹取到 [0, 有效人数]；夹取边界在入口收口，调用方不必再判越界。 */
    fun rank(
        members: List<DrumheadWeightMember>,
        scheme: DrumheadWeightScheme,
        k: Int
    ): DrumheadWeightResult {
        val valid = mutableListOf<DrumheadWeightMember>()
        val invalid = mutableListOf<String>()
        for (m in members) {
            if (isValid(m)) {
                valid.add(m)
            } else {
                invalid.add(m.id.ifBlank { "未命名" })
            }
        }
        if (valid.isEmpty()) {
            return DrumheadWeightResult(
                ok = false,
                scheme = scheme,
                topK = emptyList(),
                all = emptyList(),
                invalidIds = invalid,
                message = if (members.isEmpty()) "空队列" else "无有效成员"
            )
        }
        val maxBeats = valid.maxOf { it.beats }
        val scored = valid.map { m -> score(m, maxBeats, scheme) }
        val ordered = scored.sortedWith(
            compareByDescending<DrumheadWeightRank> { it.total }
                .thenByDescending { it.beats }
                .thenBy { it.id }
        ).mapIndexed { index, row -> row.copy(rank = index + 1) }
        val safeK = when {
            k < 0 -> 0
            k > ordered.size -> ordered.size
            else -> k
        }
        val top = ordered.take(safeK)
        return DrumheadWeightResult(
            ok = true,
            scheme = scheme,
            topK = top,
            all = ordered,
            invalidIds = invalid,
            message = "按${scheme.label}排出 ${ordered.size} 人"
        )
    }

    /** 两套权重互切：在同一份成员名单上重算另一方案，便于对比名次变化。 */
    fun switchScheme(
        members: List<DrumheadWeightMember>,
        from: DrumheadWeightScheme,
        k: Int
    ): Map<DrumheadWeightScheme, DrumheadWeightResult> {
        val other = if (from == DrumheadWeightScheme.BEAT) {
            DrumheadWeightScheme.SYNC
        } else {
            DrumheadWeightScheme.BEAT
        }
        return mapOf(
            from to rank(members, from, k),
            other to rank(members, other, k)
        )
    }

    /** 单成员校验：编号非空、拍数非负、整齐度落在 [0,1] 且非 NaN。 */
    private fun isValid(m: DrumheadWeightMember): Boolean {
        if (m.id.isBlank()) return false
        if (m.beats < DrumheadWeightRules.BEATS_MIN) return false
        if (m.syncRate.isNaN()) return false
        if (m.syncRate < DrumheadWeightRules.SYNC_MIN ||
            m.syncRate > DrumheadWeightRules.SYNC_MAX
        ) return false
        return true
    }

    /**
     * 打分：拍数按队内最大值归一到 [0,1]，整齐度本身已是 [0,1]；
     * 两项分别乘方案权重后相加，贡献分解原样带出。
     * 为什么先归一：拍数是绝对量纲（几十到几百拍），不齐归一无法与整齐度相加。
     */
    private fun score(
        m: DrumheadWeightMember,
        maxBeats: Int,
        scheme: DrumheadWeightScheme
    ): DrumheadWeightRank {
        val beatNorm = if (maxBeats == 0) 0.0 else m.beats.toDouble() / maxBeats
        val beatPart = scheme.beatWeight * beatNorm
        val syncPart = scheme.syncWeight * m.syncRate
        return DrumheadWeightRank(
            id = m.id,
            beats = m.beats,
            syncRate = m.syncRate,
            beatPart = beatPart,
            syncPart = syncPart,
            total = beatPart + syncPart,
            rank = 0
        )
    }

    /** 名次回填工具：供统计层按编号取回行。 */
    fun byId(result: DrumheadWeightResult, id: String): DrumheadWeightRank? =
        result.all.firstOrNull { it.id == id }

    /** 落选原因：有效成员返回 null，非法成员返回对应原因码；按码归因便于界面区分空编号、负拍数与整齐度越界。 */
    fun rejectReason(m: DrumheadWeightMember): Int? = when {
        m.id.isBlank() -> DrumheadWeightInvalidReason.BLANK_ID
        m.beats < DrumheadWeightRules.BEATS_MIN -> DrumheadWeightInvalidReason.NEGATIVE_BEATS
        m.syncRate.isNaN() -> DrumheadWeightInvalidReason.SYNC_NAN
        m.syncRate < DrumheadWeightRules.SYNC_MIN ||
            m.syncRate > DrumheadWeightRules.SYNC_MAX -> DrumheadWeightInvalidReason.SYNC_OUT_OF_RANGE
        else -> null
    }

    /** 名次名单：按排名顺序取编号；界面渲染榜单只取编号列，不必再遍历名次行分解字段。 */
    fun topNames(result: DrumheadWeightResult): List<String> =
        result.all.map { it.id }

    /** 编号→名次查表：二次查找名次时不必扫全量列表。 */
    fun rankMap(result: DrumheadWeightResult): Map<String, Int> =
        result.all.associate { it.id to it.rank }

    /** 方案权重和自检：两套方案权重之和均为 1，保证总分区间可比。 */
    fun weightsBalanced(scheme: DrumheadWeightScheme): Boolean =
        kotlin.math.abs(scheme.beatWeight + scheme.syncWeight - 1.0) < 1.0E-9
}

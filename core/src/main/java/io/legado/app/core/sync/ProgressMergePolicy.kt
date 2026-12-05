package io.legado.app.core.sync

/**
 * 阅读进度云同步合并策略（纯 JVM 内核，零状态、零平台依赖）。
 *
 * 为什么归 core：两台（或多台）设备各自上报一条「bookId + chapterId + 字符偏移」进度，
 * 如何按最后修改时间戳裁决出应落库的一条，是给定记录后的纯规则判定；本件不读本地库、
 * 不起线程、不联网、不读系统时钟（时间只从入参 [ProgressRecord.updatedAt] 来）。WebDAV
 * 收发、进度写回缓存、上屏样式均归后置接线层，本件只出合并结论、裁决依据与冲突留痕。
 *
 * 〔口径回源〕规格切片《落文-原文-03-阅读进度云同步》：第 12 行进度三元组为
 * 「阅读进度（bookId + chapterId + 字符偏移）」；第 22 行冲突口径原句为
 * 「最后修改时间戳，晚的覆盖早的。不搞 diff 合并，太复杂不值得。」本件严格只做后写
 * 覆盖先写，不做章节 / 偏移内容 diff。
 *
 * 〔定序口径〕updatedAt 晚者胜；updatedAt 相同（同刻冲突）时按 deviceId 字典序取大者，
 * 仍并列再按 chapterId、charOffset 依次定序，保证同一输入两次调用结果一致（确定性）。
 *
 * 〔边界口径〕单边为空、bookId 不一致、时间戳非法 / 时钟回拨、偏移越界、双方完全一致，
 * 全部走 [ProgressMergeResult] sealed 分支；禁 `null` 兜底、禁静默降级、禁空白态。
 */
object ProgressMergePolicy {

    /**
     * 合并本地与远端两条进度记录（双设备主入口）。
     *
     * @param local 本地记录；null 表示本端无进度，走单边采纳分支。
     * @param remote 远端记录；null 表示对端无进度，走单边采纳分支。
     * @param chapterLengths 各章字符长度表，key 为 chapterId，value 为该章字符数；
     *   用于偏移越界截断校验，未收录的章不做长度校验并记 [MergeNote.LengthUnknown]。
     * @return sealed 结果，见 [ProgressMergeResult] 各分支定义。
     */
    fun merge(
        local: ProgressRecord?,
        remote: ProgressRecord?,
        chapterLengths: Map<String, Int> = emptyMap(),
    ): ProgressMergeResult {
        // 边界分支零：两侧记录均缺失，属于空数据态，显式返回而不是给一条空记录。
        if (local == null && remote == null) {
            return ProgressMergeResult.NoData(
                "本地与远端进度记录均为空，无可合并对象，须上层先回传至少一条进度",
            )
        }

        // 边界分支一：单边为空，直接采纳有记录的一侧，并标单边留痕。
        if (local == null) {
            val (record, notes) = normalize(remote!!, chapterLengths)
            return ProgressMergeResult.SingleSide(
                record = record,
                side = MergeSide.Remote,
                notes = notes + MergeNote.SingleSideRemote,
                reason = "仅远端有进度记录，直接采纳远端记录",
            )
        }
        if (remote == null) {
            val (record, notes) = normalize(local, chapterLengths)
            return ProgressMergeResult.SingleSide(
                record = record,
                side = MergeSide.Local,
                notes = notes + MergeNote.SingleSideLocal,
                reason = "仅本地有进度记录，直接采纳本地记录",
            )
        }

        // 边界分支二：bookId 不一致，两条进度不属于同一本书，拒绝合并并带两侧 bookId。
        if (local.bookId != remote.bookId) {
            return ProgressMergeResult.BookIdMismatch(
                localBookId = local.bookId,
                remoteBookId = remote.bookId,
                reason = "bookId 不一致：本地=${local.bookId}，远端=${remote.bookId}，拒绝跨书合并",
            )
        }

        // 边界分支三：时间戳为 0 或负数，时序不可信，不自动裁决，保留两条原始记录。
        val timelineReasons = mutableListOf<String>()
        if (local.updatedAt <= 0) {
            timelineReasons += "本地时间戳非法：updatedAt=${local.updatedAt}（须 > 0）"
        }
        if (remote.updatedAt <= 0) {
            timelineReasons += "远端时间戳非法：updatedAt=${remote.updatedAt}（须 > 0）"
        }

        // 边界分支四：时钟回拨——时间戳较早的一侧章节反而更靠后，时序与章节次序矛盾。
        if (isClockRollback(local, remote)) {
            timelineReasons += "时钟回拨：时间戳较早的一侧章节更靠后，本地(chapter=${local.chapterId},updatedAt=${local.updatedAt})，" +
                "远端(chapter=${remote.chapterId},updatedAt=${remote.updatedAt})，不自动裁决"
        }
        if (timelineReasons.isNotEmpty()) {
            return ProgressMergeResult.SuspiciousTimeline(
                local = local,
                remote = remote,
                reasons = timelineReasons.toList(),
            )
        }

        // 边界分支五：双方逐字段完全一致，返回「无变化」而不是「合并成功」。
        if (sameRecord(local, remote)) {
            val (record, notes) = normalize(local, chapterLengths)
            return ProgressMergeResult.NoChange(
                record = record,
                reason = "本地与远端进度完全一致，无变化，不产生新的裁决",
                notes = notes,
            )
        }

        // 正常裁决：晚者胜；同刻按 deviceId 字典序取大者，再按 chapterId / charOffset 兜底定序。
        val winner = chooseWinner(local, remote)
        val loser = if (winner === local) remote else local
        val winnerSide = if (winner === local) MergeSide.Local else MergeSide.Remote
        val sameMoment = winner.updatedAt == loser.updatedAt
        val conflict = if (sameMoment) ConflictKind.SameMomentTiebreak else ConflictKind.LaterWins

        val (normalizedWinner, offsetNotes) = normalize(winner, chapterLengths)
        val notes = buildList {
            if (sameMoment) add(MergeNote.SameMomentConflict)
            addAll(offsetNotes)
        }
        val reason = if (sameMoment) {
            "updatedAt 同为 ${winner.updatedAt}（同刻冲突），按 deviceId 字典序取大者：${winner.deviceId}"
        } else {
            "updatedAt ${winner.updatedAt} 晚于 ${loser.updatedAt}，晚者覆盖先写，不做内容 diff"
        }
        return ProgressMergeResult.Merged(
            winner = normalizedWinner,
            loser = loser,
            winnerSide = winnerSide,
            conflict = conflict,
            notes = notes,
            reason = reason,
        )
    }

    /**
     * 多设备（三方及以上）进度合并：在同一份裁决规则下取全局最晚者，留痕同刻冲突与越界截断。
     *
     * 为什么单独提供：双设备 [merge] 只能比较 local / remote 两侧；三方以上上报时需要在
     * 同一比较器下一次选出全局胜者，避免两两合并把「后写覆盖先写」的次序绕成不确定的累积序。
     *
     * @param records 各设备上报的进度记录；空列表走 [ProgressMergeResult.NoData]，单条走单边。
     * @param chapterLengths 各章字符长度表，口径同 [merge]。
     * @return sealed 结果；多设备场景胜者侧别记为 [MergeSide.Device]。
     */
    fun mergeAll(
        records: List<ProgressRecord>,
        chapterLengths: Map<String, Int> = emptyMap(),
    ): ProgressMergeResult {
        if (records.isEmpty()) {
            return ProgressMergeResult.NoData(
                "进度记录列表为空，无可合并对象，须上层先回传至少一条进度",
            )
        }
        if (records.size == 1) {
            val (record, notes) = normalize(records.single(), chapterLengths)
            return ProgressMergeResult.SingleSide(
                record = record,
                side = MergeSide.Device,
                notes = notes,
                reason = "仅一台设备上报进度，直接采纳该记录",
            )
        }

        // 多设备 bookId 一致性：任一条与首条不同即拒绝，带两侧 bookId 定位。
        val firstBookId = records.first().bookId
        val mismatch = records.firstOrNull { it.bookId != firstBookId }
        if (mismatch != null) {
            return ProgressMergeResult.BookIdMismatch(
                localBookId = firstBookId,
                remoteBookId = mismatch.bookId,
                reason = "多设备 bookId 不一致：首条=$firstBookId，另有=${mismatch.bookId}，拒绝跨书合并",
            )
        }

        // 时间戳非法：逐条收集定位，任一非法即进入可疑时序态，保留原始记录不裁决。
        val timelineReasons = mutableListOf<String>()
        records.forEachIndexed { index, record ->
            if (record.updatedAt <= 0) {
                timelineReasons += "第 ${index + 1} 条时间戳非法：updatedAt=${record.updatedAt}（须 > 0）"
            }
        }

        // 回拨校验：全局最早一条与最晚一条相比，若最早者章节反而更靠后，判时序矛盾。
        val earliest = records.minWith(compareBy { it.updatedAt })
        val latest = records.maxWith(compareBy { it.updatedAt })
        if (earliest.updatedAt < latest.updatedAt && earliest.chapterId > latest.chapterId) {
            timelineReasons += "时钟回拨：最早记录(chapter=${earliest.chapterId},updatedAt=${earliest.updatedAt})" +
                "章节更靠后，晚于最晚记录(chapter=${latest.chapterId},updatedAt=${latest.updatedAt})，不自动裁决"
        }
        if (timelineReasons.isNotEmpty()) {
            return ProgressMergeResult.SuspiciousTimeline(
                local = records.firstOrNull(),
                remote = records.getOrNull(1),
                reasons = timelineReasons.toList(),
            )
        }

        // 全量逐字段一致：任意一条与首条相同即判无变化。
        if (records.all { sameRecord(it, records.first()) }) {
            val (record, notes) = normalize(records.first(), chapterLengths)
            return ProgressMergeResult.NoChange(
                record = record,
                reason = "全部设备进度完全一致，无变化，不产生新的裁决",
                notes = notes,
            )
        }

        val winner = records.maxWith(java.util.Comparator { x, y -> compareRecords(x, y) })
        val sameMomentCount = records.count { it.updatedAt == winner.updatedAt }
        val sameMoment = sameMomentCount > 1
        val conflict = if (sameMoment) ConflictKind.SameMomentTiebreak else ConflictKind.LaterWins

        val strongestLoser = records.filter { it !== winner }
            .maxWith(java.util.Comparator { x, y -> compareRecords(x, y) })
        val (normalizedWinner, offsetNotes) = normalize(winner, chapterLengths)
        val notes = buildList {
            if (sameMoment) add(MergeNote.SameMomentConflict)
            addAll(offsetNotes)
        }
        val reason = if (sameMoment) {
            "$sameMomentCount 台设备 updatedAt 同为 ${winner.updatedAt}（同刻冲突），" +
                "按 deviceId 字典序取大者：${winner.deviceId}"
        } else {
            "全局 updatedAt ${winner.updatedAt} 最晚，晚者覆盖先写，不做内容 diff"
        }
        return ProgressMergeResult.Merged(
            winner = normalizedWinner,
            loser = strongestLoser,
            winnerSide = MergeSide.Device,
            conflict = conflict,
            notes = notes,
            reason = reason,
        )
    }

    // ---- 内部实现 ----

    /** 双记录裁决：返回比较器下的胜者；比较结果确定，不依赖输入顺序。 */
    private fun chooseWinner(a: ProgressRecord, b: ProgressRecord): ProgressRecord =
        if (compareRecords(a, b) >= 0) a else b

    /**
     * 显式裁决比较（KDoc 定序口径）：updatedAt 晚者胜；同刻 deviceId 字典序大者胜；
     * 仍并列再按 chapterId、charOffset 大者兜底。返回 a 相对 b 的序：>0 a 胜、<0 b 胜、0 并列。
     */
    private fun compareRecords(a: ProgressRecord, b: ProgressRecord): Int {
        b.updatedAt.compareTo(a.updatedAt).let { if (it != 0) return it }
        b.deviceId.compareTo(a.deviceId).let { if (it != 0) return it }
        b.chapterId.compareTo(a.chapterId).let { if (it != 0) return it }
        return b.charOffset.compareTo(a.charOffset)
    }

    /** 时钟回拨判定：一侧时间戳较早却章节更靠后，时序与章节次序相互矛盾。 */
    private fun isClockRollback(a: ProgressRecord, b: ProgressRecord): Boolean {
        if (a.updatedAt < b.updatedAt && a.chapterId > b.chapterId) return true
        if (b.updatedAt < a.updatedAt && b.chapterId > a.chapterId) return true
        return false
    }

    /** 逐字段比对两条记录是否完全一致；percent 为 null 时两侧同为 null 才算一致。 */
    private fun sameRecord(a: ProgressRecord, b: ProgressRecord): Boolean =
        a.bookId == b.bookId &&
            a.chapterId == b.chapterId &&
            a.charOffset == b.charOffset &&
            a.deviceId == b.deviceId &&
            a.updatedAt == b.updatedAt &&
            a.percent == b.percent

    /**
     * 偏移规范化：超出章长截断到章末并标越界；负偏移钳到 0；章长未收录则记长度未知，不猜长度。
     *
     * @return 规范化后的记录与本次产生的偏移留痕；记录字段无改动时原样返回，不造拷贝。
     */
    private fun normalize(
        record: ProgressRecord,
        chapterLengths: Map<String, Int>,
    ): Pair<ProgressRecord, List<MergeNote>> {
        val notes = mutableListOf<MergeNote>()
        var offset = record.charOffset

        val length = chapterLengths[record.chapterId]
        if (length == null) {
            notes += MergeNote.LengthUnknown
        } else if (offset > length) {
            offset = length
            notes += MergeNote.OutOfBoundTruncated
        }
        if (offset < 0) {
            offset = 0
            notes += MergeNote.NegativeOffsetClamped
        }

        val normalized = if (offset == record.charOffset) record else record.copy(charOffset = offset)
        return normalized to notes.toList()
    }
}

/**
 * 进度记录归属侧别：本地、远端，或多设备合并时的第三方设备。
 *
 * 为什么外露：合并结论要能回源说明「胜者来自哪一侧」，单边采纳与冲突留痕都按侧别记账。
 */
enum class MergeSide {
    /** 本机本地记录。 */
    Local,

    /** 对端（云端 / 另一台设备）记录。 */
    Remote,

    /** 多设备合并场景下的上报设备，无本地 / 远端之分。 */
    Device,
}

/**
 * 裁决性质：晚覆盖先写，还是同时间戳靠 deviceId 字典序裁决。
 *
 * 为什么外露：上层需要区分「正常后写覆盖」与「同刻并列裁决」，后者要在同步日志里单独留痕。
 */
enum class ConflictKind {
    /** updatedAt 不同，晚者胜。 */
    LaterWins,

    /** updatedAt 相同，按 deviceId 字典序取大者作确定性裁决。 */
    SameMomentTiebreak,
}

/**
 * 合并过程留痕项：单边、同刻冲突、偏移越界、负偏移钳制、章长未知。
 *
 * 为什么用枚举而不是自由文本：留痕要被上层逐态消费（如打日志、提示用户），枚举可穷举、可断言。
 */
enum class MergeNote {
    /** 仅本地有记录，单边采纳。 */
    SingleSideLocal,

    /** 仅远端有记录，单边采纳。 */
    SingleSideRemote,

    /** 同时间戳并列，按 deviceId 字典序裁决。 */
    SameMomentConflict,

    /** charOffset 超出章长，已截断到章末。 */
    OutOfBoundTruncated,

    /** charOffset 为负，已钳到 0。 */
    NegativeOffsetClamped,

    /** 该章长度未在 chapterLengths 收录，未做越界校验。 */
    LengthUnknown,
}

/**
 * 一条阅读进度记录（不可变纯数据）。
 *
 * @param bookId 书籍标识；两侧 / 多侧不一致时拒绝合并。
 * @param chapterId 章节标识；章节次序按字典序比较，调用方应使用零填充数字 id 以保次序正确。
 * @param charOffset 章内字符偏移（0 起）；越界由合并策略截断，负值钳到 0。
 * @param deviceId 上报设备标识；同刻冲突时按字典序取大者。
 * @param updatedAt 最后修改时间戳（毫秒）；只从入参取，本件不读系统时钟；须 > 0。
 * @param percent 可选阅读百分比；仅随记录携带，本件不重算。
 */
data class ProgressRecord(
    val bookId: String,
    val chapterId: String,
    val charOffset: Int,
    val deviceId: String,
    val updatedAt: Long,
    val percent: Float? = null,
)

/**
 * 阅读进度合并结果（sealed 六态；每个分支携带定位信息与非空理由，供接线层逐态消费）。
 *
 * 视觉样式不在本件：进度条形态、冲突提示文案、徽标颜色均由后置皮肤层取值。
 */
sealed class ProgressMergeResult {

    /** 正常合并：两侧 / 多侧均有效，胜者已确定；[loser] 为被覆盖一方（多设备时为最强负者）。 */
    data class Merged(
        val winner: ProgressRecord,
        val loser: ProgressRecord,
        val winnerSide: MergeSide,
        val conflict: ConflictKind,
        val notes: List<MergeNote>,
        val reason: String,
    ) : ProgressMergeResult()

    /** 单边采纳：仅一侧有记录，直接采纳；[side] 标明来源侧，[notes] 含单边留痕与偏移处理留痕。 */
    data class SingleSide(
        val record: ProgressRecord,
        val side: MergeSide,
        val notes: List<MergeNote>,
        val reason: String,
    ) : ProgressMergeResult()

    /** bookId 不匹配：两侧不属于同一本书，拒绝合并；[localBookId] / [remoteBookId] 带两侧原值。 */
    data class BookIdMismatch(
        val localBookId: String,
        val remoteBookId: String,
        val reason: String,
    ) : ProgressMergeResult()

    /** 可疑时序：时间戳非法或时钟回拨；保留两条原始记录 [local] / [remote]，不自动裁决。 */
    data class SuspiciousTimeline(
        val local: ProgressRecord?,
        val remote: ProgressRecord?,
        val reasons: List<String>,
    ) : ProgressMergeResult()

    /** 无变化：双方逐字段完全一致；[record] 为规范化后的原样记录，[notes] 为偏移处理留痕。 */
    data class NoChange(
        val record: ProgressRecord,
        val reason: String,
        val notes: List<MergeNote>,
    ) : ProgressMergeResult()

    /** 空数据：两侧 / 列表均无记录；与「单边」区分，上层可分别展示空态引导。 */
    data class NoData(val reason: String) : ProgressMergeResult()
}

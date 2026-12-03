package io.legado.app.core.index

import io.legado.app.core.index.AlphaJumpReachState.LetterProbe
import io.legado.app.core.index.AlphaJumpReachState.ReachBucket
import io.legado.app.core.index.AlphaJumpReachState.ReachEvent
import io.legado.app.core.index.AlphaJumpReachState.ReachResult
import io.legado.app.core.index.AlphaJumpReachState.ReachSnapshot
import io.legado.app.core.index.AlphaJumpReachState.RejectReason

/**
 * 字母 / 数字首字可达性判定纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定已定序条目名表，首字归一、键域归属、逐键可达性与首条位置、非法输入拒绝
 * 都是封闭规则判定；本件不做分词、不读时钟、不读写存储、不起线程，不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。条目去重 / 别名归并 / 分页 / 读音排序
 * 仍归既有件，本件不重复实现条目裁决。
 *
 * 〔判定顺序，固定不变〕
 * 1. 闸一空集：入参表为空 → [RejectReason.EMPTY_ENTRIES] 整体拒绝。
 * 2. 闸二超上限：条目数超 [AlphaJumpReachState.MAX_ENTRIES] → [RejectReason.ENTRY_OVER_LIMIT]
 *    整体拒绝，不截断尾部。
 * 3. 闸三逐条归一：条目名裁空白、简单小写折叠后取首字符；a–z 归大写字母键，0–9 归数字键，
 *    其余（纯空白 / CJK / 符号）首字非字母数字 → [RejectReason.NON_ALNUM_ENTRY] 整体拒绝。
 * 4. 建快照：按 [AlphaJumpReachState.ORDER] 固定序落桶；非空桶入可达清单，空桶入不可达清单。
 * 5. 探针：请求字母归一后非单字符 → [RejectReason.MULTI_CHAR_LETTER]；域外字符 →
 *    [RejectReason.OUT_OF_DOMAIN_LETTER]；域内命中非空桶回首条位置，空桶回不可达。
 *
 * 〔纯函数约束〕不就地改动入参表；同输入两次调用结论逐字段一致（幂等）；不抛运行时异常，
 * 非法输入一律落封闭 [ReachResult] / [LetterProbe] 分支。
 */
object AlphaJumpReachJudger {

    /** 请求归一内部结论：单字符域内 / 非单字符 / 域外字符。 */
    private sealed interface Norm {
        /** 归一后合法键 [key]（大写字母或数字）。 */
        data class Ok(val key: String) : Norm

        /** 归一后不是单字符（空串 / 纯空白 / 多字符）。 */
        object MultiChar : Norm

        /** 单字符但在 A–Z 与 0–9 之外。 */
        object OutOfDomain : Norm
    }

    /**
     * 批量判定：条目名表经空集闸、上限闸、逐条归一与建快照后返回封闭两态之一。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出快照均为不可变数据，由接线层决定如何落表。
     */
    fun judge(entries: List<String>): ReachResult {
        val events = mutableListOf<ReachEvent>()

        // 闸一：首字集合为空 → 整体拒绝。
        if (entries.isEmpty()) {
            events += ReachEvent.ReachRejected(RejectReason.EMPTY_ENTRIES, "")
            return ReachResult.Rejected(
                reason = RejectReason.EMPTY_ENTRIES,
                message = "首字集合为空，无键可判",
                rawRequest = "",
                events = events.toList(),
            )
        }

        // 闸二：条目数超上限 → 整体拒绝，不静默截断尾部条目。
        if (entries.size > AlphaJumpReachState.MAX_ENTRIES) {
            events += ReachEvent.ReachRejected(RejectReason.ENTRY_OVER_LIMIT, "")
            return ReachResult.Rejected(
                reason = RejectReason.ENTRY_OVER_LIMIT,
                message = "条目数 ${entries.size} 超上限 ${AlphaJumpReachState.MAX_ENTRIES}，整条拒绝",
                rawRequest = "",
                events = events.toList(),
            )
        }

        // 闸三：逐条归一入桶；首字非字母数字的条目留事件后整体拒绝。
        val bucketIndices = LinkedHashMap<String, MutableList<Int>>()
        entries.forEachIndexed { index, raw ->
            val key = firstKeyOf(raw)
            if (key == null) {
                events += ReachEvent.EntryRejected(raw, index, RejectReason.NON_ALNUM_ENTRY)
                events += ReachEvent.ReachRejected(RejectReason.NON_ALNUM_ENTRY, raw)
                return ReachResult.Rejected(
                    reason = RejectReason.NON_ALNUM_ENTRY,
                    message = "条目首字非字母数字：$raw",
                    rawRequest = raw,
                    events = events.toList(),
                )
            }
            bucketIndices.getOrPut(key) { mutableListOf() } += index
            events += ReachEvent.EntryAssigned(raw, key, index)
        }

        // 闸四：按固定序落桶快照；空桶逐条列入不可达清单并发事件。
        val buckets = mutableListOf<ReachBucket>()
        val reachableKeys = mutableListOf<String>()
        val unreachableKeys = mutableListOf<String>()
        for (key in AlphaJumpReachState.ORDER) {
            val indices = bucketIndices[key]
            if (indices.isNullOrEmpty()) {
                unreachableKeys += key
                events += ReachEvent.BucketEmptyRecorded(key)
            } else {
                buckets += ReachBucket(
                    key = key,
                    startIndex = indices.first(),
                    endIndex = indices.last() + 1,
                    count = indices.size,
                )
                reachableKeys += key
                events += ReachEvent.BucketRecorded(key, indices.size)
            }
        }

        val snapshot = ReachSnapshot(
            buckets = buckets.toList(),
            reachableKeys = reachableKeys.toList(),
            unreachableKeys = unreachableKeys.toList(),
        )
        return ReachResult.Reached(snapshot, events.toList())
    }

    /**
     * 单字母探针：在已判定快照 [snapshot] 上按请求字母 [letter] 查可达性；返回可达 / 不可达 /
     * 拒绝三态之一。
     *
     * 纯函数：只读快照，不改其字段；不可达键不回退相邻键，落点结论只报本键。
     */
    fun probe(snapshot: ReachSnapshot, letter: String): LetterProbe = when (val norm = normalizeRequest(letter)) {
        is Norm.MultiChar -> LetterProbe.Rejected(RejectReason.MULTI_CHAR_LETTER, letter)
        is Norm.OutOfDomain -> LetterProbe.Rejected(RejectReason.OUT_OF_DOMAIN_LETTER, letter)
        is Norm.Ok -> {
            val bucket = snapshot.buckets.firstOrNull { it.key == norm.key }
            if (bucket == null) {
                LetterProbe.Unreachable(letter)
            } else {
                LetterProbe.Reachable(bucket.key, bucket.firstIndex, bucket.count)
            }
        }
    }

    /**
     * 条目首字归一后的桶键：裁空白、简单小写折叠后取首字符；a–z 大写入字母键，0–9 入数字键，
     * 其余返回 `null` 交拒绝分支。
     *
     * 确定性：不走区域性大小写规则；同串两次归一逐字符一致。
     */
    private fun firstKeyOf(name: String): String? {
        val folded = name.trim().lowercase()
        if (folded.isEmpty()) return null
        val c = folded[0]
        return when {
            c in 'a'..'z' -> c.uppercaseChar().toString()
            c in '0'..'9' -> c.toString()
            else -> null
        }
    }

    /**
     * 请求字母归一：裁空白、简单小写折叠；非单字符回 [Norm.MultiChar]，单字符域外回
     * [Norm.OutOfDomain]，域内回 [Norm.Ok]。
     */
    private fun normalizeRequest(raw: String): Norm {
        val folded = raw.trim().lowercase()
        if (folded.length != 1) return Norm.MultiChar
        val c = folded[0]
        return when {
            c in 'a'..'z' -> Norm.Ok(c.uppercaseChar().toString())
            c in '0'..'9' -> Norm.Ok(c.toString())
            else -> Norm.OutOfDomain
        }
    }
}

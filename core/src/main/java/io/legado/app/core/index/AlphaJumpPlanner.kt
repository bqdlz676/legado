package io.legado.app.core.index

import io.legado.app.core.index.AlphaJumpState.AlphaGroup
import io.legado.app.core.index.AlphaJumpState.AlphaJumpEvent
import io.legado.app.core.index.AlphaJumpState.AlphaJumpResult
import io.legado.app.core.index.AlphaJumpState.RejectReason

/**
 * 首字母分组与跳转纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定已定序条目名表，首字符归一、分桶、记起止下标、空组清单、空组跳相邻非空、
 * 非法字母 / 空集拒绝都是封闭规则判定；本件不做分词、不读时钟、不读写存储、不起线程，
 * 不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。条目去重 / 别名归并 / 分页仍归 WB15 / WB39 /
 * WB44，本件不重复实现条目裁决。
 *
 * 〔分组与跳转顺序，固定不变〕
 * 1. 归一：条目名大小写简单折叠、首尾裁空白；取首个非空白字符。
 * 2. 分桶：ASCII a–z 大写入字母桶；其余字符（CJK / 数字 / 符号 / 纯空白）入 `#` 桶。
 * 3. 建组：按 A–Z 后接 `#` 固定序落桶快照，每桶记 startIndex / endIndex / count；空桶列入清单。
 * 4. 跳转：请求字母归一后必须单字符；命中非空桶返回起始偏移；命中空桶先右后左找相邻非空组，
 *    回报实际字母与偏移；非单字符请求落拒绝分支。
 *
 * 〔纯函数约束〕不就地改动入参表；同输入两次调用结论逐字段一致（幂等）；不抛运行时异常，
 * 非法输入一律落封闭 [AlphaJumpResult] 分支。
 */
object AlphaJumpPlanner {

    /** 合法跳转请求归一后允许的字符数：单字符；空串 / 纯空白 / 多字符同此闸拒绝。 */
    private const val REQUEST_SINGLE_CHAR: Int = 1

    /** 桶序全表：A–Z 之后接 [AlphaJumpState.HASH_BUCKET]；分组与跳转排位都按本表。 */
    private val ORDER: List<String> = AlphaJumpState.ALPHABET + AlphaJumpState.HASH_BUCKET

    /** 桶键 → 固定序排位；跳转找左右相邻非空组时按排位比较。 */
    private val rank: Map<String, Int> = ORDER.withIndex().associate { (index, key) -> key to index }

    /**
     * 状态机初始空态：尚未载入条目；接线层载入条目后由 [plan] 转入已分组或空内容态。
     */
    fun initial(): AlphaJumpResult = AlphaJumpResult.Empty(emptyList())

    /**
     * 批量分组：条目名表经归一、分桶、建组后返回封闭态之一：空 / 已分组 / 拒绝。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出桶快照均为不可变数据，由接线层决定如何落表。
     */
    fun plan(entries: List<String>): AlphaJumpResult {
        val events = mutableListOf<AlphaJumpEvent>()

        // 闸一：条目集为空 → 整体拒绝，原因码 [RejectReason.EMPTY_ENTRIES]。
        if (entries.isEmpty()) {
            events += AlphaJumpEvent.JumpRejected(RejectReason.EMPTY_ENTRIES, "")
            return AlphaJumpResult.Rejected(
                reason = RejectReason.EMPTY_ENTRIES,
                message = "条目集为空，无桶可建",
                rawRequest = "",
                events = events.toList(),
            )
        }

        // 闸二：逐条归一入桶；纯空白条目无可取首字符，留事件剔出分组表。
        val bucketIndices = LinkedHashMap<String, MutableList<Int>>()
        entries.forEachIndexed { index, raw ->
            if (raw.trim().isEmpty()) {
                events += AlphaJumpEvent.EntryBlank(raw)
                return@forEachIndexed
            }
            val key = bucketKeyOf(raw)
            bucketIndices.getOrPut(key) { mutableListOf() } += index
            events += AlphaJumpEvent.EntryAssigned(raw, key)
        }

        // 闸三：归一后无任何可入桶条目 → 空内容态（合法空白形态，不按拒绝处理）。
        if (bucketIndices.isEmpty()) {
            return AlphaJumpResult.Empty(events.toList())
        }

        // 闸四：按固定序落桶快照；空桶逐条列入清单并发事件，跳转时跳过。
        val groups = mutableListOf<AlphaGroup>()
        val emptyGroups = mutableListOf<String>()
        for (key in ORDER) {
            val indices = bucketIndices[key]
            if (indices.isNullOrEmpty()) {
                emptyGroups += key
                events += AlphaJumpEvent.EmptyGroupRecorded(key)
            } else {
                groups += AlphaGroup(
                    key = key,
                    startIndex = indices.first(),
                    endIndex = indices.last() + 1,
                    count = indices.size,
                )
            }
        }
        return AlphaJumpResult.Grouped(
            groups = groups.toList(),
            groupCount = groups.size,
            emptyGroups = emptyGroups.toList(),
            events = events.toList(),
        )
    }

    /**
     * 跳转：在已分组快照 [grouped] 上按请求字母 [request] 落点；返回命中 / 相邻非空兜底 / 拒绝三态之一。
     *
     * 纯函数：只读分组快照，不改其字段；空组先向右找下一非空组，右侧无则向左找上一非空组，
     * 落点必须回报实际字母与起始偏移。
     */
    fun jump(grouped: AlphaJumpResult.Grouped, request: String): AlphaJumpResult {
        val events = mutableListOf<AlphaJumpEvent>()

        // 闸一：请求字母归一后必须单字符；多字符 / 空串 / 纯空白拒绝。
        val key = normalizeRequest(request)
        if (key == null) {
            events += AlphaJumpEvent.JumpRejected(RejectReason.INVALID_LETTER, request)
            return AlphaJumpResult.Rejected(
                reason = RejectReason.INVALID_LETTER,
                message = "请求字母归一后非单字符，无合法桶可查",
                rawRequest = request,
                events = events.toList(),
            )
        }

        // 闸二：命中非空桶 → 返回其起始偏移。
        grouped.groups.firstOrNull { it.key == key }?.let { hit ->
            return AlphaJumpResult.JumpHit(hit.key, hit.startIndex, events.toList())
        }

        // 闸三：目标为空组；先右后左找相邻非空组，实际落点显式回报。
        val requestedRank = rank.getValue(key)
        val next = grouped.groups.firstOrNull { rank.getValue(it.key) > requestedRank }
        if (next != null) {
            events += AlphaJumpEvent.FallbackToNext(key, next.key, next.startIndex)
            return AlphaJumpResult.JumpAdjacent(
                requestedLetter = key,
                actualLetter = next.key,
                offset = next.startIndex,
                events = events.toList(),
            )
        }
        val prev = grouped.groups.lastOrNull { rank.getValue(it.key) < requestedRank }
        if (prev != null) {
            events += AlphaJumpEvent.FallbackToPrev(key, prev.key, prev.startIndex)
            return AlphaJumpResult.JumpAdjacent(
                requestedLetter = key,
                actualLetter = prev.key,
                offset = prev.startIndex,
                events = events.toList(),
            )
        }

        // 防御分支：Grouped 不变量为至少一个非空组，必存在相邻落点；此态正常不可到达，
        // 仍落封闭拒绝分支留痕，不静默兜底。
        events += AlphaJumpEvent.JumpRejected(RejectReason.EMPTY_ENTRIES, request)
        return AlphaJumpResult.Rejected(
            reason = RejectReason.EMPTY_ENTRIES,
            message = "分组内无任何非空组可落点（Grouped 不变量不应到达）",
            rawRequest = request,
            events = events.toList(),
        )
    }

    /**
     * 条目名归一后的桶键：大小写简单折叠、首尾裁空白后取首字符；ASCII a–z 大写入字母桶，
     * 其余字符（含纯空白）入 [AlphaJumpState.HASH_BUCKET]。
     *
     * 确定性：不走区域性大小写规则；同串两次归一逐字符一致。
     */
    fun bucketKeyOf(name: String): String {
        val folded = name.trim().lowercase()
        if (folded.isEmpty()) return AlphaJumpState.HASH_BUCKET
        val first = folded[0]
        return if (first in 'a'..'z') first.uppercaseChar().toString() else AlphaJumpState.HASH_BUCKET
    }

    /**
     * 请求字母归一：裁空白、简单小写折叠；归一后恰一单字符才返桶键（字母大写化，非字母归 `#`），
     * 否则返回 `null` 交拒绝分支。
     */
    private fun normalizeRequest(raw: String): String? {
        val folded = raw.trim().lowercase()
        if (folded.length != REQUEST_SINGLE_CHAR) return null
        val c = folded[0]
        return if (c in 'a'..'z') c.uppercaseChar().toString() else AlphaJumpState.HASH_BUCKET
    }
}

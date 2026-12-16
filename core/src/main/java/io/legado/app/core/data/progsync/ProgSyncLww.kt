package io.legado.app.core.data.progsync

import java.security.MessageDigest
import java.util.TreeMap

/**
 * 阅读进度云同步 · LWW（Last-Write-Wins，晚覆盖早）裁决器（纯 JVM 内核，零状态纯规则）。
 *
 * 〔口径回源〕规格《落文-原文-03-阅读进度云同步》第 22 行原句：「最后修改时间戳，晚的覆盖
 * 早的。不搞 diff 合并，太复杂不值得。」本件严格只做整条覆盖：不做字段级合并、不做内容 diff、
 * 不按章节 / 偏移谁更靠后来猜新旧。
 *
 * 〔裁决顺序〕
 *  1. 按条目 [ProgSyncEntry.lastModified] 比较，时间戳晚的整条覆盖早的；
 *  2. 时间戳相等（同刻冲突）时，取该条目规范化主体的 SHA-256 摘要，按摘要十六进制字典序
 *     较小者胜；
 *  3. 摘要也相等，说明两端内容一致，记 [Basis.Identical]，保留既有侧，不产生新覆盖动作。
 *
 * 〔为什么同刻要用内容哈希字典序兜底，而不是「保留本地」〕
 *  - 「保留本地 / 先到先得」是随 Replica 位置变化的规则：A 端看本地赢、B 端也看本地赢，
 *    两端结论相反，下一轮互推就会形成互相覆盖的乒乓死循环。
 *  - 摘要字典序是与设备无关的确定性规则：任意两端对同一对条目算出同一个胜者，收敛一致；
 *    哈希只用于同刻定序，不要求密码学抗碰撞，SHA-256 摘要足够稳定。
 *
 * 〔边界〕单边为空直接采纳另一侧；不同 [entryId] 的条目不进同一裁决，由 [mergeEntries] 按
 * 身份分组。本件不读库、不联网、不取系统时钟，时间戳全部来自入参条目。
 */
object ProgSyncLww {

    /** 裁决依据分类，供上层留痕与排障。 */
    enum class Basis {
        /** 时间戳晚者胜。 */
        LaterTimestamp,

        /** 时间戳相同，按内容哈希字典序定序。 */
        HashTiebreak,

        /** 两端内容摘要一致，无实质变化。 */
        Identical,

        /** 仅一侧有记录，单边采纳。 */
        SingleSide,
    }

    /**
     * 单条裁决结果。
     *
     * @param winner 胜出条目；`null` 仅当两侧都为空
     * @param basis 裁决依据
     * @param winnerIsExisting 胜者是否为传入的既有侧（便于上层回写方向留痕）
     */
    data class Decision(
        val winner: ProgSyncEntry?,
        val basis: Basis,
        val winnerIsExisting: Boolean,
    )

    /** 裁决一对同身份条目；两侧皆空返回 `Decision(null, ...)`。 */
    fun choose(existing: ProgSyncEntry?, incoming: ProgSyncEntry?): Decision {
        if (existing == null && incoming == null) {
            return Decision(null, Basis.Identical, winnerIsExisting = true)
        }
        if (existing == null) {
            return Decision(incoming, Basis.SingleSide, winnerIsExisting = false)
        }
        if (incoming == null) {
            return Decision(existing, Basis.SingleSide, winnerIsExisting = true)
        }

        when {
            existing.lastModified > incoming.lastModified ->
                return Decision(existing, Basis.LaterTimestamp, winnerIsExisting = true)
            existing.lastModified < incoming.lastModified ->
                return Decision(incoming, Basis.LaterTimestamp, winnerIsExisting = false)
            else -> {
                // 同刻：内容哈希字典序兜底；摘要小者胜，两端收敛到同一胜者。
                val hashExisting = digest(existing)
                val hashIncoming = digest(incoming)
                return when {
                    hashExisting < hashIncoming ->
                        Decision(existing, Basis.HashTiebreak, winnerIsExisting = true)
                    hashExisting > hashIncoming ->
                        Decision(incoming, Basis.HashTiebreak, winnerIsExisting = false)
                    else ->
                        Decision(existing, Basis.Identical, winnerIsExisting = true)
                }
            }
        }
    }

    /**
     * 按 [ProgSyncEntry.entryId] 分组，把本地与远端两组条目逐条 LWW 合并。
     *
     * @return 合并后的条目表；每个身份只留一条胜者
     */
    fun mergeEntries(
        local: List<ProgSyncEntry>,
        remote: List<ProgSyncEntry>,
    ): List<ProgSyncEntry> {
        val byId = LinkedHashMap<String, Pair<ProgSyncEntry?, ProgSyncEntry?>>()
        local.forEach { byId[it.entryId] = it to byId[it.entryId]?.second }
        remote.forEach { byId[it.entryId] = byId[it.entryId]?.first to it }
        return byId.values.mapNotNull { (l, r) -> choose(l, r).winner }
    }

    /** 条目规范化主体的 SHA-256 十六进制摘要；键排序后编码，保证顺序无关。 */
    private fun digest(entry: ProgSyncEntry): String {
        val canonical = TreeMap<String, Any?>()
        entry.bodyCanonical().forEach { (k, v) -> canonical[k] = v }
        val json = ProgSyncJson.stringify(canonical)
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(json.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}

package io.legado.app.core.sourceauth.cookiekeep

/**
 * Cookie 留存评估器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：剩余寿命是否落入续期窗口、无过期算不算长期，是给定时刻与规则后的
 * 纯规则判定；不接视图、不读时钟（评估时刻由 nowMs 入参传入）、不打日志、不调随机数。
 *
 * 〔确定性口径〕
 * - 无过期（[CookieRecord.LONG_LIVED]）优先于余量比较：它不参与临期 / 过期划分；
 *   规则关闭承认长期时，才按保守口径归入需重登。
 * - 临期口径：剩余寿命落入 [0, refreshLeadMs] 即临期；等于窗口边界算临期（提前量宁可早不可晚）。
 * - 余量为负即已过期；签发时刻晚于评估时刻属于时钟错位，按非法记录拒绝，不参与判定。
 */
object CookieKeepEvaluator {

    /**
     * 主入口：记录表 + 规则 + 时刻 → 封闭评估结果。
     *
     * 校验顺序（先空表后结构再内容，命中即返回互斥态）：
     * 1. 空表 → [CookieKeepPlan.Empty]；
     * 2. 空白回查键 / 过期时刻越界 / 签发时刻错位 → [CookieKeepPlan.InvalidParameter]，坏名留痕；
     * 3. 通过校验 → 逐条判定并汇总四态计数，出 [CookieKeepPlan.Success]。
     *
     * @param records 凭据记录表；入参不被修改
     * @param rule 留存规则（续期窗口、是否承认长期）
     * @param nowMs 评估时刻（毫秒），由接线层传入，本件不读系统钟
     */
    fun evaluate(
        records: List<CookieRecord>,
        rule: CookieKeepRule,
        nowMs: Long,
    ): CookieKeepPlan {
        if (records.isEmpty()) {
            return CookieKeepPlan.Empty("入参凭据表为空，出空回执而非崩溃")
        }

        val badNames = collectBadNames(records, nowMs)
        if (badNames.isNotEmpty()) {
            return CookieKeepPlan.InvalidParameter(
                reason = "存在空白回查键、过期时刻越界或签发时刻晚于评估时刻，未进入判定",
                badNames = badNames,
            )
        }

        val entries = records.map { classify(it, rule, nowMs) }
        return CookieKeepPlan.Success(
            entries = entries,
            longLivedCount = entries.count { it.verdict == KeepVerdict.LONG_LIVED },
            validCount = entries.count { it.verdict == KeepVerdict.VALID },
            expiringCount = entries.count { it.verdict == KeepVerdict.EXPIRING },
            expiredCount = entries.count { it.verdict == KeepVerdict.EXPIRED },
            evaluatedAtMs = nowMs,
        )
    }

    /**
     * 过期时间比较：长期有效排在有限寿命之前；有限寿命按过期时刻先后比较。
     *
     * 为什么独立收口：续期队列排序要统一口径——长期凭据不抢队，有限凭据越早过期越靠前；
     * 返回 -1 / 0 / 1 与 [compareTo] 约定一致，便于直接接排序。
     *
     * @return 负：a 早于 b 过期；0：两者同等；正：a 晚于 b（或 a 长期而 b 有限）
     */
    fun compareExpiry(a: CookieRecord, b: CookieRecord): Int {
        val aLong = a.expiresAtMs == CookieRecord.LONG_LIVED
        val bLong = b.expiresAtMs == CookieRecord.LONG_LIVED
        if (aLong && bLong) return 0
        if (aLong) return 1
        if (bLong) return -1
        return when {
            a.expiresAtMs < b.expiresAtMs -> -1
            a.expiresAtMs > b.expiresAtMs -> 1
            else -> 0
        }
    }

    /** 单条判定：长期标记优先，其次按余量分临期 / 有效 / 过期。 */
    private fun classify(record: CookieRecord, rule: CookieKeepRule, nowMs: Long): CookieEntry {
        if (record.expiresAtMs == CookieRecord.LONG_LIVED) {
            if (rule.allowLongLived) {
                return CookieEntry(
                    record,
                    KeepVerdict.LONG_LIVED,
                    Long.MAX_VALUE,
                    "无过期时间，按长期有效处理，不进续期队列",
                )
            }
            return CookieEntry(
                record,
                KeepVerdict.EXPIRED,
                -1L,
                "规则不承认无过期记录，按保守口径需重新登录",
            )
        }

        val remaining = record.expiresAtMs - nowMs
        val verdict = when {
            remaining < 0 -> KeepVerdict.EXPIRED
            remaining <= rule.refreshLeadMs -> KeepVerdict.EXPIRING
            else -> KeepVerdict.VALID
        }
        val note = when (verdict) {
            KeepVerdict.LONG_LIVED -> "无过期时间，长期有效"
            KeepVerdict.VALID -> "剩余寿命大于续期窗口，暂不处理"
            KeepVerdict.EXPIRING -> "剩余寿命落入续期窗口，提前续期"
            KeepVerdict.EXPIRED -> "已超过过期时刻，需重新登录"
        }
        return CookieEntry(record, verdict, remaining, note)
    }

    /**
     * 收集坏记录名：空白名 / 空白域、过期时刻小于 -1、签发时刻晚于评估时刻；去重升序。
     *
     * 为什么独立收口：坏数据清单要可回源展示，集中一处避免校验与出参口径不一致。
     */
    private fun collectBadNames(records: List<CookieRecord>, nowMs: Long): List<String> {
        val bad = LinkedHashSet<String>()
        for (record in records) {
            if (record.name.isBlank() || record.domain.isBlank()) {
                bad.add("<空键>")
                continue
            }
            if (record.expiresAtMs < CookieRecord.LONG_LIVED || record.issuedAtMs > nowMs) {
                bad.add(record.name)
            }
        }
        return bad.sorted()
    }
}

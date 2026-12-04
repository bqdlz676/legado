package io.legado.app.core.schedule

import io.legado.app.core.schedule.ScheduleConflictWindowContract.ConflictWindowOutcome
import io.legado.app.core.schedule.ScheduleConflictWindowContract.ReminderTier
import io.legado.app.core.schedule.ScheduleConflictWindowContract.ScheduleItem
/**
 * 日程冲突检测与提醒时机判定（纯 JVM 内核，功能侧冻结项）。
 *
 * 〔本件定位〕给定一组半开区间日程 [ScheduleItem]、一组提前量档位 [ReminderTier]、
 * 当前时刻 nowMillis（epoch 毫秒长整型，由接线层注入，core 不直读系统时钟）、衔接缓冲
 * [bufferMillis] 与提醒冷静期 [cooldownMillis]，输出：区间冲突对、缓冲吸收对、逐条目提醒
 * 时刻与抑制原因。只出不可变快照与封闭结论，不持有运行时状态、不抛运行时异常。
 *
 * 〔与既有切片的分工·冻结〕
 * - 调度执行归既有 [ScheduleEngine]：本件不排今日任务、不算逾期欠账、不驱动执行；
 *   只对给定快照做一次性纯判定，结果交上层调度消费。
 * - 行军日程归 W117 [io.legado.app.core.campaign.MarchSchedule]：本件不算单军行程与
 *   粮账，不读战役沙盘字段；两边日程口径各自独立，不互相调用。
 * - 通知投递、状态栏提醒手感、日程表 UI 归接线层 / 视觉侧；core 零 `android.*` /
 *   `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔时间口径〕全程 epoch 毫秒长整型，不引 `java.time` 与时区换算；越界值在数据闸门
 * 显式拒绝。半开区间：[startMillis, endMillis)，端点相接（前一条 end == 后一条 start）
 * 不判重叠。
 *
 * 〔边界口径·冻结〕日程列表空、起止倒挂、缓冲期为负、提前量档为空、时间戳越界、冷静期
 * 为负、条目标识空白 / 重复，全部落 [ConflictWindowOutcome.InsufficientData]，不抛异常、
 * 不补默认值、不出空白态。
 */
interface ScheduleConflictWindowContract {

    /**
     * 日程条目（不可变纯数据）。
     *
     * @param itemId 条目标识；空白串 / 重复登记落 InsufficientData
     * @param title 可读名（仅结论描述回源，不参与判定）
     * @param startMillis 起点（epoch 毫秒，半开区间左闭）；必须落在
     *        [Contract.MIN_EPOCH_MILLIS, Contract.MAX_EPOCH_MILLIS] 内
     * @param endMillis 终点（epoch 毫秒，半开区间右开）；必须 > startMillis，否则为起止倒挂
     */
    data class ScheduleItem(
        val itemId: String,
        val title: String,
        val startMillis: Long,
        val endMillis: Long,
    )

    /**
     * 提醒档位：提前量 leadMillis 为「起点前多少毫秒触发」。
     *
     * @param tierId 档位标识；空白串落 InsufficientData
     * @param label 可读名（仅结论描述回源，不参与择档）
     * @param leadMillis 提前量（毫秒，> 0）；择档时与剩余时长比较
     */
    data class ReminderTier(
        val tierId: String,
        val label: String,
        val leadMillis: Long,
    )

    /** 冲突 / 吸收对类别（封闭集合，禁外部扩展）。 */
    enum class PairKind {
        /** 硬重叠：重叠深度超出缓冲可吸收范围，必须报警。 */
        OVERLAP,

        /** 缓冲吸收：间隔落在衔接缓冲内（或轻微相接被缓冲兜住），视为可衔接，不报警。 */
        BUFFER_ABSORBED,
    }

    /**
     * 相邻日程判定对（不可变）。
     *
     * @param earlierId 起点较早的条目标识（起点相同按标识升序兜底确定性）
     * @param laterId 起点较晚的条目标识
     * @param gapMillis 间隔 = later.start - earlier.end；负值即重叠深度的相反数
     * @param overlapMillis 重叠毫秒数；不重叠为 0
     * @param kind 判定类别：硬重叠 / 缓冲吸收
     * @param reason 判定依据（回源描述，不参与下游算账）
     */
    data class ConflictPair(
        val earlierId: String,
        val laterId: String,
        val gapMillis: Long,
        val overlapMillis: Long,
        val kind: PairKind,
        val reason: String,
    )

    /**
     * 单条目提醒决策（不可变）。
     *
     * @param itemId 条目标识
     * @param remainingMillis 距起点剩余毫秒；已开始为负值
     * @param chosenTier 命中档位；无档位命中（已开始 / 窗口外）为 null
     * @param remindAtMillis 提醒时刻（起点 - 提前量）；无档位时回退为起点
     * @param suppressed 是否被冷静期抑制
     * @param suppressReason 抑制原因；未抑制为 null
     */
    data class ReminderDecision(
        val itemId: String,
        val remainingMillis: Long,
        val chosenTier: ReminderTier?,
        val remindAtMillis: Long,
        val suppressed: Boolean,
        val suppressReason: String?,
    )

    /**
     * 判定封闭结论：无冲突 / 有冲突 / 全部抑制 / 数据不足，四态互斥，禁 null 兜底。
     */
    sealed interface ConflictWindowOutcome {

        /**
         * 无硬冲突：[items] 为入表条目，[reminders] 为逐条目提醒决策，[absorbed] 为缓冲吸收对。
         */
        data class Clear(
            val items: List<ScheduleItem>,
            val reminders: List<ReminderDecision>,
            val absorbed: List<ConflictPair>,
        ) : ConflictWindowOutcome

        /**
         * 存在硬冲突：[pairs] 为报警对，[reason] 写明冲突依据；[reminders] 仍随附供上层评估。
         */
        data class Conflicts(
            val pairs: List<ConflictPair>,
            val reason: String,
            val reminders: List<ReminderDecision>,
            val absorbed: List<ConflictPair>,
        ) : ConflictWindowOutcome

        /** 全部条目被冷静期抑制：[items] 为入表条目，[reason] 写明抑制依据。 */
        data class Suppressed(
            val items: List<ScheduleItem>,
            val reason: String,
            val reminders: List<ReminderDecision>,
        ) : ConflictWindowOutcome

        /** 数据不足：非法 / 缺位输入；上层走待补数据分支，不得解释为「日程无冲突」。 */
        data class InsufficientData(val reason: String) : ConflictWindowOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 时间戳合法下界（闭区间）：epoch 毫秒不得为负；负时间戳属日历数据异常。 */
        const val MIN_EPOCH_MILLIS: Long = 0L

        /** 时间戳合法上界（闭区间）：取 2255 年前后，超出即越界；不按「遥远未来」兜底。 */
        const val MAX_EPOCH_MILLIS: Long = 9_000_000_000_000L

        /**
         * 纯函数判定：快照 → 四态封闭结论。
         *
         * 校验顺序：空表 / 档空闸门 → 缓冲 / 冷静期闸门 → 逐条时间与标识闸门 →
         * 两两区间比对 → 逐条目择档与冷静期 → 结论收口。本函数纯：不读时钟 / 平台状态，不抛异常。
         */
        fun analyze(
            items: List<ScheduleItem>,
            tiers: List<ReminderTier>,
            nowMillis: Long,
            bufferMillis: Long,
            cooldownMillis: Long,
            history: Map<String, Long>,
        ): ConflictWindowOutcome {
            val dataIssue = validate(items, tiers, nowMillis, bufferMillis, cooldownMillis)
            if (dataIssue != null) return ConflictWindowOutcome.InsufficientData(dataIssue)

            val ordered = items.sortedWith(compareBy({ it.startMillis }, { it.itemId }))
            val conflictPairs = mutableListOf<ConflictPair>()
            val absorbedPairs = mutableListOf<ConflictPair>()

            for (i in ordered.indices) {
                for (j in i + 1 until ordered.size) {
                    val pair = comparePair(ordered[i], ordered[j], bufferMillis) ?: continue
                    when (pair.kind) {
                        PairKind.OVERLAP -> conflictPairs += pair
                        PairKind.BUFFER_ABSORBED -> absorbedPairs += pair
                    }
                }
            }

            val reminders = ordered.map {
                decide(it, tiers, nowMillis, cooldownMillis, history)
            }
            val allSuppressed = reminders.isNotEmpty() && reminders.all { it.suppressed }

            when {
                conflictPairs.isNotEmpty() -> return ConflictWindowOutcome.Conflicts(
                    pairs = conflictPairs,
                    reason = "检出 ${conflictPairs.size} 对硬重叠日程，需上层调整排期",
                    reminders = reminders,
                    absorbed = absorbedPairs,
                )
                allSuppressed -> return ConflictWindowOutcome.Suppressed(
                    items = ordered,
                    reason = "全部条目处于提醒冷静期内，本轮不重复提醒",
                    reminders = reminders,
                )
                else -> return ConflictWindowOutcome.Clear(
                    items = ordered,
                    reminders = reminders,
                    absorbed = absorbedPairs,
                )
            }
        }

        /**
         * 半开区间重叠判定：[a.start, a.end) 与 [b.start, b.end) 相交当且仅当
         * `a.start < b.end && b.start < a.end`；端点相接（end == 另一端 start）不相交。
         */
        fun overlaps(a: ScheduleItem, b: ScheduleItem): Boolean =
            a.startMillis < b.endMillis && b.startMillis < a.endMillis

        /**
         * 择档：剩余时长 = start - now；已开始（剩余 < 0）无档位命中。
         * 命中条件：档位提前量 ≥ 剩余时长；近程档优先 = 命中档中提前量最小者。
         */
        fun chooseTier(tiers: List<ReminderTier>, startMillis: Long, nowMillis: Long): ReminderTier? {
            val remaining = startMillis - nowMillis
            if (remaining < 0L) return null
            return tiers.filter { it.leadMillis >= remaining }
                .minByOrNull { it.leadMillis }
        }

        /**
         * 两两比对：硬重叠 / 缓冲吸收 / 正常间隔（返回 null，不进任何对列表）。
         * 轻微相接（重叠深度 ≤ 缓冲）由缓冲兜住；超出缓冲即硬重叠。
         */
        private fun comparePair(
            a: ScheduleItem,
            b: ScheduleItem,
            bufferMillis: Long,
        ): ConflictPair? {
            val gap = b.startMillis - a.endMillis
            val overlap = if (overlaps(a, b)) {
                minOf(a.endMillis, b.endMillis) - maxOf(a.startMillis, b.startMillis)
            } else {
                0L
            }

            if (overlap > 0L) {
                return if (overlap <= bufferMillis) {
                    ConflictPair(
                        earlierId = a.itemId,
                        laterId = b.itemId,
                        gapMillis = gap,
                        overlapMillis = overlap,
                        kind = PairKind.BUFFER_ABSORBED,
                        reason = "重叠 ${overlap}ms，未超出缓冲 ${bufferMillis}ms，按可衔接吸收",
                    )
                } else {
                    ConflictPair(
                        earlierId = a.itemId,
                        laterId = b.itemId,
                        gapMillis = gap,
                        overlapMillis = overlap,
                        kind = PairKind.OVERLAP,
                        reason = "重叠 ${overlap}ms，超出缓冲 ${bufferMillis}ms，硬冲突",
                    )
                }
            }

            // 不重叠：间隔落在缓冲开区间内视为可衔接吸收；缓冲之外为正常间隔。
            if (gap in 0L until bufferMillis) {
                return ConflictPair(
                    earlierId = a.itemId,
                    laterId = b.itemId,
                    gapMillis = gap,
                    overlapMillis = 0L,
                    kind = PairKind.BUFFER_ABSORBED,
                    reason = "间隔 ${gap}ms，小于缓冲 ${bufferMillis}ms，按可衔接吸收",
                )
            }
            return null
        }

        /** 单条目决策：先过冷静期闸门，未抑制再择档；抑制期内不选档位、不重复计时。 */
        private fun decide(
            item: ScheduleItem,
            tiers: List<ReminderTier>,
            nowMillis: Long,
            cooldownMillis: Long,
            history: Map<String, Long>,
        ): ReminderDecision {
            val remaining = item.startMillis - nowMillis
            val lastReminded = history[item.itemId]
            val suppressed = lastReminded != null && nowMillis - lastReminded < cooldownMillis

            if (suppressed) {
                return ReminderDecision(
                    itemId = item.itemId,
                    remainingMillis = remaining,
                    chosenTier = null,
                    remindAtMillis = item.startMillis,
                    suppressed = true,
                    suppressReason = "距上次提醒 ${nowMillis - lastReminded}ms，" +
                        "未过冷静期 ${cooldownMillis}ms",
                )
            }

            val tier = chooseTier(tiers, item.startMillis, nowMillis)
            return ReminderDecision(
                itemId = item.itemId,
                remainingMillis = remaining,
                chosenTier = tier,
                remindAtMillis = tier?.let { item.startMillis - it.leadMillis } ?: item.startMillis,
                suppressed = false,
                suppressReason = null,
            )
        }

        /** 数据闸门：返回中文理由即 InsufficientData；null = 字段齐备可进判定。 */
        private fun validate(
            items: List<ScheduleItem>,
            tiers: List<ReminderTier>,
            nowMillis: Long,
            bufferMillis: Long,
            cooldownMillis: Long,
        ): String? {
            if (items.isEmpty()) return "日程列表为空，无冲突与提醒可判定"
            if (tiers.isEmpty()) return "提醒提前量档为空，无法择档"
            if (bufferMillis < 0L) return "衔接缓冲为 ${bufferMillis}ms（< 0），缓冲数据异常"
            if (cooldownMillis < 0L) return "提醒冷静期为 ${cooldownMillis}ms（< 0），抑制数据异常"
            if (nowMillis < MIN_EPOCH_MILLIS || nowMillis > MAX_EPOCH_MILLIS) {
                return "当前时刻 ${nowMillis} 越界（合法区间 [${MIN_EPOCH_MILLIS}, ${MAX_EPOCH_MILLIS}]）"
            }

            val seenIds = mutableSetOf<String>()
            for (item in items) {
                val id = item.itemId.trim()
                if (id.isEmpty()) return "存在标识空白的日程条目，条目无法归属"
                if (!seenIds.add(id)) return "日程标识「${item.itemId}」重复登记，日程数据异常"
                if (item.startMillis < MIN_EPOCH_MILLIS || item.startMillis > MAX_EPOCH_MILLIS) {
                    return "条目「${item.title}」起点 ${item.startMillis} 越界"
                }
                if (item.endMillis < MIN_EPOCH_MILLIS || item.endMillis > MAX_EPOCH_MILLIS) {
                    return "条目「${item.title}」终点 ${item.endMillis} 越界"
                }
                if (item.endMillis <= item.startMillis) {
                    return "条目「${item.title}」起止倒挂：起点 ${item.startMillis} ≥ 终点 ${item.endMillis}"
                }
            }

            for (tier in tiers) {
                if (tier.tierId.isBlank()) return "存在标识空白的提醒档位，档位无法归属"
                if (tier.leadMillis <= 0L) {
                    return "档位「${tier.label}」提前量 ${tier.leadMillis}ms（≤ 0），档位数据异常"
                }
            }
            return null
        }
    }
}

/**
 * 日程冲突判定门面（归功能侧）：规则收口在 [ScheduleConflictWindowContract.Contract]，
 * 本对象只做门面转发。写法口径同 [MarchScheduleAdvisor]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object ScheduleConflictWindow : ScheduleConflictWindowContract {

    /** 冲突与提醒判定门面：委托 [ScheduleConflictWindowContract.Contract.analyze]，纯函数无附加状态。 */
    fun analyze(
        items: List<ScheduleConflictWindowContract.ScheduleItem>,
        tiers: List<ScheduleConflictWindowContract.ReminderTier>,
        nowMillis: Long,
        bufferMillis: Long,
        cooldownMillis: Long,
        history: Map<String, Long>,
    ): ScheduleConflictWindowContract.ConflictWindowOutcome =
        ScheduleConflictWindowContract.Contract.analyze(
            items, tiers, nowMillis, bufferMillis, cooldownMillis, history,
        )
}

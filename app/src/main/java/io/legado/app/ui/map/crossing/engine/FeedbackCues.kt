package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.SnapshotDiff
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 回合变化 → 反馈提示纯函数（GOTY-25，纯 JVM 状态层）。
 *
 * 分层定位：本对象只吃两条不可变 [TurnSnapshot]、产出确定性的 [FeedbackCue] 列表；
 * 不持有时钟、随机数、Compose 状态或控制器内部，也不拼任何 UI 文案 / 说教句。
 * 演出、音效、震动等下游消费者按 [FeedbackCue.kind] / [FeedbackCue.severity] 取数，
 * 提示里的数字与枚举均可回源到快照真实字段。
 *
 * 口径边界（基线字段不支持的事实一律不臆造）：
 * - 据点归属变化：[TurnSnapshot] 不下发 pointHolders（该表只在 BranchSnapshot），本层不算据点易主。
 * - 跨军距离接敌：lat/lng 对情报雾敌军掩码为 NaN，且无独立「交战中」标志，本层只消费
 *   引擎自带的 [CorpsView.exposed] 姿态转折，不另算两军距离。
 * - 兵力增员、士气回升、阵亡后复活等好转事实：不在本回合反馈提示口径内，静默不产出。
 */
object FeedbackCues {

    /** 提示类别：只描述快照间可核对的事实，不映射颜色 / 音色。 */
    enum class CueKind {
        /** 单回合兵力净损失（增兵不计）。 */
        STRENGTH_LOSS,

        /** 士气档位下调（高昂→平稳→动摇→溃散方向）。 */
        MORALE_DROP,

        /** 存活 → 阵亡 / 溃散：alive 由真转假。 */
        ROUTED,

        /** 投降：surrendered 由假转真。 */
        SURRENDERED,

        /** 上一回合在册、本回合缺编（出局 / 被移出棋盘）。 */
        CORPS_LOST_IN_ORDER,

        /** 上一回合缺编、本回合在册（归建 / 新投入）。 */
        CORPS_APPEARED,

        /**
         * 暴露姿态由假转真。引擎口径下 exposed 三态合一：接战、穿越敌军视野、佯退诱出；
         * 本提示只复述「姿态转入暴露」这一事实，不替引擎断定具体是哪一种触发。
         */
        CONTACT_EXPOSED,
    }

    /** 严重度排序键：rank 越大越优先；下游演出 / 音效按此分级，不做红绿色块映射。 */
    enum class CueSeverity(val rank: Int) {
        CRITICAL(4),
        HIGH(3),
        MODERATE(2),
        MILD(1),
    }

    /**
     * 单条反馈提示。
     *
     * 可选数字 / 枚举只填本类别相关的字段：兵力类填 strengthFrom / strengthTo / loss；
     * 士气类填 moraleFrom / moraleTo；存亡类填 aliveFrom / aliveTo；投降、暴露类同理。
     * 其余字段保持 null，下游不得跨类别反推。
     */
    data class FeedbackCue(
        val corpsId: String,
        val corpsName: String,
        val sideId: String,
        val kind: CueKind,
        val severity: CueSeverity,
        val strengthFrom: Double? = null,
        val strengthTo: Double? = null,
        val loss: Double? = null,
        val moraleFrom: Morale? = null,
        val moraleTo: Morale? = null,
        val aliveFrom: Boolean? = null,
        val aliveTo: Boolean? = null,
        val surrenderedFrom: Boolean? = null,
        val surrenderedTo: Boolean? = null,
        val exposedFrom: Boolean? = null,
        val exposedTo: Boolean? = null,
    )

    /**
     * 对比上一快照与当前快照，产出本回合反馈提示列表。
     *
     * @param prev 上一回合快照；null 表示无上游状态（首回合 / 缺侧），整列回落空列表。
     * @param current 当前回合快照；null 同理回落空列表，不抛。
     * @return 确定性排序的提示列表；两快照一致时为空列表。不修改入参。
     */
    fun cues(prev: TurnSnapshot?, current: TurnSnapshot?): List<FeedbackCue> {
        if (prev == null || current == null) return emptyList()
        val prevById = prev.corps.associateBy { it.id }
        val curById = current.corps.associateBy { it.id }
        val ids = (prevById.keys + curById.keys).sorted()
        val out = mutableListOf<FeedbackCue>()
        for (id in ids) {
            val p = prevById[id]
            val c = curById[id]
            if (p == null || c == null) {
                orderTransition(id, p, c)?.let(out::add)
                continue
            }
            out += corpsDelta(p, c)
        }
        return out.sortedWith(
            compareByDescending<FeedbackCue> { it.severity.rank }
                .thenBy { it.corpsId }
                .thenBy { it.kind.name },
        )
    }

    /** 一侧在册、一侧缺编：只按存亡事实出提示，不逐项比兵力 / 位置。 */
    private fun orderTransition(id: String, p: CorpsView?, c: CorpsView?): FeedbackCue? {
        val name = p?.name ?: c?.name ?: id
        val side = p?.sideId ?: c?.sideId ?: ""
        return when {
            p != null && c == null -> FeedbackCue(
                corpsId = id,
                corpsName = name,
                sideId = side,
                kind = CueKind.CORPS_LOST_IN_ORDER,
                severity = CueSeverity.CRITICAL,
                aliveFrom = p.alive,
                aliveTo = false,
            )
            p == null && c != null -> FeedbackCue(
                corpsId = id,
                corpsName = name,
                sideId = side,
                kind = CueKind.CORPS_APPEARED,
                severity = CueSeverity.MILD,
                aliveFrom = false,
                aliveTo = c.alive,
            )
            else -> null
        }
    }

    /** 逐军对比在册双方的真实字段，各类事实独立成条，互不合并。 */
    private fun corpsDelta(p: CorpsView, c: CorpsView): List<FeedbackCue> {
        val cues = mutableListOf<FeedbackCue>()
        strengthLoss(p, c)?.let(cues::add)
        moraleDrop(p, c)?.let(cues::add)
        if (p.alive && !c.alive) {
            cues += FeedbackCue(
                corpsId = c.id,
                corpsName = c.name,
                sideId = c.sideId,
                kind = CueKind.ROUTED,
                severity = CueSeverity.CRITICAL,
                aliveFrom = true,
                aliveTo = false,
                strengthFrom = p.strength,
                strengthTo = c.strength,
            )
        }
        if (!p.surrendered && c.surrendered) {
            cues += FeedbackCue(
                corpsId = c.id,
                corpsName = c.name,
                sideId = c.sideId,
                kind = CueKind.SURRENDERED,
                severity = CueSeverity.HIGH,
                surrenderedFrom = false,
                surrenderedTo = true,
            )
        }
        if (!p.exposed && c.exposed) {
            cues += FeedbackCue(
                corpsId = c.id,
                corpsName = c.name,
                sideId = c.sideId,
                kind = CueKind.CONTACT_EXPOSED,
                severity = CueSeverity.MODERATE,
                exposedFrom = false,
                exposedTo = true,
            )
        }
        return cues
    }

    /** 兵力净损失：超出与分支对比同口径的容差才计入；非有限值 / 兵力回升不出提示。 */
    private fun strengthLoss(p: CorpsView, c: CorpsView): FeedbackCue? {
        if (!p.strength.isFinite() || !c.strength.isFinite()) return null
        val loss = p.strength - c.strength
        if (loss <= SnapshotDiff.STRENGTH_EPSILON) return null
        return FeedbackCue(
            corpsId = c.id,
            corpsName = c.name,
            sideId = c.sideId,
            kind = CueKind.STRENGTH_LOSS,
            severity = strengthSeverity(p.strength, loss),
            strengthFrom = p.strength,
            strengthTo = c.strength,
            loss = loss,
        )
    }

    /** 士气降档：仅档位序号增大（向溃散方向）出提示；升档静默，不产「降档」条。 */
    private fun moraleDrop(p: CorpsView, c: CorpsView): FeedbackCue? {
        if (moraleOrdinal(c.morale) <= moraleOrdinal(p.morale)) return null
        return FeedbackCue(
            corpsId = c.id,
            corpsName = c.name,
            sideId = c.sideId,
            kind = CueKind.MORALE_DROP,
            severity = moraleSeverity(p.morale, c.morale),
            moraleFrom = p.morale,
            moraleTo = c.morale,
        )
    }

    /** 兵力损失分级：按损失占上回合兵力比例；基数为 0 时回落 MILD，不除零。 */
    private fun strengthSeverity(prev: Double, loss: Double): CueSeverity {
        if (prev <= 0.0) return CueSeverity.MILD
        val ratio = loss / prev
        return when {
            ratio >= 0.30 -> CueSeverity.HIGH
            ratio >= 0.10 -> CueSeverity.MODERATE
            else -> CueSeverity.MILD
        }
    }

    /** 士气降档分级：落到溃散档或连降两级为 HIGH，单档下调为 MODERATE。 */
    private fun moraleSeverity(from: Morale, to: Morale): CueSeverity {
        if (to == Morale.BROKEN) return CueSeverity.HIGH
        return if (moraleOrdinal(to) - moraleOrdinal(from) >= 2) CueSeverity.HIGH else CueSeverity.MODERATE
    }

    /** 士气档位序：HIGH=0 … BROKEN=3，序号越大越差；与枚举声明顺序一致。 */
    private fun moraleOrdinal(m: Morale): Int = Morale.entries.indexOf(m)
}

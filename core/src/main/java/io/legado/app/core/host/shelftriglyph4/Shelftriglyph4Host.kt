package io.legado.app.core.host.shelftriglyph4

import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Event
import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Mark
import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Stage
import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Stats
import io.legado.app.core.host.shelftriglyph4.Triglyph4Spec
import io.legado.app.core.host.shelftriglyph4.Triglyph4State

/**
 * 三竖槽饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，槽数 / 槽宽钳制与
 * 拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grooves 钳到 [2, 6]，越界计 clamped。
 * - ② glyphMm 钳到 [30, 140]，越界计 clamped。
 * - ③ rhythm = 槽数/6×0.4 + 槽宽/140×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ grooves > 5 时 crowded=true，计 crowded（5 不判）。
 * - ⑤ 同槽数 / 同槽宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / crowded）/ Empty（未设槽数）/ Failed。
 */
class Shelftriglyph4Host {

    private companion object {
        /** 槽数下限（判据①）。 */
        const val GROOVES_MIN = 2

        /** 槽数上限（判据①）。 */
        const val GROOVES_MAX = 6

        /** 槽宽下限（判据②）。 */
        const val GLYPH_MIN = 30

        /** 槽宽上限（判据②）。 */
        const val GLYPH_MAX = 140

        /** 拥挤阈值：槽数严格大于此值判 crowded（判据④）。 */
        const val CROWDED_ABOVE = 5

        /** 槽数折合节奏感权重（判据③）。 */
        const val WEIGHT_GROOVES = 0.4f

        /** 槽宽折合节奏感权重（判据③）。 */
        const val WEIGHT_GLYPH = 0.6f
    }

    /** 当前槽饰快照（不可变，外部只读）；未设槽数时规格为零值。 */
    var state: Triglyph4State = Triglyph4State(
        spec = Triglyph4Spec(grooves = 0, glyphMm = 0),
        rhythm = 0f,
        crowded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelftriglyph4Stage = Shelftriglyph4Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelftriglyph4Mark = Shelftriglyph4Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelftriglyph4Stats = Shelftriglyph4Stats.Empty
        private set

    /** 当前槽数；null 表示未设槽数（Empty）。 */
    private var grooves: Int? = null

    /** 当前槽宽（判据②）。 */
    private var glyph: Int = 0

    /** 是否已设过槽数；未设落 Empty（判据⑥）。 */
    private var groovesSet: Boolean = false

    /** 槽宽是否已设过；用于区分首次下发与同值幂等。 */
    private var glyphSet: Boolean = false

    /** 拥挤判定是否已有槽数 setter 成功回读；首字段未配给时默认值不参与从属判定。 */
    private var crowdSet: Boolean = false

    /** 降级置位：发生过 clamped / crowded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelftriglyph4Event): Triglyph4State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelftriglyph4Event.SetGrooves -> onSetGrooves(event.n)
            is Shelftriglyph4Event.SetGlyph -> onSetGlyph(event.mm)
            is Shelftriglyph4Event.Reset -> onReset()
        }
    }

    private fun onSetGrooves(raw: Int): Triglyph4State {
        if (stage == Shelftriglyph4Stage.Failed) {
            return reject()
        }
        val stored = grooves
        if (groovesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelftriglyph4Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < GROOVES_MIN || raw > GROOVES_MAX
        grooves = raw.coerceIn(GROOVES_MIN, GROOVES_MAX)
        groovesSet = true
        crowdSet = true
        // 判据④：只在 false→true 跃迁时落一次拥挤账，重复落定事件不重复累计。
        val wasCrowded = crowdedOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val crowded = crowdedOf()
        if (crowded) {
            degraded = true
            if (!wasCrowded) {
                stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
            }
        }
        lastMark = when {
            crowded -> Shelftriglyph4Mark.CROWDED
            clamped -> Shelftriglyph4Mark.CLAMPED
            else -> Shelftriglyph4Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlyph(raw: Int): Triglyph4State {
        if (stage == Shelftriglyph4Stage.Failed) {
            return reject()
        }
        if (!groovesSet) {
            return reject()
        }
        if (glyphSet && raw == glyph) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelftriglyph4Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < GLYPH_MIN || raw > GLYPH_MAX
        glyph = raw.coerceIn(GLYPH_MIN, GLYPH_MAX)
        glyphSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelftriglyph4Mark.CLAMPED else Shelftriglyph4Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Triglyph4State {
        grooves = null
        glyph = 0
        groovesSet = false
        glyphSet = false
        crowdSet = false
        degraded = false
        reason = null
        stage = Shelftriglyph4Stage.Empty
        lastMark = Shelftriglyph4Mark.PLAIN
        return publish()
    }

    /** 节奏感：槽数/6×0.4 + 槽宽/140×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun rhythmOf(): Float {
        val groovesPart = (grooves ?: 0).toFloat() / 6f * WEIGHT_GROOVES
        val glyphPart = glyph.toFloat() / 140f * WEIGHT_GLYPH
        val raw = minOf(1f, groovesPart + glyphPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 拥挤：槽数严格大于 5（判据④）；仅槽数 setter 成功后回读。 */
    private fun crowdedOf(): Boolean = crowdSet && (grooves ?: 0) > CROWDED_ABOVE

    private fun refreshStage() {
        if (stage == Shelftriglyph4Stage.Failed) {
            return
        }
        stage = when {
            !groovesSet -> Shelftriglyph4Stage.Empty
            degraded -> Shelftriglyph4Stage.Degraded
            else -> Shelftriglyph4Stage.Ready
        }
    }

    private fun reject(): Triglyph4State {
        lastMark = Shelftriglyph4Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /**
     * 非法输入落 Failed。本包入参为 Int，无 NaN / Inf 可能，此方法为 INVALID 契约对齐保留，
     * 运行期不可达；后续若新增浮点入参，需先接此校验并补对应测试。
     */
    @Suppress("unused")
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelftriglyph4Stage.Failed
        lastMark = Shelftriglyph4Mark.INVALID
    }

    private fun publish(): Triglyph4State {
        val spec = Triglyph4Spec(grooves = grooves ?: 0, glyphMm = glyph)
        state = Triglyph4State(spec = spec, rhythm = rhythmOf(), crowded = crowdedOf())
        return state
    }
}

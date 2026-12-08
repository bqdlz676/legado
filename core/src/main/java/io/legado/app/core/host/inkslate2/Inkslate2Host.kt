package io.legado.app.core.host.inkslate2

import kotlin.math.min

/**
 * 石板灰状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，石份 / 胶比钳制、不透明度折算与起皮判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① stoneParts 钳到 [0, 18]，越界计 clamped。
 * - ② glueRatio 钳到 [0, 1]，越界计 clamped；NaN / ±Inf 落 Failed。
 * - ③ opacity = min(1, 石份/18×0.75 + 胶比×0.25)，钳到 [0,1]。
 * - ④ glueRatio < 0.15f 时 flaking = true，计 flaking。
 * - ⑤ 同一 (石份, 胶比) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / flaking）/ Empty（未设石份）/ Failed。
 */
class Inkslate2Host {

    private companion object {
        /** 石粉份数下限（判据①）。 */
        const val STONE_MIN = 0

        /** 石粉份数上限（判据①）。 */
        const val STONE_MAX = 18

        /** 石份折算分母（判据③）。 */
        const val STONE_DIVISOR = 18f

        /** 胶比下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶比上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 起皮闸门：胶比严格小于此值判起皮（判据④）。 */
        const val FLAKE_BELOW = 0.15f

        /** 石份折合不透明度权重（判据③）。 */
        const val STONE_WEIGHT = 0.75f

        /** 胶比折合不透明度权重（判据③）。 */
        const val GLUE_WEIGHT = 0.25f

        /** 不透明度归一上限（判据③）。 */
        const val OPACITY_MAX = 1f
    }

    /** 当前石板灰快照（不可变，外部只读）。 */
    var state: Inkslate2State = Inkslate2State(
        spec = Inkslate2Spec(stoneParts = 0, glueRatio = 0f),
        opacity = 0f,
        flaking = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkslate2Stage = Inkslate2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkslate2Mark = Inkslate2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkslate2Stats = Inkslate2Stats.Empty
        private set

    /** 石份是否已设置；未设置落 Empty（判据⑥）。 */
    private var stoneSet: Boolean = false

    /** 当前归一后的石粉份数。 */
    private var stone: Int = 0

    /** 当前归一后的胶比。 */
    private var glue: Float = 0f

    /** 胶比是否已设置；未设置前不触发不透明度折算（边界守卫）。 */
    private var glueSet: Boolean = false

    /** 当前覆盖不透明度。 */
    private var opacity: Float = 0f

    /** 当前是否起皮。 */
    private var flaking: Boolean = false

    /** 降级置位：发生过 clamped / flaking 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkslate2Event): Inkslate2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkslate2Event.SetStone -> onSetStone(event.n)
            is Inkslate2Event.SetGlue -> onSetGlue(event.v)
            Inkslate2Event.Reset -> onReset()
        }
    }

    private fun onSetStone(n: Int): Inkslate2State {
        if (stage == Inkslate2Stage.Failed) {
            return reject()
        }
        val clamped = n < STONE_MIN || n > STONE_MAX
        val stoneClamped = n.coerceIn(STONE_MIN, STONE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stoneSet && stone == stoneClamped && glue == this.glue) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkslate2Mark.IDEMPOTENT
            return publish()
        }
        stone = stoneClamped
        stoneSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (flaking) {
            degraded = true
            stats = stats.copy(flakingCount = stats.flakingCount + 1)
        }
        lastMark = when {
            flaking -> Inkslate2Mark.FLAKING
            clamped -> Inkslate2Mark.CLAMPED
            else -> Inkslate2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlue(v: Float): Inkslate2State {
        if (stage == Inkslate2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设石份时胶比动作被拒，快照保持空态。
        if (!stoneSet) {
            return reject()
        }
        if (!v.isFinite()) {
            fail("胶比含非有限浮点值：$v")
            return state
        }
        val clamped = v < GLUE_MIN || v > GLUE_MAX
        val glueClamped = v.coerceIn(GLUE_MIN, GLUE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (glueSet && glue == glueClamped && stone == this.stone) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkslate2Mark.IDEMPOTENT
            return publish()
        }
        glue = glueClamped
        glueSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (flaking) {
            degraded = true
            stats = stats.copy(flakingCount = stats.flakingCount + 1)
        }
        lastMark = when {
            flaking -> Inkslate2Mark.FLAKING
            clamped -> Inkslate2Mark.CLAMPED
            else -> Inkslate2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 不透明度 = min(1, 石份/18×0.75 + 胶比×0.25)；起皮 = 胶比 < 0.15（判据③④）。 */
    private fun recompute() {
        if (!stoneSet || !glueSet) {
            opacity = 0f
            flaking = false
            return
        }
        val stonePart = stone / STONE_DIVISOR * STONE_WEIGHT
        val gluePart = glue * GLUE_WEIGHT
        val raw = stonePart + gluePart
        opacity = min(1f, raw).coerceIn(0f, OPACITY_MAX)
        flaking = glue < FLAKE_BELOW
    }

    private fun onReset(): Inkslate2State {
        stoneSet = false
        stone = 0
        glue = 0f
        glueSet = false
        opacity = 0f
        flaking = false
        degraded = false
        stage = Inkslate2Stage.Empty
        reason = null
        lastMark = Inkslate2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkslate2Stage.Failed) {
            return
        }
        stage = when {
            !stoneSet -> Inkslate2Stage.Empty
            degraded -> Inkslate2Stage.Degraded
            else -> Inkslate2Stage.Ready
        }
    }

    private fun reject(): Inkslate2State {
        lastMark = Inkslate2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkslate2Stage.Failed
        lastMark = Inkslate2Mark.INVALID
    }

    private fun publish(): Inkslate2State {
        state = Inkslate2State(
            spec = Inkslate2Spec(stoneParts = stone, glueRatio = glue),
            opacity = opacity,
            flaking = flaking,
        )
        return state
    }
}

package io.legado.app.core.host.shelfcrepidoma3

import io.legado.app.core.host.shelfcrepidoma3.Crepidoma3Spec
import io.legado.app.core.host.shelfcrepidoma3.Crepidoma3State
import io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Mark
import io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Stage
import io.legado.app.core.host.shelfcrepidoma3.Shelfcrepidoma3Event
import io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Stats
import kotlin.math.min

/**
 * 台基层（crepidoma3）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，层数 / 基座厚钳制与缺损判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① courses 钳到 [1, 8]，越界计 clamped。
 * - ② plinthMm 钳到 [180, 1000]，越界计 clamped。
 * - ③ footing = min(1, 层数/8×0.45 + 基座厚/1000×0.55)，钳到 [0,1]。
 * - ④ plinthMm 严格小于 260 时 chipped=true，计 chipped（260 不判）。
 * - ⑤ 同一 (courses, plinthMm) 幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（有 clamped / chipped）/ Empty（未设层数）/ Failed。
 * - ⑦ 未设层数时基座厚动作被拒，计 rejected。
 */
class ShelfCrepidoma3Host {

    private companion object {
        /** 层数下限（判据①）。 */
        const val COURSES_MIN = 1

        /** 层数上限（判据①）。 */
        const val COURSES_MAX = 8

        /** 基座厚下限（判据②）。 */
        const val PLINTH_MIN = 180

        /** 基座厚上限（判据②）。 */
        const val PLINTH_MAX = 1000

        /** 缺损阈值：基座厚严格小于此值判 chipped（判据④）。 */
        const val CHIPPED_BELOW = 260

        /** 层数折合承托感权重（判据③）。 */
        const val WEIGHT_COURSES = 0.45f

        /** 基座厚折合承托感权重（判据③）。 */
        const val WEIGHT_PLINTH = 0.55f

        /** 层数归一满量程（判据③）。 */
        const val COURSES_FULL = 8f

        /** 基座厚归一满量程（判据③）。 */
        const val PLINTH_FULL = 1000f
    }

    /** 当前台基快照（不可变，外部只读）；未设层数时规格为零值。 */
    var state: Crepidoma3State = Crepidoma3State(
        spec = Crepidoma3Spec(courses = 0, plinthMm = 0),
        footing = 0f,
        chipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfCrepidoma3Stage = ShelfCrepidoma3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfCrepidoma3Mark = ShelfCrepidoma3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfCrepidoma3Stats = ShelfCrepidoma3Stats.Empty
        private set

    /** 当前层数；null 表示未设层数（Empty）。 */
    private var courses: Int? = null

    /** 当前归一后的基座厚 mm（判据②）。 */
    private var plinth: Int = PLINTH_MIN

    /** 基座厚是否已设过；用于缺损守卫与首次下发区分。 */
    private var plinthSet: Boolean = false

    /** 降级置位：发生过 clamped / chipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfcrepidoma3Event): Crepidoma3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfcrepidoma3Event.SetCourses -> onSetCourses(event.n)
            is Shelfcrepidoma3Event.SetPlinth -> onSetPlinth(event.mm)
            Shelfcrepidoma3Event.Reset -> onReset()
        }
    }

    private fun onSetCourses(raw: Int): Crepidoma3State {
        if (stage == ShelfCrepidoma3Stage.Failed) {
            return reject()
        }
        val stored = courses
        val clamped = raw < COURSES_MIN || raw > COURSES_MAX
        val coursesClamped = raw.coerceIn(COURSES_MIN, COURSES_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stored != null && coursesClamped == stored && plinth == this.plinth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfCrepidoma3Mark.IDEMPOTENT
            return publish()
        }

        courses = coursesClamped
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 缺损只由基座厚决定，层数 setter 不触发 chipped 计数与 CHIPPED 标记（W586 守卫口径）。
        lastMark = if (clamped) ShelfCrepidoma3Mark.CLAMPED else ShelfCrepidoma3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPlinth(raw: Int): Crepidoma3State {
        if (stage == ShelfCrepidoma3Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设层数时基座厚动作被拒，快照保持空态。
        if (courses == null) {
            return reject()
        }

        val clamped = raw < PLINTH_MIN || raw > PLINTH_MAX
        val plinthClamped = raw.coerceIn(PLINTH_MIN, PLINTH_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (plinthSet && plinthClamped == plinth && courses == this.courses) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfCrepidoma3Mark.IDEMPOTENT
            return publish()
        }

        plinth = plinthClamped
        plinthSet = true
        val chipped = chippedOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        lastMark = when {
            chipped -> ShelfCrepidoma3Mark.CHIPPED
            clamped -> ShelfCrepidoma3Mark.CLAMPED
            else -> ShelfCrepidoma3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 承托感：层数/8×0.45 + 基座厚/1000×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun footingOf(): Float {
        val coursesPart = (courses ?: 0).toFloat() / COURSES_FULL * WEIGHT_COURSES
        val plinthPart = plinth.toFloat() / PLINTH_FULL * WEIGHT_PLINTH
        val raw = min(1f, coursesPart + plinthPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 缺损：基座厚严格小于 260；基座厚未设过守卫为 false（判据④）。 */
    private fun chippedOf(): Boolean = plinthSet && plinth < CHIPPED_BELOW

    private fun onReset(): Crepidoma3State {
        courses = null
        plinth = PLINTH_MIN
        plinthSet = false
        degraded = false
        stage = ShelfCrepidoma3Stage.Empty
        reason = null
        lastMark = ShelfCrepidoma3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfCrepidoma3Stage.Failed) {
            return
        }
        stage = when {
            courses == null -> ShelfCrepidoma3Stage.Empty
            degraded -> ShelfCrepidoma3Stage.Degraded
            else -> ShelfCrepidoma3Stage.Ready
        }
    }

    private fun reject(): Crepidoma3State {
        lastMark = ShelfCrepidoma3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfCrepidoma3Stage.Failed
        lastMark = ShelfCrepidoma3Mark.INVALID
    }

    private fun publish(): Crepidoma3State {
        state = Crepidoma3State(
            spec = Crepidoma3Spec(courses = courses ?: 0, plinthMm = plinth),
            footing = footingOf(),
            chipped = chippedOf(),
        )
        return state
    }
}

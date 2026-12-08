package io.legado.app.core.host.goldleaf

import io.legado.app.core.host.goldleaf.GoldleafEvent
import io.legado.app.core.host.goldleaf.GoldleafMark
import io.legado.app.core.host.goldleaf.GoldleafStage
import io.legado.app.core.host.goldleaf.GoldleafState
import io.legado.app.core.host.goldleaf.GoldleafStats
import io.legado.app.core.host.goldleaf.LeafPatch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * 金箔贴面状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① region 只允许 标题 / 边框 / 纹章，其他回落 标题计 invalid。
 * - ② loss 钳到 [0, 1]，越界计 clamped。
 * - ③ lightAngle 归一化到 [0, 360)，越界按取模回绕计 wrapped。
 * - ④ sheen = 平均 (1-loss) × |cos(angle)|，结果钳到 [0, 1]；角度先转弧度再取 cos。
 * - ⑤ patches 为空时 sheen 恒 0 计 empty。
 * - ⑥ 四态 Ready / Degraded(invalid/clamped/wrapped) / Empty(无箔片) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，快照内不产生 NaN。
 */
class GoldleafHost {

    private companion object {
        /** 损耗下限（判据②）。 */
        const val LOSS_MIN = 0f

        /** 损耗上限。 */
        const val LOSS_MAX = 1f

        /** 角度回绕周期（度，判据③）。 */
        const val ANGLE_CYCLE = 360f

        /** 兜底光照角度（度，未设前的快照值）。 */
        const val DEFAULT_ANGLE = 0f

        /** 白名单区域名（判据①）。 */
        val REGION_WHITELIST: Set<String> = setOf("标题", "边框", "纹章")

        /** 非法区域回落值（判据①）。 */
        const val FALLBACK_REGION = "标题"
    }

    /** 当前金箔快照（不可变，外部只读）。 */
    var state: GoldleafState = GoldleafState(
        patches = emptyList(),
        lightAngle = DEFAULT_ANGLE,
        sheen = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GoldleafStage = GoldleafStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GoldleafMark = GoldleafMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GoldleafStats = GoldleafStats.Empty
        private set

    /** 当前归一化箔片清单。 */
    private var patches: List<LeafPatch> = emptyList()

    /** 当前归一化光照角度（度）。 */
    private var lightAngle: Float = DEFAULT_ANGLE

    /** 当前可见光泽 [0,1]。 */
    private var sheen: Float = 0f

    /** 降级置位：发生过 invalid / clamped / wrapped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GoldleafEvent): GoldleafState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GoldleafEvent.DataReady -> onDataReady(event.patches)
            is GoldleafEvent.SetLight -> onSetLight(event.angle)
            is GoldleafEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<LeafPatch>): GoldleafState {
        if (stage == GoldleafStage.Failed) {
            return reject()
        }
        val normalized = mutableListOf<LeafPatch>()
        var invalidRegions = 0
        var clampedLoss = 0
        for (patch in raw) {
            if (!patch.loss.isNaN() && !patch.loss.isInfinite()) {
                // 判据①：区域名不在白名单回落标题；判据②：损耗越界钳回。
                val region = if (patch.region in REGION_WHITELIST) patch.region else FALLBACK_REGION
                if (region != patch.region) {
                    invalidRegions += 1
                }
                val loss = patch.loss.coerceIn(LOSS_MIN, LOSS_MAX)
                if (loss != patch.loss) {
                    clampedLoss += 1
                }
                normalized.add(LeafPatch(region = region, loss = loss))
            } else {
                fail("箔片损耗含非有限浮点值：$patch")
                return state
            }
        }
        patches = normalized
        if (normalized.isEmpty()) {
            // 判据⑤：空清单光泽恒 0 计 empty。
            sheen = 0f
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = GoldleafMark.EMPTY
        } else {
            sheen = computeSheen()
            if (invalidRegions > 0) {
                degraded = true
                stats = stats.copy(invalidCount = stats.invalidCount + invalidRegions)
            }
            if (clampedLoss > 0) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + clampedLoss)
            }
            lastMark = when {
                invalidRegions > 0 -> GoldleafMark.INVALID
                clampedLoss > 0 -> GoldleafMark.CLAMPED
                else -> GoldleafMark.PLAIN
            }
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLight(rawAngle: Float): GoldleafState {
        if (stage == GoldleafStage.Failed) {
            return reject()
        }
        if (rawAngle.isNaN() || rawAngle.isInfinite()) {
            fail("光照角度含非有限浮点值：$rawAngle")
            return state
        }
        // 判据③：归一化到 [0, 360)，越界按取模回绕计 wrapped。
        val wrapped = rawAngle < 0f || rawAngle >= ANGLE_CYCLE
        val angle = ((rawAngle % ANGLE_CYCLE) + ANGLE_CYCLE) % ANGLE_CYCLE
        lightAngle = angle
        sheen = computeSheen()
        if (wrapped) {
            degraded = true
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
            lastMark = GoldleafMark.WRAPPED
        } else {
            lastMark = GoldleafMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GoldleafState {
        patches = emptyList()
        lightAngle = DEFAULT_ANGLE
        sheen = 0f
        degraded = false
        stage = GoldleafStage.Empty
        reason = null
        lastMark = GoldleafMark.PLAIN
        return publish()
    }

    /** 判据④：平均 (1-loss) × |cos(angle)|，结果钳到 [0, 1]；角度先转弧度。 */
    private fun computeSheen(): Float {
        if (patches.isEmpty()) {
            return 0f
        }
        val avgSurvival = patches.map { 1f - it.loss }.average().toFloat()
        // 角度由度转弧度：整周 360° 对应 2π，因子为 2·PI / 360（同仓 RingMask `angleDeg * PI / 180` 口径）。
        val radians = lightAngle * (2 * PI / ANGLE_CYCLE)
        val cosFactor = abs(cos(radians)).toFloat()
        return (avgSurvival * cosFactor).coerceIn(LOSS_MIN, LOSS_MAX)
    }

    private fun refreshStage() {
        if (stage == GoldleafStage.Failed) {
            return
        }
        stage = when {
            patches.isEmpty() -> GoldleafStage.Empty
            degraded -> GoldleafStage.Degraded
            else -> GoldleafStage.Ready
        }
    }

    private fun reject(): GoldleafState {
        lastMark = GoldleafMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = GoldleafStage.Failed
        lastMark = GoldleafMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): GoldleafState {
        val next = GoldleafState(
            patches = patches,
            lightAngle = lightAngle,
            sheen = sheen,
        )
        state = next
        return next
    }
}

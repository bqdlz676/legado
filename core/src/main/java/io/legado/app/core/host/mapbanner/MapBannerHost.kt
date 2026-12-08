package io.legado.app.core.host.mapbanner

import io.legado.app.core.host.mapbanner.Banner
import io.legado.app.core.host.mapbanner.BannerMark
import io.legado.app.core.host.mapbanner.BannerStage
import io.legado.app.core.host.mapbanner.BannerState
import io.legado.app.core.host.mapbanner.MapBannerEvent
import io.legado.app.core.host.mapbanner.MapBannerStats

/**
 * 地图旗标状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① zoom < 0.8 时只显示 priority ≥2 的旗标，防糊屏，被挡下者计 filtered。
 * - ② zoom 钳到 [0.3, 4.0]，越界计 clamped。
 * - ③ 旗标 x/y 钳到 [0,1]，越界计 clamped。
 * - ④ [MapBannerEvent.Focus] 到不存在 id 被拒；成功则仅保留该旗标在 visible 并记 focusId。
 * - ⑤ 同 id 重复 [MapBannerEvent.DataReady] 写覆盖，计 overwrite。
 * - ⑥ 四态 Ready / Degraded(filtered/clamped/overwrite) / Empty(尚无被接受事件) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 快照。
 */
class MapBannerHost {

    private companion object {
        /** 缩放下限（判据②）。 */
        const val ZOOM_MIN = 0.3f

        /** 缩放上限。 */
        const val ZOOM_MAX = 4.0f

        /** 低倍过滤阈值：zoom 低于此值只留高优先级（判据①）。 */
        const val FILTER_ZOOM = 0.8f

        /** 低倍缩放保留的优先级下限。 */
        const val PRIORITY_MIN = 2

        /** 兜底缩放级别。 */
        const val DEFAULT_ZOOM = 1.0f
    }

    /** 当前旗标墙快照（不可变，外部只读）。 */
    var state: BannerState = BannerState(
        banners = emptyList(),
        zoom = DEFAULT_ZOOM,
        visible = emptyList(),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BannerStage = BannerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BannerMark = BannerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MapBannerStats = MapBannerStats.Empty
        private set

    /** 当前聚焦旗标 id；无聚焦为 null（判据④）。 */
    var focusId: String? = null
        private set

    /** 当前全量旗标。 */
    private val banners = mutableListOf<Banner>()

    /** 当前缩放级别。 */
    private var zoom = DEFAULT_ZOOM

    /** 当前可见旗标 id 列表。 */
    private var visibleIds: List<String> = emptyList()

    /** 是否已有被接受落定的事件；Empty 以「尚未交互」为口径，而非旗标列表为空。 */
    private var interacted: Boolean = false

    /** 降级置位：发生过 filtered / clamped / overwrite 即保持，Reset 才清。 */
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: MapBannerEvent): BannerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MapBannerEvent.DataReady -> onDataReady(event.list)
            is MapBannerEvent.SetZoom -> onSetZoom(event.z)
            is MapBannerEvent.Focus -> onFocus(event.id)
            is MapBannerEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(list: List<Banner>): BannerState {
        if (stage == BannerStage.Failed) {
            return reject()
        }
        for (raw in list) {
            if (!raw.x.isFinite() || !raw.y.isFinite()) {
                fail("旗标坐标含非有限浮点：$raw")
                return state
            }
        }
        interacted = true
        var clampedFields = 0
        val incoming = list.map { raw ->
            val x = raw.x.coerceIn(0f, 1f)
            val y = raw.y.coerceIn(0f, 1f)
            if (x != raw.x) {
                clampedFields += 1
            }
            if (y != raw.y) {
                clampedFields += 1
            }
            raw.copy(x = x, y = y)
        }
        if (clampedFields > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
        }
        // 判据⑤：同 id 旧条目被新数据顶替，逐 id 计 overwrite。
        val existingIds = banners.map { it.id }.toSet()
        val overwritten = incoming.count { it.id in existingIds }
        if (overwritten > 0) {
            degraded = true
            stats = stats.copy(overwriteCount = stats.overwriteCount + overwritten)
            lastMark = BannerMark.OVERWRITE
        } else {
            lastMark = BannerMark.PLAIN
        }
        banners.clear()
        banners.addAll(incoming)
        if (focusId != null && banners.none { it.id == focusId }) {
            focusId = null
        }
        recomputeVisible()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetZoom(z: Float): BannerState {
        if (stage == BannerStage.Failed) {
            return reject()
        }
        if (!z.isFinite()) {
            fail("缩放级别含非有限浮点：$z")
            return state
        }
        interacted = true
        val clamped = z.coerceIn(ZOOM_MIN, ZOOM_MAX)
        if (clamped != z) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = BannerMark.CLAMPED
        } else {
            lastMark = BannerMark.PLAIN
        }
        zoom = clamped
        recomputeVisible()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onFocus(id: String): BannerState {
        if (stage == BannerStage.Failed) {
            return reject()
        }
        if (id.isBlank()) {
            return reject()
        }
        val target = banners.firstOrNull { it.id == id }
        if (target == null) {
            // 判据④：聚焦不存在的 id 被拒，可见清单不动。
            return reject()
        }
        interacted = true
        focusId = target.id
        visibleIds = listOf(target.id)
        lastMark = BannerMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BannerState {
        banners.clear()
        zoom = DEFAULT_ZOOM
        focusId = null
        visibleIds = emptyList()
        interacted = false
        degraded = false
        stage = BannerStage.Empty
        reason = null
        lastMark = BannerMark.PLAIN
        return publish()
    }

    /** 低倍缩放按优先级过滤；聚焦态由 [onFocus] 直接覆盖可见清单。 */
    private fun recomputeVisible() {
        val eligible = if (zoom < FILTER_ZOOM) {
            banners.filter { it.priority >= PRIORITY_MIN }
        } else {
            banners
        }
        val excluded = banners.size - eligible.size
        if (excluded > 0) {
            degraded = true
            stats = stats.copy(filteredCount = stats.filteredCount + excluded)
        }
        visibleIds = eligible.map { it.id }
    }

    private fun refreshStage() {
        if (stage == BannerStage.Failed) {
            return
        }
        // 判据⑥：Empty 只表示尚无被接受事件；已交互后出现 filtered/clamped/overwrite 即落 Degraded，
        // 空态判定不得抢占降级判定。
        stage = when {
            !interacted -> BannerStage.Empty
            degraded -> BannerStage.Degraded
            else -> BannerStage.Ready
        }
    }

    private fun reject(): BannerState {
        lastMark = BannerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BannerStage.Failed
        lastMark = BannerMark.REJECTED
    }

    private fun publish(): BannerState {
        val next = BannerState(
            banners = banners.toList(),
            zoom = zoom,
            visible = visibleIds.toList(),
        )
        state = next
        return next
    }
}

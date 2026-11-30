package io.legado.app.core.campaign

import kotlin.math.abs
import kotlin.math.hypot

/**
 * D17 沙盘 · 选中与镜头交互契约（功能侧冻结项，视觉接缝）。
 *
 * 边界口径同 [io.legado.app.core.host.ReadingHost]：本契约只声明选中态 + 镜头帧快照
 * [FocusState]、动作 [FocusAction] 与迁移规则 [MapFocusReducer]；标记描边、飞行动画、
 * 倾斜角 / 旋转态归视觉侧，core 零 `android.*` / `io.legado.app.ui.*` import
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔缺口背景〕crossing 引擎侧现状无运行时选中实体状态：`CampaignController.kt` 无
 * selectedId 槽位；`TerrainFocus(center, radiusKm)`（`model/CampaignModels.kt:28-31`）
 * 是战役静态定义范围，不是可平移 / 缩放的运行时镜头。本契约把点选、取消选中、镜头夹取、
 * 同名消歧降级四类规则收口为纯函数。
 *
 * 〔消歧降级口径·冻结〕点中多名候选或同名多实体时不许弹空 / 不许随机取一条：先取落点
 * 距离最近；距离并列取层级更上层（[FocusEntity.tier] 小者）；仍并列按 id 稳定序取首条，
 * 并在 [FocusSelection.ambiguous] 标真、[FocusSelection.fallback] 记录降级路径，
 * 供视觉侧挂「疑似待核」标识。无候选命中时清空选中，不保留上一条悬空选中。
 */
interface MapFocusContract {

    /**
     * 镜头可夹取范围边界（单位由投影层解释，core 不绑具体地理坐标系）。
     *
     * @param defaultLat / defaultLng 复位镜头中心
     * @param defaultZoom 复位镜头倍率
     * @param maxPanEastKm / maxPanNorthKm 平移量双向上限（公里）
     */
    data class CameraBounds(
        val minLat: Double,
        val maxLat: Double,
        val minLng: Double,
        val maxLng: Double,
        val minZoom: Double,
        val maxZoom: Double,
        val defaultZoom: Double,
        val maxPanEastKm: Double,
        val maxPanNorthKm: Double,
        val defaultLat: Double,
        val defaultLng: Double,
    )

    /** 镜头帧：不可变快照；视觉侧只读它驱动投影，不得就地改帧。 */
    data class CameraFrame(
        val centerLat: Double,
        val centerLng: Double,
        val zoom: Double,
        val panEastKm: Double,
        val panNorthKm: Double,
    )

    /** 可点选实体（标注层 / 军队 / 据点统一命中口径）。 */
    data class FocusEntity(
        val id: String,
        val name: String,
        val lat: Double,
        val lng: Double,
        /** 层级序号：越小越上层；同名 / 同距并列时取上层。 */
        val tier: Int,
    )

    /** 消歧降级路径：EXACT 唯一命中；NEAREST 距离最近；UPPER_TIER 同距取上层；FIRST 稳定序首条；NONE 无候选。 */
    enum class FallbackKind { EXACT, NEAREST, UPPER_TIER, FIRST, NONE }

    /** 选中结论快照。 */
    data class FocusSelection(
        val selectedId: String?,
        val ambiguous: Boolean,
        val fallback: FallbackKind,
        val candidateCount: Int,
    ) {
        companion object {
            /** 空选中态：无候选 / 取消选中后的保守终态。 */
            val NONE: FocusSelection = FocusSelection(
                selectedId = null,
                ambiguous = false,
                fallback = FallbackKind.NONE,
                candidateCount = 0,
            )
        }
    }

    /** 交互状态快照：选中态与镜头帧并存，互不粘滞。 */
    data class FocusState(
        val selection: FocusSelection,
        val camera: CameraFrame,
        val bounds: CameraBounds,
    )

    /** 用户输入被视觉侧翻译出的动作；迁移器只认这一封闭集合。 */
    sealed interface FocusAction {
        /** 点选：壳层把落点坐标 + 当前候选表 + 命中半径传入；命中判定在功能侧。 */
        data class PickAt(
            val lat: Double,
            val lng: Double,
            val candidates: List<FocusEntity>,
            val hitRadiusDeg: Double,
        ) : FocusAction

        /** 同名多候选时由列表显式指定其一；id 不在候选表内则选中态保持不变。 */
        data class Disambiguate(val id: String, val candidates: List<FocusEntity>) : FocusAction

        /** 点空地：取消选中；镜头帧不动。 */
        data object ClearSelection : FocusAction

        /** 双指 / 拖拽平移；平移量夹取在边界内。 */
        data class PanBy(val deltaEastKm: Double, val deltaNorthKm: Double) : FocusAction

        /** 双指捏合缩放；factor>1 拉远，<1 拉近；倍率夹取在 [CameraBounds.minZoom, maxZoom]。 */
        data class ZoomBy(val factor: Double) : FocusAction

        /** 双击空地：镜头复位到默认中心 / 倍率 / 平移量清零。 */
        data object ResetCamera : FocusAction

        /** 双击实体：镜头飞到实体位置；坐标先夹取进边界，平移量清零。 */
        data class FlyTo(val entity: FocusEntity) : FocusAction
    }

    /** 迁移规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {
        /** 落点距离（度平面近似；core 不引入球面库，沙盘域内命中判定够用）。 */
        fun distanceDeg(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double =
            hypot(aLat - bLat, aLng - bLng)

        /** 中心坐标夹取进经纬度边界。 */
        fun clampCenter(
            lat: Double,
            lng: Double,
            bounds: CameraBounds,
        ): Pair<Double, Double> =
            lat.coerceIn(bounds.minLat, bounds.maxLat) to
                lng.coerceIn(bounds.minLng, bounds.maxLng)

        /**
         * 点选判定：半径内无候选 → 空选中；唯一候选 → EXACT；多候选按
         * （距离升序 → 层级升序 → id 字典序）排序取首，降级路径按并列层级标注。
         */
        fun resolvePick(
            candidates: List<FocusEntity>,
            lat: Double,
            lng: Double,
            hitRadiusDeg: Double,
        ): FocusSelection {
            val within = candidates.filter {
                distanceDeg(it.lat, it.lng, lat, lng) <= hitRadiusDeg
            }
            return resolveCandidates(within, lat, lng)
        }

        /**
         * 同名消歧：按名筛出候选后走与点选同一套排序 / 降级口径；
         * 无同名实体 → 空选中（不拿别的名字实体凑数）。
         */
        fun resolveByName(
            name: String,
            candidates: List<FocusEntity>,
            lat: Double,
            lng: Double,
        ): FocusSelection {
            val same = candidates.filter { it.name == name }
            return resolveCandidates(same, lat, lng)
        }

        /** 共享排序与降级标注：距离并列看层级，层级再并列看 id 稳定序。 */
        private fun resolveCandidates(
            candidates: List<FocusEntity>,
            lat: Double,
            lng: Double,
        ): FocusSelection {
            if (candidates.isEmpty()) return FocusSelection.NONE
            val sorted = candidates.sortedWith(
                compareBy<FocusEntity> { distanceDeg(it.lat, it.lng, lat, lng) }
                    .thenBy { it.tier }
                    .thenBy { it.id },
            )
            val winner = sorted.first()
            val minDist = distanceDeg(winner.lat, winner.lng, lat, lng)
            val tiedByDist = sorted.filter {
                abs(distanceDeg(it.lat, it.lng, lat, lng) - minDist) <= DIST_EPSILON
            }
            val fallback = when {
                sorted.size == 1 -> FallbackKind.EXACT
                tiedByDist.size == 1 -> FallbackKind.NEAREST
                tiedByDist.any { it.tier != winner.tier } -> FallbackKind.UPPER_TIER
                else -> FallbackKind.FIRST
            }
            return FocusSelection(
                selectedId = winner.id,
                ambiguous = sorted.size > 1,
                fallback = fallback,
                candidateCount = sorted.size,
            )
        }

        /** 距离并列容差（度）：浮点抖动内视为同距，避免同点两实体被距离差误排序。 */
        const val DIST_EPSILON: Double = 1e-9
    }
}

/**
 * 选中与镜头纯函数迁移器（归功能侧）：当前快照 + 动作 → 下一个快照。
 *
 * 〔写法口径·勿回退〕同 [io.legado.app.core.campaign.MapLayerReducer]：object 实现接口时
 * 实现体内一律用全限定名 [MapFocusContract.FocusState] / [MapFocusContract.FocusAction.X]，
 * 不裸写嵌套类型、不用 typealias 绕行（CI 实红先例见
 * `core/src/main/java/io/legado/app/core/host/ReadingHost.kt:68-71`）。
 */
object MapFocusReducer : MapFocusContract {

    fun reduce(
        state: MapFocusContract.FocusState,
        action: MapFocusContract.FocusAction,
    ): MapFocusContract.FocusState = when (action) {
        is MapFocusContract.FocusAction.PickAt ->
            state.copy(
                selection = MapFocusContract.Contract.resolvePick(
                    candidates = action.candidates,
                    lat = action.lat,
                    lng = action.lng,
                    hitRadiusDeg = action.hitRadiusDeg,
                ),
            )

        is MapFocusContract.FocusAction.Disambiguate -> {
            val hit = action.candidates.firstOrNull { it.id == action.id }
                ?: return state
            state.copy(
                selection = MapFocusContract.FocusSelection(
                    selectedId = hit.id,
                    ambiguous = false,
                    fallback = MapFocusContract.FallbackKind.EXACT,
                    candidateCount = 1,
                ),
            )
        }

        MapFocusContract.FocusAction.ClearSelection ->
            state.copy(selection = MapFocusContract.FocusSelection.NONE)

        is MapFocusContract.FocusAction.PanBy -> {
            val bounds = state.bounds
            val east = (state.camera.panEastKm + action.deltaEastKm)
                .coerceIn(-bounds.maxPanEastKm, bounds.maxPanEastKm)
            val north = (state.camera.panNorthKm + action.deltaNorthKm)
                .coerceIn(-bounds.maxPanNorthKm, bounds.maxPanNorthKm)
            state.copy(camera = state.camera.copy(panEastKm = east, panNorthKm = north))
        }

        is MapFocusContract.FocusAction.ZoomBy -> {
            if (action.factor <= 0.0) return state
            val bounds = state.bounds
            val zoom = (state.camera.zoom * action.factor)
                .coerceIn(bounds.minZoom, bounds.maxZoom)
            state.copy(camera = state.camera.copy(zoom = zoom))
        }

        MapFocusContract.FocusAction.ResetCamera -> {
            val bounds = state.bounds
            state.copy(
                camera = MapFocusContract.CameraFrame(
                    centerLat = bounds.defaultLat,
                    centerLng = bounds.defaultLng,
                    zoom = bounds.defaultZoom,
                    panEastKm = 0.0,
                    panNorthKm = 0.0,
                ),
            )
        }

        is MapFocusContract.FocusAction.FlyTo -> {
            val (lat, lng) = MapFocusContract.Contract.clampCenter(
                lat = action.entity.lat,
                lng = action.entity.lng,
                bounds = state.bounds,
            )
            state.copy(
                camera = state.camera.copy(
                    centerLat = lat,
                    centerLng = lng,
                    panEastKm = 0.0,
                    panNorthKm = 0.0,
                ),
            )
        }
    }
}

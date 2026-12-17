package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.GlobeController
import io.legado.app.ui.map.globe.astro.contract.AnomalyStageState
import io.legado.app.ui.map.globe.astro.cosmo.CosmoClock
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import io.legado.app.ui.map.globe.offline.DegradationLevel
import io.legado.app.ui.map.globe.offline.TextureKind
import io.legado.app.ui.map.globe.mesh.DisposeLedger
import io.legado.app.ui.map.globe.mesh.DisposeTrack
import io.legado.app.ui.map.globe.render.FrameSnapshot
import io.legado.app.ui.map.globe.replay.campaign.Campaign
import java.util.Calendar
import java.util.TimeZone

/**
 * 地球仪宿主粘合层（纯 JVM，不引用 Android / Compose 类型，便于在单测里驱动完整关键路径）。
 *
 * 职责：把 [GlobeController] 门面的手势、回放、离线兜底入口收口成宿主可直接消费的
 * 状态与派生文案；Compose 壳只负责按帧重读快照并自绘，不直接摸 rotator / lod / fallback。
 * 为什么不再包一层场景逻辑：门面已经是纯 JVM 唯一入口，这里只做转发与展示态派生，
 * 避免在宿主层复制一份回放 / 离线状态机。
 *
 * 边界兜底：无匹配战役、离线无缓存、素材未就位等分支都由门面返回非空兜底结果；
 * 本层派生文案同样不允许出现空白态。
 */
class GlobeHostController(
    val controller: GlobeController = GlobeController(),
    /**
     * 六项图层开关；默认自建一份。五槽壳里球面与星空两个槽位要传**同一份**，
     * 否则用户在球面关掉城池、切到星空又看见城池，会以为开关没生效。
     */
    val layerToggles: MapLayerToggles = MapLayerToggles(),
) {

    /**
     * 三轨释放对账台账（geometry / texture / material，切片-08）。
     * 纯 JVM 元数据层：登记在册资源的创建 / 释放计数，离开页面时由宿主 onDispose 调
     * [releaseAllDisposables] 逐项销账；真实 GL 对象销毁由渲染层 pass 执行。
     */
    val disposeLedger: DisposeLedger = DisposeLedger()

    /** 登记一件在册资源（几何 / 纹理 / 材质轨）。 */
    fun registerDisposable(handle: String, track: DisposeTrack) =
        disposeLedger.register(handle, track)

    /** 释放一件在册资源；幂等，重复释放不计数。 */
    fun releaseDisposable(handle: String, track: DisposeTrack) =
        disposeLedger.release(handle, track)

    /** 离开页面：销账台账内全部在册资源，返回三轨是否归零。 */
    fun releaseAllDisposables(): Boolean = disposeLedger.releaseAll()

    /** 三轨是否全部释放归零（只读断言，不触发清理）。 */
    val disposablesDisposedAll: Boolean get() = disposeLedger.disposedAll()

    // ───────────────────── 帧驱动 ─────────────────────

    /** 推进一帧并取回不可视快照；dtSec 为帧间隔秒，utcMillis 用于太阳方位。 */
    fun frame(dtSec: Double, utcMillis: Long, turnsPerSec: Double = 1.0): FrameSnapshot {
        // 道相降级阶梯逐帧喂入；复用既有帧节拍，不另起计时器 / 线程（冲突 20）。
        // 只在道相真的在画时计数：平面 / 沙盘 / 纯星空槽走的是同一条帧链，若一并喂，
        // 用户在没开道相的槽位里就把档位攒下去了，等真进道相先看到的是一张被降过的画面。
        if (controller.cosmoState != null) cosmoDegrade.recordFrame(dtSec)
        // 图层开关在这一层收口：门口来的快照是「全部图层都在」的全量快照，
        // 关掉的层必须在这里真的归零，否则开关只是把 chip 换个颜色。
        return layerToggles.apply(controller.nextFrame(dtSec, utcMillis, turnsPerSec))
    }

    // ───────────────────── 手势（转发门面，切片 20 交互表）─────────────────────

    fun dragStart() = controller.onDragStart()

    fun drag(dxPx: Double, dyPx: Double) = controller.onDrag(dxPx, dyPx)

    fun dragEnd() = controller.onDragEnd()

    /** 双指捏合：scaleFactor >1 拉近，<1 推远。 */
    fun zoom(scaleFactor: Float) = controller.onZoom(scaleFactor)

    /** 双击飞到点击经纬度。 */
    fun flyTo(lat: Double, lng: Double) = controller.onFlyTo(lat, lng)

    /** 右下角按钮：自动旋转开关。 */
    fun toggleAutoRotate() = controller.toggleAutoRotate()

    // ───────────────────── 战役回放 ─────────────────────

    val campaigns: List<Campaign> get() = controller.scene.replay.campaigns

    val currentCampaign: Campaign? get() = controller.scene.replay.current

    fun selectCampaign(id: String) {
        controller.selectCampaign(id)
        applyReplayObservationTime()
    }

    fun play() = controller.play()

    fun pause() = controller.pause()

    fun resetReplay() {
        controller.resetReplay()
        applyReplayObservationTime()
    }

    fun seekTurn(turn: Double) {
        controller.seekTurn(turn)
        // 时间轴拖动即时刻注入入口：回合位置折算成战役年代 UTC，星空 LST 按该历史时刻推导（§十四.2）。
        applyReplayObservationTime()
    }

    // ───────────────────── 道相反跳聚焦（§7.6 / §9.2）─────────────────────

    /** 反跳聚焦标量；null = 普通地球仪进入，无定位键。 */
    var cosmoFocus: CosmoFocus? = null
        private set

    /**
     * 装配反跳聚焦：phase 非法 / 缺失回退 EARTH；deityId / cosmoAnchor 空白视为未带键。
     * 只存标量，不持条目对象引用（§7.6.3）。
     *
     * 〔相位要真的切模式，不能只存一个字符串〕神仙卡点「观」带 `phase=cosmo` 回来时，
     * 如果这里只写字段不切模式，用户会被丢回普通地球仪，看着「点了没反应」——
     * 双向闭环（宇宙观→神仙卡→回道相）就断在最后一步。所以相位与模式在这里一对一：
     * COSMO 进道相、SKY 进星空、EARTH / SHI 都回地相（SHI 是诗相叠加态，宿主暂无独立渲染，
     * 归到地相但保留 phase 标量供上层判断，不许把它当成道相偷偷打开）。
     */
    fun applyCosmoFocus(phase: String?, deityId: String?, cosmoAnchor: String?) {
        val safePhase = if (phase in CosmoFocus.VALID_PHASES) {
            phase ?: CosmoFocus.PHASE_EARTH
        } else {
            CosmoFocus.PHASE_EARTH
        }
        cosmoFocus = CosmoFocus(
            phase = safePhase,
            deityId = deityId?.takeIf { it.isNotBlank() },
            cosmoAnchor = cosmoAnchor?.takeIf { it.isNotBlank() },
        )
        when (safePhase) {
            CosmoFocus.PHASE_COSMO -> enterCosmo()
            CosmoFocus.PHASE_SKY -> enterSky(io.legado.app.ui.map.globe.astro.contract.SkyViewMode.SKY_HEAVEN)
            else -> {
                // EARTH / SHI：回地相，两个叠加态都摘掉，避免反跳回地球却还挂着道相图元。
                controller.exitSky()
                controller.exitCosmo()
            }
        }
    }

    // ───────────────────── 道相门面转发（N-020；与既有手势转发同一风格，既有签名一个不改）─────────────────────

    /** 道相降级阶梯状态机；帧节拍逐帧喂入，档位开关供挂件 / 图层消费侧读取（冲突 20）。 */
    val cosmoDegrade: CosmoDegrade = CosmoDegrade()

    /**
     * 进入国学道相（转发 [GlobeController.enterCosmo]）；相位键非法由门面按默认道相收口，
     * 宿主不另判。重复进入幂等：门面内只翻启用标记，不叠加第二份状态。
     *
     * 〔模式互斥（切片-26 §九.1）〕进道相前先 [GlobeController.exitSky]：星空与道相是同一 canvas 的
     * 两种取景语言，叠在一起会出现「球面上飘着星官标签」的错帧。互斥放在宿主这层，
     * 是因为门面两个入口各自幂等、互不知道对方，跨模式约束只能由调用方收口。
     */
    fun enterCosmo() {
        controller.exitSky()
        controller.enterCosmo()
    }

    /** 带相位键进入道相；预留推演分支，口径同上。 */
    fun enterCosmo(mode: String) {
        controller.exitSky()
        controller.enterCosmo(mode)
    }

    /**
     * 进入天球星空；若正在道相则先退道相（同上条互斥的反向）。
     * 为什么宿主也开这个入口：壳层切「星空」槽位只需要一个方法，不该由壳去摸门面的两套互斥逻辑。
     */
    fun enterSky(mode: io.legado.app.ui.map.globe.astro.contract.SkyViewMode) {
        if (controller.cosmoState != null) controller.exitCosmo()
        controller.enterSky(mode)
    }

    /** 退出道相：快照 cosmo 归 null，国学图元零残留（冲突 13 零残留判据）。 */
    fun exitCosmo() = controller.exitCosmo()

    /** 注入推演时刻（UTC 毫秒）；传 null 回到系统观察时钟（双时钟源收口在 CosmoClock，§4.6.1）。 */
    fun setCosmoClock(utcMillis: Long?) = controller.setCosmoClock(utcMillis)

    /** 当前道相状态；未入道相 / 派生失败为 null，界面据此零残留摘除，不读半成品叠加。 */
    val cosmoState: CosmoState? get() = controller.cosmoState

    /**
     * 节气盘吸附落点 → 反算该节气推演时刻并注入双时钟（§4.1 动作序列 3）。
     * 反算以当前道相帧时刻为参照年；反算异常回退 null（系统实时），不崩、不留错时刻。
     */
    fun snapCosmoToJieqi(jieqi: Jieqi.Jieqi) {
        val anchor = controller.cosmoState?.utcMillis ?: CosmoClock.currentUtcMillis()
        val resolved = runCatching { CosmoClockResolver.jieqiUtcMillis(jieqi, anchor) }.getOrNull()
        controller.setCosmoClock(resolved)
    }

    /** 节气盘中央轻点：回到系统实时时刻（注入 null）；只换时钟源，不改几何（跨态约束 2）。 */
    fun resetCosmoClock() = controller.setCosmoClock(null)

    // ───────────────────── 异象演出五槽（对照 cosmoFocus 粘合位）─────────────────────

    /** 在播异象状态；null = 普通进入，无异象演出。 */
    val anomalyStage: AnomalyStageState? get() = controller.anomalyStage

    /** 装配在播异象状态；非活动态归一到 null 收束，不崩、不留空态。 */
    fun applyAnomalyStage(stage: AnomalyStageState?) {
        controller.applyAnomalyStage(stage?.takeIf { it.isActive })
    }

    /** 结束 / 打断 / 换书回收：清空异象槽。 */
    fun clearAnomalyStage() = controller.clearAnomalyStage()

    /** 同刻是否已有异象在播（Director 互斥入口口径）。 */
    val anomalyPlaying: Boolean get() = anomalyStage?.alreadyPlaying == true

    // ───────────────────── 离线兜底 ─────────────────────

    /**
     * 覆盖图解码栅格（packed ARGB，512×512）；null = 缺件 / 解码失败，采样器回退程序化 fbm。
     * 由宿主装配期经 [io.legado.app.ui.map.globe.terrain.LandCoverAssets] 注入；纯 JVM 属性，
     * 不持有 Android 资源句柄。
     */
    @Volatile
    var landCoverPixels: IntArray? = null

    fun setOnline(online: Boolean) = controller.setOnline(online)

    fun markAssetCached(kind: TextureKind, handle: Any? = null) =
        controller.markAssetCached(kind, handle)

    // ───────────────────── 展示态派生（纯 JVM 可断言）─────────────────────

    val playing: Boolean get() = controller.scene.replay.playing

    val turn: Double get() = controller.scene.replay.turn

    val autoRotate: Boolean get() = controller.scene.rotator.autoRotate

    val distanceRatio: Float get() = controller.scene.distanceRatio

    // ───────────────────── 观测时刻注入（§十四.2 时刻注入入口）─────────────────────

    /**
     * 战役回放时刻 → 星空帧注入：时间轴拖动 / 选战役 / 重置后调用。
     * 把战役 `era` 年代（「前218」= 公元前 218 年）+ 回合占比折算成 UTC 毫秒，
     * 经 [GlobeController.setObservationTime] 喂入；无战役 / 年代解析失败时回退 null，
     * 星空 LST 跟随帧驱动墙钟，不编造历史时刻。
     */
    fun applyReplayObservationTime() {
        val campaign = currentCampaign
        val epochYear = campaign?.let { parseEraYear(it.era) }
        if (campaign == null || epochYear == null) {
            controller.setObservationTime(null)
            return
        }
        val fraction = if (campaign.rounds > 0) {
            (turn / campaign.rounds).coerceIn(0.0, 1.0)
        } else 0.0
        controller.setObservationTime(eraYearMillis(epochYear, fraction))
    }

    /** 战役年代串 → 公历年份（公元前记负）；非数字 / 空串返回 null（回退墙钟，不抛）。 */
    private fun parseEraYear(era: String): Int? {
        val cleaned = era.trim()
        if (cleaned.isEmpty()) return null
        val bc = cleaned.startsWith("前")
        val digits = cleaned.removePrefix("前").removePrefix("公元").trim()
        val year = digits.toIntOrNull() ?: return null
        return if (bc) -year else year
    }

    /** 公历年份 + 年内占比 → UTC 毫秒；BC 年用负年份交 Calendar 解释，异常回落 null。 */
    private fun eraYearMillis(year: Int, fraction: Double): Long? = runCatching {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 12)
        val dayFraction = fraction.coerceIn(0.0, 1.0) * 365.25
        cal.timeInMillis + (dayFraction * 24 * 60 * 60 * 1000).toLong()
    }.getOrNull()

    /** 当前回合所处阶段名；无阶段返回 null，宿主回退为不显示阶段签。 */
    fun phaseLabel(): String? = controller.scene.replay.currentPhase()?.label

    /** 退化档位 → 兜底文案；三档都有可画结果，不出现空白说明。 */
    fun degradationLabel(level: DegradationLevel): String = when (level) {
        DegradationLevel.FULL_TEXTURES -> "纹理就位"
        DegradationLevel.CACHED_MIX -> "部分缓存 · 离线可读"
        DegradationLevel.PROCEDURAL_ONLY -> "离线兜底 · 程序化舆图"
    }

    /** 路线汇总：弧长公里 + 日程（按日行里数换算）。 */
    fun routeSummary(snapshot: FrameSnapshot): String {
        val route = snapshot.route ?: return "无行军路线"
        val km = route.totalKm()
        val days = route.marchDays()
        return "弧长 ${km.toInt()} 公里 · 行程约 $days 日"
    }

    /**
     * 素材就位计数：real/total，离线未命中时仍显示兜底覆盖情况。
     * 清单为空时不显示「0/0 素材就位」——那不是读数而是玄学，用户看不出是没素材还是没加载；
     * 直接说清「清单为空 · 程序化兜底」，与三档降解徽记同一口径（ban 空白态）。
     */
    fun fallbackSummary(snapshot: FrameSnapshot): String {
        val total = snapshot.fallbackResolutions.size
        if (total == 0) return "素材清单为空 · 程序化兜底"
        val real = snapshot.fallbackResolutions.count { it.status.hasRealTexture }
        return "$real/$total 素材就位"
    }

    /** 当前战役阵营名串（顶栏 / 信息卡用）。 */
    fun sidesLabel(): String =
        currentCampaign?.sides?.joinToString(" · ") { it.name }.orEmpty()
}

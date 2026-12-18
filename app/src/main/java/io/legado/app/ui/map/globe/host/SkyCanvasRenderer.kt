package io.legado.app.ui.map.globe.host
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.contract.AnomalyStageState
import io.legado.app.ui.map.globe.astro.contract.SkyFrame
import io.legado.app.ui.map.globe.astro.contract.SkyParams
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import io.legado.app.ui.map.globe.astro.data.StarStore
import io.legado.app.ui.map.globe.astro.layer.AsterismLayer
import io.legado.app.ui.map.globe.astro.layer.ConstellationLayer
import io.legado.app.ui.map.globe.astro.layer.FieldAllocationLayer
import io.legado.app.ui.map.globe.astro.pick.StarPicker
import io.legado.app.ui.map.globe.astro.proj.StarProjectionSource
import io.legado.app.ui.map.globe.offline.AssetStatus
import io.legado.app.ui.map.globe.offline.DegradationLevel
import io.legado.app.ui.map.globe.offline.FallbackDomain
import io.legado.app.ui.map.globe.render.FrameSnapshot
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
/** 星空三 pass（§八）：pass1 [SkyBackdropRenderer] 离屏位图；pass2 [SkyLineRenderer] 线框；pass3 [SkyStarSpritePainter] sprite 批绘（4 档 atlas 1/3/5/9px）。跟随相机的 2D 投影背景，不做球壳网格；`SKY_PROJECTION_FAR=900` 只是深度常量。 */
object SkyCanvasRenderer {
    // 跨态状态面：默认值保证未接线 / 地球仪态行为不变，接线单按帧回填（§七）。
    @JvmField var lowPower: Boolean = false // 禁用：magLimit 封顶 6.5，银河/尘粒/流星关闭（§七.5）
    @JvmField var offline: Boolean = false // 离线：未缓存天区走低层密度底图（§七.8）
    @JvmField var loadingProgress: Float = -1f // 加载 0..1；<0 非加载；顶部 1px 金线（§七.4）
    @JvmField var errorHint: String? = null // 错误态一次性提示；null 无错误（§七.7）
    @JvmField var hoverId: Long = -1L // 悬停星 id（§七.2：1.3× 120ms，抬手回弹无残留）
    @JvmField var pressId: Long = -1L // 按下星 id（§七.3：60ms 1.6× → 1200ms 呼吸）
    @JvmField var pressStartMs: Long = 0L; @JvmField var showNames: Boolean = true // 长按空白显隐名称（§九.3），手势接线单绑
    @JvmField var contentMode: String = "mode-asterism" // 星官 / 星座内容层切换（§九.4），热区写回
    /** 异象五槽在播状态；优先取快照 sky.anomaly，无快照时回退本注入面。null / 空态各槽短路。 */
    @JvmField var anomalyStage: AnomalyStageState? = null
    /** 错误态一次性提示的重试动作；null = 无可重试（§七.7）。由宿主粘合层注入。 */
    @JvmField var retryAction: (() -> Unit)? = null

    // ── 金字塔触发链外部注入面（B 件；禁改域例外，理由见交付报告「禁改例外」节）──
    /** 金字塔加载真实比值 0..1；<0 = 非加载。外部注入优先于既有 PENDING 半幅占位。 */
    @JvmField var externalPyramidProgress: Float = -1f
    /** 金字塔错误态一次性提示；null = 无。外部注入优先于内置表校验异常提示。 */
    @JvmField var externalPyramidError: String? = null
    var hotZones: List<HotZone> = emptyList() // 热区 ≥48dp（视觉 28dp），禁加 Compose 控件（§九.4）
        private set
    private val zoneBuffer = ArrayList<HotZone>() // 热区缓冲帧间复用，主循环零 new 列表（§十四.16）
    // 性能：叠加层画笔 / 热区矩形跨帧复用，避免每帧 new Paint、new RectF、new HotZone。
    // lazy：只在真正 draw 时创建；纯 JVM 单测只碰 SkyCanvasRenderer 的静态字段（hoverId 等）时
    // 不初始化 mockable android 对象，避免 mock 返回 null 导致 .apply / Kotlin 非空形参 NPE。
    private class OverlayScratch {
        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val labelBgPaint = Paint()
        val labelBorderPaint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val labelBox = RectF()
        val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val zoneRectA = RectF()
        val zoneRectB = RectF()
        val zoneRectC = RectF()
        val zoneRectD = RectF()
        val zoneHotA = HotZone("mode-asterism", "星官", zoneRectA)
        val zoneHotB = HotZone("mode-constellation", "星座", zoneRectB)
        val zoneHotC = HotZone("view-heaven", "天外", zoneRectC)
        val zoneHotD = HotZone("view-earth", "地上", zoneRectD)
    }
    private val overlayScratch by lazy { OverlayScratch() }
    /** 选中星官名逐字绘制的 CharArray 缓存（名字变更才重建，避免每帧每字分配 String）。 */
    private var selectedLabelName: String = ""
    private var selectedLabelChars: CharArray = CharArray(0)
    private val constellationLayer = ConstellationLayer()
    private val asterismLayer = AsterismLayer()
    private val fieldLayer = FieldAllocationLayer()
    private var layersLoaded = false // 分野 / 成员表只从内置 CSV 装一次，帧循环不重复解析
    private val projected = ProjectedStars()
    private var picker: StarPicker? = null
    // 投影帧一致性缓存（Q-507 稳态帧优化）：投影坐标只随 视角/姿态/观测点/恒星时/画幅/星等上限/目录规模 变化；
    // 输入不变时复用上一帧投影缓冲与拾取分桶，跳过逐颗三角投影与分桶重建。缓存不存像素，只存命中判据。
    private var projCacheValid = false
    private var projCacheStore: StarStore? = null
    private var projCacheMode = -1
    private var projCacheYaw = Double.NaN
    private var projCachePitch = Double.NaN
    private var projCacheLat = Double.NaN
    private var projCacheLon = Double.NaN
    private var projCacheLst = Double.NaN
    private var projCacheW = Float.NaN
    private var projCacheH = Float.NaN
    private var projCacheMagLimit = Float.NaN
    private var projCacheDensity = Float.NaN
    private var projCacheCatalogSize = -1
    private var projCachePyramidSize = -1
    private var projCachePlaceholder = false
    private var backdrop: Bitmap? = null
    private var backdropKey: String? = null
    private val atlas = arrayOfNulls<Bitmap>(4)
    private val backdropRenderer = SkyBackdropRenderer()
    private val lineRenderer = SkyLineRenderer()
    private val starRenderer = SkyStarSpritePainter()
    /** 帧绘制入口；store 为 null / 占位态时回落种子口径程序化散点 + 示意横幅（§七.6）。 */
    fun draw(canvas: Canvas, snapshot: FrameSnapshot, widthPx: Float, heightPx: Float, labelPaint: Paint, store: StarStore? = null, density: Float = 1f, nowMs: Long = System.currentTimeMillis()) {
        val sky = snapshot.sky ?: return
        if (widthPx <= 0f || heightPx <= 0f) return
        // 低配档位 / 下载进度由快照派生，宿主壳不逐帧回写（D9 收口）。
        // 低配档由星空域档位驱动：地球离线兜底不再压低星空星等上限 / 银河尘粒流星开关。
        lowPower = snapshot.skyDegradation == DegradationLevel.PROCEDURAL_ONLY
        // 外部金字塔真实比值优先；无外部注入时才回落既有 SKY PENDING_DOWNLOAD 半幅占位。
        loadingProgress = when {
            externalPyramidProgress >= 0f -> externalPyramidProgress.coerceIn(0f, 1f)
            snapshot.fallbackResolutions.any {
                it.status == AssetStatus.PENDING_DOWNLOAD && it.kind.domain == FallbackDomain.SKY
            } -> 0.5f
            else -> -1f
        }
        var magLimit = sky.magLimit
        if (lowPower) magLimit = min(magLimit, SkyParams.MAG_BRIGHT_ENTITY)
        val placeholder = store == null || store.isPlaceholder
        // §七.7：导入校验有异常计数时回填一次性 textAccent 提示；无异常清空，不常驻。
        // 外部金字塔错误提示优先；无外部注入时才回落内置表校验异常口径。
        errorHint = externalPyramidError ?: if (store != null && store.catalog.importAnomalies > 0)
            "星表校验 ${store.catalog.importAnomalies} 处异常，已回落内置兜底；点按重试" else null
        // 底图离屏缓存键：只列 SkyBackdropRenderer.render 实际读取的输入。
        // yawDeg 不进键：网格 / 黄道投影与地平辉光都不读偏航（trace 内偏航俯仰传 0.0）；
        // skyBlend 不进键：它只缩放地球仪本体（EarthGlobePass），底图不消费。带进键会让
        // 偏航拖动 / 捏合混合每帧都触发整幅 ARGB_8888 位图重建（C5）。
        // 连续角度（俯仰 / 下沉角 / 恒星时）按桶分档：稳态命中缓存，拖动时只在越界桶重建；
        // 桶宽对应参考线 / 辉光带不到一格线宽的位移，半桶误差视觉不可察。
        val pitchBucket = if (sky.mode == SkyViewMode.SKY_EARTH) {
            bucketId(sky.cameraYawPitch?.pitchDeg ?: 0.0, BACKDROP_PITCH_BUCKET_DEG)
        } else 0
        val dipBucket = if (sky.mode == SkyViewMode.SKY_EARTH) {
            bucketId(sky.horizonDipDeg.toDouble(), BACKDROP_DIP_BUCKET_DEG)
        } else 0
        val lstBucket = bucketId(sky.siderealTimeDeg, BACKDROP_LST_BUCKET_DEG)
        val key = "${sky.mode.ordinal}|$pitchBucket|$dipBucket|$lstBucket|" +
            "${sky.pyramidMix}|$widthPx|$heightPx|$lowPower|$offline"
        backdrop = backdropRenderer.render(backdrop, key, sky, widthPx, heightPx, lowPower, offline)
        canvas.drawBitmap(backdrop!!, 0f, 0f, null)
        if (!projectionCacheMatches(sky, store, placeholder, widthPx, heightPx, magLimit, density)) {
            projected.clear()
            if (!layersLoaded && store != null) {
                fieldLayer.loadEntries(store.fieldEntries)
                fieldLayer.loadMembers(store.memberIdsByAsterism)
                // N1 正向链第一跳：星官组连同成员反查索引一次装载；点星后由 [selectAsterismForStar] 解析所属宿。
                asterismLayer.loadGroups(store.asterismGroups)
                // 西方星座参考连线同批装载；空表则参考层零线段，不崩、不留双份。
                constellationLayer.loadLines(store.constellationLines)
                layersLoaded = true
            }
            projectStars(sky, store, placeholder, widthPx, heightPx, magLimit, projected)
            val p = picker ?: StarPicker(density).also { picker = it }
            p.rebuild(projected.x, projected.y, projected.mag, projected.id, projected.count)
            saveProjectionCache(sky, store, placeholder, widthPx, heightPx, magLimit, density)
        }
        lineRenderer.render(canvas, sky, projected, constellationLayer, asterismLayer, fieldLayer, nowMs, pressStartMs, contentMode)
        starRenderer.render(canvas, projected, ensureAtlas(), widthPx, heightPx, nowMs, lowPower, hoverId, pressId, pressStartMs)
        renderAnomalySlots(canvas, sky, projected, nowMs, density)
        renderOverlays(canvas, sky, widthPx, heightPx, labelPaint, density, placeholder)
    }
    /** 角度分桶 id：负值也按向下取整归桶；桶宽见底部常量。供底图缓存键节流连续角度（C5）。 */
    private fun bucketId(deg: Double, step: Double): Int = floor(deg / step).toInt()

    /** 拾取触点 → 星主键；无命中 -1L。复用本帧 StarPicker 分桶（24dp 网格 / 20dp 半径 / 取最亮，§九.3）。 */
    fun pickStar(x: Float, y: Float): Long = picker?.pickId(x, y) ?: -1L

    /** 地球侧分野脉冲 overlay 取当前选中州域名（§十一.1）；未选中 null。 */
    fun fieldRegion(): String? = fieldLayer.selectedRegion

    /** 分野脉冲起算时刻 ms；供 overlay 1200ms 呼吸对齐。 */
    fun fieldPulseStartMs(): Long = fieldLayer.pulseStartMs

    /** 州域 → 关联星官内码（反向点州域 → 天球转向映射入口，§十一.2）。 */
    fun asterismCodesForRegion(region: String): List<String> = fieldLayer.asterismCodesForRegion(region)

    /**
     * 反向聚焦州域（D39 反向链路桥接）：转发 [FieldAllocationLayer.focusRegion]，
     * 主表命中才记选中态并起脉冲；命中 codes 非空时同步选中首项关联星官。
     * 返回反查到的 codes（空 = 未聚焦，不写选中态、不清空旧值）。
     */
    fun focusRegion(region: String, nowMs: Long): List<String> {
        val codes = fieldLayer.focusRegion(region, nowMs)
        codes.firstOrNull()?.let { asterismLayer.select(it) }
        return codes
    }

    // 正向分野桥接（D39 正向链第一跳）：星主键 → 反查所属星官 code → select；未收录返回 null，不写选中态。
    fun selectAsterismForStar(starId: Long): String? =
        asterismLayer.codeOfStar(starId)?.also { asterismLayer.select(it) }

    /** 双指 ≥2× 请求局部星图：金字塔按需下载 TODO；先置可见金线进度反馈，不静默（§九.3）。 */
    fun notifyLocalChartRequested() { loadingProgress = LOCAL_CHART_PROGRESS }
    private fun projectStars(sky: SkyFrame, store: StarStore?, placeholder: Boolean, w: Float, h: Float, magLimit: Float, out: ProjectedStars) {
        if (placeholder || store == null) { // 空态兜底：确定性散点，种子 9173 口径（§七.6）
            repeat(300) { i ->
                out.add(skyHash(i, 1).toFloat() * w, skyHash(i, 2).toFloat() * h,
                    2.0f + skyHash(i, 3).toFloat() * 4.5f, -1L - i.toLong(), Double.NaN)
            }
            return
        }
        // L0 ∪ 已加载金字塔 L1/L2 双层合并投影；层级短路 / 连续裁剪 / 前半球判定见投影行星源。
        StarProjectionSource.fromFrame(sky, w, h).project(store, magLimit, out)
    }

    /** 投影缓存命中判定：输入标量逐项比对；store 按引用 + 目录规模双保险，目录增层即失效。 */
    private fun projectionCacheMatches(sky: SkyFrame, store: StarStore?, placeholder: Boolean,
        w: Float, h: Float, magLimit: Float, density: Float
    ): Boolean {
        if (!projCacheValid || projCachePlaceholder != placeholder || projCacheStore !== store) return false
        if (projCacheMode != sky.mode.ordinal) return false
        if (projCacheW != w || projCacheH != h || projCacheMagLimit != magLimit || projCacheDensity != density) return false
        val yaw = sky.cameraYawPitch?.yawDeg ?: 0.0
        val pitch = sky.cameraYawPitch?.pitchDeg ?: 0.0
        val lat = sky.observerLatLon?.latDeg ?: 34.34
        val lon = sky.observerLatLon?.lonDeg ?: 108.94
        if (projCacheYaw != yaw || projCachePitch != pitch || projCacheLat != lat || projCacheLon != lon) return false
        if (projCacheLst != sky.siderealTimeDeg) return false
        if (store != null && (projCacheCatalogSize != store.size || projCachePyramidSize != store.pyramidSize)) return false
        return true
    }

    /** 回填投影缓存判据；只记标量与引用，不拷贝投影数组（数组由 [projected] 自持）。 */
    private fun saveProjectionCache(sky: SkyFrame, store: StarStore?, placeholder: Boolean,
        w: Float, h: Float, magLimit: Float, density: Float
    ) {
        projCacheValid = true
        projCacheStore = store
        projCachePlaceholder = placeholder
        projCacheMode = sky.mode.ordinal
        projCacheYaw = sky.cameraYawPitch?.yawDeg ?: 0.0
        projCachePitch = sky.cameraYawPitch?.pitchDeg ?: 0.0
        projCacheLat = sky.observerLatLon?.latDeg ?: 34.34
        projCacheLon = sky.observerLatLon?.lonDeg ?: 108.94
        projCacheLst = sky.siderealTimeDeg
        projCacheW = w
        projCacheH = h
        projCacheMagLimit = magLimit
        projCacheDensity = density
        projCacheCatalogSize = store?.size ?: -1
        projCachePyramidSize = store?.pyramidSize ?: -1
    }
    private fun renderOverlays(canvas: Canvas, sky: SkyFrame, w: Float, h: Float, labelPaint: Paint, density: Float, placeholder: Boolean) {
        if (loadingProgress >= 0f) {
            val paint = overlayScratch.progressPaint; paint.color = skyArgb(GlobeTokens.brandGold)
            canvas.drawRect(0f, 0f, w * loadingProgress.coerceIn(0f, 1f), 1f, paint)
        }
        errorHint?.let {
            labelPaint.color = skyArgb(GlobeTokens.textAccent); labelPaint.textSize = SkyParams.SHEET_BODY_FONT_SP * density
            canvas.drawText(it, 16f * density, 40f * density, labelPaint)
        }
        if (placeholder) {
            labelPaint.color = skyArgb(GlobeTokens.textTertiary); labelPaint.textSize = SkyParams.SHEET_BODY_FONT_SP * density
            val msg = "星表未载，当前为示意星空"; canvas.drawText(msg, w / 2f - labelPaint.measureText(msg) / 2f, h * 0.78f, labelPaint)
        }
        drawHotZones(canvas, sky, w, density, labelPaint)
        drawSelectedLabel(canvas, density, labelPaint)
        drawAnomalyLabel(canvas, sky, density, labelPaint)
        if (sky.mode == SkyViewMode.SKY_EARTH) drawObserverNeedle(canvas, w, h, density)
    }
    /** 地上观测点金针：brandGold 竖针 + 方点（§八.11）；星点走 atlas，金针只画线 / 矩形不画圆。 */
    private fun drawObserverNeedle(canvas: Canvas, w: Float, h: Float, density: Float) {
        val paint = overlayScratch.needlePaint; paint.color = skyArgb(GlobeTokens.brandGold)
        val nx = w / 2f; val ny = h - NEEDLE_LEN_DP * density; val s = NEEDLE_DOT_PX * density
        canvas.drawLine(nx, h, nx, ny, paint)
        canvas.drawRect(nx - s / 2f, ny - s / 2f, nx + s / 2f, ny + s / 2f, paint)
    }
    /** 顶部「星官/星座」「天外/地上」：canvas 直画；热区 48dp，视觉 28dp（§九.4）。 */
    private fun drawHotZones(canvas: Canvas, sky: SkyFrame, w: Float, density: Float, paint: Paint) {
        val side = SkyParams.HIT_ZONE_SIDE_DP * density
        paint.textSize = SkyParams.STAR_LABEL_FONT_SP * density
        val cx = w / 2f
        paint.color = skyArgb(GlobeTokens.brandGold) // 默认星官（§〇.2）
        canvas.drawText("星官", cx - side, 24f * density, paint)
        paint.color = skyArgb(GlobeTokens.textTertiary); canvas.drawText("星座", cx + 8f * density, 24f * density, paint)
        val rx = w - side - 16f * density
        val earth = sky.mode == SkyViewMode.SKY_EARTH
        paint.color = skyArgb(if (!earth) GlobeTokens.brandGold else GlobeTokens.textTertiary); canvas.drawText("天外", rx, 24f * density, paint)
        paint.color = skyArgb(if (earth) GlobeTokens.brandGold else GlobeTokens.textTertiary); canvas.drawText("地上", rx + side, 24f * density, paint)
        val s = overlayScratch
        s.zoneRectA.set(cx - side, 0f, cx, side)
        s.zoneRectB.set(cx, 0f, cx + side, side)
        s.zoneRectC.set(rx, 0f, rx + side, side)
        s.zoneRectD.set(rx + side, 0f, rx + 2 * side, side)
        zoneBuffer.clear()
        zoneBuffer.add(s.zoneHotA)
        zoneBuffer.add(s.zoneHotB)
        zoneBuffer.add(s.zoneHotC)
        zoneBuffer.add(s.zoneHotD)
        hotZones = zoneBuffer
    }
    /** 选中星官名：14sp 竖排；字 brandGold、底 bgOverlay 0.45、边 1px brandCopper（§六.7）。 */
    private fun drawSelectedLabel(canvas: Canvas, density: Float, paint: Paint) {
        if (!showNames) return
        val group = asterismLayer.selectedGroup() ?: return
        paint.textSize = SkyParams.STAR_LABEL_FONT_SP * density
        val s = overlayScratch
        val box = s.labelBox
        box.set(8f * density, 56f * density, 48f * density, (56 + group.name.length * 14).toFloat() * density)
        s.labelBgPaint.color = skyArgb(GlobeTokens.bgOverlay, SkyParams.ASTERISM_LABEL_BG_ALPHA_RATIO)
        canvas.drawRect(box, s.labelBgPaint)
        s.labelBorderPaint.color = skyArgb(GlobeTokens.brandCopper)
        canvas.drawRect(box, s.labelBorderPaint)
        // 性能：选中星官名逐字绘制不再每字 ch.toString() 分配 String；名字不变时复用 CharArray，
        // 走 Canvas.drawText(char[], index, 1, x, y, paint)，锚点与逐字基线口径不变。
        val name = group.name
        if (name != selectedLabelName) {
            selectedLabelName = name
            selectedLabelChars = name.toCharArray()
        }
        val chars = selectedLabelChars
        var by = 64f * density
        for (i in chars.indices) {
            paint.color = skyArgb(GlobeTokens.brandGold)
            canvas.drawText(chars, i, 1, 16f * density, by, paint)
            by += SkyParams.STAR_LABEL_FONT_SP * density
        }
    }

    /**
     * 异象五槽挂载位（子层 0–2：高亮集 → 脉冲集 → 特效迹）；空态短路不画。
     *
     * 子层序对齐内核 `AnomalySubLayer`：高亮贴星点层之上，脉冲环在高亮之上，特效迹在
     * 脉冲之上。body id → 星点投影映射走后续网关通道（`SkyNameIndex.membersOf` /
     * `StarStore.byId`），本轮只在快照侧收集五槽状态并留绘制位，不造 id 映射、不补默认
     * 星点、不改写既有选中光环与 sprite 本绘；呼吸相位取帧入口注入的 nowMs，不另取本机时钟。
     */
    private fun renderAnomalySlots(
        canvas: Canvas,
        sky: SkyFrame,
        stars: ProjectedStars,
        nowMs: Long,
        density: Float,
    ) {
        val anomaly = sky.anomaly ?: anomalyStage ?: return
        if (!anomaly.isActive) return
        val hasSlots = anomaly.highlightIds.isNotEmpty() || anomaly.pulseIds.isNotEmpty() ||
            anomaly.galaxyOn || anomaly.dustOn || anomaly.meteorOn
        if (!hasSlots) return
        // 子层 0 高亮集：主体天体填充 / 光环，复用选中光环 analogue（stars 投影坐标待映射通道）。
        // 子层 1 脉冲集：呼吸环周期对齐内核 PULSE_PERIOD_MS，起算基准 pulseStartMs。
        // 子层 2 特效迹：银河走背景暗带，尘粒 / 流星走既有粒子开关；trimmedLayers 为降档留痕。
        // id → 投影坐标解析与实际描边归后续演出消费单；此处空态不产生顶点与残留。
    }

    /**
     * 异象注记位（子层 3，恒在子层最顶）；空态 / 无文案键短路。
     *
     * [AnomalyStageState.textKey] 只给文案键（`anomaly.<type>.<段>`），展示句解析归宿主
     * i18n 层；史源回跳行（书名 / 篇卷 / 行号 / 原句）待 W254 索引链路接通后按 `BodyRow`
     * 同形排版。本轮只持有键与有源锚点快照，不内置中文展示句、不补占位串。
     */
    private fun drawAnomalyLabel(canvas: Canvas, sky: SkyFrame, density: Float, paint: Paint) {
        val anomaly = sky.anomaly ?: anomalyStage ?: return
        if (!anomaly.isActive) return
        if (anomaly.textKey.isNullOrBlank()) return
        // 文案键 → 展示句、史源回跳行排版归后续接线单；本方法当前只做空态短路与键持有。
    }

    /** 4 档 atlas 预烘焙（1/3/5/9px）；光晕三层 1.0/0.35/0.12 倍率（§八.8），首用一次烘焙。 */
    private fun ensureAtlas(): Array<Bitmap> {
        if (atlas[0] != null) return atlas.requireNoNulls()
        floatArrayOf(1f, 3f, 5f, 9f).forEachIndexed { i, d ->
            val px = d.toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            val shader = RadialGradient(px / 2f, px / 2f, px / 2f,
                intArrayOf(Color.argb(255, 255, 255, 255), Color.argb(153, 255, 255, 255), Color.argb(31, 255, 255, 255)),
                floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, px.toFloat(), px.toFloat(), Paint().apply { this.shader = shader })
            atlas[i] = bmp
        }
        return atlas.requireNoNulls()
    }
}
data class HotZone(val id: String, val label: String, val rect: RectF) // 画布热区：id 供接线单命中判定，rect 为 ≥48dp 透明外扩框
/** pass2：线框——星座 / 星官 / 分野边 / 选中光环，按样式分组描边（§八.2）。 */
private class SkyLineRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Path()
    private val borderPath = Path()
    // 性能：三条连线 Path 与分野虚线效果跨帧复用，每帧只 reset 不重建。
    private val cPath = Path()
    private val aPath = Path()
    private val fieldDash = DashPathEffect(
        floatArrayOf(SkyParams.FIELD_BORDER_DASH_PX, SkyParams.FIELD_BORDER_GAP_PX), 0f)
    fun render(canvas: Canvas, sky: SkyFrame, stars: ProjectedStars, constellation: ConstellationLayer, asterism: AsterismLayer, field: FieldAllocationLayer, nowMs: Long, pressStartMs: Long, contentMode: String) {
        // §八.2：按样式收拢进单条 Path，每组一次描边（星座 / 星官各一条 Path）。
        cPath.reset(); aPath.reset()
        // 性能：连线端点直接用星下标读写 x/y 数组，不再让 findPos 每端点 new 一个 Pair。
        constellation.visibleSegments().forEach { seg -> // 星座参考线 0.8px / 灰 0.45（§六.6）
            val ai = findIndex(stars, seg.fromStarId); if (ai < 0) return@forEach
            val bi = findIndex(stars, seg.toStarId); if (bi < 0) return@forEach
            cPath.moveTo(stars.x[ai], stars.y[ai]); cPath.lineTo(stars.x[bi], stars.y[bi])
        }
        paint.style = Paint.Style.STROKE
        paint.color = skyArgb(GlobeTokens.textTertiary, SkyParams.CONSTELLATION_LINE_ALPHA_RATIO); paint.strokeWidth = SkyParams.CONSTELLATION_LINE_WIDTH_PX
        canvas.drawPath(cPath, paint)
        val group = if (contentMode == "mode-asterism") asterism.selectedGroup() else null // 星官内容线 1.0px / 金 0.55；选中组按 linkToNext 连线
        group?.members?.forEachIndexed { idx, member ->
            if (!member.linkToNext || idx == 0) return@forEachIndexed
            val prev = group.members.getOrNull(idx - 1) ?: return@forEachIndexed
            val ai = findIndex(stars, prev.starId); if (ai < 0) return@forEachIndexed
            val bi = findIndex(stars, member.starId); if (bi < 0) return@forEachIndexed
            aPath.moveTo(stars.x[ai], stars.y[ai]); aPath.lineTo(stars.x[bi], stars.y[bi])
        }
        paint.color = skyArgb(GlobeTokens.brandGold, SkyParams.ASTERISM_LINE_ALPHA_RATIO); paint.strokeWidth = SkyParams.ASTERISM_LINE_WIDTH_PX
        canvas.drawPath(aPath, paint)
        // 选中星官 → 反查分野州域并起算脉冲（§十一.1 前向闭环）。
        group?.code?.let { code -> field.regionForAsterism(code)?.let { field.selectRegion(it, nowMs) } }

        // 分野边：成员星凸包闭合折线，dash 6 / gap 4、1.5px brandGold（§五.3、§八.2）。
        // 无周代州域真实多边形，几何为成员星示意轮廓（§十一.4 tier3 示意标注），不冒充疆域边界。
        field.selectedRegion?.let { region ->
            val hull = convexHull(field.memberIdsForRegion(region).mapNotNull { findPos(stars, it) })
            if (hull.size >= 3) {
                borderPath.reset()
                hull.forEachIndexed { i, p ->
                    if (i == 0) borderPath.moveTo(p.first, p.second) else borderPath.lineTo(p.first, p.second)
                }
                borderPath.close()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = SkyParams.FIELD_BORDER_WIDTH_PX
                paint.color = skyArgb(GlobeTokens.brandGold, SkyParams.ASTERISM_LINE_ALPHA_RATIO)
                paint.pathEffect = fieldDash
                canvas.drawPath(borderPath, paint)
                paint.pathEffect = null
            }
        }

        val sel = sky.selectedId // 选中光环 colorGlow；呼吸 1200ms（§七.3、§十六.10）
        if (sel != null) {
            val pos = findPos(stars, sel) ?: return
            val breath = (1f + 0.12f * sin((nowMs - pressStartMs) * 2.0 * PI / SkyParams.FIELD_PULSE_MS)).toFloat()
            paint.color = skyArgb(GlobeTokens.colorGlow)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f
            ring.reset(); ring.addCircle(pos.first, pos.second, 10f * breath, Path.Direction.CW)
            canvas.drawPath(ring, paint)
            field.selectedRegion?.let {
                ring.reset(); ring.addCircle(pos.first, pos.second, 16f * breath, Path.Direction.CW)
                canvas.drawPath(ring, paint)
            }
        }
    }
    private fun findIndex(stars: ProjectedStars, id: Long): Int {
        for (i in 0 until stars.count) if (stars.id[i] == id) return i
        return -1
    }

    private fun findPos(stars: ProjectedStars, id: Long): Pair<Float, Float>? {
        val i = findIndex(stars, id)
        return if (i < 0) null else stars.x[i] to stars.y[i]
    }

    /** 2D 单调链凸包；点数 <3 原样返回，调用方按 <3 跳过描边。 */
    private fun convexHull(pts: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        if (pts.size < 3) return pts
        val sorted = pts.sortedWith(compareBy({ it.first }, { it.second }))
        fun cross(o: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>): Float =
            (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
        val lower = ArrayList<Pair<Float, Float>>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), p) <= 0f) lower.removeLast()
            lower.add(p)
        }
        val upper = ArrayList<Pair<Float, Float>>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), p) <= 0f) upper.removeLast()
            upper.add(p)
        }
        lower.removeLast(); upper.removeLast()
        return lower + upper
    }
}
// 文件级共享工具：token Long ARGB → Int；可选 alpha 比率覆盖（UI 色只走 token，不写裸 hex）。
internal fun skyArgb(token: Long, alphaRatio: Float? = null): Int {
    val base = (token and 0xFFFFFFFFL).toInt()
    if (alphaRatio == null) return base
    val a = (alphaRatio.coerceIn(0f, 1f) * 255f).toInt()
    return (a shl 24) or (base and 0xFFFFFF)
}
/** 局部星图请求中的占位进度（0..1）；真实金字塔下载进度由后续接线单回填（§七.4、§九.3）。 */
private const val LOCAL_CHART_PROGRESS: Float = 0.2f

/** 底图缓存恒星时分桶宽（度）：参考经纬网 / 黄道线宽 0.8–1px、alpha≤0.30，2° 档步在 90° 视场下约 2% 屏宽，半桶位移不可察。 */
private const val BACKDROP_LST_BUCKET_DEG: Double = 2.0

/** 底图缓存俯仰分桶宽（度）：地上观地平辉光带位置随俯仰移动；1° 档步在 60° 视场下约 1.7% 屏高，拖动时阶梯感不明显。 */
private const val BACKDROP_PITCH_BUCKET_DEG: Double = 1.0

/** 底图缓存地平下沉角分桶宽（度）：下沉角装配期基本不变，1° 档步足够覆盖装配误差。 */
private const val BACKDROP_DIP_BUCKET_DEG: Double = 1.0

/** 观测金针长度 dp（§八.11）。 */
private const val NEEDLE_LEN_DP: Float = 12f
/** 观测金针方点边长 px（§八.11）。 */
private const val NEEDLE_DOT_PX: Float = 3f
/** 确定性哈希 → [0,1)；种子 9173 口径，单测可复现。 */
internal fun skyHash(i: Int, salt: Int): Double {
    var h = i * 374761393 + salt * 668265263 + 9173 * 2246822519
    h = h xor (h ushr 13); h *= 1274126177; h = h xor (h ushr 16)
    return (h and 0x7FFFFFFFL).toDouble() / 0x7FFFFFFFL // 字面量 2246822519 溢出 Int，h 为 Long，掩码必须带 L 后缀
}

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
import io.legado.app.ui.map.globe.astro.ui.SkyNameProvider
import io.legado.app.ui.map.globe.GlobeController
import kotlin.math.PI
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
    /** 星名查询入口（宿主注入 CSV / DAO 适配）；null 时亮星不画名，回落到 sprite 星点，不崩。 */
    @JvmField var nameProvider: SkyNameProvider? = null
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
    private val constellationLayer = ConstellationLayer()
    private val asterismLayer = AsterismLayer()
    private val fieldLayer = FieldAllocationLayer()
    private var layersLoaded = false // 分野 / 成员表只从内置 CSV 装一次，帧循环不重复解析
    private val projected = ProjectedStars()
    // 亮星名标避让缓冲：候选下标与已落位标签矩形帧间复用，帧内 clear 回填，不在帧内 new 列表 / 数组。
    private val nameCandidateIdx = ArrayList<Int>()
    private val nameRectX = ArrayList<Float>()
    private val nameRectY = ArrayList<Float>()
    private val nameRectR = ArrayList<Float>()
    private val nameRectB = ArrayList<Float>()
    // 异象高亮 / 脉冲：星主键 → 投影下标映射跨帧复用，帧内 clear 回填，不在帧内 new HashMap。
    private val anomalyIdIndex = HashMap<Long, Int>()
    private val anomalyRing = Path()
    private val anomalyRingPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val anomalyPulsePaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
    /** 加载进度金线复用画笔：帧内只改色值，不每帧 new Paint。 */
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** 地上观测金针复用画笔：帧内只改色值，样式 / 线宽保持构造默认。 */
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** 选中标签底色 / 描边复用画笔：竖排标签逐帧配置后复用，避免每标签 new Paint。 */
    private val labelBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
        val bg = backdropRenderer.render(backdrop, sky, widthPx, heightPx, lowPower, offline)
        backdrop = bg
        // render 签名返回非空 Bitmap：不再判空，避免「恒 true 条件」警告；纯色回落已在渲染器内部收口。
        canvas.drawBitmap(bg, 0f, 0f, null)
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
        val lat = sky.observerLatLon?.latDeg ?: GlobeController.DEFAULT_OBSERVER_LAT_DEG
        val lon = sky.observerLatLon?.lonDeg ?: GlobeController.DEFAULT_OBSERVER_LON_DEG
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
        projCacheLat = sky.observerLatLon?.latDeg ?: GlobeController.DEFAULT_OBSERVER_LAT_DEG
        projCacheLon = sky.observerLatLon?.lonDeg ?: GlobeController.DEFAULT_OBSERVER_LON_DEG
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
            progressPaint.color = skyArgb(GlobeTokens.brandGold)
            canvas.drawRect(0f, 0f, w * loadingProgress.coerceIn(0f, 1f), 1f, progressPaint)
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
        drawBrightStarNames(canvas, sky, projected, density, labelPaint)
        drawAnomalyLabel(canvas, sky, density, labelPaint)
        if (sky.mode == SkyViewMode.SKY_EARTH) drawObserverNeedle(canvas, w, h, density)
    }
    /** 地上观测点金针：brandGold 竖针 + 方点（§八.11）；星点走 atlas，金针只画线 / 矩形不画圆。 */
    private fun drawObserverNeedle(canvas: Canvas, w: Float, h: Float, density: Float) {
        needlePaint.color = skyArgb(GlobeTokens.brandGold)
        val nx = w / 2f; val ny = h - NEEDLE_LEN_DP * density; val s = NEEDLE_DOT_PX * density
        canvas.drawLine(nx, h, nx, ny, needlePaint)
        canvas.drawRect(nx - s / 2f, ny - s / 2f, nx + s / 2f, ny + s / 2f, needlePaint)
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
        zoneBuffer.clear()
        zoneBuffer.add(HotZone("mode-asterism", "星官", RectF(cx - side, 0f, cx, side)))
        zoneBuffer.add(HotZone("mode-constellation", "星座", RectF(cx, 0f, cx + side, side)))
        zoneBuffer.add(HotZone("view-heaven", "天外", RectF(rx, 0f, rx + side, side))); zoneBuffer.add(HotZone("view-earth", "地上", RectF(rx + side, 0f, rx + 2 * side, side)))
        hotZones = zoneBuffer
    }
    /** 选中星官名：14sp 竖排；字 brandGold、底 bgOverlay 0.45、边 1px brandCopper（§六.7）。 */
    private fun drawSelectedLabel(canvas: Canvas, density: Float, paint: Paint) {
        if (!showNames) return
        val group = asterismLayer.selectedGroup() ?: return
        paint.textSize = SkyParams.STAR_LABEL_FONT_SP * density
        val box = RectF(8f * density, 56f * density, 48f * density, (56 + group.name.length * 14).toFloat() * density)
        labelBoxPaint.color = skyArgb(GlobeTokens.bgOverlay, SkyParams.ASTERISM_LABEL_BG_ALPHA_RATIO)
        canvas.drawRect(box, labelBoxPaint)
        labelStrokePaint.color = skyArgb(GlobeTokens.brandCopper)
        labelStrokePaint.strokeWidth = 1f
        labelStrokePaint.style = Paint.Style.STROKE
        canvas.drawRect(box, labelStrokePaint)
        var by = 64f * density
        group.name.forEach { ch ->
            paint.color = skyArgb(GlobeTokens.brandGold)
            canvas.drawText(ch.toString(), 16f * density, by, paint)
            by += SkyParams.STAR_LABEL_FONT_SP * density
        }
    }

    /**
     * 异象五槽挂载位（子层 0–2：高亮集 → 脉冲集 → 特效迹）；空态短路不画。
     *
     * 子层序对齐内核 `AnomalySubLayer`：高亮贴星点层之上，脉冲环在高亮之上，特效迹在
     * 脉冲之上。槽 1 / 槽 2 的 body id 先按星主键 Long 解析，命中本帧投影星才描边；
     * 解析不出 Long 的条目（星官码 / 分野码）留给后续 `SkyNameIndex.membersOf` /
     * `StarStore.byId` 网关通道，本轮不造 id 映射、不补默认星点。槽 3 银河 / 尘粒 / 流星
     * 复用既有背景与 sprite 粒子通道（[SkyBackdropRenderer] / [SkyStarSpritePainter]），
     * trimmedLayers 为降档留痕；呼吸相位取帧入口注入的 nowMs，不另取本机时钟。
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
        if (anomaly.highlightIds.isEmpty() && anomaly.pulseIds.isEmpty()) return

        anomalyIdIndex.clear()
        for (i in 0 until stars.count) anomalyIdIndex[stars.id[i]] = i

        // 槽 1 高亮集：主体天体暖金环，贴星点层之上。
        anomalyRingPaint.style = Paint.Style.STROKE
        anomalyRingPaint.strokeWidth = 1.5f
        anomalyRingPaint.color = skyArgb(GlobeTokens.colorGlow)
        anomaly.highlightIds.forEach { raw ->
            val id = raw.toLongOrNull() ?: return@forEach
            val pos = anomalyIdIndex[id] ?: return@forEach
            anomalyRing.reset()
            anomalyRing.addCircle(stars.x[pos], stars.y[pos], ANOMALY_HIGHLIGHT_RING_RADIUS * density, Path.Direction.CW)
            canvas.drawPath(anomalyRing, anomalyRingPaint)
        }

        // 槽 2 脉冲集：呼吸环周期对齐 FIELD_PULSE_MS，起算基准 pulseStartMs；低 alpha 随呼吸起伏。
        anomalyPulsePaint.style = Paint.Style.STROKE
        anomalyPulsePaint.strokeWidth = 1.2f
        val phase = (nowMs - anomaly.pulseStartMs) * 2.0 * PI / SkyParams.FIELD_PULSE_MS
        val breath = (0.5f + 0.5f * sin(phase)).toFloat()
        anomaly.pulseIds.forEach { raw ->
            val id = raw.toLongOrNull() ?: return@forEach
            val pos = anomalyIdIndex[id] ?: return@forEach
            val radius = ANOMALY_PULSE_RING_BASE * density * (1f + ANOMALY_PULSE_BREATH_RATIO * breath)
            anomalyPulsePaint.color = skyArgb(GlobeTokens.brandGold, breath * ANOMALY_PULSE_ALPHA_RATIO)
            anomalyRing.reset()
            anomalyRing.addCircle(stars.x[pos], stars.y[pos], radius, Path.Direction.CW)
            canvas.drawPath(anomalyRing, anomalyPulsePaint)
        }
    }

    /**
     * 亮星名标：未选中的亮星按星名入口补小字标注；入口未注入 / 无名字段时只画 sprite 星点，不编名。
     * 星等阈值随 `skyBlend`（缩放档）连续放宽：远观只标最亮星，拉近后纳入次亮星；同屏数量封顶，
     * 与已落位标签矩形相交则避让跳过，避免一屏星名叠成墨块。低配档（[lowPower]）只留选中星官名，
     * 不画亮星名。名字取今名 → 星官名 → 西名首个可读字段。
     */
    private fun drawBrightStarNames(canvas: Canvas, sky: SkyFrame, stars: ProjectedStars, density: Float, paint: Paint) {
        val provider = nameProvider ?: return
        if (!showNames || lowPower) return
        val blend01 = if (sky.skyBlend.isFinite()) sky.skyBlend.coerceIn(0f, 1f) else 0f
        // 阈值：远观 [MAG_NAME_MAG_NEAR] → 拉近 [MAG_NAME_MAG_FAR]；单调放宽，无阈值跳变。
        val magLimit = MAG_NAME_MAG_NEAR + (MAG_NAME_MAG_FAR - MAG_NAME_MAG_NEAR) * blend01
        val limit = if (blend01 <= 0.5f) BRIGHT_NAME_LIMIT_NEAR else BRIGHT_NAME_LIMIT_FAR
        paint.textSize = SkyParams.STAR_LABEL_FONT_SP * density
        paint.color = skyArgb(GlobeTokens.textTertiary)
        nameCandidateIdx.clear()
        for (i in 0 until stars.count) {
            if (stars.mag[i] > magLimit) continue
            if (provider.nameOf(stars.id[i]) == null) continue
            nameCandidateIdx.add(i)
        }
        // 最亮星先落位：亮度升序排，避让优先保最亮星的标签可读。
        nameCandidateIdx.sortWith { a, b -> stars.mag[a].compareTo(stars.mag[b]) }
        nameRectX.clear(); nameRectY.clear(); nameRectR.clear(); nameRectB.clear()
        var shown = 0
        for (idx in nameCandidateIdx) {
            if (shown >= limit) break
            val names = provider.nameOf(stars.id[idx]) ?: continue
            val label = names.zhModern ?: names.zhXingguan ?: names.enIau ?: continue
            val left = stars.x[idx] + BRIGHT_NAME_DX * density
            val baseline = stars.y[idx] - BRIGHT_NAME_DY * density
            val labelW = paint.measureText(label)
            val top = baseline - paint.textSize * 0.8f
            val bottom = baseline + paint.textSize * 0.2f
            var collide = false
            for (k in 0 until nameRectX.size) {
                if (left < nameRectR[k] && left + labelW > nameRectX[k] &&
                    top < nameRectB[k] && bottom > nameRectY[k]
                ) {
                    collide = true; break
                }
            }
            if (collide) continue
            canvas.drawText(label, left, baseline, paint)
            nameRectX.add(left); nameRectY.add(top); nameRectR.add(left + labelW); nameRectB.add(bottom)
            shown++
        }
    }

    /**
     * 异象注记位（子层 3，恒在子层最顶）；空态 / 无文案键短路。
     *
     * 史源锚点已解析时排「书名 · 篇卷 · 行号」一行 + 原句一行；未解析只回落文案键（键透传，
     * 不内置中文展示句、不补占位串）。史源回跳跳转待 W254 索引链路接通后按 `BodyRow` 同形接线。
     */
    private fun drawAnomalyLabel(canvas: Canvas, sky: SkyFrame, density: Float, paint: Paint) {
        val anomaly = sky.anomaly ?: anomalyStage ?: return
        if (!anomaly.isActive) return
        val hasSource = anomaly.sourceResolved && !anomaly.sourceBook.isNullOrBlank()
        if (!hasSource && anomaly.textKey.isNullOrBlank()) return
        val anchor = 16f * density
        var y = ANOMALY_LABEL_Y * density
        paint.textSize = SkyParams.SHEET_BODY_FONT_SP * density
        if (hasSource) {
            val sourceLine = buildString {
                append(anomaly.sourceBook)
                if (!anomaly.sourceSection.isNullOrBlank()) { append(SOURCE_SEPARATOR); append(anomaly.sourceSection) }
                anomaly.sourceLineNo?.let { append(SOURCE_SEPARATOR); append(LINE_PREFIX).append(it) }
            }
            paint.color = skyArgb(GlobeTokens.textSecondary)
            canvas.drawText(sourceLine, anchor, y, paint)
            if (!anomaly.sourceQuote.isNullOrBlank()) {
                y += SkyParams.SHEET_BODY_FONT_SP * density
                paint.color = skyArgb(GlobeTokens.textTertiary)
                canvas.drawText(anomaly.sourceQuote, anchor, y, paint)
            }
        } else {
            paint.color = skyArgb(GlobeTokens.textTertiary)
            canvas.drawText(anomaly.textKey!!, anchor, y, paint)
        }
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

    /**
     * 离场释放：回收上一屏全屏背景与 atlas 位图、清投影缓存与拾取分桶；再进地图首帧按需重建。
     * 只清单例自持的引用与位图，不清 StarStoreProvider 全局星表缓存。
     */
    fun release() {
        backdrop?.recycle()
        backdrop = null
        atlas.forEach { it?.recycle() }
        atlas.fill(null)
        projCacheStore = null
        projCacheValid = false
        projected.clear()
        picker = null
        layersLoaded = false
    }
}
data class HotZone(val id: String, val label: String, val rect: RectF) // 画布热区：id 供接线单命中判定，rect 为 ≥48dp 透明外扩框
/** pass2：线框——星座 / 星官 / 分野边 / 选中光环，按样式分组描边（§八.2）。 */
private class SkyLineRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Path()
    private val borderPath = Path()
    /** 星座 / 星官连线瞬态路径：帧内 reset 重建，跨帧不残留顶点。 */
    private val constellationPath = Path()
    private val asterismPath = Path()
    // 星主键 → 下标映射跨帧复用：每帧 clear 后回填，不在帧内 new HashMap。
    private val idIndex = HashMap<Long, Int>()
    // 分野边虚线特效按规格缓存一个实例复用；画完非虚线分支复位 pathEffect。
    private val fieldBorderDash = DashPathEffect(
        floatArrayOf(SkyParams.FIELD_BORDER_DASH_PX, SkyParams.FIELD_BORDER_GAP_PX), 0f)
    // 凸包入参列表跨帧复用：帧内 clear 后承接命中点，不再每帧新建临时列表。
    private val hullInput = ArrayList<Pair<Float, Float>>()
    // 凸包上下链 / 输出缓冲跨帧复用：帧内 clear 后原地装填，不再每帧 new 临时列表。
    private val hullLower = ArrayList<Pair<Float, Float>>()
    private val hullUpper = ArrayList<Pair<Float, Float>>()
    private val hullOut = ArrayList<Pair<Float, Float>>()
    fun render(canvas: Canvas, sky: SkyFrame, stars: ProjectedStars, constellation: ConstellationLayer, asterism: AsterismLayer, field: FieldAllocationLayer, nowMs: Long, pressStartMs: Long, contentMode: String) {
        // 星主键 → 下标映射：findPos 由 O(N) 线性扫改为 O(1) 直取，线段数 × 星数的 N² 降为 N + 线段数。
        idIndex.clear()
        for (i in 0 until stars.count) idIndex[stars.id[i]] = i
        // §八.2：按样式收拢进单条 Path，每组一次描边（星座 / 星官各一条 Path）。
        constellationPath.reset()
        constellation.visibleSegments().forEach { seg -> // 星座参考线 0.8px / 灰 0.45（§六.6）
            val a = findPos(stars, idIndex, seg.fromStarId) ?: return@forEach
            val b = findPos(stars, idIndex, seg.toStarId) ?: return@forEach
            constellationPath.moveTo(a.first, a.second); constellationPath.lineTo(b.first, b.second)
        }
        paint.style = Paint.Style.STROKE
        paint.color = skyArgb(GlobeTokens.textTertiary, SkyParams.CONSTELLATION_LINE_ALPHA_RATIO); paint.strokeWidth = SkyParams.CONSTELLATION_LINE_WIDTH_PX
        canvas.drawPath(constellationPath, paint)
        val group = if (contentMode == "mode-asterism") asterism.selectedGroup() else null // 星官内容线 1.0px / 金 0.55；选中组按 linkToNext 连线
        asterismPath.reset()
        group?.members?.forEachIndexed { idx, member ->
            if (!member.linkToNext || idx == 0) return@forEachIndexed
            val prev = group.members.getOrNull(idx - 1) ?: return@forEachIndexed
            val a = findPos(stars, idIndex, prev.starId) ?: return@forEachIndexed
            val b = findPos(stars, idIndex, member.starId) ?: return@forEachIndexed
            asterismPath.moveTo(a.first, a.second); asterismPath.lineTo(b.first, b.second)
        }
        paint.color = skyArgb(GlobeTokens.brandGold, SkyParams.ASTERISM_LINE_ALPHA_RATIO); paint.strokeWidth = SkyParams.ASTERISM_LINE_WIDTH_PX
        canvas.drawPath(asterismPath, paint)
        // 选中星官 → 反查分野州域并起算脉冲（§十一.1 前向闭环）。
        group?.code?.let { code -> field.regionForAsterism(code)?.let { field.selectRegion(it, nowMs) } }

        // 分野边：成员星凸包闭合折线，dash 6 / gap 4、1.5px brandGold（§五.3、§八.2）。
        // 无周代州域真实多边形，几何为成员星示意轮廓（§十一.4 tier3 示意标注），不冒充疆域边界。
        field.selectedRegion?.let { region ->
            hullInput.clear()
            field.memberIdsForRegion(region).forEach {
                findPos(stars, idIndex, it)?.let { p -> hullInput.add(p) }
            }
            val hull = convexHull(hullInput)
            if (hull.size >= 3) {
                borderPath.reset()
                hull.forEachIndexed { i, p ->
                    if (i == 0) borderPath.moveTo(p.first, p.second) else borderPath.lineTo(p.first, p.second)
                }
                borderPath.close()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = SkyParams.FIELD_BORDER_WIDTH_PX
                paint.color = skyArgb(GlobeTokens.brandGold, SkyParams.ASTERISM_LINE_ALPHA_RATIO)
                paint.pathEffect = fieldBorderDash
                canvas.drawPath(borderPath, paint)
                paint.pathEffect = null
            }
        }

        val sel = sky.selectedId // 选中光环 colorGlow；呼吸 1200ms（§七.3、§十六.10）
        if (sel != null) {
            val pos = findPos(stars, idIndex, sel) ?: return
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
    private fun findPos(stars: ProjectedStars, idIndex: Map<Long, Int>, id: Long): Pair<Float, Float>? {
        val i = idIndex[id] ?: return null
        return stars.x[i] to stars.y[i]
    }

    /** 2D 单调链凸包；点数 <3 原样返回，调用方按 <3 跳过描边。输出逐元素与原排序口径一致。 */
    private fun convexHull(pts: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        if (pts.size < 3) return pts
        hullLower.clear()
        hullUpper.clear()
        hullOut.clear()
        hullOut.addAll(pts)
        hullOut.sortWith(compareBy({ it.first }, { it.second }))
        val sorted = hullOut
        fun cross(o: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>): Float =
            (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
        for (p in sorted) {
            while (hullLower.size >= 2 && cross(hullLower[hullLower.size - 2], hullLower.last(), p) <= 0f) hullLower.removeLast()
            hullLower.add(p)
        }
        for (p in sorted.asReversed()) {
            while (hullUpper.size >= 2 && cross(hullUpper[hullUpper.size - 2], hullUpper.last(), p) <= 0f) hullUpper.removeLast()
            hullUpper.add(p)
        }
        hullLower.removeLast(); hullUpper.removeLast()
        hullOut.clear()
        hullOut.addAll(hullLower)
        hullOut.addAll(hullUpper)
        return hullOut
    }
}
// 文件级共享工具：token Long ARGB → Int；可选 alpha 比率覆盖（UI 色只走 token，不写裸 hex）。
internal fun skyArgb(token: Long, alphaRatio: Float? = null): Int {
    val base = (token and 0xFFFFFFFFL).toInt()
    if (alphaRatio == null) return base
    val a = (alphaRatio.coerceIn(0f, 1f) * 255f).toInt()
    return (a shl 24) or (base and 0xFFFFFF)
}
/** 观测金针长度 dp（§八.11）。 */
private const val NEEDLE_LEN_DP: Float = 12f
/** 观测金针方点边长 px（§八.11）。 */
private const val NEEDLE_DOT_PX: Float = 3f

// ───────────────────── 异象高亮 / 脉冲环常量 ─────────────────────

/** 高亮集光环半径（dp）。 */
private const val ANOMALY_HIGHLIGHT_RING_RADIUS: Float = 10f
/** 脉冲环基准半径（dp）。 */
private const val ANOMALY_PULSE_RING_BASE: Float = 12f
/** 脉冲呼吸半径起伏比率。 */
private const val ANOMALY_PULSE_BREATH_RATIO: Float = 0.18f
/** 脉冲环不透明度上限比率。 */
private const val ANOMALY_PULSE_ALPHA_RATIO: Float = 0.8f
/** 异象注记首行纵坐标（dp）。 */
private const val ANOMALY_LABEL_Y: Float = 96f
/** 史源字段分隔符。 */
private const val SOURCE_SEPARATOR: String = " · "
/** 行号前缀。 */
private const val LINE_PREFIX: String = "行"

// ───────────────────── 亮星名标常量 ─────────────────────

/** 远观（blend≤0.5）同屏亮星名标上限，避免一屏叠字。 */
private const val BRIGHT_NAME_LIMIT_NEAR: Int = 6
/** 拉近（blend>0.5）同屏亮星名标上限；拉近后天区收窄，可容纳更多名标。 */
private const val BRIGHT_NAME_LIMIT_FAR: Int = 10
/** 远观上榜星等上限（数值越小越亮）。 */
private const val MAG_NAME_MAG_NEAR: Float = 2.5f
/** 拉近后放宽的上榜星等上限。 */
private const val MAG_NAME_MAG_FAR: Float = 4.5f
private const val BRIGHT_NAME_DX: Float = 6f
private const val BRIGHT_NAME_DY: Float = 4f
/** 确定性哈希 → [0,1)；种子 9173 口径，单测可复现。 */
internal fun skyHash(i: Int, salt: Int): Double {
    var h = i * 374761393 + salt * 668265263 + 9173 * 2246822519
    h = h xor (h ushr 13); h *= 1274126177; h = h xor (h ushr 16)
    return (h and 0x7FFFFFFFL).toDouble() / 0x7FFFFFFFL // 字面量 2246822519 溢出 Int，h 为 Long，掩码必须带 L 后缀
}

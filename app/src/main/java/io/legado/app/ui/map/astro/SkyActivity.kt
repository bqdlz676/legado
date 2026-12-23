package io.legado.app.ui.map.astro

import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.data.AssetSource
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.main.chrono.ChronoActivity
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.StarField
import io.legado.app.ui.map.globe.astro.contract.CameraYawPitch
import io.legado.app.ui.map.globe.astro.contract.ObserverLatLon
import io.legado.app.ui.map.globe.astro.contract.SkyFrame
import io.legado.app.ui.map.globe.astro.contract.SkyParams
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import io.legado.app.ui.map.globe.astro.data.StarStore
import io.legado.app.ui.map.globe.astro.data.StarStoreProvider
import io.legado.app.ui.map.globe.astro.proj.StarProjectionSource
import io.legado.app.ui.map.globe.astro.proj.StarProjector
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.tan

/**
 * 星空天象独立页（W906 闭环入口）。
 *
 * 〔本页职责〕把已完整实现但此前无外部入口的 astro 层接成可点开的闭环：
 * 星表 → 投影行星源 → Compose Canvas 自绘星点；单指拖动改相机偏航 / 俯仰，
 * 双指捏合改透视焦距；底部一行展示当前节气、日干支、年干支（生肖）与月建。
 *
 * 〔与 GlobeActivity 地球仪宿主的分工〕地球仪宿主走 [io.legado.app.ui.map.globe.host.GlobeScreenHost]
 * 完整回放链；本页只挂天文投影闭环，不接战役 / 势力 / 回放控制台，保持单页职责干净。
 *
 * 〔兜底口径〕内置星表缺失 / 占位态时回落 [StarField] 种子 9173 程序化散点，
 * 经 [StarProjector] 同一投影出口成图，不空白、不崩；节气 / 干支内核拒绝态显示「待定」占位。
 */
class SkyActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 装配期把内置天文表 / 历法五表注入 core.data 注册表；core.sky 目录句柄懒加载，首次查询前注入即可。
        attachAstroAssets()
        // 回跳日级快照（纪年 / 日课页 → 星象）：日期锚点 + 观测点经纬度一并读入；键与序列化收口在 [SkyDaySnapshot]。
        val inbound = intent.readDaySnapshot()
        val observer = resolveObserver(this, intent, inbound)
        val anchorMillis = SkyDaySnapshot.dateTextToEpochMillis(inbound.dateText)
        val handOffYaw = intent.getDoubleExtra(EXTRA_YAW_DEG, 0.0)
        val handOffPitch = intent.getDoubleExtra(EXTRA_PITCH_DEG, 0.0)
        setContent {
            SkyScreen(
                observerLat = observer.lat,
                observerLon = observer.lon,
                observerSource = observer.source,
                observerNote = observer.note,
                anchorMillis = anchorMillis,
                inbound = inbound,
                initialYaw = handOffYaw,
                initialPitch = handOffPitch,
                onBack = { finish() },
            )
        }
    }

    /**
     * 观测点解析三级回落（口径回源地球仪宿主 [GlobeScreenHost] 既有定位链路）：
     *  1. 回跳快照 / 宿主 hand-off 显式 extra 携带的经纬度；
     *  2. 系统最后一次已知定位（GPS → 网络缓存）；无权限 / 无缓存落 null；
     *  3. 长安示意默认点，[ObserverPoint.note] 显式留降级说明，不写 0 假装实测。
     */
    private fun resolveObserver(
        context: Context,
        intent: Intent,
        inbound: SkyDaySnapshot,
    ): ObserverPoint {
        val snapshotLat = inbound.latitude
        val snapshotLon = inbound.longitude
        if (snapshotLat != null && snapshotLon != null && snapshotLat.isFinite() && snapshotLon.isFinite()) {
            return ObserverPoint(snapshotLat, snapshotLon, SkyDaySnapshot.SOURCE_HANDOFF, null)
        }
        if (intent.hasExtra(EXTRA_OBSERVER_LAT) || intent.hasExtra(EXTRA_OBSERVER_LON)) {
            val lat = intent.getDoubleExtra(EXTRA_OBSERVER_LAT, OBSERVER_LAT)
            val lon = intent.getDoubleExtra(EXTRA_OBSERVER_LON, OBSERVER_LON)
            if (lat.isFinite() && lon.isFinite()) {
                return ObserverPoint(lat, lon, SkyDaySnapshot.SOURCE_HANDOFF, null)
            }
        }
        val lm = runCatching {
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        }.getOrNull()
        // lastLocation 是 API 30+ 属性且要定位权限：走 getLastKnownLocation（全版本可用），
        // 无权限抛 SecurityException 由 runCatching 兜住，结果落 null 即走示意兜底，不弹权限墙。
        @Suppress("MissingPermission")
        val last: Location? = runCatching {
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        if (last != null &&
            last.latitude.isFinite() && last.longitude.isFinite() &&
            last.latitude in -90.0..90.0 && last.longitude in -180.0..180.0
        ) {
            return ObserverPoint(last.latitude, last.longitude, SkyDaySnapshot.SOURCE_SYSTEM, null)
        }
        return ObserverPoint(
            lat = OBSERVER_LAT,
            lon = OBSERVER_LON,
            source = SkyDaySnapshot.SOURCE_DEFAULT,
            note = "未取得系统定位（无定位权限或无缓存定位），经纬度回落长安示意 ${OBSERVER_LON}°E / ${OBSERVER_LAT}°N",
        )
    }

    /** 观测点解析结论：纬度 / 经度 / 来源档 / 降级说明（实测链路 note 为 null）。 */
    private data class ObserverPoint(
        val lat: Double,
        val lon: Double,
        val source: String,
        val note: String?,
    )

    /**
     * 天文表 / 历法表供给接缝：按注册表契约路径从 assets 读星表 / 专名 / 星官 / 成员表文本，
     * 以及干支日 / 年、节气、朔望、术数五表；缺件 / 读失败返 null，交 core 空表降级态，不抛穿透到页面。
     */
    private fun attachAstroAssets() {
        val source = AssetSource { _, assetName ->
            runCatching {
                when (assetName) {
                    "astro/stars.csv", "astro/star_names.csv",
                    "astro/asterisms.csv", "astro/asterism_members.csv",
                    "calendar/ganzhi_days.tsv", "calendar/ganzhi_years.tsv",
                    "calendar/solar_terms.tsv", "calendar/new_moons.tsv",
                    "calendar/shushu_tables.tsv" ->
                        assets.open(assetName).bufferedReader().use { it.readText() }
                    else -> null
                }
            }.getOrNull()
        }
        DataAssetRegistry.attachSource(source)
    }

    companion object {
        /** 地球仪宿主 hand-off 快照 extra：观测点纬度（度）。 */
        const val EXTRA_OBSERVER_LAT = "observer_lat"

        /** 地球仪宿主 hand-off 快照 extra：观测点经度（度）。 */
        const val EXTRA_OBSERVER_LON = "observer_lon"

        /** 地球仪宿主 hand-off 快照 extra：地平下沉角（度）；天外视角暂不消费。 */
        const val EXTRA_HORIZON_DIP_DEG = "horizon_dip_deg"

        /** 地球仪宿主 hand-off 快照 extra：相机偏航（度）。 */
        const val EXTRA_YAW_DEG = "yaw_deg"

        /** 地球仪宿主 hand-off 快照 extra：相机俯仰（度）。 */
        const val EXTRA_PITCH_DEG = "pitch_deg"
    }
}

/** 由 UTC 毫秒戳 + 东八偏移取公历年；供 core.sky 历元对照，非法时间退当前年。 */
private fun epochYearOf(nowMillis: Long): Int {
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    cal.timeInMillis = nowMillis + ZONE_OFFSET_MINUTES * 60_000L
    return cal.get(java.util.Calendar.YEAR)
}

/** 由 UTC 毫秒戳 + 东八偏移取 `yyyy-MM-dd` 日期串；出站日级快照日期槽位单一来源。 */
private fun dateTextOf(nowMillis: Long): String {
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    cal.timeInMillis = nowMillis + ZONE_OFFSET_MINUTES * 60_000L
    return "%04d-%02d-%02d".format(
        cal.get(java.util.Calendar.YEAR),
        cal.get(java.util.Calendar.MONTH) + 1,
        cal.get(java.util.Calendar.DAY_OF_MONTH),
    )
}

/**
 * 星图 Compose 壳：状态面只有相机姿态（偏航 / 俯仰）与焦距缩放；星表经
 * [StarStoreProvider.get] 进程内缓存一次，帧循环只读引用，不在每帧重建目录数组。
 */
@Composable
private fun SkyScreen(
    observerLat: Double,
    observerLon: Double,
    observerSource: String,
    observerNote: String?,
    anchorMillis: Long?,
    inbound: SkyDaySnapshot,
    initialYaw: Double,
    initialPitch: Double,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    // 星表解析移后台：首帧先取占位态，后台解析完成后轮询回填真值；占位态由程序化星场兜底，不空白不崩。
    var store by remember { mutableStateOf(StarStoreProvider.get(context.assets)) }
    LaunchedEffect(store.isPlaceholder) {
        while (store.isPlaceholder) {
            delay(STAR_STORE_POLL_MS)
            store = StarStoreProvider.get(context.assets)
        }
    }
    var yawDeg by remember { mutableStateOf(initialYaw) }
    var pitchDeg by remember { mutableStateOf(initialPitch) }
    var zoom by remember { mutableStateOf(1f) }

    // 真实时刻滴答：恒星时 / 昼夜因子随墙钟推进；非固定循环动画，步进 [ROTATION_TICK_MS]。
    // 回跳锚定日（anchorMillis 非空）时冻结在锚点时刻，不被墙钟拖到当下，保证「对应日」可读。
    var nowMillis by remember { mutableStateOf(anchorMillis ?: System.currentTimeMillis()) }
    LaunchedEffect(anchorMillis) {
        if (anchorMillis != null) return@LaunchedEffect
        while (true) {
            delay(ROTATION_TICK_MS)
            nowMillis = System.currentTimeMillis()
        }
    }

    // core.sky 深推演：可见星官分区 / 宿属 / 方位 + 日月五星落宿 / 地平方位 / 视运动；值日宿 / 天球自转帧；缺件落空表兜底。
    val deepReport = remember(nowMillis) {
        SkyDeepBridge.build(nowMillis, observerLat, observerLon, epochYearOf(nowMillis))
    }
    val dayCosmo = deepReport.dayCosmo

    // 出站日级快照（星象 → 纪年 / 日课）：字段全部取自当前深推演结果，键与序列化收口在 [SkyDaySnapshot]。
    val outbound = SkyDaySnapshot(
        dateText = dateTextOf(nowMillis),
        dayGanzhi = dayCosmo.dayGanzhi.takeIf { it != "干支待定" },
        dutyMansion = deepReport.duty?.todayName,
        dutyGroup = deepReport.duty?.todayGroup,
        sunMansion = deepReport.sunMansion,
        moonMansion = deepReport.moonMansion,
        jieqi = dayCosmo.jieqi.takeIf { it != "节气待定" },
        yearGanzhi = dayCosmo.yearGanzhi.takeIf { !it.startsWith("干支待定") },
        monthJian = dayCosmo.monthJian.takeIf { it != "—" },
        hourGanzhi = dayCosmo.hourGanzhi,
        latitude = observerLat,
        longitude = observerLon,
        locationSource = observerSource,
        locationNote = observerNote,
        fromSky = true,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    // 单指平移折算相机姿态：横向改偏航、纵向改俯仰；捏合改焦距缩放，钳在额定倍率内。
                    yawDeg += pan.x * DRAG_YAW_DEG_PER_PX
                    pitchDeg += pan.y * DRAG_PITCH_DEG_PER_PX
                    zoom = (zoom * gestureZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                }
            },
    ) {
        SkyCanvas(
            store = store,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            zoom = zoom,
            observerLat = observerLat,
            observerLon = observerLon,
            rotation = deepReport.rotation,
        )

        // 顶栏：返回 + 标题 + 纪年跳转；配色走 GlobeTokens，不另造色值。
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "←",
                style = TextStyle(color = Color(GlobeTokens.textSecondary), fontSize = 18.sp),
                modifier = Modifier
                    .padding(end = 12.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { onBack() }
                    },
            )
            BasicText(
                text = "星图天象",
                style = TextStyle(
                    color = Color(GlobeTokens.textPrimary),
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            BasicText(
                text = "纪年",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .padding(start = 16.dp)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            // 跳纪年页：携带公元年 + 当日日级快照（干支 / 值日宿 / 日躔 / 月离 / 节气 / 时干支），
                            // 意图构造与 extra 写入收口在 [ChronoActivity.createIntent] / [putDaySnapshot]。
                            val intent = ChronoActivity.createIntent(
                                context = context,
                                year = epochYearOf(nowMillis),
                                snapshot = outbound,
                            )
                            context.startActivity(intent)
                        }
                    },
            )
        }

        // 深推演信息层：分区汇总 + 星官条 + 值日 / 宿属条 + 四象画廊；缺件由桥接层置标记，面板出兜底文案。
        SkyDeepPanel(
            report = deepReport,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 88.dp, start = 16.dp, end = 16.dp),
        )

        // 底部一行：节气 · 年干支（生肖）· 日干支 · 时干支 · 月建；全部由 core 纯内核公开方法算出。
        val hourText = dayCosmo.hourGanzhi?.let { "· 时干支 $it" }.orEmpty()
        BasicText(
            text = "${dayCosmo.jieqi}　·　${dayCosmo.yearGanzhi}　·　日干支 ${dayCosmo.dayGanzhi}$hourText　·　月建${dayCosmo.monthJian}",
            style = TextStyle(
                color = Color(GlobeTokens.textTertiary),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        // 定位降级说明：非实测链路（无权限 / 无缓存定位 / 快照回落）显式一行留痕，不把示意值装成实测。
        observerNote?.let { note ->
            BasicText(
                text = note,
                style = TextStyle(
                    color = Color(GlobeTokens.textSecondary),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * 星空自绘画布：帧内装配 [SkyFrame] → [StarProjectionSource.fromFrame] 同源投影，
 * 出口缓冲 [Sink] 收集可见星；占位态改走 [StarField] 种子散点兜底。
 */
@Composable
private fun SkyCanvas(
    store: StarStore,
    yawDeg: Double,
    pitchDeg: Double,
    zoom: Float,
    observerLat: Double,
    observerLon: Double,
    rotation: SkyRotationClock.RotationReport,
) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val lstDeg = rotation.lstDeg
        val sky = SkyFrame(
            mode = SkyViewMode.SKY_HEAVEN,
            cameraYawPitch = CameraYawPitch(yawDeg, pitchDeg),
            observerLatLon = ObserverLatLon(observerLat, observerLon),
            siderealTimeDeg = lstDeg,
            magLimit = SkyParams.MAG_BRIGHT_ENTITY,
        )
        // 焦距由短边与 90° 天外视场反推；捏合缩放作为焦距倍率作用于同一投影出口。
        val fovRad = SKY_HEAVEN_FOV_DEG * PI / 180.0
        val baseFocal = (min(w, h) / 2.0) / tan(fovRad / 2.0)
        val source = StarProjectionSource(
            mode = sky.mode,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            focalPx = baseFocal * zoom,
            cx = w / 2.0,
            cy = h / 2.0,
            latDeg = observerLat,
            lonDeg = observerLon,
            lstDeg = lstDeg,
        )

        if (store.isPlaceholder) {
            drawProgrammaticField(yawDeg, pitchDeg, baseFocal * zoom, w, h, lstDeg, observerLat, observerLon)
            return@Canvas
        }

        // 出口缓冲帧间复用：add 前清 count 与列表，容量保留，避免每帧 new 四个 ArrayList。
        sharedSink.reset()
        source.project(store, SkyParams.MAG_BRIGHT_ENTITY, sharedSink)
        repeat(sharedSink.count) { i ->
            val radius = SkyParams.starDiameterPx(sharedSink.mag[i]) / 2f
            val tint = if (sharedSink.id[i] % GOLD_STAR_MOD == 0L) {
                Color(GlobeTokens.brandGold)
            } else {
                Color.White
            }
            drawCircle(tint, radius = radius, center = Offset(sharedSink.x[i], sharedSink.y[i]))
        }

        // 昼夜分界：昼侧暖洗 / 夜侧压暗，晨昏由 dayFactor 平滑过渡，不做硬切；太阳位置投在盘面。
        val washColor = if (rotation.isDay) {
            Color(GlobeTokens.textAccent).copy(alpha = 0.05f * rotation.dayFactor)
        } else {
            Color(GlobeTokens.textPrimary).copy(alpha = 0.16f * (1f - rotation.dayFactor))
        }
        drawRect(washColor)
        if (rotation.sunRaDeg.isFinite() && rotation.sunDecDeg.isFinite()) {
            val sunOut = FloatArray(3)
            val ok = StarProjector.project(
                mode = SkyViewMode.SKY_HEAVEN,
                raDeg = rotation.sunRaDeg,
                decDeg = rotation.sunDecDeg,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg,
                focalPx = baseFocal * zoom,
                cx = w / 2.0,
                cy = h / 2.0,
                latDeg = observerLat,
                lonDeg = observerLon,
                lstDeg = lstDeg,
                out = sunOut,
            )
            if (ok) {
                drawCircle(
                    Color(GlobeTokens.brandGold),
                    radius = 6f,
                    center = Offset(sunOut[0], sunOut[1]),
                )
            }
        }
    }
}

/** 占位态程序化星场：种子固定、成员表构造后只读；懒加载单例，进程内只构造一次。 */
private val placeholderField: StarField by lazy { StarField() }

/**
 * 占位态兜底：[StarField] 种子 9173 均匀球面散点，方向向量反解 RA / Dec 后
 * 仍交 [StarProjector.project] 投影，保证兜底与真实目录走同一相机模型。
 */
private fun DrawScope.drawProgrammaticField(
    yawDeg: Double,
    pitchDeg: Double,
    focalPx: Double,
    w: Float,
    h: Float,
    lstDeg: Double,
    observerLat: Double,
    observerLon: Double,
) {
    // 程序化星空种子固定、构造后只读；文件级单例只建一次，不在占位态每帧重算散点表。
    val field = placeholderField
    val out = FloatArray(3)
    field.stars.forEach { star ->
        val ra = Math.toDegrees(atan2(star.direction.z, star.direction.x))
        val dec = Math.toDegrees(asin(star.direction.y.coerceIn(-1.0, 1.0)))
        val ok = StarProjector.project(
            mode = SkyViewMode.SKY_HEAVEN,
            raDeg = ra,
            decDeg = dec,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            focalPx = focalPx,
            cx = w / 2.0,
            cy = h / 2.0,
            latDeg = observerLat,
            lonDeg = observerLon,
            lstDeg = lstDeg,
            out = out,
        )
        if (!ok) return@forEach
        val tint = if (star.gold) Color(GlobeTokens.brandGold) else Color.White
        drawCircle(tint, radius = star.sizePx / 2f, center = Offset(out[0], out[1]))
    }
}

/** 投影出口缓冲：顺序收集可见星标量；帧间复用同一实例，列表容量保留。 */
private class Sink : StarProjectionSource.ProjectionSink {
    var count = 0
    val x = ArrayList<Float>()
    val y = ArrayList<Float>()
    val mag = ArrayList<Float>()
    val id = ArrayList<Long>()

    /** 帧间复用前清计数与列表；尾部多余元素不参与读取（读取按 count 下标）。 */
    fun reset() {
        count = 0
        x.clear()
        y.clear()
        mag.clear()
        id.clear()
    }

    override fun add(px: Float, py: Float, mag: Float, id: Long, colorBv: Double) {
        x += px
        y += py
        this.mag += mag
        this.id += id
        count++
    }
}

/** 帧间复用的出口缓冲实例；Compose 绘制在主线程串行执行，复用前 [Sink.reset] 清空。 */
private val sharedSink = Sink()

/** 无定位默认观测点：长安示意 34.34°N / 108.94°E，与投影源既有默认值同口径。 */
private const val OBSERVER_LAT: Double = 34.34
private const val OBSERVER_LON: Double = 108.94

/** 东八区偏移分钟；南充与默认观测点同属北京时间口径。 */
private const val ZONE_OFFSET_MINUTES: Int = 480

/** 天外上帝视角视场 90°；地上观 60° 归地球仪宿主，本页暂只挂天外视角。 */
private const val SKY_HEAVEN_FOV_DEG: Double = 90.0

/** 拖动灵敏度：单 px 平移折算的偏航 / 俯仰角度。 */
private const val DRAG_YAW_DEG_PER_PX: Double = 0.25
private const val DRAG_PITCH_DEG_PER_PX: Double = 0.25

/** 捏合缩放倍率上下限；1 = 基准焦距。 */
private const val MIN_ZOOM: Float = 0.5f
private const val MAX_ZOOM: Float = 3.0f

/** 亮星染金取模槽位：与种子散点 gold 标记相互独立，仅用于真实目录星染色。 */
private const val GOLD_STAR_MOD: Long = 17L

/** 天球自转滴答步进（毫秒）：恒星时随墙钟推进，16s 步进一档，非固定循环动画。 */
private const val ROTATION_TICK_MS: Long = 16_000L

/** 后台星表解析轮询间隔（毫秒）：未就绪期间占位散点兜底，解析完成即回填真值目录。 */
private const val STAR_STORE_POLL_MS: Long = 120L

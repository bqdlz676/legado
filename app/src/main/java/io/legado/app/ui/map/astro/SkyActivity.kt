package io.legado.app.ui.map.astro

import android.content.Intent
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.chronicle.GanzhiCosmoAdvisor
import io.legado.app.core.chronicle.GanzhiCosmoContract
import io.legado.app.core.chronicle.JieqiSolver
import io.legado.app.core.chronicle.JieqiSolverContract
import io.legado.app.core.chronicle.SexagenaryCycleAdvisor
import io.legado.app.core.chronicle.SexagenaryCycleContract
import io.legado.app.ui.map.globe.GlobeController
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.StarField
import io.legado.app.ui.map.globe.astro.contract.CameraYawPitch
import io.legado.app.ui.map.globe.astro.contract.ObserverLatLon
import io.legado.app.ui.map.globe.astro.contract.SkyFrame
import io.legado.app.ui.map.globe.astro.contract.SkyParams
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import io.legado.app.ui.map.globe.astro.data.SiderealTime
import io.legado.app.ui.map.globe.astro.data.StarStore
import io.legado.app.ui.map.globe.astro.data.StarStoreProvider
import io.legado.app.ui.map.globe.astro.proj.StarProjectionSource
import io.legado.app.ui.map.globe.astro.proj.StarProjector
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
 * 双指捏合改透视焦距；底部一行展示当前节气、年干支（生肖）与月建。
 *
 * 〔与 GlobeActivity 地球仪宿主的分工〕地球仪宿主走 [io.legado.app.ui.map.globe.host.GlobeScreenHost]
 * 完整回放链；本页只挂天文投影闭环，不接战役 / 势力 / 回放控制台，保持单页职责干净。
 *
 * 〔观测点 / 朝向同源〕本页启动瞬间从地球页门面回读一份标量快照（经纬度 + 地平下沉角 +
 * 初始姿态），不再各算一套；extras 缺失 / 非法时回落门面既有长安示意兜底，本页不另造默认值。
 * 本页手势只改本地 Compose 态，不持门面引用、不挂监听器或协程，返回后地球页状态不被反写。
 *
 * 〔兜底口径〕内置星表缺失 / 占位态时回落 [StarField] 种子 9173 程序化散点，
 * 经 [StarProjector] 同一投影出口成图，不空白、不崩；节气 / 干支内核拒绝态显示「待定」占位。
 */
class SkyActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 跳转快照在装配期读一次：观测点 / 下沉角 / 初始姿态全部来自地球页门面回读，
        // 缺失标量由解析器回门面既有兜底；后续帧循环只读本页本地态，不回写门面。
        val handOff = handOffFromIntent(intent)
        setContent {
            SkyScreen(handOff = handOff, onBack = { finish() })
        }
    }

    companion object {
        /** extras 键：观测点纬度（度）；缺失 / 非有限由解析器回地球页既有长安兜底。 */
        const val EXTRA_OBSERVER_LAT: String = "astro.observerLat"

        /** extras 键：观测点经度（度）；口径同 [EXTRA_OBSERVER_LAT]。 */
        const val EXTRA_OBSERVER_LON: String = "astro.observerLon"

        /** extras 键：地平线下压暗倾角（度）；天外视角不消费，原样随快照携带。 */
        const val EXTRA_HORIZON_DIP_DEG: String = "astro.horizonDipDeg"

        /** extras 键：初始相机偏航（度）；缺失 / 非有限落 0°。 */
        const val EXTRA_YAW_DEG: String = "astro.yawDeg"

        /** extras 键：初始相机俯仰（度）；缺失 / 非有限落 0°。 */
        const val EXTRA_PITCH_DEG: String = "astro.pitchDeg"

        /**
         * 从启动 intent 装配跳转快照。
         * 〔兜底口径〕经纬度缺失 / 非有限时回 [GlobeController.defaultObserver]（地球页既有长安示意），
         * 本解析器不另写默认数值；姿态标量非有限落 0°；下沉角缺省按 [SkyFrame] 既有默认 0°。
         * 〔健壮性〕intent 本身无 extra 属正常冷启动路径，不抛异常、不留空态。
         */
        internal fun handOffFromIntent(intent: Intent): SkyHandOff {
            val fallback = GlobeController.defaultObserver
            val rawLat = intent.getDoubleExtra(EXTRA_OBSERVER_LAT, Double.NaN)
            val rawLon = intent.getDoubleExtra(EXTRA_OBSERVER_LON, Double.NaN)
            val rawYaw = intent.getDoubleExtra(EXTRA_YAW_DEG, Double.NaN)
            val rawPitch = intent.getDoubleExtra(EXTRA_PITCH_DEG, Double.NaN)
            return SkyHandOff(
                latDeg = if (rawLat.isFinite()) rawLat else fallback.latDeg,
                lonDeg = if (rawLon.isFinite()) rawLon else fallback.lonDeg,
                horizonDipDeg = intent.getFloatExtra(EXTRA_HORIZON_DIP_DEG, 0f),
                yawDeg = if (rawYaw.isFinite()) rawYaw else 0.0,
                pitchDeg = if (rawPitch.isFinite()) rawPitch else 0.0,
            )
        }
    }
}

/**
 * 地球页跳转快照：观测点经纬度 + 地平下沉角 + 初始相机姿态。
 * 〔为什么是标量快照〕与 [io.legado.app.ui.map.globe.SheetOpenSnapshot] 同一不可变口径：
 * 离开地球页后快照不再随门面漂移；本页不持有门面实例，关闭路径无残留监听 / 协程。
 */
// 为什么是 public 而不是 internal：handOffFromIntent 声明在 companion object 里，
// companion 成员在 JVM 层面按 public 暴露，返回类型若更私会触发
// "'public' function exposes its 'internal' return type" 编译错。快照本身无副作用，公开无损。
data class SkyHandOff(
    val latDeg: Double,
    val lonDeg: Double,
    val horizonDipDeg: Float,
    val yawDeg: Double,
    val pitchDeg: Double,
)

/**
 * 星图 Compose 壳：状态面只有相机姿态（偏航 / 俯仰）与焦距缩放；星表经
 * [StarStoreProvider.get] 进程内缓存一次，帧循环只读引用，不在每帧重建目录数组。
 * 初始姿态 / 观测点取地球页跳转快照；本页拖动只改本地态，不回写地球页门面。
 */
@Composable
private fun SkyScreen(handOff: SkyHandOff, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { StarStoreProvider.get(context.assets) }
    // 初始姿态来自地球页当前朝向；后续单指平移只改这两个本地 Compose 态。
    var yawDeg by remember { mutableStateOf(handOff.yawDeg) }
    var pitchDeg by remember { mutableStateOf(handOff.pitchDeg) }
    var zoom by remember { mutableStateOf(1f) }
    val nowMillis = remember { System.currentTimeMillis() }
    val cosmic = remember(nowMillis) { SkyCosmoLabel.describe(nowMillis, ZONE_OFFSET_MINUTES) }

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
        SkyCanvas(store = store, handOff = handOff, yawDeg = yawDeg, pitchDeg = pitchDeg, zoom = zoom, nowMillis = nowMillis)

        // 顶栏：返回 + 标题；配色走 GlobeTokens，不另造色值。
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
                    fontFamily = FontFamily.Serif,
                ),
            )
        }

        // 底部一行：节气 · 年干支（生肖）· 月建；全部由 core 纯内核公开方法算出。
        BasicText(
            text = "${cosmic.jieqi}　·　${cosmic.yearGanzhi}　·　月建${cosmic.monthJian}",
            style = TextStyle(
                color = Color(GlobeTokens.textTertiary),
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

/**
 * 星空自绘画布：帧内装配 [SkyFrame] → [StarProjectionSource.fromFrame] 同源投影，
 * 出口缓冲 [Sink] 收集可见星；占位态改走 [StarField] 种子散点兜底。
 * 观测点经纬度 / 地平下沉角取 [handOff] 快照，不另设本页默认值。
 */
@Composable
private fun SkyCanvas(
    store: StarStore,
    handOff: SkyHandOff,
    yawDeg: Double,
    pitchDeg: Double,
    zoom: Float,
    nowMillis: Long,
) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 地方恒星时按快照经度推导；时刻仍跟随本页墙钟（回放年代注入口径归地球页门面，本页不另开时钟）。
        val lstDeg = SiderealTime.localSiderealTimeDeg(nowMillis, handOff.lonDeg)
        val sky = SkyFrame(
            mode = SkyViewMode.SKY_HEAVEN,
            cameraYawPitch = CameraYawPitch(yawDeg, pitchDeg),
            observerLatLon = ObserverLatLon(handOff.latDeg, handOff.lonDeg),
            siderealTimeDeg = lstDeg,
            magLimit = SkyParams.MAG_BRIGHT_ENTITY,
            horizonDipDeg = handOff.horizonDipDeg,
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
            latDeg = handOff.latDeg,
            lonDeg = handOff.lonDeg,
            lstDeg = lstDeg,
        )

        if (store.isPlaceholder) {
            drawProgrammaticField(yawDeg, pitchDeg, baseFocal * zoom, w, h, lstDeg, handOff.latDeg, handOff.lonDeg)
            return@Canvas
        }

        val sink = Sink()
        source.project(store, SkyParams.MAG_BRIGHT_ENTITY, sink)
        repeat(sink.count) { i ->
            val radius = SkyParams.starDiameterPx(sink.mag[i]) / 2f
            val tint = if (sink.id[i] % GOLD_STAR_MOD == 0L) {
                Color(GlobeTokens.brandGold)
            } else {
                Color.White
            }
            drawCircle(tint, radius = radius, center = Offset(sink.x[i], sink.y[i]))
        }
    }
}

/**
 * 占位态兜底：[StarField] 种子 9173 均匀球面散点，方向向量反解 RA / Dec 后
 * 仍交 [StarProjector.project] 投影，保证兜底与真实目录走同一相机模型。
 * 观测点经纬度由调用方快照传入，兜底路径不内置第二份默认经纬度。
 */
private fun DrawScope.drawProgrammaticField(
    yawDeg: Double,
    pitchDeg: Double,
    focalPx: Double,
    w: Float,
    h: Float,
    lstDeg: Double,
    latDeg: Double,
    lonDeg: Double,
) {
    // 显式实例化程序化星空（种子固定，单测可复现分布）；方向 → 赤道坐标反解。
    val field = StarField()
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
            latDeg = latDeg,
            lonDeg = lonDeg,
            lstDeg = lstDeg,
            out = out,
        )
        if (!ok) return@forEach
        val tint = if (star.gold) Color(GlobeTokens.brandGold) else Color.White
        drawCircle(tint, radius = star.sizePx / 2f, center = Offset(out[0], out[1]))
    }
}

/** 投影出口缓冲：顺序收集可见星标量，帧间不 new 实体列表（口径同 host 侧 ProjectedStars）。 */
private class Sink : StarProjectionSource.ProjectionSink {
    var count = 0
    val x = ArrayList<Float>()
    val y = ArrayList<Float>()
    val mag = ArrayList<Float>()
    val id = ArrayList<Long>()

    override fun add(px: Float, py: Float, mag: Float, id: Long, colorBv: Double) {
        x += px
        y += py
        this.mag += mag
        this.id += id
        count++
    }
}

/**
 * 节气 / 干支文案装配（纯 JVM，不碰 Android 时钟与定位；便于脱离页面做单测）。
 *
 * 〔口径〕节气走 [JieqiSolver] 定气求解；年干支 + 生肖走 [SexagenaryCycleAdvisor]
 * 公元年正推；月建走 [GanzhiCosmoAdvisor.monthJian]，当前节气已交节，故按节后建支取。
 * 任一内核落拒绝 / 数据不足态，对应槽位给「待定」占位，不留空白、不抛异常。
 */
internal object SkyCosmoLabel {

    /** 装配一行展示文案；[nowMillis] UTC 毫秒，[zoneOffsetMinutes] 本地时区偏移（东八 = 480）。 */
    fun describe(nowMillis: Long, zoneOffsetMinutes: Int): CosmoLabel {
        val jieqiName = when (
            val out = JieqiSolver.solve(
                utcMillis = nowMillis,
                zoneOffsetMinutes = zoneOffsetMinutes,
                followLocalDay = true,
                snap = JieqiSolverContract.SnapRequest(enabled = false, radiusDeg = 0.0),
            )
        ) {
            is JieqiSolverContract.JieqiOutcome.Resolved -> out.snapshot.termName
            is JieqiSolverContract.JieqiOutcome.InsufficientData -> "节气待定"
        }

        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = nowMillis + zoneOffsetMinutes * 60_000L
        val year = cal.get(java.util.Calendar.YEAR)
        val month = cal.get(java.util.Calendar.MONTH) + 1

        val yearGanzhi = when (val r = SexagenaryCycleAdvisor.resolveYear(year)) {
            is SexagenaryCycleContract.CycleResult.Resolved -> "${r.ganzhi}（${r.zodiac}）"
            else -> "干支待定"
        }
        val monthJian = when (val r = GanzhiCosmoAdvisor.monthJian(month, pastJieqi = true)) {
            is GanzhiCosmoContract.MonthJianResult.Resolved -> r.branch
            else -> "—"
        }
        return CosmoLabel(jieqi = jieqiName, yearGanzhi = yearGanzhi, monthJian = monthJian)
    }
}

/** 底部行三槽文案；字段可空语义由装配方兜底为占位串。 */
internal data class CosmoLabel(
    val jieqi: String,
    val yearGanzhi: String,
    val monthJian: String,
)

// 本文件顶部声明的 Composable / 私有函数与 [SkyCosmoLabel] 均为文件级顶层成员，
// 顶层成员无法访问 Activity 类 companion 的成员，故这些天文口径常量以文件级
// private const val 落位（数值为天文口径，不许改动）。观测点默认值不在本页登记，
// 缺失时统一回地球页门面 [GlobeController.defaultObserver] 兜底。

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

package io.legado.app.ui.tool.relativity

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.core.relativity.RelativityLabCurve

/**
 * 相对论实验室 · 数据包接线快照（app 适配层）。
 *
 * ## 数值红线（R2 交接单第三节）
 *
 * - 曲线 / 钟差 / 锚点数值一律读 `assets/topics/relativity/` 冻结数据包：
 *   `lab.json`（96 点扫描 + 临界点 + 三端点锚点）、`derivation.json`（四段讲法）、
 *   `observer_runtime.json`（手机钟参考口径 + 晶振漂移隔离说明）。
 * - 本层只做 JSON → DTO 搬运与表内插值装配，**不内置 GM / R⊕ / c 等物理常数、不重算第二套曲线**；
 *   表内线性插值统一走 [RelativityLabCurve] 内核件，展示层不另写插值公式。
 * - 晶振漂移（ppm / 秒·日）与相对论效应（μs/日）分字段陈列，快照不把两路相加；
 *   合并相加归展示层明示决定，本件不代加。
 *
 * 缺数据降级：任一资产缺失 / 坏 JSON，对应块回落空表 / 零值兜底，不抛异常穿透、不造占位数。
 */

/** lab.json 单条扫描点；字段与数据包 points[] 逐一对位。 */
data class LabScanPoint(
    val altitudeKm: Double,
    val speedKms: Double,
    val vOverC: Double,
    val srUsPerDay: Double,
    val grUsPerDay: Double,
    val netUsPerDay: Double,
)

/** lab.json anchors[] 一档端点锚点（ISS / GPS / GEO）。 */
data class LabAnchorView(
    val id: String,
    val altitudeKm: Double,
    val netUsPerDay: Double,
    val srUsPerDay: Double,
    val grUsPerDay: Double,
)

/** derivation.json 单段讲法；数值只搬运 `valueUsPerDay`，不参与复算。 */
data class LabStageView(
    val index: Int,
    val title: String,
    val symbol: String,
    val valueUsPerDay: Double,
    val explain: String,
)

/** clock_separation.items[] 单栏：晶振档或相对论档，两路严格分列。 */
data class ClockSeparationItem(
    val item: String,
    val unit: String,
    val nature: String,
    /** 晶振档典型标称频偏（ppm）；相对论档为 null。 */
    val typicalPpm: Double?,
    /** 晶振档典型日漂（秒/日）；相对论档为 null。 */
    val typicalDriftSecondsPerDay: Double?,
    /** 相对论档分量键表；晶振档为 null。 */
    val components: List<String>?,
)

/**
 * 实验室快照：曲线扫描 + 临界点 + 锚点 + 四段讲法 + 双钟隔离口径。
 *
 * @param altitudeMinKm 滑杆下限（lab.json meta.altitudeRangeKm[0]）
 * @param altitudeMaxKm 滑杆上限（lab.json meta.altitudeRangeKm[1]）
 * @param sampleCount 扫描点数（lab.json meta.sampleCount）
 * @param criticalAltitudeKm 临界高度 km（lab.json criticalPoint.altitudeKm，3189.069）
 * @param criticalAnalyticKm 解析解高度 km（criticalPoint.analyticAltitudeKm）
 * @param criticalMethod 临界点求法说明原文
 * @param points 96 点扫描（源序稳定，高度升序由内核排序）
 * @param anchors 三端点锚点
 * @param stages derivation.json 四段
 * @param referenceClockLabel 地面参考钟口径原文（observer_runtime.phoneClock.referenceClock）
 * @param phoneDriftNote 晶振漂移隔离提示原文
 * @param measurableNote 可辨性说明原文（μs/日量级，肉眼不可辨）
 * @param separationItems 双路分列条目（晶振 / 相对论）
 * @param separationRule 两路独立记账规则原文
 * @param satelliteAheadUsPerDay 各卫星净日差参考表（phoneClock.satelliteAheadUsPerDay）
 */
data class RelativityLabSnapshot(
    val altitudeMinKm: Double,
    val altitudeMaxKm: Double,
    val sampleCount: Int,
    val criticalAltitudeKm: Double,
    val criticalAnalyticKm: Double,
    val criticalMethod: String,
    val points: List<LabScanPoint>,
    val anchors: List<LabAnchorView>,
    val stages: List<LabStageView>,
    val referenceClockLabel: String,
    val phoneDriftNote: String,
    val measurableNote: String,
    val separationItems: List<ClockSeparationItem>,
    val separationRule: String,
    val satelliteAheadUsPerDay: Map<String, Double>,
) {

    /** 表内插值内核：由扫描点装配；展示层取数只经此件，不另写插值。 */
    val curve: RelativityLabCurve by lazy {
        RelativityLabCurve(
            points.map {
                RelativityLabCurve.LabPoint(
                    altitudeKm = it.altitudeKm,
                    speedKms = it.speedKms,
                    vOverC = it.vOverC,
                    srUsPerDay = it.srUsPerDay,
                    grUsPerDay = it.grUsPerDay,
                    netUsPerDay = it.netUsPerDay,
                )
            },
        )
    }

    companion object {
        private const val ASSET_DIR = "topics/relativity"

        /**
         * 从三份冻结资产装配快照；任一关键块缺失返 null，调用侧走空态兜底，不崩。
         * 只读：lab.json / derivation.json / observer_runtime.json。
         */
        fun load(context: Context): RelativityLabSnapshot? {
            val lab = readObject(context, "$ASSET_DIR/lab.json") ?: return null
            val derivation = readObject(context, "$ASSET_DIR/derivation.json")
            val observer = readObject(context, "$ASSET_DIR/observer_runtime.json")

            // arr() 返回的是 JsonElement 列表，toScanPoint() 只挂在 JsonObject 上；先降级再解析，非对象元素按坏点剔除。
            val points = lab.arr("points").mapNotNull { it.asJsonObjectOrNull()?.toScanPoint() }
            if (points.isEmpty()) return null

            val metaRange = lab.obj("meta")?.arr("altitudeRangeKm")
            val critical = lab.obj("criticalPoint")
            val anchors = lab.obj("anchors")?.entrySet()?.mapNotNull { (id, el) ->
                el.asJsonObjectOrNull()?.let { LabAnchorView(id, it.double("altitudeKm"), it.double("netUsPerDay"), it.double("srUsPerDay"), it.double("grUsPerDay")) }
            }.orEmpty()

            val stages = derivation?.arr("stages").orEmpty().mapNotNull { el ->
                el.asJsonObjectOrNull()?.let {
                    LabStageView(
                        index = it.int("index") ?: 0,
                        title = it.str("title") ?: "",
                        symbol = it.str("symbol") ?: "",
                        valueUsPerDay = it.double("valueUsPerDay"),
                        explain = it.str("explain") ?: "",
                    )
                }
            }

            val phoneClock = observer?.obj("phoneClock")
            val separation = observer?.obj("clock_separation")
            val separationItems = separation?.arr("items").orEmpty().mapNotNull { el ->
                el.asJsonObjectOrNull()?.let {
                    ClockSeparationItem(
                        item = it.str("item") ?: "",
                        unit = it.str("unit") ?: "",
                        nature = it.str("nature") ?: "",
                        typicalPpm = it.nullableDouble("typical_ppm"),
                        typicalDriftSecondsPerDay = it.nullableDouble("typical_drift_seconds_per_day"),
                        components = it.arr("components")
                            .map { c -> (c as? com.google.gson.JsonPrimitive)?.asString ?: "" }
                            .filter { it.isNotBlank() }
                            .ifEmpty { null },
                    )
                }
            }

            return RelativityLabSnapshot(
                altitudeMinKm = metaRange?.getOrNull(0)?.asNumberOrNull() ?: points.first().altitudeKm,
                altitudeMaxKm = metaRange?.getOrNull(1)?.asNumberOrNull() ?: points.last().altitudeKm,
                sampleCount = lab.obj("meta")?.int("sampleCount") ?: points.size,
                criticalAltitudeKm = critical?.double("altitudeKm") ?: Double.NaN,
                criticalAnalyticKm = critical?.double("analyticAltitudeKm") ?: Double.NaN,
                criticalMethod = critical?.str("method") ?: "",
                points = points,
                anchors = anchors,
                stages = stages,
                referenceClockLabel = phoneClock?.str("referenceClock") ?: "用户手机系统钟（地面参考钟）",
                phoneDriftNote = phoneClock?.str("phoneDriftNote") ?: "",
                measurableNote = phoneClock?.str("measurable") ?: "",
                separationItems = separationItems,
                separationRule = separation?.str("rule") ?: "",
                satelliteAheadUsPerDay = phoneClock?.obj("satelliteAheadUsPerDay")?.entrySet()
                    ?.mapNotNull { (k, v) -> v.asNumberOrNull()?.let { k to it } }
                    ?.toMap().orEmpty(),
            )
        }

        /** 读资产文本并解析为 JsonObject；缺失 / 坏 JSON 返 null。 */
        private fun readObject(context: Context, relative: String): JsonObject? = runCatching {
            val text = context.assets.open(relative).bufferedReader().use { it.readText() }
            val root = JsonParser.parseString(text)
            if (root.isJsonObject) root.asJsonObject else null
        }.getOrNull()
    }
}

// ── Gson 取数小助手：缺字段回落零值 / null，不抛穿透 ──

private fun JsonObject.toScanPoint(): LabScanPoint? = LabScanPoint(
    altitudeKm = double("altitudeKm"),
    speedKms = double("speedKms"),
    vOverC = double("vOverC"),
    srUsPerDay = double("srUsPerDay"),
    grUsPerDay = double("grUsPerDay"),
    netUsPerDay = double("netUsPerDay"),
)

private fun JsonObject?.obj(key: String): JsonObject? =
    this?.get(key)?.takeIf { it.isJsonObject }?.asJsonObject

private fun JsonObject?.arr(key: String): List<com.google.gson.JsonElement> =
    this?.get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.map { it } ?: emptyList()

private fun JsonObject.str(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString

private fun JsonObject.int(key: String): Int? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asNumber?.toInt()

private fun JsonObject.double(key: String): Double =
    nullableDouble(key) ?: 0.0

private fun JsonObject.nullableDouble(key: String): Double? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asNumber?.toDouble()

private fun com.google.gson.JsonElement.asJsonObjectOrNull(): JsonObject? =
    takeIf { it.isJsonObject }?.asJsonObject

private fun com.google.gson.JsonElement.asNumberOrNull(): Double? =
    takeIf { it.isJsonPrimitive }?.asNumber?.toDouble()

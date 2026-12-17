package io.legado.app.core.campaign

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.toRadians

/**
 * 战役推演双模式裁决内核（纯 JVM）。
 *
 * 〔规格依据〕切片-20：「同一份 campaign.json，引擎自动判断在哪个模式跑」——沙盘区域
 * 走 A* + 地形分析，球面 / 海洋走大圆最短弧 + 遭遇结算。本件只按战役几何范围与场景
 * 标记裁决整体模式，不跑寻路、不算兰彻斯特、不读时钟 / 网络 / 文件。
 *
 * 〔与既有 CampaignModeArbiter 的分工〕Arbiter 是逐段裁决（陆地段 / 涉水段 / 极区段
 * 分段分类与引擎可用性闸门）；本件是战役级粗判：一份 campaign 整体落沙盘口径还是
 * 球面口径，供回放 / 推演入口选路径算法。两者口径不冲突：本件判 SPHERE 的战役，
 * Arbiter 逐段也会落球面段。
 *
 * 〔裁决优先级〕全球标记 → 跨海标记 → 经度跨度阈值 → 纬度跨度阈值 → 里程阈值；
 * 前置命中即返回，不静默反推。阈值常量全部收口在 [Contract]，供单测逐例核对边界。
 */
object CampaignModeClassifier {

    /** 裁决规则口径（阈值单一来源，纯函数）。 */
    object Contract {

        /** 沙盘经度跨度上限（度）：超出即视为跨区 / 洲际，走球面大圆。 */
        const val PLANAR_MAX_LNG_SPAN_DEG: Double = 30.0

        /** 沙盘纬度跨度上限（度）：超出即走球面大圆。 */
        const val PLANAR_MAX_LAT_SPAN_DEG: Double = 20.0

        /** 沙盘里程跨度上限（公里）：等距圆柱估算的对角里程超出即走球面大圆。 */
        const val PLANAR_MAX_SPAN_KM: Double = 1500.0

        /** 纬度每度公里均值（兜底，只做量程分档，不做精确测距）。 */
        private const val KM_PER_DEG_LAT: Double = 111.32

        /** 赤道经度每度公里均值（兜底，随纬度余弦折减）。 */
        private const val KM_PER_DEG_LNG_EQUATOR: Double = 111.32

        /**
         * 纯函数裁决：战役几何范围 → 封闭结论。
         * 范围字段缺省时兜底 [CampaignMode.PLANAR]，[ModeDecision.defaulted] 置 true，
         * 上层补数据后可重判；不抛异常、不猜未知海域。
         */
        fun classify(range: CampaignGeoRange): ModeDecision {
            if (range.global == true) {
                return ModeDecision(CampaignMode.SPHERE, "覆盖全球 / 洲际场景标记，走球面大圆", false)
            }
            if (range.crossesSea == true) {
                return ModeDecision(CampaignMode.SPHERE, "跨海 / 跨洋场景，走球面大圆遭遇结算", false)
            }
            val minLat = range.minLat ?: return missing()
            val maxLat = range.maxLat ?: return missing()
            val minLng = range.minLng ?: return missing()
            val maxLng = range.maxLng ?: return missing()

            val lngSpan = abs(maxLng - minLng)
            val latSpan = abs(maxLat - minLat)
            if (lngSpan > PLANAR_MAX_LNG_SPAN_DEG) {
                return ModeDecision(
                    CampaignMode.SPHERE,
                    "经度跨度 ${"%.1f".format(lngSpan)}° 超沙盘阈值 $PLANAR_MAX_LNG_SPAN_DEG°",
                    false,
                )
            }
            if (latSpan > PLANAR_MAX_LAT_SPAN_DEG) {
                return ModeDecision(
                    CampaignMode.SPHERE,
                    "纬度跨度 ${"%.1f".format(latSpan)}° 超沙盘阈值 $PLANAR_MAX_LAT_SPAN_DEG°",
                    false,
                )
            }
            val spanKm = estimateSpanKm(minLat, maxLat, minLng, maxLng)
            if (spanKm > PLANAR_MAX_SPAN_KM) {
                return ModeDecision(
                    CampaignMode.SPHERE,
                    "对角里程 ${"%.0f".format(spanKm)} 公里超沙盘半径 $PLANAR_MAX_SPAN_KM 公里",
                    false,
                )
            }
            return ModeDecision(
                CampaignMode.PLANAR,
                "范围落在沙盘高精度区内，走网格 A* 寻路",
                false,
            )
        }

        /** 缺省兜底：范围字段未给，保守回落沙盘模式，标记待补数据重判。 */
        private fun missing(): ModeDecision =
            ModeDecision(CampaignMode.PLANAR, "范围字段缺省，兜底沙盘模式（补数据后可重判）", true)

        /** 对角里程估算（公里，等距圆柱近似，只做量程分档）。 */
        private fun estimateSpanKm(minLat: Double, maxLat: Double, minLng: Double, maxLng: Double): Double {
            val midLat = (minLat + maxLat) / 2.0
            val dLat = (maxLat - minLat) * KM_PER_DEG_LAT
            val dLng = (maxLng - minLng) * KM_PER_DEG_LNG_EQUATOR * cos(midLat.toRadians())
            return hypot(dLat, dLng)
        }
    }

    /** 门面转发：委托 [Contract.classify]，纯函数无附加状态。 */
    fun classify(range: CampaignGeoRange): ModeDecision = Contract.classify(range)
}

/** 战役推演引擎模式：沙盘平面 A* / 球面大圆。 */
enum class CampaignMode { PLANAR, SPHERE }

/**
 * 战役几何范围快照（不可变）。经纬度极值为 null 表示资产未给，走缺省兜底；
 * [crossesSea] / [global] 为场景标记，null = 资产未给，不臆测海域。
 */
data class CampaignGeoRange(
    val minLat: Double?,
    val maxLat: Double?,
    val minLng: Double?,
    val maxLng: Double?,
    val crossesSea: Boolean? = null,
    val global: Boolean? = null,
)

/**
 * 模式裁决结论（不可变）。
 *
 * @param mode 裁决模式
 * @param reason 裁决依据（中文短句，可直接展示）
 * @param defaulted true = 范围缺省兜底得出的模式，上层可补数据后重判
 */
data class ModeDecision(
    val mode: CampaignMode,
    val reason: String,
    val defaulted: Boolean,
)

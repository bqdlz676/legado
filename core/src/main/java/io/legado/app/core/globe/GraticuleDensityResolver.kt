package io.legado.app.core.globe

import kotlin.math.max
import kotlin.math.min

/**
 * 地球仪「经纬网密度分级与抽稀裁决」内核（纯 JVM 纯函数，零平台依赖）。
 *
 * 〔分工边界〕同包既有件各管一段，本件不越界：
 *  - [GlobeLodPolicy]：瓦片 / 网格体 LOD 档（LOD0/1/2）与 morph 帧；不管经纬网线出多少条。
 *  - [TileLodContract]：视口瓦片编号集合与缺瓦顶替；不管网格线密度与抽稀档。
 *  - 本件只管：给定缩放档 / 相机距离比、视场角、屏宽高、星空态、低端机、线条预算，
 *    裁决「经线多少条、间隔多少度、纬线多少条、间隔多少度、线宽档、透明度、极点退化线
 *    如何合并跳过、抽稀降档是否仍在预算内」。不画几何、不读时钟 / 网络 / 文件、不引 UI 类型；
 *    颜色只回 token 名，裸色值一律不进本件。
 *
 * 〔规格回源〕
 *  - 网格 = `textTertiary` 0.12；黄道 = `brandGold` 0.30；天赤道 = `stoneBlue` 0.30
 *    （`docs/落文-规格切片/切片-26-星空天象层.md:87`、`:130`，规格:186）。
 *  - 网格线宽 赤经 / 赤纬 0.8px（`docs/落文-规格切片/切片-26-星空天象层.md:55`，规格:154）。
 *  - 冻结上限 `GRID_MERIDIANS` / `GRID_PARALLELS` = 128
 *    （`app/src/main/java/io/legado/app/ui/map/globe/contract/GlobeParams.kt:69`、`:72`）；
 *    core 侧不反向依赖 ui 包，预算由调用方入参，[DEFAULT_BUDGET] 镜像该冻结上限，只消费不改它。
 *
 * 〔间隔口径〕经线间隔必须整除 360、纬线间隔必须整除 180；候选档只取 30/15/10/5/2/1 度，
 *  不出现 7.5° 这类非整除值——非整除间隔在极区会堆叠出不等距纬线。
 *
 * 〔边界口径〕非法视口 / 视场角 / 预算 / 选择器一律走 [GraticuleResult.InsufficientData]，
 *  不抛异常、不返 `null`；超预算必须向粗档抽稀并在 [GraticuleResult.Planned.downgradeTrail]
 *  留痕，不许静默超预算。
 */

/** 线宽档（名义 px；本件只给档位与名义值，像素换算归上层渲染）。 */
enum class LineWidthTier(
    /** 名义线宽 px；供上层按屏密度换算，本件不碰平台画布。 */
    val nominalPx: Double,
) {
    /** 发丝线：最密档使用，避免整球网格糊成一片。兜底取值，规格未给密档线宽。 */
    HAIRLINE(0.6),

    /** 细线：规格基准档，赤经 / 赤纬 0.8px（切片-26:55，规格:154）。 */
    THIN(0.8),

    /** 中线：远档整球可见，主网格略加粗以保可读。兜底取值，规格未给远档线宽。 */
    MEDIUM(1.0),
}

/**
 * 抽稀密度档（由粗到细排列；枚举序即抽稀方向：序号减小 = 降一档，序号增大 = 升一档）。
 *
 * @param meridianIntervalDeg 经线间隔度数；整除 360
 * @param parallelIntervalDeg 纬线间隔度数；整除 180
 * @param meridianCount 经线画出条数 = 360 / 间隔
 * @param parallelCount 纬线画出条数 = 180 / 间隔 - 1（±90° 极点退化线不计入）
 * @param width 本档线宽档
 */
enum class GraticuleDensityTier(
    val meridianIntervalDeg: Int,
    val parallelIntervalDeg: Int,
    val meridianCount: Int,
    val parallelCount: Int,
    val width: LineWidthTier,
) {
    /** 远距（整球可见）：30° 间隔，12 经线 / 5 纬线。 */
    FAR(30, 30, 12, 5, LineWidthTier.MEDIUM),

    /** 中距（大洲可见）：15° 间隔，24 经线 / 11 纬线。 */
    MID(15, 15, 24, 11, LineWidthTier.THIN),

    /** 近距（国家可见）：10° 间隔，36 经线 / 17 纬线。 */
    NEAR(10, 10, 36, 17, LineWidthTier.THIN),

    /** 细节档：5° 间隔，72 经线 / 35 纬线。 */
    DETAIL(5, 5, 72, 35, LineWidthTier.HAIRLINE),

    /** 高细节档：2° 间隔，180 经线 / 89 纬线（经线数超 128 冻结上限，靠预算抽稀回落）。 */
    MAX(2, 2, 180, 89, LineWidthTier.HAIRLINE),

    /** 最近档：1° 间隔，360 经线 / 179 纬线（须预算放宽才可达，默认预算下会被抽稀）。 */
    CLOSEST(1, 1, 360, 179, LineWidthTier.HAIRLINE),
}

/** 拒入原因枚举：输入 / 配置不足，未产出有效网格规划；reason 说明拒入分支。 */
enum class GraticuleInsufficientReason {
    /** 屏宽 / 屏高 ≤0 或非有限：退化窗口，网格密度口径无定义。 */
    INVALID_VIEWPORT_SIZE,

    /** 视场角不在 (0, 180) 度：FOV 非法，可见跨度无定义。 */
    INVALID_FOV,

    /** 线条预算 <0：预算口径非法，不静默夹取为 0。 */
    INVALID_BUDGET,

    /** 缩放档与相机距离比均缺失 / 非法：没有选择器可定档。 */
    INVALID_SELECTOR,

    /** 预算为 0：一整条线都不允许画，与「经纬网必出」口径冲突，显式拒入。 */
    ZERO_BUDGET,

    /** 已降至最粗档仍超预算：预算小于最粗档总线条数，无法在预算内出网格。 */
    BUDGET_TOO_SMALL,
}

/**
 * 网格规划请求快照（不可变；调用方按相机当前帧装入，本内核不改任何状态）。
 *
 * @param zoomLevel 请求缩放档；合法 ≥0，与 [cameraRatio] 二选一，zoom 优先；均非法走 INVALID_SELECTOR
 * @param cameraRatio 相机到球心距离 / 球半径；对齐 [GlobeLodPolicy] 距离带（>3 远、1–3 中、<1 近）
 * @param fovDeg 视场角（度）；合法区间 (0, 180)
 * @param widthPx 屏宽 px；≤0 走 INVALID_VIEWPORT_SIZE
 * @param heightPx 屏高 px；≤0 同上
 * @param skyMode true = 星空态（天球网格），网格透明度按切片-26 口径 0.12；false = 地面地球仪态
 * @param lowEndDevice true = 低端机：密度向粗档降一档，留痕进 trail
 * @param budget 线条总预算（经线 + 纬线）；默认镜像冻结上限 128
 */
data class GraticuleRequest(
    val zoomLevel: Int? = null,
    val cameraRatio: Double? = null,
    val fovDeg: Double,
    val widthPx: Int,
    val heightPx: Int,
    val skyMode: Boolean = false,
    val lowEndDevice: Boolean = false,
    val budget: Int = GraticuleDensityResolver.DEFAULT_BUDGET,
)

/**
 * 规划结论（sealed 两态；恒非 null，两态之外不抛异常、不返 `null`）。
 */
sealed interface GraticuleResult {

    /**
     * 正常规划：密度档、间隔、条数、线宽、透明度、极点跳过清单、预算判定全部就位。
     *
     * @param tier 最终生效密度档（含低端机 / 视口 / 预算抽稀后的落档）
     * @param meridianIntervalDeg 经线间隔度数
     * @param parallelIntervalDeg 纬线间隔度数
     * @param meridianCount 经线画出条数
     * @param parallelCount 纬线画出条数（不含极点退化线）
     * @param lineWidth 线宽档
     * @param gridToken 网格线颜色 token 名（只给名，不给裸色值）
     * @param gridOpacity 网格线透明度数值 ∈ [0,1]
     * @param equatorToken 赤道基准线颜色 token 名
     * @param equatorOpacity 赤道基准线透明度数值 ∈ [0,1]
     * @param skippedParallels 极点附近跳过 / 合并为点的纬线纬度清单（稳定序：北极大、南极小）
     * @param totalLines 本帧线条总数 = 经线 + 纬线
     * @param budget 入参预算回显
     * @param withinBudget true = 总线条数 ≤ 预算；false = 已尽力抽稀仍超（仅 BUDGET_TOO_SMALL 前置场景）
     * @param downgradeTrail 降档 / 抽稀留痕清单；顺序固定为裁决先后，同输入两次求值逐位相同
     * @param skyMode 星空态回显
     * @param lowEndDevice 低端机回显
     */
    data class Planned(
        val tier: GraticuleDensityTier,
        val meridianIntervalDeg: Int,
        val parallelIntervalDeg: Int,
        val meridianCount: Int,
        val parallelCount: Int,
        val lineWidth: LineWidthTier,
        val gridToken: String,
        val gridOpacity: Double,
        val equatorToken: String,
        val equatorOpacity: Double,
        val skippedParallels: List<Double>,
        val totalLines: Int,
        val budget: Int,
        val withinBudget: Boolean,
        val downgradeTrail: List<String>,
        val skyMode: Boolean,
        val lowEndDevice: Boolean,
    ) : GraticuleResult

    /** 输入 / 配置不足：未产出有效规划；[reason] 为拒入分支。 */
    data class InsufficientData(val reason: GraticuleInsufficientReason) : GraticuleResult
}

/**
 * 密度分级与抽稀裁决内核；公开入口 [resolve]，内部纯函数逐分支收口，可被纯 JVM 直接单测。
 */
object GraticuleDensityResolver {

    /**
     * 默认线条预算：镜像冻结上限 `GRID_MERIDIANS` / `GRID_PARALLELS` = 128
     * （GlobeParams.kt:69 / :72）。core 不反向依赖 ui 包，此处只登记同一数值，不改冻结件。
     */
    const val DEFAULT_BUDGET: Int = 128

    /** 星空态网格透明度：切片-26:87（规格:186）网格 = textTertiary 0.12。 */
    const val SKY_GRID_OPACITY: Double = 0.12

    /** 地面地球仪态网格透明度：规格未给地面网格 alpha，兜底取星空 0.12 之上一档，避免整球网格糊住地形。 */
    const val MAP_GRID_OPACITY: Double = 0.18

    /** 赤道基准线 token：切片-26:87（规格:186）天赤道 = stoneBlue 0.30，地面地球仪赤道复用同一基准线口径。 */
    const val EQUATOR_TOKEN: String = "stoneBlue"

    /** 赤道基准线透明度：切片-26:87（规格:186）0.30。 */
    const val EQUATOR_OPACITY: Double = 0.30

    /** 普通网格线 token：切片-26:87（规格:186）textTertiary。 */
    const val GRID_TOKEN: String = "textTertiary"

    /** 极点退化纬线纬度：±90° 经线汇聚为点，不画纬线。 */
    val POLE_LATITUDES: List<Double> = listOf(90.0, -90.0)

    /** 远距距离带：>3R 整球可见（对齐 GlobeLodPolicy.LOD_FAR_RATIO）。 */
    const val FAR_RATIO: Double = 3.0

    /** 近距距离带：<1R 国家可见（对齐 GlobeLodPolicy.LOD_NEAR_RATIO）。 */
    const val NEAR_RATIO: Double = 1.0

    /** 窄屏宽度 px 兜底阈值：屏宽低于此值向粗档收一档。 */
    const val NARROW_WIDTH: Int = 360

    /** 宽屏宽度 px 兜底阈值：屏宽达到此值向细档放一档。 */
    const val WIDE_WIDTH: Int = 720

    /** 档位枚举序表：由粗到细，供抽稀 / 升档按序号步进。 */
    private val LADDER: List<GraticuleDensityTier> = GraticuleDensityTier.values().toList()

    /**
     * 主入口：请求快照 → 网格规划结论。
     *
     * @param request 视口与设备状态快照；合法性逐分支校验，非法走 [GraticuleResult.InsufficientData]
     */
    fun resolve(request: GraticuleRequest): GraticuleResult {
        // ① 视口尺寸闸：宽 / 高 ≤0 或非有限，跨度与格数口径无定义，显式拒入。
        if (request.widthPx <= 0 || request.heightPx <= 0) {
            return GraticuleResult.InsufficientData(GraticuleInsufficientReason.INVALID_VIEWPORT_SIZE)
        }

        // ② 视场角闸：必须落在 (0, 180)；非有限 / 越界直接拒入，不静默夹取。
        if (!request.fovDeg.isFinite() || request.fovDeg <= 0.0 || request.fovDeg >= 180.0) {
            return GraticuleResult.InsufficientData(GraticuleInsufficientReason.INVALID_FOV)
        }

        // ③ 预算闸：<0 非法；=0 与「经纬网必出」冲突，单独留分支。
        if (request.budget < 0) {
            return GraticuleResult.InsufficientData(GraticuleInsufficientReason.INVALID_BUDGET)
        }
        if (request.budget == 0) {
            return GraticuleResult.InsufficientData(GraticuleInsufficientReason.ZERO_BUDGET)
        }

        // ④ 选择器闸：zoom 优先，其次距离比；两者都非法才拒入，不在内核里猜默认档。
        val baseTier = selectBaseTier(request)
            ?: return GraticuleResult.InsufficientData(GraticuleInsufficientReason.INVALID_SELECTOR)

        val trail = ArrayList<String>()
        var tier = baseTier

        // ⑤ 视口宽窄微调：窄屏收一档、宽屏放一档；留痕，同输入可复算。
        val notch = viewportNotch(request.widthPx)
        if (notch < 0) {
            tier = stepCoarser(tier)
            trail += "窄屏（宽 ${request.widthPx}px < $NARROW_WIDTH）：密度向粗档收一档 → ${tier.name}"
        } else if (notch > 0) {
            tier = stepFiner(tier)
            trail += "宽屏（宽 ${request.widthPx}px ≥ $WIDE_WIDTH）：密度向细档放一档 → ${tier.name}"
        }

        // ⑥ 低端机：密度降一档，留痕；不砍网格、不删赤道。
        if (request.lowEndDevice) {
            val before = tier
            tier = stepCoarser(tier)
            if (tier != before) {
                trail += "低端机：密度降一档 → ${tier.name}"
            } else {
                trail += "低端机：已处最粗档，不再下探"
            }
        }

        // ⑦ 预算抽稀：超预算逐档向粗回落，每步留痕；最粗档仍超 → BUDGET_TOO_SMALL。
        val afterDevice = tier
        while (totalLines(tier) > request.budget && tier != LADDER.first()) {
            val coarser = stepCoarser(tier)
            trail += "预算 ${request.budget}：${tier.name}（${totalLines(tier)} 条）超预算，抽稀降至 ${coarser.name}"
            tier = coarser
        }
        if (totalLines(tier) > request.budget) {
            return GraticuleResult.InsufficientData(GraticuleInsufficientReason.BUDGET_TOO_SMALL)
        }
        if (tier != afterDevice) {
            trail += "预算抽稀落档：${tier.name}（共 ${totalLines(tier)} 条 ≤ 预算 ${request.budget}）"
        }

        // ⑧ 透明度与色 token：星空态走切片-26 口径 0.12；地面态兜底 0.18；赤道基准线固定 stoneBlue 0.30。
        val gridOpacity = if (request.skyMode) SKY_GRID_OPACITY else MAP_GRID_OPACITY

        return GraticuleResult.Planned(
            tier = tier,
            meridianIntervalDeg = tier.meridianIntervalDeg,
            parallelIntervalDeg = tier.parallelIntervalDeg,
            meridianCount = tier.meridianCount,
            parallelCount = tier.parallelCount,
            lineWidth = tier.width,
            gridToken = GRID_TOKEN,
            gridOpacity = gridOpacity,
            equatorToken = EQUATOR_TOKEN,
            equatorOpacity = EQUATOR_OPACITY,
            skippedParallels = POLE_LATITUDES,
            totalLines = totalLines(tier),
            budget = request.budget,
            withinBudget = totalLines(tier) <= request.budget,
            downgradeTrail = trail.toList(),
            skyMode = request.skyMode,
            lowEndDevice = request.lowEndDevice,
        )
    }

    /** 选择基础档：zoom 优先；zoom 缺失 / 非法时回退距离比；两者皆非法返 null。 */
    private fun selectBaseTier(request: GraticuleRequest): GraticuleDensityTier? {
        val zoom = request.zoomLevel
        if (zoom != null) {
            if (zoom < 0) return null
            return tierForZoom(zoom)
        }
        val ratio = request.cameraRatio
        if (ratio != null && ratio.isFinite() && ratio >= 0.0) {
            return tierForRatio(ratio)
        }
        return null
    }

    /** 缩放档 → 密度档：0 远、1 中、2 近、3 细节、4 高细节、≥5 最近；负 zoom 由调用方拒入。 */
    private fun tierForZoom(zoom: Int): GraticuleDensityTier = when {
        zoom <= 0 -> GraticuleDensityTier.FAR
        zoom == 1 -> GraticuleDensityTier.MID
        zoom == 2 -> GraticuleDensityTier.NEAR
        zoom == 3 -> GraticuleDensityTier.DETAIL
        zoom == 4 -> GraticuleDensityTier.MAX
        else -> GraticuleDensityTier.CLOSEST
    }

    /** 归一化距离比 → 密度档；距离带对齐 [GlobeLodPolicy]，ratio=0 视为最近距。 */
    private fun tierForRatio(ratio: Double): GraticuleDensityTier = when {
        ratio > FAR_RATIO -> GraticuleDensityTier.FAR
        ratio >= NEAR_RATIO -> GraticuleDensityTier.MID
        else -> GraticuleDensityTier.NEAR
    }

    /** 视口宽窄微调：返回 -1 收粗 / 0 保持 / 1 放细；阈值为兜底常量。 */
    private fun viewportNotch(widthPx: Int): Int = when {
        widthPx < NARROW_WIDTH -> -1
        widthPx >= WIDE_WIDTH -> 1
        else -> 0
    }

    /** 向粗档降一档；已在最粗档则保持自身。 */
    private fun stepCoarser(tier: GraticuleDensityTier): GraticuleDensityTier {
        val idx = LADDER.indexOf(tier)
        return LADDER[max(0, idx - 1)]
    }

    /** 向细档升一档；已在最细档则保持自身。 */
    private fun stepFiner(tier: GraticuleDensityTier): GraticuleDensityTier {
        val idx = LADDER.indexOf(tier)
        return LADDER[min(LADDER.size - 1, idx + 1)]
    }

    /** 线条总数 = 经线 + 纬线；极点退化线不计入。 */
    private fun totalLines(tier: GraticuleDensityTier): Int =
        tier.meridianCount + tier.parallelCount

    /**
     * 档位间隔整除性自检（供单测与未来档位登记调用）：经线间隔整除 360、纬线间隔整除 180。
     * 纯函数，无副作用。
     */
    fun intervalsAreDivisible(tier: GraticuleDensityTier): Boolean =
        360 % tier.meridianIntervalDeg == 0 && 180 % tier.parallelIntervalDeg == 0
}

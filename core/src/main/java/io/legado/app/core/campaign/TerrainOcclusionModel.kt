package io.legado.app.core.campaign

import io.legado.app.core.port.GeoPoint
import io.legado.app.core.globe.GlobeProjection

/**
 * 战役沙盘 · 地形遮蔽高度差模型（功能侧冻结项，纯规则收口在 core）。
 *
 * 边界口径同 [FlankSightContract]：本模型只回答「观察点沿视线到目标点，被山地棱线 /
 * 林地密度 / 城墙高度三类遮蔽体各遮断多少高差」，不做地形采样、不查地图瓦片、不读时钟
 * 与平台状态；core 零 `android.*` / `io.legado.app.ui.*` import
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。地形剖面 / DEM 采样的不可纯
 * 部分由 [io.legado.app.core.port.VisionPort] 注入，本模型只吃快照纯数据做比对。
 *
 * 〔与端口的接缝〕生产版 `VisionPort` 实现可先采集沿线棱线高程、林分密度、墙体高度填进
 * [OcclusionSnapshot]，再调 [TerrainOcclusionModel.synthesize] 取封闭结论；模型不反向
 * 依赖端口实现，便于 B 段换地形数据源。
 *
 * 〔边界口径·冻结〕高程缺失、地形类型未知、两点重合、距离超有效范围、测量值非有限或负值，
 * 一律落 [OcclusionVerdict.InsufficientData]，不抛异常、不按零高差 / 零密度 / 零墙高
 * 静默兜底，也不默认「通视」。
 */
object TerrainOcclusionModel {

    /**
     * 遮蔽模型有效判定距离上沿（公里）：超过该距离的视线不再由本模型下遮蔽结论。
     *
     * 依据：单兵目视通视与近距地形剖面比对的常识档，山地大气折减后取 20 公里保守上沿；
     * 规格切片未给通视距离数值，本档为沙盘推演参数，集中此处定义，不在分支散落魔法数，
     * B 段回源复核。
     */
    const val MAX_EFFECTIVE_SIGHT_DISTANCE_KM: Double = 20.0

    /**
     * 两点重合判定阈值（公里）：平面距离小于该值视为观察点与目标点同点，视线退化不可判。
     * 为什么用小阈值而不是严格相等：经纬度浮点内插后可能残留 1e-6 度级误差，严格 `==`
     * 会把重合点误当成有效视线。
     */
    private const val COINCIDENT_EPS_KM: Double = 1e-3

    /**
     * 合成视线结论：先做共享前置校验，再逐类判定，按「最高遮挡优先、平局按类型序」收口。
     *
     * 优先级口径：① 前置校验（高程 / 坐标 / 地形类型 / 重合 / 超距）不通过 → 数据不足；
     * ② 类型必填快照缺失 → 数据不足；③ 任一类判定落数据不足 → 按 [OcclusionType]
     * 固定序首条上报；④ 多条遮蔽命中时取遮挡高度差最大者，高差持平取类型序首条；
     * ⑤ 均未达遮断阈值 → [OcclusionVerdict.Clear]。
     */
    fun synthesize(snapshot: OcclusionSnapshot): OcclusionVerdict {
        precheck(snapshot)?.let { return it }

        val requiredMissing = requiredSnapshotMissing(snapshot)
        if (requiredMissing != null) return requiredMissing

        val verdicts = listOf(
            judgeRidge(snapshot),
            judgeForest(snapshot),
            judgeWall(snapshot),
        )

        // 缺数据的遮蔽体不许猜通视：按类型序首条 InsufficientData 上报。
        verdicts.filterIsInstance<OcclusionVerdict.InsufficientData>()
            .firstOrNull()
            ?.let { return it }

        val occluded = verdicts.filterIsInstance<OcclusionVerdict.Occluded>()
        if (occluded.isEmpty()) return OcclusionVerdict.Clear

        return occluded.sortedWith(
            compareByDescending<OcclusionVerdict.Occluded> { it.heightDiffM }
                .thenBy { OcclusionType.ORDER.indexOf(it.type) },
        ).first()
    }

    /**
     * 山地棱线判定：棱线最高点高程相对视线基线的抬升高差，超过既有遮蔽高度差阈值即遮断。
     *
     * 视线基线在棱线位置按观察点 / 目标点高程线性内插；棱线快照缺失时本类型不参与遮蔽
     * （[OcclusionVerdict.Clear]），必填性由 [synthesize] 的前置校验收口。
     */
    fun judgeRidge(snapshot: OcclusionSnapshot): OcclusionVerdict {
        val ridge = snapshot.ridge ?: return OcclusionVerdict.Clear
        val crest = ridge.crestElevationM
            ?: return OcclusionVerdict.InsufficientData(
                "山地棱线缺最高点高程快照，无法比对视线基线",
            )
        if (!crest.isFinite()) {
            return OcclusionVerdict.InsufficientData(
                "棱线最高点高程非有限（NaN / 无穷），数据异常",
            )
        }
        if (ridge.crestFraction !in 0.0..1.0) {
            return OcclusionVerdict.InsufficientData(
                "棱线位置系数须落在 0..1（实得 ${ridge.crestFraction}），数据异常",
            )
        }
        val observerElev = snapshot.observer.elevationM
            ?: return OcclusionVerdict.InsufficientData(
                "缺观察点高程，无法内插棱线处视线基线",
            )
        val targetElev = snapshot.target.elevationM
            ?: return OcclusionVerdict.InsufficientData(
                "缺目标点高程，无法内插棱线处视线基线",
            )

        val baselineAtCrest = observerElev + (targetElev - observerElev) * ridge.crestFraction
        val rise = crest - baselineAtCrest

        return if (rise > FlankSightContract.Contract.OCCLUSION_HEIGHT_DIFF_M) {
            OcclusionVerdict.Occluded(
                type = OcclusionType.RIDGE,
                heightDiffM = rise,
                reason = "山脊高出视线基线 ${rise} 米，遮断通视",
            )
        } else {
            OcclusionVerdict.Clear
        }
    }

    /**
     * 林地密度判定：有效冠层抬升 = 冠高 × 林分密度，超过既有遮蔽高度差阈值即遮断。
     *
     * 密度 0 = 无林木，有效冠层抬升为 0，本类型通视；密度越界（< 0 或 > 1）、冠高为负
     * 属数据异常，落数据不足，不按密林中植兜底。
     */
    fun judgeForest(snapshot: OcclusionSnapshot): OcclusionVerdict {
        val forest = snapshot.forest ?: return OcclusionVerdict.Clear

        if (!forest.density.isFinite() || forest.density < 0.0 || forest.density > 1.0) {
            return OcclusionVerdict.InsufficientData(
                "林分密度须落在 0..1（实得 ${forest.density}），数据异常",
            )
        }
        if (!forest.canopyHeightM.isFinite() || forest.canopyHeightM < 0.0) {
            return OcclusionVerdict.InsufficientData(
                "树冠高度不能为负（实得 ${forest.canopyHeightM} 米），数据异常",
            )
        }

        val effectiveCanopyM = forest.canopyHeightM * forest.density
        return if (effectiveCanopyM > FlankSightContract.Contract.OCCLUSION_HEIGHT_DIFF_M) {
            OcclusionVerdict.Occluded(
                type = OcclusionType.FOREST,
                heightDiffM = effectiveCanopyM,
                reason = "密林树冠层抬升 ${effectiveCanopyM} 米，遮断通视",
            )
        } else {
            OcclusionVerdict.Clear
        }
    }

    /**
     * 城墙高度判定：墙体高出地面的净高度超过既有遮蔽高度差阈值即遮断。
     *
     * 墙高 0 = 无墙，本类型通视；墙高为负说明快照符号颠倒或地形错位，落数据不足，
     * 不按「无墙」兜底。
     */
    fun judgeWall(snapshot: OcclusionSnapshot): OcclusionVerdict {
        val wall = snapshot.wall ?: return OcclusionVerdict.Clear

        if (!wall.wallHeightM.isFinite() || wall.wallHeightM < 0.0) {
            return OcclusionVerdict.InsufficientData(
                "城墙高度不能为负（实得 ${wall.wallHeightM} 米），数据异常",
            )
        }

        return if (wall.wallHeightM > FlankSightContract.Contract.OCCLUSION_HEIGHT_DIFF_M) {
            OcclusionVerdict.Occluded(
                type = OcclusionType.WALL,
                heightDiffM = wall.wallHeightM,
                reason = "城墙高 ${wall.wallHeightM} 米，遮断通视",
            )
        } else {
            OcclusionVerdict.Clear
        }
    }

    /** 共享前置校验：坐标 / 高程 / 地形类型 / 重合 / 超距任一不通过，返回对应数据不足分型。 */
    private fun precheck(snapshot: OcclusionSnapshot): OcclusionVerdict.InsufficientData? {
        val observer = snapshot.observer
        val target = snapshot.target

        if (!observer.lat.isFinite() || !observer.lng.isFinite() ||
            !target.lat.isFinite() || !target.lng.isFinite()
        ) {
            return OcclusionVerdict.InsufficientData(
                "观察点 / 目标点经纬度非有限（NaN / 无穷），无法定位视线",
            )
        }

        val observerElev = observer.elevationM
        val targetElev = target.elevationM
        if (observerElev == null || targetElev == null ||
            !observerElev.isFinite() || !targetElev.isFinite()
        ) {
            return OcclusionVerdict.InsufficientData(
                "观察点或目标点高程缺失 / 非有限，无法做高差比对",
            )
        }

        if (snapshot.terrainKind == TerrainKind.UNKNOWN) {
            return OcclusionVerdict.InsufficientData(
                "地形类型未知，无法判定沿线遮蔽体构成",
            )
        }

        val distanceKm = distanceKm(observer, target)
        if (distanceKm < COINCIDENT_EPS_KM) {
            return OcclusionVerdict.InsufficientData(
                "观察点与目标点重合（视线距离 ${distanceKm} 公里），无法做遮蔽判定",
            )
        }
        if (distanceKm > MAX_EFFECTIVE_SIGHT_DISTANCE_KM) {
            return OcclusionVerdict.InsufficientData(
                "视线距离 ${distanceKm} 公里超出遮蔽模型有效判定范围" +
                    "（上沿 ${MAX_EFFECTIVE_SIGHT_DISTANCE_KM} 公里）",
            )
        }

        return null
    }

    /** 地形类型要求的必填遮蔽快照缺失：按类型返回数据不足，不拿空快照冒充无遮蔽体。 */
    private fun requiredSnapshotMissing(snapshot: OcclusionSnapshot): OcclusionVerdict.InsufficientData? {
        when (snapshot.terrainKind) {
            TerrainKind.MOUNTAIN -> if (snapshot.ridge == null) {
                return OcclusionVerdict.InsufficientData(
                    "山地地形缺棱线高程快照，无法判定山脊遮蔽",
                )
            }
            TerrainKind.FOREST -> if (snapshot.forest == null) {
                return OcclusionVerdict.InsufficientData(
                    "林地地形缺林分密度快照，无法判定树冠遮蔽",
                )
            }
            TerrainKind.FORTIFIED -> if (snapshot.wall == null) {
                return OcclusionVerdict.InsufficientData(
                    "筑垒地形缺城墙高度快照，无法判定墙体遮蔽",
                )
            }
            TerrainKind.OPEN, TerrainKind.UNKNOWN -> Unit
        }
        return null
    }

    /** 两点平面距离（公里，球面弧长口径，对齐 [GlobeProjection.arcKm]）；前置校验已保坐标有限。 */
    private fun distanceKm(observer: GeoPoint, target: GeoPoint): Double {
        val observerDir = GlobeProjection.direction(observer.lat, observer.lng)
        val targetDir = GlobeProjection.direction(target.lat, target.lng)
        return GlobeProjection.arcKm(observerDir, targetDir)
    }
}

/**
 * 遮蔽体类型枚举；合成结论平局时按 [ORDER] 固定类型序取首条。
 *
 * 类型序口径：山地棱线 > 林地密度 > 城墙高度。为什么棱线居首：山脊抬升改变的是整条
 * 视线基线，一旦遮断最难绕避；城墙是点状筑垒，侧翼尚可绕行，故同高差时优先级最低。
 */
enum class OcclusionType {

    /** 山地棱线：山脊 / 高地高出视线基线。 */
    RIDGE,

    /** 林地密度：树冠层沿视线遮断。 */
    FOREST,

    /** 城墙高度：筑垒墙体高出地面遮断。 */
    WALL;

    companion object {
        /** 平局类型序：同遮挡高差时先取序首者；新增类型必须同步扩序，否则平局不可判。 */
        val ORDER: List<OcclusionType> = listOf(RIDGE, FOREST, WALL)
    }
}

/** 地形类型分类：决定本视线必填哪一类遮蔽快照；[UNKNOWN] 属数据不足，不按开阔通视兜底。 */
enum class TerrainKind {

    /** 山地：必填棱线快照。 */
    MOUNTAIN,

    /** 林地：必填林分密度快照。 */
    FOREST,

    /** 筑垒 / 城寨：必填城墙高度快照。 */
    FORTIFIED,

    /** 开阔平地：无遮蔽体预期，模型直接收口通视。 */
    OPEN,

    /** 地形类型未知：快照未识别出分类，落数据不足，不猜地形。 */
    UNKNOWN,
}

/** 山地棱线快照：视线沿线最高山脊点的纯数据描述，不可变；模型只读不改。 */
data class RidgeOccluder(

    /** 棱线最高点高程（米）；缺高程传 `null`，由模型落数据不足，不按零高程兜底。 */
    val crestElevationM: Double?,

    /** 棱线在视线连线上的位置系数 0..1（0=观察点，1=目标点），用于内插基线高程。 */
    val crestFraction: Double,
)

/** 林地快照：沿线林分密度与树冠层高度的纯数据描述，不可变。 */
data class ForestOccluder(

    /** 林分密度 0..1（0=无林木，1=密林）；越界负值 / 大于 1 属数据异常。 */
    val density: Double,

    /** 树冠层高出地面的平均高度（米）；负值属数据异常。 */
    val canopyHeightM: Double,
)

/** 城墙 / 筑垒快照：墙体高度的纯数据描述，不可变。 */
data class WallOccluder(

    /** 墙体高出地面的高度（米）；0=无墙，负值属数据异常。 */
    val wallHeightM: Double,
)

/**
 * 一次遮蔽判定的输入组合：观察点、目标点、地形类型与三类遮蔽快照，不可变纯数据。
 *
 * @param observer 我军观察点（高程可空，缺失走数据不足分支）
 * @param target 目标点（高程可空，缺失走数据不足分支）
 * @param terrainKind 地形类型分类，决定必填遮蔽快照
 * @param ridge 棱线快照；`null` = 本类型无采样，必填性由模型按地形类型校验
 * @param forest 林地快照；`null` 同上
 * @param wall 城墙快照；`null` 同上
 */
data class OcclusionSnapshot(
    val observer: GeoPoint,
    val target: GeoPoint,
    val terrainKind: TerrainKind,
    val ridge: RidgeOccluder? = null,
    val forest: ForestOccluder? = null,
    val wall: WallOccluder? = null,
)

/** 遮蔽判定封闭结果：通视 / 被遮蔽 / 数据不足三态，禁 `null` 兜底。 */
sealed interface OcclusionVerdict {

    /** 通视：三类遮蔽均未达到遮断高差阈值。 */
    data object Clear : OcclusionVerdict

    /**
     * 被遮蔽：存在达到阈值的遮蔽体。
     *
     * @param type 命中的遮蔽体类型
     * @param heightDiffM 遮挡高度差（米，遮蔽体高出视线基线 / 地面的净高差）
     * @param reason 判定理由（中文短句，可直接展示）
     */
    data class Occluded(
        val type: OcclusionType,
        val heightDiffM: Double,
        val reason: String,
    ) : OcclusionVerdict

    /**
     * 数据不足：高程缺失、地形类型未知、两点重合、距离超范围或测量值异常；
     * 上层必须走待补数据 / 绕路分支，不得把本态解释为「通视」或「被遮蔽」。
     */
    data class InsufficientData(val reason: String) : OcclusionVerdict
}

package io.legado.app.core.host.gateweight

/**
 * 待排序墙段：id 为段名，height 为墙高，thickness 为墙厚。
 * 为什么厚度与高度分开存：双权重排序要做贡献分解，混合成一个分数就拆不回去了。
 */
data class GateSegment(val id: String, val height: Double, val thickness: Double)

/**
 * 权重方案：墙高权重与墙厚权重。
 * 两套权重可切，方案名固定登记在 Host 层，Stats 层按方案名对比排序一致性。
 */
data class WeightScheme(
    val name: String,
    val heightWeight: Double,
    val thicknessWeight: Double
)

/**
 * 单段得分与贡献分解。
 * @param heightContrib 墙高侧贡献 = 高权重 × 归一化墙高
 * @param thicknessContrib 墙厚侧贡献 = 厚权重 × 归一化墙厚
 * @param rank 名次，1 起；未上榜记 0
 */
data class SegmentScore(
    val id: String,
    val score: Double,
    val heightContrib: Double,
    val thicknessContrib: Double,
    val rank: Int
)

/**
 * 排序结果。
 * @param top 上榜分段（按名次升序）
 * @param schemeName 本次采用的权重方案名
 * @param totalScored 参与打分的合法段数
 * @param errorCode 0 成功；1 空列表；2 含非法段；3 TopK 非法
 */
data class RankingResult(
    val top: List<SegmentScore>,
    val schemeName: String,
    val totalScored: Int,
    val errorCode: Int
)

/** 方案名：高权重优先，墙高主导排序。 */
const val SCHEME_HEIGHT_FIRST = "height_first"

/** 方案名：高厚均衡，两侧各占一半。 */
const val SCHEME_BALANCED = "balanced"

/** 墙高归一化基准：超过该值按满分计，避免极高段压垮其余样本。 */
const val HEIGHT_BASE = 10.0

/** 墙厚归一化基准：与墙高基准独立，厚度量级天然小于高度。 */
const val THICKNESS_BASE = 3.0

/** 默认 TopK：未指定或传入非法值时的兜底上榜数。 */
const val DEFAULT_TOP_K = 5

package io.legado.app.core.host.glowweight

/**
 * 双权重排序注记（glowweight）：按透光率与耗纸量双权重给灯次排序。
 * 排序回答“先做哪一盏”，不负责形制推算；与相邻工艺包口径互不引用。
 */

/**
 * 权重方案。
 *
 * lightWeight：透光段权重，越高越看重通透；
 * paperWeight：省纸段权重，越高越看重用料克制。
 * 两套方案权重之和都归一到 1，便于贡献占比直接对照。
 */
enum class WeightScheme(
    val lightWeight: Double,
    val paperWeight: Double,
    val label: String
) {
    /** 均衡方案：通透与省纸各占一半。 */
    BALANCED(0.5, 0.5, "均衡"),

    /** 省纸优先：耗纸权重更高，用料克制的灯排前。 */
    PAPER_SAVING(0.35, 0.65, "省纸优先");

    companion object {
        /** 按名称反查方案，未知名称回落均衡，保证调用方拿到确定方案。 */
        fun byName(name: String): WeightScheme =
            entries.firstOrNull { it.label == name || it.name == name } ?: BALANCED
    }
}

/**
 * 待排序灯盏：transmittance 透光率 0..1，paperCost 耗纸量（相对单位，越大越费纸）。
 * label 为灯盏标识，排序结果逐条回带，便于对照贡献分解。
 */
data class GlowLamp(
    val label: String,
    val transmittance: Double,
    val paperCost: Double
)

/**
 * 排序条目：综合得分与逐条贡献分解。
 *
 * @param rank 名次，从 1 起。
 * @param score 综合得分，0..1 相对值。
 * @param lightShare 透光段贡献占比：透光加权项占总分的比例。
 * @param paperShare 耗纸段贡献占比：省纸加权项占总分的比例。
 * @param lamp 原始灯盏回带。
 */
data class ScoreEntry(
    val rank: Int,
    val score: Double,
    val lightShare: Double,
    val paperShare: Double,
    val lamp: GlowLamp
) {
    /** 两段占比之和，验收用：正常应贴近 1。 */
    fun shareSum(): Double = lightShare + paperShare
}

/** 高分段下限：得分 ≥ 0.66 列入优选。 */
const val BAND_HIGH = 0.66

/** 低分段上限：得分 < 0.33 列入待改，中间为中段。 */
const val BAND_LOW = 0.33

/**
 * 得分分段：优选 / 中段 / 待改，只作选型分层，不改变排序口径。
 */
enum class ScoreBand(val label: String) {
    HIGH("优选"),
    MID("中段"),
    LOW("待改");

    companion object {
        /** 按得分落段；得分越界（非有限）回落待改，不抛异常。 */
        fun ofScore(score: Double): ScoreBand = when {
            !score.isFinite() -> LOW
            score >= BAND_HIGH -> HIGH
            score < BAND_LOW -> LOW
            else -> MID
        }
    }
}

/**
 * 归一化视图：把原始透光率、耗纸量换算成 0..1 归一值并落段。
 * 供工艺层直接看“通透度”和“省纸度”，不必再读原始量纲。
 */
data class LampView(
    val label: String,
    val lightNorm: Double,
    val paperSave: Double,
    val score: Double,
    val band: ScoreBand
)

/** 优选筛选下限：透光率不低于此值才进入候选。 */
const val ELIGIBLE_MIN_LIGHT = 0.3

/** 优选筛选上限：耗纸量不高于此值才进入候选。 */
const val ELIGIBLE_MAX_PAPER = 0.8

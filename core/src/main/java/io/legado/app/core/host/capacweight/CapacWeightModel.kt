package io.legado.app.core.host.capacweight

/**
 * 双权重排序模型。
 *
 * 口径：本包只做瓮器成型的容水—耗泥双权重排序注记，绕开陶碗、瓷枕、陶俑、窑变、
 * 蒸笼等既有四包。排序同时看两项：容水比（每克泥盛多少水，越高越好）与耗泥量
 * （单件耗泥，越低越好），两套权重方案可切换。
 */

/** 权重方案：均衡方案两项各半；省泥优先方案压低容水权重、抬高省泥权重。 */
enum class WeightScheme(
    val code: String,
    val weightRatio: Double,
    val weightMud: Double,
    val label: String
) {
    /** 均衡：容水与省泥同等看待，各占一半。 */
    BALANCED("balanced", 0.5, 0.5, "均衡"),

    /** 省泥优先：更看重耗泥量，容水权重降到三成。 */
    MUD_SAVING("mud_saving", 0.3, 0.7, "省泥优先");

    companion object {
        /** 按 code 取方案，未知 code 回退均衡方案，绝不抛异常。 */
        fun byCode(code: String): WeightScheme {
            return entries.firstOrNull { it.code == code } ?: BALANCED
        }
    }
}

/**
 * 待排序瓮件原始记录。
 *
 * @param id 瓮件标识，用于排序后回指。
 * @param capacityMl 容水量（mL）。
 * @param mudConsumedG 耗泥量（g）。
 */
data class VatWeightItem(
    val id: String,
    val capacityMl: Double,
    val mudConsumedG: Double
)

/**
 * 排序后的单条结果，含归一化分项、综合分与贡献分解。
 *
 * @param ratio 容水比 = 容水量 / 耗泥量。
 * @param ratioNorm 容水项归一化分：本批最大容水比为 1，其余按比例折算。
 * @param mudNorm 耗泥项归一化分：本批最小耗泥为 1，其余按反比折算。
 * @param composite 综合分 = 容水权重 × ratioNorm + 耗泥权重 × mudNorm。
 * @param ratioShare 容水段占比：综合分中容水项贡献的比例。
 * @param mudShare 耗泥段占比：综合分中耗泥项贡献的比例。
 * @param rank 名次，从 1 开始；未进 TopK 也给出全量名次。
 */
data class RankedVat(
    val id: String,
    val capacityMl: Double,
    val mudConsumedG: Double,
    val ratio: Double,
    val ratioNorm: Double,
    val mudNorm: Double,
    val composite: Double,
    val ratioShare: Double,
    val mudShare: Double,
    val rank: Int
)

/**
 * 一批排序的整体结果。
 *
 * @param ranked 按综合分降序的全量结果。
 * @param topK 实际返回的前 K 条（取 ranked 前缀）。
 * @param scheme 本次使用的权重方案。
 * @param errorCode / errorMessage 异常说明；合法批为 0。
 */
data class CapacWeightResult(
    val ranked: List<RankedVat>,
    val topK: List<RankedVat>,
    val scheme: WeightScheme,
    val errorCode: Int,
    val errorMessage: String
) {
    val isValid: Boolean
        get() = errorCode == CODE_OK

    companion object {
        const val CODE_OK = 0

        /** 入参列表为空：返回空结果对象，不抛异常。 */
        const val CODE_EMPTY_INPUT = 1

        /** 全部条目均含非有限数或非正耗泥：无可排序对象。 */
        const val CODE_ALL_INVALID = 2
    }
}

/** 单条排序结果的贡献段判定工具。 */
object RankedSegment {

    /**
     * 判定综合分由哪一段主导。
     * 两段占比相等时记为均衡，避免随意归到某一段造成误读。
     */
    fun dominant(vat: RankedVat): String {
        return when {
            vat.ratioShare > vat.mudShare -> "容水主导"
            vat.mudShare > vat.ratioShare -> "省泥主导"
            else -> "两段均衡"
        }
    }
}

/**
 * 两套方案对同一瓮件的得分对照。
 *
 * @param id 瓮件标识。
 * @param balancedScore 均衡方案综合分。
 * @param mudSavingScore 省泥优先方案综合分。
 * @param delta 省泥分减均衡分；为正说明省泥方案更抬举该件，为负反之。
 */
data class SchemeCompare(
    val id: String,
    val balancedScore: Double,
    val mudSavingScore: Double,
    val delta: Double
) {
    /** 省泥方案下名次是否相对更靠前：由 delta 符号定性，供方案取舍参考。 */
    val favorsMudSaving: Boolean
        get() = delta > 0.0
}

/**
 * 排序方案的对照结论汇总。
 *
 * @param total 对照条目数。
 * @param mudSavingFavored 省泥方案更抬举的条目数。
 * @param balancedFavored 均衡方案更抬举的条目数。
 * @param tie 两方案得分持平的条目数。
 */
data class SchemeCompareSummary(
    val total: Int,
    val mudSavingFavored: Int,
    val balancedFavored: Int,
    val tie: Int
) {
    companion object {
        /** 空对照兜底：全零对象，禁止返回 null。 */
        val EMPTY = SchemeCompareSummary(0, 0, 0, 0)
    }
}

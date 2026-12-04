package io.legado.app.core.lexicon.variant2

/** 登记回执：OK 入账；CONFLICT 异体已挂别的正体，保留先登；REJECTED 脏输入不记账。 */
enum class PairResult { OK, CONFLICT, REJECTED }

/**
 * 异体字对登记表：正体 ⇄ 异体双向索引。
 *
 * 判定口径：
 * - 一条异体只能挂一个正体；重复挂第二个正体标 CONFLICT，先登关系保留不覆写。
 * - 一个正体可挂多个异体；异体之间不自动归并，簇归并另走 [VariantGroup2]。
 * - 空字串、正体 == 异体（自环）判 REJECTED，不计 conflict、不入索引。
 *
 * 命名避让：本仓已有 kotlin.Pair，本件不再用 Pair 作类名，定为 [VariantPair]。
 */
class VariantPair {

    private val standardOfVariant = mutableMapOf<String, String>()
    private val variantsOfStandard = mutableMapOf<String, MutableList<String>>()

    /** 一异体二正体的冲突累计次数。 */
    var conflictCount = 0
        private set

    /**
     * 登记一对正异体。
     *
     * @return OK 新入账；CONFLICT 异体另有所属，本次不覆写；REJECTED 输入不合法
     */
    fun register(standard: String, variant: String): PairResult {
        if (standard.isBlank() || variant.isBlank()) return PairResult.REJECTED
        if (standard == variant) return PairResult.REJECTED
        val prior = standardOfVariant[variant]
        when {
            prior == standard -> return PairResult.OK
            prior != null -> {
                conflictCount++
                return PairResult.CONFLICT
            }
        }
        standardOfVariant[variant] = standard
        variantsOfStandard.getOrPut(standard) { mutableListOf() }.add(variant)
        return PairResult.OK
    }

    /** 反查异体所属正体；未登记返 null。 */
    fun standardOf(variant: String): String? = standardOfVariant[variant]

    /** 取某正体名下全部异体，按登记序；无登记返空表。 */
    fun variantsOf(standard: String): List<String> =
        variantsOfStandard[standard]?.toList().orEmpty()

    /** 已登记异体条数。 */
    fun size(): Int = standardOfVariant.size
}

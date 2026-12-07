package io.legado.app.core.host.bmkblank

/**
 * 书签空态输入：total 为书签总数，matched 为当前筛选命中数，loading 表示首批是否还在加载。
 * 为什么三个量一起传：空态到底是「真没有」还是「筛没了」还是「还没来」，
 * 只看 total 会给出错误提示（用户以为自己没有书签）。
 */
data class BmkblankInput(
    val total: Int,
    val matched: Int,
    val loading: Boolean
)

/**
 * 空态装配结果四态，禁 null。
 * Ready 装配出完整文案（标题/正文/动作/插画）；Degraded 文案可用但缺插画；
 * Empty 不该显示空态；Failed 入参非法。
 */
sealed class BmkblankResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val actionKey: String,
        val illustration: String
    ) : BmkblankResult()

    data class Degraded(
        val titleKey: String,
        val bodyKey: String,
        val reasonKey: String
    ) : BmkblankResult()

    data class Empty(
        val reasonKey: String
    ) : BmkblankResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : BmkblankResult()
}

/** 空态种类，供壳层选插画与埋点，取值固定，不许扩展成自由字符串。 */
object BmkblankKind {
    const val NO_BOOKMARK = "no_bookmark"
    const val NO_MATCH = "no_match"
    const val LOADING = "loading"
    const val NONE = "none"
}

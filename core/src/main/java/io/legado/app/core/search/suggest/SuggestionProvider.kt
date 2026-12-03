package io.legado.app.core.search.suggest

/**
 * 单域候选供给函数式接口：给定查询串与本屏条数上限，回该域候选列表。
 *
 * 为什么是 SAM：合并层只依赖这个签名，各域实现可直接用 lambda 注入；接口内不持有时钟、
 * 不联网、不读资产。取数发生在域外实现里，本层只做编排、去重、排序与兜底。
 */
fun interface SuggestionProvider {

    /**
     * 召回本域候选；返回空表表示该域无命中。实现内部抛出的异常由合并层吞掉并计入
     * failures，不要求实现方自己 try/catch，也不向合并层穿透。
     *
     * @param query 用户查询串（未做表层规整，规整归上层检索件）
     * @param limit 本屏条数上限，实现方据此自我裁剪，避免回灌整条域库
     */
    fun suggest(query: String, limit: Int): List<Suggestion>
}

/**
 * 供给引用：把可读域名与函数式接口绑成一条注入单元。
 *
 * 为什么单独绑名：SAM 接口不能再带一个抽象 name 字段；合并编排、失败留痕、来源 explain
 * 都需要知道结果来自哪个域，故用引用件把身份与行为并列传入，而不是在 [Suggestion]
 * 里塞实现方身份以外的字段。
 *
 * @param name 域名展示名，须在同一次合并内唯一，留痕与跳过判定都按它对账
 * @param provider 域召回行为实现
 */
data class SuggestionProviderRef(
    val name: String,
    val provider: SuggestionProvider,
)

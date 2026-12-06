package io.legado.app.core.people.dossier.relation

/**
 * 关系归约规则常量与归一纯函数（去重键、双向判定、聚合口径集中一处）。
 */
object RelationRule {

    /** 空态原因码：入参无边。 */
    const val EMPTY_NO_EDGE: String = "NO_EDGE"

    /** 键分隔符：取不可见单位分隔符，避免人物标识内普通字符串位造成伪撞键。 */
    private const val KEY_SEP: String = "\u001F"

    /** 去重键：起点＋终点＋关系类型＋出处书目；同键视为同一条有向边的重复抽取。 */
    fun dedupKey(edge: RelationEdge): String =
        listOf(
            edge.fromId.trim(), edge.toId.trim(),
            edge.relationType.trim(), edge.sourceBook.trim(),
        ).joinToString(KEY_SEP)

    /**
     * 互指判定：a→b 与 b→a 构成双向；关系类型各自保留，归约后合并为一条双向关系。
     * 为什么不要求类型同名：古人互指常各记一侧称谓（如「师事」对「弟子」），方向互指即合并。
     */
    fun isReverseOf(a: RelationEdge, b: RelationEdge): Boolean =
        a.fromId.trim() == b.toId.trim() && a.toId.trim() == b.fromId.trim()

    /** 聚合键：跨书同名关系按 起点＋终点＋关系类型 归组，出处清单并集。 */
    fun aggregateKey(fromId: String, toId: String, relationType: String): String =
        listOf(fromId.trim(), toId.trim(), relationType.trim()).joinToString(KEY_SEP)
}

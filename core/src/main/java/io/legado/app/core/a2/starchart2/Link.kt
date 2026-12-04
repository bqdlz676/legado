package io.legado.app.core.a2.starchart2

/**
 * 一个星官：名称 + 成员星序号序列。
 *
 * @param name 星官名（如「角宿」「天市左垣」）
 * @param starIds 成员星序号；连星折线严格按此顺序取点
 */
data class Asterism(
    val name: String,
    val starIds: List<String>,
)

/**
 * 连星回执：折线成员序列 + 退化标记。
 *
 * @param asterism 星官名
 * @param starIds 折线经过的成员星序号
 * @param degenerate 成员不足 2 颗，不画连线（单点或空表无法成折线）
 */
data class Polyline(
    val asterism: String,
    val starIds: List<String>,
    val degenerate: Boolean,
)

/**
 * 共星留痕：同一颗星被两个及以上星官引用。
 *
 * @param starId 被共用的星序号
 * @param groups 引用它的星官名清单（保留首次出现顺序）
 */
data class SharedStar(
    val starId: String,
    val groups: List<String>,
)

/** 星官连星与共星归集：只出折线序列与留痕清单，不做画布绘制。 */
object Link {

    /**
     * 按成员序列出折线；成员 <2（空表或单星）标 degenerate，折线不连。
     * 为什么不把单星也画成圆点：点星归星点支路，本件只管两点以上的折线归属。
     */
    fun build(asterism: Asterism): Polyline {
        val degenerate = asterism.starIds.size < 2
        return Polyline(asterism.name, asterism.starIds, degenerate)
    }

    /**
     * 跨星官扫共星：一颗星出现在 ≥2 个星官名下即标 shared。
     *
     * 为什么留痕而不是去重：古代星官确有共星（宿与官边界共用主星），
     * 强行去重会抹掉归属关系；这里只记录引用清单，归属裁定归上层。
     */
    fun sharedStars(groups: List<Asterism>): List<SharedStar> {
        val refs = LinkedHashMap<String, MutableList<String>>()
        for (group in groups) {
            for (starId in group.starIds) {
                refs.getOrPut(starId) { mutableListOf() }.add(group.name)
            }
        }
        return refs.filterValues { it.size >= 2 }
            .map { (starId, names) -> SharedStar(starId, names) }
    }
}

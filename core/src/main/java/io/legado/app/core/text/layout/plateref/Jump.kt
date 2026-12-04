package io.legado.app.core.text.layout.plateref

import kotlin.math.abs

/**
 * 互跳落点：图版 ↔ 正文位置。
 *
 * @property plateId 落点图版稳定键。
 * @property chapterIndex 正文章序。
 * @property charOffset 章内字偏移。
 * @property nearest back 命中「章节号 ≤ 给定章节」的最近一条。
 * @property futureOnly 全部图版都晚于给定章节，兜底返章节序最前一条。
 */
data class JumpTarget(
    val plateId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val nearest: Boolean = false,
    val futureOnly: Boolean = false,
)

/**
 * 图版 ↔ 正文互跳：本层只按绑定表取位置，不做几何定位、不读分页表。
 *
 * 为什么不返空：从地图回正文是读者主动发起的回程，落点丢了等于图版白看；
 * 全晚于当前章节时兜底返最前一条，位置可辨，不许静默落空。
 */
object Jump {

    /**
     * 跳到图版：返该图版最早一条引用位置（章节序最前）；plateId 不存在返 null（miss）。
     *
     * 多条引用同一图版时取最前：读者从正文进图版，落点固定在首次提及处，
     * 后续同图引用只作正文内锚点，不改变图版入口。
     */
    fun jump(bindings: List<Binding>, plateId: String): JumpTarget? {
        val hit = bindings
            .filter { !it.dangling && it.ref.plateId == plateId }
            .minWithOrNull(compareBy({ it.ref.chapterIndex }, { it.ref.charOffset }))
            ?: return null
        return JumpTarget(hit.ref.plateId, hit.ref.chapterIndex, hit.ref.charOffset)
    }

    /**
     * 回正文：返最近一条「章节号 ≤ 给定章节」的图版，标 [JumpTarget.nearest]；
     * 全都晚于给定章节时标 [JumpTarget.futureOnly] 返章节序最前一条，不许返空。
     *
     * 就近口径：先取章序不晚于给定章的诸条，再取章序最大、同章内偏移最大者；
     * 同章内偏移最大即离给定位置最近，避免回跳到本章开头的旧引用。
     */
    fun back(bindings: List<Binding>, chapterIndex: Int, charOffset: Int): JumpTarget? {
        val valid = bindings.filterNot { it.dangling }
        if (valid.isEmpty()) return null

        val prior = valid.filter { it.ref.chapterIndex <= chapterIndex }
        if (prior.isNotEmpty()) {
            // 先取章序最大者；同章内取离给定偏移最近者，距离持平取靠前引用。
            val nearest = prior.minWithOrNull(
                compareBy(
                    { -it.ref.chapterIndex },
                    { abs(it.ref.charOffset - charOffset) },
                ),
            )!!
            return JumpTarget(
                nearest.ref.plateId,
                nearest.ref.chapterIndex,
                nearest.ref.charOffset,
                nearest = true,
            )
        }

        val first = valid.minWithOrNull(
            compareBy({ it.ref.chapterIndex }, { it.ref.charOffset }),
        )!!
        return JumpTarget(
            first.ref.plateId,
            first.ref.chapterIndex,
            first.ref.charOffset,
            futureOnly = true,
        )
    }
}

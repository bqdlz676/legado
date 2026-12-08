package io.legado.app.core.summary.pick

import io.legado.app.core.summary.score.Sentence

/**
 * 顺序还原：按句子在原文中的起始偏移升序稳定排序。
 */
object OrderRestore {

    /**
     * sortedBy 在 Kotlin 中为稳定排序，偏移相同（理论上不发生）时保留传入相对次序。
     * 选句链路中各步骤可能打乱顺序，统一以此组件归位，避免各处自写排序造成口径分歧。
     */
    fun restore(picked: List<Sentence>): List<Sentence> {
        if (picked.size <= 1) return picked
        return picked.sortedBy { it.start }
    }
}

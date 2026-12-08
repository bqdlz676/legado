package io.legado.app.core.fontfallback.chain

import kotlin.math.abs

// 回退链构建：三级排序键——字重差小者优先 → 同差按 priority 升序 → name 字典序兜底。
// 三级键保证全序，消除并列，避免不稳定排序残留原始顺序。
object FontChainBuilder {

    fun build(candidates: List<FontCandidate>, requiredWeight: Int): List<FontCandidate> {
        // 复制后排序，不改动入参列表，调用方原有顺序不受影响。
        return candidates.sortedWith(
            compareBy(
                { abs(it.weight - requiredWeight) }, // 一级：字重接近度，差值绝对值越小越靠前
                { it.priority },                     // 二级：优先级升序，数值小的优先
                { it.name }                          // 三级：名称字典序兜底，形成全序
            )
        )
    }
}

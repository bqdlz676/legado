package io.legado.app.core.host.permplan.deny

import io.legado.app.core.host.permplan.ask.PermKind

/**
 * 挑中的降级路径结果。
 *
 * @property path 选中的路径。
 * @property fallback `true` 表示该权限类挑不出候选路径，走了「关功能 + 说明」兜底；
 *  `false` 表示从该类候选表里正常挑出。
 */
data class DenyPickResult(
    val path: DenyPath,
    val fallback: Boolean,
)

/**
 * 按权限类与拒绝次数挑降级路径。
 *
 * 为什么拒绝次数参与挑选：第一次被拒先给最轻的退路（缓存 / 手动），再次被拒往更靠后、
 * 更收敛的路径退；候选表为空时不许返回空路径，统一兜底到 [DenyPath.DISABLE_FEATURE]。
 */
object DenyPick {

    /** 每类权限的候选退路，按优先顺序排列；表内顺序即退让顺序。 */
    fun pathsFor(kind: PermKind): List<DenyPath> = when (kind) {
        PermKind.STORAGE -> listOf(DenyPath.USE_CACHE, DenyPath.DISABLE_FEATURE)
        PermKind.NETWORK -> listOf(DenyPath.USE_CACHE, DenyPath.MANUAL_INPUT, DenyPath.DISABLE_FEATURE)
        PermKind.NOTIFICATION -> listOf(DenyPath.DISABLE_FEATURE)
        PermKind.LOCATION -> listOf(DenyPath.MANUAL_INPUT, DenyPath.DISABLE_FEATURE)
        PermKind.MICROPHONE -> listOf(DenyPath.MANUAL_INPUT, DenyPath.DISABLE_FEATURE)
    }

    /**
     * 挑一条路径。
     *
     * @param kind 被拒的权限种类。
     * @param denyCount 拒绝次数（从 1 起算）；≤0 按 1 次处理，越界钳到末位候选。
     */
    fun pick(kind: PermKind, denyCount: Int): DenyPickResult =
        pickFrom(pathsFor(kind), denyCount)

    /**
     * 通用挑选：候选表为空时兜底关功能。拆出纯函数便于单测覆盖「挑不出」分支，
     * 也便于以后新增权限种类时复用同一套挑选规则。
     */
    fun pickFrom(candidates: List<DenyPath>, denyCount: Int): DenyPickResult {
        if (candidates.isEmpty()) {
            return DenyPickResult(DenyPath.DISABLE_FEATURE, fallback = true)
        }
        val index = if (denyCount <= 0) 0 else denyCount - 1
        val clamped = if (index >= candidates.size) candidates.size - 1 else index
        return DenyPickResult(candidates[clamped], fallback = false)
    }
}

package io.legado.app.ui.map.build

/**
 * 单阶段产物：阶段名 + 确定性数值令牌表 + 备注。
 *
 * 数值令牌是该阶段在该种子下的派生结果；纯 Long 便于哈希与跨阶段传递，本件不持有渲染对象。
 */
data class StageArtifact(
    val stage: Stage,
    val tokens: Map<String, Long>,
    val note: String,
) {

    /** 阶段内稳定摘要：令牌按键排序后拼接，避免遍历序影响哈希结果。 */
    fun summary(): String {
        val joined = tokens.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }
        return "${stage.id}::$joined"
    }
}

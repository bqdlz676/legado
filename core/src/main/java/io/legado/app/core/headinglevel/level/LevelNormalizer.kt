package io.legado.app.core.headinglevel.level

// 层级归一：不改标题顺序与偏移，只消除跳级、补齐首节点下限，输出可直接进目录的层级序列
object LevelNormalizer {

    // normalize：一遍遍历完成归一；prev 记录最近一个正文层级，0/-1 不作为基准
    fun normalize(nodes: List<HeadingNode>): List<HeadingNode> {
        var prev: Int? = null // 最近一个已归一的正文章节层级，null 表示尚未出现正文节点
        return nodes.map { node ->
            when {
                node.level == -1 -> {
                    // 未知前缀不臆造：继承前一正层级；前面尚无正文节点时保留 -1 待后续修复
                    val inherited = prev ?: -1
                    node.copy(level = inherited)
                }
                node.level == 0 -> {
                    // 序/楔子/尾声为前置后置，保持 0 且不写入 prev，避免抬高正文层级基准
                    node
                }
                else -> {
                    val settled = if (prev == null) {
                        1 // 首个正文节点提升到一级：目录从一档起排，避免缺卷时章沦为孤立二级
                    } else {
                        // 跳级压缩：超过上一级 +1 时压平到上一级 +1，杜绝一级直接蹦到三级
                        node.level.coerceAtMost(prev + 1).coerceAtLeast(1)
                    }
                    prev = settled
                    node.copy(level = settled)
                }
            }
        }
    }
}

package io.legado.app.core.headinglevel.level

// 层级配额：把目录深度限制在产品可呈现档位内，超出部分压平到上限，避免层级过深压垮目录排版
object LevelQuota {

    // cap：maxLevel 非法（<=0）时按 4 档兜底，与样式表预设档位对齐；0/-1 节点不参与压平
    fun cap(nodes: List<HeadingNode>, maxLevel: Int): List<HeadingNode> {
        val limit = if (maxLevel <= 0) 4 else maxLevel // 兜底档位数，防止 0/负数入参导致全压平
        return nodes.map { node ->
            if (node.level <= 0) node // 前置后置与未知节点保留原状态，不被深度配额改写
            else node.copy(level = node.level.coerceAtMost(limit)) // 超上限压到 limit，下限不动
        }
    }
}

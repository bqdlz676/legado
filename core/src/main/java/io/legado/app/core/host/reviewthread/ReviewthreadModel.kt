package io.legado.app.core.host.reviewthread

/**
 * 楼中楼层级模型（包 · reviewthread）。
 *
 * 解决什么：按回复引用关系（parentId）把扁平帖子列表还原成层级森林，
 * 给出每节点深度、最大深度、折叠阈值之上的折叠标记；宿主只做归约，面板消费快照。
 * 本件纯 JVM 纯数据，不读系统时钟，nowMs 仅由入参透传留痕，可离线单测。
 *
 * 判据对齐：
 * - 根帖 depth=0，回复帖 depth=父级 depth+1（判据①）；
 * - maxDepth 取全部节点深度最大值，空森林为 0（判据②）；
 * - depth > foldThreshold 的节点标记折叠（判据③）；
 * - 引用未知父帖按孤根落位 depth=0，记 orphan（判据④）；
 * - 重复 id 仅保留首条，后续记 duplicate（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 楼层帖输入条目（不可变）。 */
data class ThreadPost(
    val id: String,
    val parentId: String,
    val author: String,
    val text: String,
)

/** 还原后的楼层节点（不可变，外部只读）。 */
data class ThreadNode(
    val id: String,
    val parentId: String,
    val author: String,
    val text: String,
    val depth: Int,
    val folded: Boolean,
    val orphan: Boolean,
)

/**
 * 楼层森林快照（不可变，外部只读）。
 *
 * @property nodes 节点序列，保持输入顺序。
 * @property maxDepth 最大深度；空森林为 0。
 * @property rootCount depth=0 的根节点数。
 * @property foldedCount 被折叠节点数。
 */
data class ThreadForest(
    val nodes: List<ThreadNode>,
    val maxDepth: Int,
    val rootCount: Int,
    val foldedCount: Int,
) {

    companion object {
        /** 空森林：无节点、零深度、零根、零折叠。 */
        val Empty: ThreadForest = ThreadForest(
            nodes = emptyList(),
            maxDepth = 0,
            rootCount = 0,
            foldedCount = 0,
        )
    }
}

/** 楼层事件封闭集合：迁移规则收口在 [ReviewthreadHost]。 */
sealed interface ReviewthreadEvent {

    /** 按引用关系整批还原楼层；foldThreshold 为折叠深度阈值；nowMs 仅留痕。 */
    data class Build(
        val posts: List<ThreadPost>,
        val foldThreshold: Int,
        val nowMs: Long,
    ) : ReviewthreadEvent

    /** 全量复位：清空森林；累计统计不清零。 */
    data object Reset : ReviewthreadEvent
}

/** 楼层处置标记：供观测打点与单测断言。 */
enum class ThreadMark {
    /** 常规还原成功。 */
    PLAIN,

    /** 含孤根或环引用等异常落位。 */
    DEGRADED,

    /** 重复 id 被剔除。 */
    DUPLICATE,

    /** 全量复位。 */
    RESET,
}

/**
 * 宿主显式状态。
 * [Ready] 层级正常；[Degraded] 出现过孤根 / 环 / 重复；[Empty] 尚未建楼；[Failed] 保留供后续扩展。
 */
enum class ReviewthreadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

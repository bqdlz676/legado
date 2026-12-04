package io.legado.app.core.text.layout.outline

/**
 * 层级树标记位：建树、寻路、同名消歧各阶段留下的可回溯痕迹；统计快照按位计数。
 *
 * 为什么用枚举而非散布尔字段：标记种类只增不减，散成布尔会让统计侧每加一类就改节点结构；
 * 枚举集中在册，新增痕迹只动本表。
 */
enum class OutlineFlag {
    /** 空标题等非法条目，不进树。 */
    INVALID,

    /** depth <0 归 0；原始深度不可信时的兜底值。 */
    ASSUMED,

    /** chapterIndex <0，无正文章号（如「附录」），目录项允许存在。 */
    NO_CHAPTER,

    /** parentId 指向不存在的节点，提升为根，整枝不丢。 */
    ORPHAN_NODE,

    /** 父子成环，断环并提升为根。 */
    CYCLE_BROKEN,

    /** 输入节点数为 0。 */
    EMPTY,

    /** 寻路 nodeId 不存在。 */
    MISS,

    /** 路径深度超可注入上限，截断留痕，不静默。 */
    TOO_DEEP,

    /** 根节点路径长度为 1。 */
    ROOT_PATH,

    /** 同名多于一个，靠各自路径区分，不靠名字。 */
    DUPLICATE_TITLE,

    /** 标题在全书唯一。 */
    UNIQUE,

    /** 同父同名，属数据错，必报。 */
    SAME_PARENT_DUP,

    /** 索引条目超上限，仍建完。 */
    OVER_CAP,
}

/**
 * 目录层级树输入条目：解析侧按「卷—篇—章」抽出来的原始记录，本层不解释文本格式。
 *
 * @property nodeId 全书内唯一标识；重复 id 后到者覆盖登记表（输入侧应先消歧）。
 * @property parentId 父节点 id；null 或空白表示根。
 * @property depth 原始层级深度；<0 在建树时归 0 并标 [OutlineFlag.ASSUMED]。
 * @property title 标题正文；空白判 invalid 跳过，不进树。
 * @property chapterIndex 正文章号；<0 标 [OutlineFlag.NO_CHAPTER]。
 */
data class OutlineInput(
    val nodeId: String,
    val parentId: String?,
    val depth: Int,
    val title: String,
    val chapterIndex: Int,
)

/**
 * 建树后的层级节点；children 不可变——树一次性构好，折叠与展开只做只读遍历。
 *
 * @property parentId 解析后的父 id；null 表示根（含孤儿提升、断环提升）。
 * @property flags 本节点携带的标记位集合；空集表示无异常痕迹。
 * @property children 下级节点；空表表示叶子。
 */
data class OutlineNode(
    val nodeId: String,
    val parentId: String?,
    val depth: Int,
    val title: String,
    val chapterIndex: Int,
    val flags: Set<OutlineFlag> = emptySet(),
    val children: List<OutlineNode> = emptyList(),
) {
    /** 后代节点总数（不含自身）；空 children 递归出 0，不抛空指针。 */
    val descendantCount: Int
        get() = children.sumOf { 1 + it.descendantCount }
}

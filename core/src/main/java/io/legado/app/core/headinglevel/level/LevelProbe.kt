package io.legado.app.core.headinglevel.level

// 层级探测：纯函数依据标题开头关键词归类，无 IO/时钟/随机依赖，结果可复现可单测
object LevelProbe {

    // 前置/后置标签：序、楔子、尾声不参与正文层级排序，统一记 0，目录阶段可单独成组
    private val frontBack = listOf("楔子", "尾声", "序")

    // 一级：卷、部是书内最高层级，先于章回判定，避免被下位词前缀吞掉
    private val levelOne = listOf("卷", "部")

    // 二级：章、回为常见正文章节单位，粒度次于卷部
    private val levelTwo = listOf("章", "回")

    // 三级：节隶属于章，是四类关键词中最细的粒度
    private val levelThree = listOf("节")

    // 「第X 卷/部/章/回/节」序数式标题：X 为中文数字 / 阿拉伯数字，单位在第字之后
    private val ordinalTitle = Regex("""第[一二三四五六七八九十百零〇0-9]+(?<unit>卷|部|章|回|节)""")

    // probe：返回 0/1/2/3；前缀无法识别时回 -1，交由归一阶段继承前值，不臆造层级
    fun probe(rawTitle: String): Int {
        val title = rawTitle.trimStart() // 去掉前导空白，保证前缀对齐正文起点
        if (title.isEmpty()) return -1   // 空串无关键词可匹配，按未知处理

        for (kw in frontBack) if (title.startsWith(kw)) return 0

        ordinalTitle.find(title)?.let { match ->
            return when (match.groups["unit"]?.value) {
                "卷", "部" -> 1
                "章", "回" -> 2
                "节" -> 3
                else -> -1
            }
        }

        for (kw in levelOne) if (title.startsWith(kw)) return 1
        for (kw in levelTwo) if (title.startsWith(kw)) return 2
        for (kw in levelThree) if (title.startsWith(kw)) return 3
        return -1
    }
}

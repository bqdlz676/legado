package io.legado.app.ui.map.sandbox

/**
 * 识别输入（纯 JVM）。刻意不吃 `Book` 对象：沙盘层不该依赖阅读页实体，
 * 只收四个字段，单测里直接构造，接线上由调用方从 Book 里取。
 *
 * manualKey 对应 `Book.variable` 里的手动覆盖（如 `sandbox_book=honglou`），零数据库迁移。
 */
data class BookIdentityInput(
    val name: String,
    val author: String = "",
    val description: String = "",
    val manualKey: String? = null,
)

/**
 * 四部名著的书籍识别与专项键判定（纯 JVM）。
 *
 * 为什么单独成类：识别规则要能被单测逐级打靶，塞进 UI 就只剩「有没有键」这一种可观测结果，
 * 判错也无法定位是哪一级判错。规格出处：`docs/规格-名著沙盘空间-v2.md` §六。
 *
 * 判定顺序（写死，改顺序会改变结果语义）：
 * 1. `manualKey` 合法即返回——手动覆盖优先于一切，包括排除词（用户明确指定就该生效）；
 * 2. L1 归一后与别名全等——精确命中不受排除词影响，否则「三国志通俗演义」会被「三国志」误杀；
 * 3. 排除词命中 → 返回 null（研究著作、续书、史书不算原著）；
 * 4. L2 核心词 + 作者双证；
 * 5. L3 简介/标签专名 ≥2 条；
 * 6. 都不中 → null。绝不猜：判不出就不出键，比出错的键便宜。
 */
object SandboxBookIdentity {

    /** 书名归一：去空白、去书名号与常见括注，避免《红楼梦》（程乙本）这类差异导致全等失配。 */
    private val NOISE = Regex("[\\s《》〈〉“”\"'（）()【】\\[\\]]")

    private fun norm(s: String): String = NOISE.replace(s, "")

    /** 合法 bookKey 集合：与本域 assets/sandbox/ 下四份文件名一一对应。 */
    val KEYS: List<String> = listOf("honglou", "sanguo", "xiyou", "shuihu")

    /** 正名 + 别名（归一后比较）。 */
    private val ALIASES: Map<String, List<String>> = mapOf(
        "honglou" to listOf("红楼梦", "石头记", "金陵十二钗", "脂砚斋重评石头记", "程甲本红楼梦", "程乙本红楼梦"),
        "sanguo" to listOf("三国演义", "三国志通俗演义", "三国志演义", "绘图三国演义"),
        "xiyou" to listOf("西游记", "西游释厄传", "西游证道书", "西游记传"),
        "shuihu" to listOf("水浒传", "忠义水浒传", "水浒全传", "忠义水浒全传", "第五才子书水浒传"),
    )

    /** L2 核心词：只取辨识度高、不会与同名词撞车的片段（不用单字）。 */
    private val CORE_WORDS: Map<String, List<String>> = mapOf(
        "honglou" to listOf("红楼", "石头记"),
        "sanguo" to listOf("三国"),
        "xiyou" to listOf("西游"),
        "shuihu" to listOf("水浒"),
    )

    /** L2 作者：至少命中一位（三国、水浒的作者有交叉，各自允许两位）。 */
    private val AUTHORS: Map<String, List<String>> = mapOf(
        "honglou" to listOf("曹雪芹", "高鹗", "脂砚斋"),
        "sanguo" to listOf("罗贯中"),
        "xiyou" to listOf("吴承恩"),
        "shuihu" to listOf("施耐庵", "罗贯中"),
    )

    /**
     * 排除词：研究专著、评点本、续书、同名史书。
     * 「三国志」单独成排除词是安全的——真正的原著《三国志通俗演义》在 L1 就精确命中并提前返回。
     */
    private val EXCLUDES = listOf(
        "红楼梦研究", "红楼梦魇", "红楼梦评论", "红楼梦考证", "红楼梦辨", "石头记索隐",
        "红楼十二层", "红楼梦人物论",
        "三国志", "三国史", "三国演义研究", "三国演义资料",
        "西游记研究", "西游记考证", "西游日记", "西游记漫话",
        "水浒研究", "水浒后传", "水浒续集", "荡寇志", "金圣叹批水浒",
    )

    /** L3 专名：一部书命中 ≥2 个才认，单个专名太容易误判（如简介里提一句「大观园」）。 */
    private val PROPER_NOUNS: Map<String, List<String>> = mapOf(
        "honglou" to listOf("大观园", "贾宝玉", "林黛玉", "薛宝钗", "怡红院", "潇湘馆", "荣国府", "宁国府"),
        "sanguo" to listOf("曹操", "刘备", "孙权", "诸葛亮", "关羽", "张飞", "赤壁", "长坂坡"),
        "xiyou" to listOf("孙悟空", "唐僧", "猪八戒", "沙僧", "花果山", "火焰山", "取经", "灵山"),
        "shuihu" to listOf("宋江", "武松", "林冲", "鲁智深", "梁山泊", "一百单八将", "忠义堂", "晁盖"),
    )

    /** L3 最低专名命中数。 */
    const val L3_MIN_HITS: Int = 2

    /**
     * 判定一部书属于四部中的哪一部。
     * @return bookKey（属于 `KEYS`）或 null（不是名著沙盘的对象）
     */
    fun identify(input: BookIdentityInput): String? {
        // 1. 手动覆盖
        input.manualKey?.trim()?.let { if (it in KEYS) return it }

        val name = norm(input.name)
        if (name.isEmpty()) return null

        // 2. L1 别名全等
        for (key in KEYS) {
            if (ALIASES.getValue(key).any { norm(it) == name }) return key
        }

        // 3. 排除词：全名里含排除词即否（放在 L1 之后，避免误杀带「演义」全称的原著）
        if (EXCLUDES.any { name.contains(norm(it)) }) return null

        // 4. L2 核心词 + 作者双证
        val author = norm(input.author)
        if (author.isNotEmpty()) {
            for (key in KEYS) {
                val hitCore = CORE_WORDS.getValue(key).any { name.contains(it) }
                val hitAuthor = AUTHORS.getValue(key).any { author.contains(it) }
                if (hitCore && hitAuthor) return key
            }
        }

        // 5. L3 简介专名双证
        val desc = norm(input.description)
        if (desc.isNotEmpty()) {
            var best: String? = null
            var bestHits = 0
            for (key in KEYS) {
                val hits = PROPER_NOUNS.getValue(key).count { desc.contains(it) }
                if (hits > bestHits) { bestHits = hits; best = key }
            }
            // 必须唯一且达标：两部并列时（如简介同时提三国与西游人物）不猜
            if (best != null && bestHits >= L3_MIN_HITS) {
                val tied = KEYS.count { PROPER_NOUNS.getValue(it).count { n -> desc.contains(n) } == bestHits }
                if (tied == 1) return best
            }
        }

        return null
    }

    /** 该书是否配有沙盘数据（四部固定为 true；留此判断是为了将来扩到其他书时不必改调用点）。 */
    fun hasSandbox(bookKey: String): Boolean = bookKey in KEYS
}

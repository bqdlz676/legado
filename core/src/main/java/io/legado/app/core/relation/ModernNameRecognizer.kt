package io.legado.app.core.relation

/**
 * D15 现代文人名识别 · 一期内置轻量规则 NER（纯 JVM，离线、无词典外依赖）。
 *
 * 规格依据：路线 §二「分词 + 人名识别两步，一期不引入端到端大模型与第三方 NLP 库；
 * 候选长度沿用古籍层口径 2..5 字；内置姓氏 / 名字字表做后置校验，过滤地名 / 成语 /
 * 普通名词误入」。
 *
 * 一期召回口径（F-73 未裁项，模型来源与人名词表待二期登记）：常见姓氏起手 + 后续 1
 * 个汉字成两字候选，命中停用词表（称谓、亲属通称、普通名词、代词）即剔除；归并不出的
 * 别称单独立条目，不强行张冠李戴。本件只返回命中原形与位区间，不做同名归并、不查档案。
 *
 * 确定性：扫描按字符固定序，命中不回退、不读时钟、不用随机数；同文本两次调用逐位一致。
 */
object ModernNameRecognizer {

    /** 候选长度下限（沿用古籍层 2 字口径）。 */
    private const val MIN_LEN: Int = 2

    /** 候选长度上限：一期只收两字姓名；三字及以上姓名待二期人名词表 / NER（F-73）。 */
    private const val MAX_LEN: Int = 2

    /** 常见现代姓氏（内置兜底子集；完整百家姓 / 复姓表属 F-73，二期补）。 */
    private val SURNAMES = setOf(
        "王", "李", "张", "刘", "陈", "杨", "黄", "赵", "吴", "周",
        "徐", "孙", "马", "朱", "胡", "郭", "何", "林", "罗", "高",
        "郑", "梁", "谢", "宋", "唐", "许", "韩", "冯", "邓", "曹",
        "彭", "曾", "肖", "田", "董", "潘", "袁", "蔡", "蒋", "余",
        "杜", "叶", "程", "苏", "魏", "吕", "丁", "任", "沈", "姚",
        "卢", "姜", "崔", "钟", "谭", "陆", "汪", "范", "金", "石",
        "廖", "贾", "夏", "韦", "方", "白", "邹", "孟", "熊", "秦",
        "邱", "江", "尹", "薛", "闫", "段", "雷", "侯", "龙", "史",
        "陶", "黎", "贺", "顾", "毛", "郝", "龚", "邵", "万", "钱",
        "严", "武", "戴", "莫", "孔", "向", "汤",
    )

    /** 停用词：称谓 / 亲属通称 / 代词 / 普通名词，不作为人名候选。 */
    private val STOPWORDS = setOf(
        "先生", "小姐", "夫人", "太太", "老师", "同学", "朋友",
        "自己", "大家", "我们", "他们", "她们", "咱们", "什么",
        "时候", "事情", "地方", "名字", "人们", "这个", "那个",
        "一天", "心里", "眼里", "父亲", "母亲", "儿子", "女儿",
        "兄弟", "姐妹", "丈夫", "妻子", "爷爷", "奶奶", "故事",
    )

    /** 称谓后缀：候选以此结尾时剔除（如「王先生」不算人名原形）。 */
    private val HONORIFIC_SUFFIXES = listOf("先生", "小姐", "夫人", "太太", "老师")

    /** 名字位禁用字：动词 / 虚词 / 代词 / 数量指示，避免姓氏后贪吃到整句。 */
    private val GIVEN_FORBIDDEN = setOf(
        '救', '护', '陪', '送', '走', '说', '看', '听', '喝', '坐', '站', '跑', '哭', '笑',
        '想', '知', '见', '来', '去', '进', '出', '上', '下', '回', '过', '到', '被', '把',
        '让', '向', '从', '在', '和', '与', '跟', '同', '又', '也', '都', '就', '才', '已',
        '正', '很', '太', '最', '不', '没', '一', '二', '三', '这', '那', '你', '我', '他',
        '她', '它', '们', '之', '其', '于', '而', '则', '者', '了', '着', '过', '地', '得',
        // 称谓前缀 / 后缀字：避免「王先生」被切成「王先」这类假人名。
        '先', '老', '夫', '师', '小', '姐',
    )

    /** 一条人名命中：原形名 + 半开区间 [start, end)。 */
    data class NameHit(
        val name: String,
        val start: Int,
        val end: Int,
    )

    /**
     * 扫描全文本，返回去重前的命中清单（按出现位置升序）；重叠区间以先命中者为准。
     */
    fun findNames(text: String): List<NameHit> {
        if (text.length < MIN_LEN) return emptyList()
        val hits = ArrayList<NameHit>(8)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch.toString() !in SURNAMES || !isCjk(ch)) {
                i++
                continue
            }
            val hit = matchCandidate(text, i)
            if (hit == null) {
                i++
            } else {
                hits.add(hit)
                i = hit.end
            }
        }
        return hits
    }

    /** 从位置 [start) 起取姓氏 + 后续 1 个汉字；命中停用词 / 禁用字回退 null。 */
    private fun matchCandidate(text: String, start: Int): NameHit? {
        var end = (start + MAX_LEN).coerceAtMost(text.length)
        while (end - start >= MIN_LEN) {
            val candidate = text.substring(start, end)
            val givenCharsAllowed = candidate.drop(1).all { it !in GIVEN_FORBIDDEN }
            if (isAllCjk(candidate) && candidate !in STOPWORDS && givenCharsAllowed &&
                HONORIFIC_SUFFIXES.none { candidate.endsWith(it) }
            ) {
                return NameHit(candidate, start, end)
            }
            end--
        }
        return null
    }

    private fun isCjk(c: Char): Boolean = c.code in 0x4E00..0x9FFF

    private fun isAllCjk(s: String): Boolean = s.all { isCjk(it) }
}

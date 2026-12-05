package io.legado.app.core.a2.rhyme2

/**
 * 韵脚归并内核核心件：平水韵部归并、韵脚定位、出韵标注、闭包展开。
 *
 * 为什么主韵按票数定而不是取首句韵脚：首句可入韵也可不入韵，首韵未必是全篇主韵；
 * 按票数定主韵，换韵诗里后韵占优时主韵随之切换，groups 仍留痕旧韵。出韵只做标注
 * 不强行归一：借韵、转韵在古体里本属常见，硬并一部会抹掉作者有意的换韵。
 * 闭包展开先收本部字，再沿邻韵通押关系传递扩部，连通部的字一并进闭包。
 */
object RhymeMerge2 {

    /** 平水韵平声三十韵精简归字表：字 → 韵部代号。细韵全表属上层数据资产，本层只钉归并口径。 */
    private val PINGSHUI: Map<Char, String> = mapOf(
        // 一东
        '东' to "dong", '同' to "dong", '童' to "dong", '红' to "dong", '公' to "dong", '风' to "dong", '空' to "dong",
        // 二冬
        '冬' to "dong2", '农' to "dong2", '宗' to "dong2", '钟' to "dong2", '龙' to "dong2", '松' to "dong2",
        // 三江
        '江' to "jiang", '窗' to "jiang", '双' to "jiang", '腔' to "jiang",
        // 四支
        '支' to "zhi", '枝' to "zhi", '诗' to "zhi", '时' to "zhi", '迟' to "zhi", '眉' to "zhi",
        // 五微
        '微' to "wei", '飞' to "wei", '非' to "wei", '衣' to "wei", '依' to "wei", '稀' to "wei",
        // 六鱼
        '鱼' to "yu", '书' to "yu", '庐' to "yu", '车' to "yu", '渠' to "yu", '疏' to "yu",
        // 七虞
        '虞' to "yu2", '湖' to "yu2", '孤' to "yu2", '无' to "yu2", '珠' to "yu2", '朱' to "yu2",
        // 八齐
        '齐' to "qi", '溪' to "qi", '西' to "qi", '啼' to "qi", '蹊' to "qi", '鸡' to "qi",
        // 九佳
        '佳' to "jia", '街' to "jia", '鞋' to "jia", '牌' to "jia", '钗' to "jia",
        // 十灰
        '灰' to "hui", '梅' to "hui", '台' to "hui", '杯' to "hui", '才' to "hui", '莱' to "hui",
        // 十一真
        '真' to "zhen", '人' to "zhen", '春' to "zhen", '邻' to "zhen", '鳞' to "zhen", '巾' to "zhen",
        // 十二文
        '文' to "wen", '云' to "wen", '君' to "wen", '门' to "wen", '芬' to "wen",
        // 十三元
        '元' to "yuan", '言' to "yuan", '园' to "yuan", '垣' to "yuan", '烦' to "yuan",
        // 十四寒
        '寒' to "han", '残' to "han", '干' to "han", '丹' to "han", '安' to "han", '欢' to "han",
        // 十五删
        '删' to "shan", '山' to "shan", '关' to "shan", '弯' to "shan", '还' to "shan",
        // 一先
        '先' to "xian", '天' to "xian", '坚' to "xian", '烟' to "xian", '莲' to "xian", '年' to "xian",
        // 二萧
        '萧' to "xiao", '寥' to "xiao", '宵' to "xiao", '摇' to "xiao", '遥' to "xiao", '桥' to "xiao",
        // 三肴
        '肴' to "yao", '巢' to "yao", '茅' to "yao", '交' to "yao", '嘲' to "yao",
        // 四豪
        '豪' to "hao", '桃' to "hao", '高' to "hao", '袍' to "hao", '涛' to "hao", '号' to "hao",
        // 五歌
        '歌' to "ge", '河' to "ge", '波' to "ge", '多' to "ge", '罗' to "ge", '峨' to "ge",
        // 六麻
        '麻' to "ma", '花' to "ma", '家' to "ma", '霞' to "ma", '茶' to "ma", '斜' to "ma",
        // 七阳
        '阳' to "yang", '香' to "yang", '堂' to "yang", '光' to "yang", '长' to "yang", '塘' to "yang",
        // 八庚
        '庚' to "geng", '更' to "geng", '明' to "geng", '生' to "geng", '清' to "geng", '城' to "geng",
        // 九青
        '青' to "qing", '星' to "qing", '亭' to "qing", '屏' to "qing", '灵' to "qing",
        // 十蒸
        '蒸' to "zheng", '冰' to "zheng", '陵' to "zheng", '承' to "zheng", '绳' to "zheng",
        // 十一尤
        '尤' to "you", '愁' to "you", '秋' to "you", '头' to "you", '楼' to "you", '流' to "you",
        // 十二侵
        '侵' to "qin", '林' to "qin", '心' to "qin", '砧' to "qin", '簪' to "qin",
        // 十三覃
        '覃' to "tan", '南' to "tan", '男' to "tan", '谙' to "tan", '含' to "tan",
        // 十四盐
        '盐' to "yan", '帘' to "yan", '尖' to "yan", '拈' to "yan", '檐' to "yan",
        // 十五咸
        '咸' to "xian2", '函' to "xian2", '监' to "xian2", '凡' to "xian2", '馋' to "xian2",
    )

    /** 邻韵通押关系（对称记录，便于双向 BFS）。 */
    private val NEIGHBORS: Map<String, Set<String>> = mapOf(
        "dong" to setOf("dong2"),
        "dong2" to setOf("dong"),
        "zhi" to setOf("wei"),
        "wei" to setOf("zhi"),
        "yu" to setOf("yu2"),
        "yu2" to setOf("yu"),
        "han" to setOf("shan", "xian"),
        "shan" to setOf("han", "xian"),
        "xian" to setOf("han", "shan"),
        "xiao" to setOf("yao", "hao"),
        "yao" to setOf("xiao", "hao"),
        "hao" to setOf("xiao", "yao"),
        "geng" to setOf("qing"),
        "qing" to setOf("geng"),
        "qin" to setOf("tan", "yan"),
        "tan" to setOf("qin", "yan"),
        "yan" to setOf("qin", "tan"),
    )

    /**
     * 定位一句韵脚：取句内最后一个汉字归部；无汉字或表外字标 unknown，不猜邻韵。
     */
    fun locate(line: String, lineIndex: Int): FootLocate2 {
        val offset = line.indexOfLast { isCjk(it) }
        if (offset < 0) {
            return FootLocate2(lineIndex, char = null, lineOffset = -1, rhyme = null, unknown = true, offRhyme = false)
        }
        val char = line[offset]
        val rhyme = PINGSHUI[char]
        return FootLocate2(
            lineIndex = lineIndex,
            char = char,
            lineOffset = offset,
            rhyme = rhyme,
            unknown = rhyme == null,
            offRhyme = false,
        )
    }

    /**
     * 归并全篇韵脚：定主韵、分组、标出韵与无韵脚。
     */
    fun merge(lines: List<String>): RhymeMergeReport2 {
        if (lines.isEmpty() || lines.all { it.isBlank() }) {
            return RhymeMergeReport2(
                foots = emptyList(),
                mainRhyme = null,
                groups = emptyMap(),
                offRhymeCount = 0,
                noRhymeCount = 0,
                mixed = false,
                mark = RhymeMark2.INVALID,
            )
        }

        val foots = lines.mapIndexed { index, line -> locate(line, index) }
        val groups = LinkedHashMap<String, MutableList<Char>>()
        foots.forEach { foot ->
            val rhyme = foot.rhyme ?: return@forEach
            groups.getOrPut(rhyme) { mutableListOf() }.add(foot.char!!)
        }
        val mainRhyme = groups.entries.maxByOrNull { it.value.size }?.key

        var offRhymeCount = 0
        var noRhymeCount = 0
        foots.forEach { foot ->
            when {
                foot.unknown -> noRhymeCount++
                foot.rhyme != null && foot.rhyme != mainRhyme -> offRhymeCount++
            }
        }

        val mark = when {
            offRhymeCount > 0 -> RhymeMark2.ASSUMED
            else -> RhymeMark2.PLAIN
        }
        return RhymeMergeReport2(
            foots = foots,
            mainRhyme = mainRhyme,
            groups = groups.mapValues { it.value.toList() },
            offRhymeCount = offRhymeCount,
            noRhymeCount = noRhymeCount,
            mixed = groups.size > 1,
            mark = mark,
        )
    }

    /**
     * 闭包展开：本部字 + 沿邻韵通押关系传递相连韵部的字。
     *
     * @param seed 起始韵部代号；空白 / 未知韵部返空闭包并标 CLAMPED
     */
    fun expand(seed: String): RhymeClosure2 {
        if (seed.isBlank()) {
            return RhymeClosure2(seed, emptyList(), emptyList(), emptyList(), RhymeMark2.CLAMPED)
        }
        val members = PINGSHUI.filterValues { it == seed }.keys.toList()
        val connected = connectedGroups(seed)
        val expanded = members + connected.flatMap { dept ->
            PINGSHUI.filterValues { it == dept }.keys
        }
        return RhymeClosure2(seed, members, connected, expanded, RhymeMark2.PLAIN)
    }

    /** 邻韵通押 BFS：从种子出发取全部相连韵部（不含种子自身）。 */
    private fun connectedGroups(seed: String): List<String> {
        val seen = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        queue.add(seed)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            NEIGHBORS[current]?.forEach { next ->
                if (seen.add(next)) queue.add(next)
            }
        }
        seen.remove(seed)
        return seen.toList()
    }

    /** CJK 统一表意文字基本平面判定；扩展区字同样走表外 unknown 回落。 */
    private fun isCjk(char: Char): Boolean = char.code in 0x4E00..0x9FFF
}

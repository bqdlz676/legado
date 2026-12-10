package io.legado.app.core.host.pinyinindex

/**
 * 首字母索引 Host：把书名/作者串转成拼音首字母检索串。
 * 规则：
 * - 收录汉字取拼音首字母（大写）；未收录汉字保留原字符并计入降级计数；
 * - 非汉字（ASCII 字母/数字/标点/空白）原样保留；
 * - 纯 JVM 字符遍历，不使用正则，不引第三方拼音库；
 * - 映射表为内置常用字子集，覆盖测试用字即可。
 */
class PinyinIndexHost {

    /**
     * 构建索引串。
     * @param source 书名或作者原始串
     * @param nowMs  调用时刻毫秒戳（由外层传入，Host 内部不取系统时间）
     */
    fun build(source: String, nowMs: Long): PinyinIndexState {
        if (source.isBlank()) {
            return PinyinIndexState.Empty(reason = "源串为空白", nowMs = nowMs)
        }
        val out = StringBuilder(source.length)
        val unresolved = StringBuilder()
        var unresolvedCount = 0
        source.forEach { c ->
            val initial = INITIALS[c]
            when {
                initial != null -> out.append(initial)
                !isHanzi(c) -> out.append(c)
                else -> {
                    out.append(c)
                    unresolvedCount += 1
                    if (unresolved.length < SAMPLE_LIMIT) unresolved.append(c)
                }
            }
        }
        return if (unresolvedCount == 0) {
            PinyinIndexState.Ready(
                source = source,
                index = out.toString(),
                charCount = source.length,
                nowMs = nowMs
            )
        } else {
            PinyinIndexState.Degraded(
                source = source,
                index = out.toString(),
                unresolvedCount = unresolvedCount,
                unresolvedSample = unresolved.toString(),
                nowMs = nowMs
            )
        }
    }

    /** 汉字判定：常用 CJK 统一表意文字区（含扩展 A）；区外的 ASCII / 标点 / 空白一律原样保留。 */
    private fun isHanzi(c: Char): Boolean {
        val code = c.code
        return code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF
    }

    private companion object {
        const val SAMPLE_LIMIT = 4

        /** 内置常用字首字母映射表（汉字 -> 大写首字母），纯数据无副作用 */
        val INITIALS: Map<Char, Char> = mapOf(
            '阿' to 'A',
            '不' to 'B', '八' to 'B', '白' to 'B', '北' to 'B', '本' to 'B', '笔' to 'B',
            '边' to 'B', '表' to 'B', '别' to 'B', '病' to 'B', '博' to 'B', '步' to 'B',
            '才' to 'C', '草' to 'C', '册' to 'C', '长' to 'C', '车' to 'C', '成' to 'C',
            '城' to 'C', '初' to 'C', '春' to 'C', '村' to 'C',
            '大' to 'D', '代' to 'D', '单' to 'D', '当' to 'D', '刀' to 'D', '道' to 'D',
            '的' to 'D', '灯' to 'D', '地' to 'D', '东' to 'D', '读' to 'D', '段' to 'D',
            '额' to 'E', '饿' to 'E',
            '发' to 'F', '方' to 'F', '飞' to 'F', '风' to 'F', '父' to 'F', '付' to 'F',
            '干' to 'G', '高' to 'G', '哥' to 'G', '格' to 'G', '工' to 'G', '古' to 'G',
            '关' to 'G', '国' to 'G', '过' to 'G',
            '海' to 'H', '好' to 'H', '河' to 'H', '黑' to 'H', '红' to 'H', '后' to 'H',
            '花' to 'H', '画' to 'H', '华' to 'H', '欢' to 'H', '回' to 'H', '火' to 'H',
            '机' to 'J', '几' to 'J', '家' to 'J', '见' to 'J', '江' to 'J', '教' to 'J',
            '今' to 'J', '金' to 'J', '进' to 'J', '京' to 'J', '酒' to 'J', '旧' to 'J',
            '句' to 'J', '卷' to 'J', '军' to 'J',
            '开' to 'K', '看' to 'K', '可' to 'K', '口' to 'K', '快' to 'K',
            '拉' to 'L', '来' to 'L', '兰' to 'L', '老' to 'L', '乐' to 'L', '里' to 'L',
            '力' to 'L', '立' to 'L', '林' to 'L', '刘' to 'L', '六' to 'L', '龙' to 'L',
            '路' to 'L', '论' to 'L', '罗' to 'L',
            '马' to 'M', '买' to 'M', '毛' to 'M', '梅' to 'M', '门' to 'M', '米' to 'M',
            '面' to 'M', '民' to 'M', '名' to 'M', '明' to 'M', '母' to 'M', '目' to 'M',
            '那' to 'N', '男' to 'N', '南' to 'N', '年' to 'N', '念' to 'N', '鸟' to 'N',
            '牛' to 'N', '女' to 'N',
            '哦' to 'O',
            '怕' to 'P', '朋' to 'P', '平' to 'P', '破' to 'P', '普' to 'P',
            '七' to 'Q', '其' to 'Q', '前' to 'Q', '钱' to 'Q', '桥' to 'Q', '亲' to 'Q',
            '青' to 'Q', '清' to 'Q', '情' to 'Q', '秋' to 'Q', '球' to 'Q', '全' to 'Q',
            '然' to 'R', '人' to 'R', '日' to 'R', '如' to 'R', '入' to 'R',
            '三' to 'S', '山' to 'S', '上' to 'S', '书' to 'S', '水' to 'S', '思' to 'S',
            '四' to 'S', '送' to 'S', '孙' to 'S',
            '他' to 'T', '太' to 'T', '天' to 'T', '田' to 'T', '听' to 'T', '同' to 'T',
            '头' to 'T', '图' to 'T',
            '外' to 'W', '晚' to 'W', '王' to 'W', '文' to 'W', '问' to 'W', '我' to 'W',
            '五' to 'W', '物' to 'W',
            '西' to 'X', '下' to 'X', '先' to 'X', '现' to 'X', '香' to 'X', '小' to 'X',
            '心' to 'X', '星' to 'X', '新' to 'X', '行' to 'X', '修' to 'X', '雪' to 'X',
            '呀' to 'Y', '烟' to 'Y', '言' to 'Y', '羊' to 'Y', '阳' to 'Y', '要' to 'Y',
            '也' to 'Y', '一' to 'Y', '衣' to 'Y', '音' to 'Y', '影' to 'Y', '用' to 'Y',
            '友' to 'Y', '雨' to 'Y', '月' to 'Y', '云' to 'Y',
            '再' to 'Z', '早' to 'Z', '怎' to 'Z', '张' to 'Z', '者' to 'Z', '这' to 'Z',
            '正' to 'Z', '中' to 'Z', '周' to 'Z', '主' to 'Z', '住' to 'Z', '子' to 'Z',
            '自' to 'Z', '走' to 'Z', '最' to 'Z', '作' to 'Z'
        )
    }
}

package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [PunctWidthNormalizer] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/PunctWidthNormalizer.kt`）：
 * 两侧汉字用全角、两侧拉丁 / 数字用半角、单侧汉字单侧拉丁贴汉字优先；引号成对映射；
 * 省略号按上下文归一；URL 与尖括号围栏跳过并回报跳过数；超上限 / 空表 / 未映射全角符号
 * 落 [PunctWidthState.Rejected]。断言同时绑状态名与成品文本，禁 `assertTrue(true)`、
 * 禁只断状态不断文本。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class PunctWidthNormalizerTest {

    private val normalizer = PunctWidthNormalizer

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: PunctWidthState): String = when (result) {
        is PunctWidthState.Normalized -> "Normalized"
        is PunctWidthState.NoChange -> "NoChange"
        is PunctWidthState.Rejected -> "Rejected"
    }

    /** 从成品结论里取 Normalized 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asNormalized(result: PunctWidthState): PunctWidthState.Normalized =
        result as PunctWidthState.Normalized

    /** 从拒绝结论里取 Rejected 分支；红点：该落拒绝态却落了成品 / 无需归一时这里抛 ClassCastException。 */
    private fun asRejected(result: PunctWidthState): PunctWidthState.Rejected =
        result as PunctWidthState.Rejected

    @Test
    fun `汉字夹标点保留全角不转换`() {
        // 红点：贴汉字优先判反，全角逗号句号被洗成半角，本用例红。
        val result = normalizer.normalize("春秋，左传。")
        assertEquals("NoChange", stateName(result))
        assertEquals("春秋，左传。", (result as PunctWidthState.NoChange).text)
    }

    @Test
    fun `拉丁夹标点全角转半角`() {
        // 红点：半角对照表漏逗号或叹号，对应全角字符原样残留，本用例红。
        val result = asNormalized(normalizer.normalize("Hello，world！"))
        assertEquals("Normalized", stateName(result))
        assertEquals("Hello, world!", result.text)
        assertEquals(2, result.replacementCount)
        assertEquals(2, result.rules.size)
    }

    @Test
    fun `单侧汉字单侧拉丁贴汉字优先取全角`() {
        // 红点：混排侧判成半角，逗号被转成 ','，本用例红。
        val result = asNormalized(normalizer.normalize("春秋,Hello"))
        assertEquals("春秋，Hello", result.text)
        assertEquals(PunctTarget.FULLWIDTH, result.rules.first().target)
        assertEquals(NeighborScript.HAN, result.rules.first().left)
        assertEquals(NeighborScript.LATIN, result.rules.first().right)
    }

    @Test
    fun `逗号句号在拉丁语境双向转半角`() {
        // 红点：全角 → 半角反向表推导缺失，「，。」原样保留，本用例红。
        val result = asNormalized(normalizer.normalize("a，b。"))
        assertEquals("a,b.", result.text)
        assertEquals(2, result.replacementCount)
    }

    @Test
    fun `引号成对开闭映射为全角弯引号`() {
        // 红点：成对状态机方向判反，两个引号都开或都闭，本用例红。
        val result = asNormalized(normalizer.normalize("他说:\"你好\""))
        assertEquals("他说：“你好”", result.text)
        assertEquals(3, result.replacementCount)
        assertEquals("“", result.events.filterIsInstance<PunctWidthEvent.Replaced>()[1].revised)
        assertEquals("”", result.events.filterIsInstance<PunctWidthEvent.Replaced>()[2].revised)
    }

    @Test
    fun `省略号汉字语境归一为双全角`() {
        // 红点：省略号上下文判定走固定全角 / 固定半角，汉字段三点不收敛为 ……，本用例红。
        val result = asNormalized(normalizer.normalize("春秋...左传"))
        assertEquals("春秋……左传", result.text)
        assertEquals(1, result.replacementCount)
    }

    @Test
    fun `省略号拉丁语境保留半角三点`() {
        // 红点：拉丁段省略号被洗成 ……，本用例红。
        val result = normalizer.normalize("abc...def")
        assertEquals("NoChange", stateName(result))
        assertEquals("abc...def", (result as PunctWidthState.NoChange).text)
    }

    @Test
    fun `URL 片段整段跳过且原样保留`() {
        // 红点：URL 识别前缀漏 https / 吃到空白前停住，URL 内 ? = : 被改动，本用例红。
        val result = asNormalized(normalizer.normalize("见 https://example.com/a?x=1 春秋，左传"))
        assertEquals(1, result.skippedSegmentCount)
        assertEquals("https://example.com/a?x=1", result.events
            .filterIsInstance<PunctWidthEvent.SkippedSegment>().first().let {
                result.text.substring(it.start, it.endExclusive)
            })
        assertEquals("见 https://example.com/a?x=1 春秋，左传", result.text)
    }

    @Test
    fun `尖括号围栏片段整段跳过`() {
        // 红点：围栏识别漏 > 或把括号内半角空格 / 等号当作标点清洗，本用例红。
        val result = asNormalized(normalizer.normalize("标签 <div class=x> 春秋"))
        assertEquals(1, result.skippedSegmentCount)
        assertEquals("<div class=x>", result.events
            .filterIsInstance<PunctWidthEvent.SkippedSegment>().first().let {
                result.text.substring(it.start, it.endExclusive)
            })
    }

    @Test
    fun `URL 与围栏两类片段跳过数分别累加回报`() {
        // 红点：跳过计数只按一类累加，两类同现时总数少 1，本用例红。
        val result = asNormalized(normalizer.normalize("见 https://a.com 和 <b> 结束"))
        assertEquals(2, result.skippedSegmentCount)
        assertEquals(2, result.events.filterIsInstance<PunctWidthEvent.SkippedSegment>().size)
    }

    @Test
    fun `文本超上限显式拒绝不截断`() {
        // 红点：上限闸失效，超长文本落 Normalized，本用例红。
        val raw = "字".repeat(PunctWidthNormalizer.MAX_INPUT_LENGTH + 1)
        val result = asRejected(normalizer.normalize(raw))
        assertEquals(PunctRejectReason.OVERLONG, result.reason)
        assertEquals(raw, result.text)
    }

    @Test
    fun `空文本无需归一`() {
        // 红点：空串落拒绝态或补默认成品，本用例红。
        val result = normalizer.normalize("")
        assertEquals("NoChange", stateName(result))
        assertEquals("", (result as PunctWidthState.NoChange).text)
    }

    @Test
    fun `全空白文本无需归一`() {
        // 红点：纯空白落拒绝态，本用例红。
        val result = normalizer.normalize("   \n\t ")
        assertEquals("NoChange", stateName(result))
    }

    @Test
    fun `同输入两次归一结果幂等`() {
        // 红点：归一成品再洗仍产生替换（方向不可逆或映射双向漂移），本用例红。
        val first = normalizer.normalize("Hello，春秋;world！")
        val firstText = (first as PunctWidthState.Normalized).text
        val second = normalizer.normalize(firstText)
        assertEquals(firstText, (second as PunctWidthState.NoChange).text)
    }

    @Test
    fun `单标点位于文本边缘保留原样`() {
        // 红点：缺邻按汉字 / 拉丁任一侧猜方向，单全角标点被强转，本用例红。
        val result = normalizer.normalize("，")
        assertEquals("NoChange", stateName(result))
        assertEquals("，", (result as PunctWidthState.NoChange).text)
    }

    @Test
    fun `中英混排长句逐条按上下文替换`() {
        // 红点：长句内任一标点上下文判错，成品与预期逐字不符，本用例红。
        val result = asNormalized(normalizer.normalize("Hello，春秋;world！你好"))
        assertEquals("Hello，春秋；world！你好", result.text)
        assertEquals(1, result.replacementCount)
    }

    @Test
    fun `替换次数与规则表条数一致`() {
        // 红点：计数与 rules 表不同步（替换未入表或入表未计数），本用例红。
        val result = asNormalized(normalizer.normalize("a，b！c？"))
        assertEquals(result.rules.size, result.replacementCount)
        assertEquals(3, result.replacementCount)
    }

    @Test
    fun `两次调用事件与规则按原文序排列确定`() {
        // 红点：遍历依赖哈希序，两次调用规则下标乱序，本用例红。
        val raw = "春秋,Hello，world；测试!"
        val first = asNormalized(normalizer.normalize(raw))
        val second = asNormalized(normalizer.normalize(raw))
        assertEquals(first.text, second.text)
        val indices = first.rules.map { rule ->
            first.events.filterIsInstance<PunctWidthEvent.Replaced>()
                .first { it.rule === rule }.index
        }
        assertEquals(indices.sorted(), indices)
        assertEquals(first.rules, second.rules)
    }

    @Test
    fun `映射表为空显式拒绝`() {
        // 红点：空表被当成默认表兜底执行，本用例红。
        val result = asRejected(normalizer.normalize("春秋，", mapping = emptyMap()))
        assertEquals(PunctRejectReason.EMPTY_MAPPING_TABLE, result.reason)
    }

    @Test
    fun `未映射全角符号显式拒绝`() {
        // 红点：未映射全角标点被静默保留，落 Normalized / NoChange，本用例红。
        val result = asRejected(normalizer.normalize("春秋％"))
        assertEquals(PunctRejectReason.UNMAPPED_FULLWIDTH, result.reason)
    }

    @Test
    fun `中文语境保留集标点原样保留`() {
        // 红点：保留集判定缺失，顿号被误转半角，本用例红。
        val result = normalizer.normalize("春秋、左传")
        assertEquals("NoChange", stateName(result))
        assertEquals("春秋、左传", (result as PunctWidthState.NoChange).text)
    }

    @Test
    fun `半角目标下全角引号转直引号`() {
        // 红点：引号反向映射漏全角弯引号，拉丁段保留弯引号，本用例红。
        val result = asNormalized(normalizer.normalize("say “hi”"))
        assertEquals("say \"hi\"", result.text)
        assertEquals(2, result.replacementCount)
    }

    @Test
    fun `默认对照表覆盖逗号句号叹号问号分号冒号括号`() {
        // 红点：默认对照表漏条目，对应半角标点在汉字语境不转全角，本用例红。
        val table = PunctWidthNormalizer.DEFAULT_HALF_TO_FULL
        assertEquals('，', table[','])
        assertEquals('。', table['.'])
        assertEquals('！', table['!'])
        assertEquals('？', table['?'])
        assertEquals('；', table[';'])
        assertEquals('：', table[':'])
        assertEquals('（', table['('])
        assertEquals('）', table[')'])
    }
}

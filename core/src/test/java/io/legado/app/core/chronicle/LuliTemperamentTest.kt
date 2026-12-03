package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.LuliTemperamentContract.Generation
import io.legado.app.core.chronicle.LuliTemperamentContract.LuliOutcome
import io.legado.app.core.chronicle.LuliTemperamentContract.Polarity
import io.legado.app.core.chronicle.LuliTemperamentContract.Tone
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LuliTemperamentContract] 十二律吕 · 三分损益与五音对应单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：律序稳定、先损后益隔八相生、五音正声配属、六律六吕、
 * 归一八度比与音分；每条用例标注「改坏哪条生产规则会让它红」。
 * 比值容差 1e-9，音分容差 0.01；平均律仅作偏差对照，不参与生律。
 */
class LuliTemperamentTest {

    private val ratioDelta = 1e-9
    private val centsDelta = 0.01

    // ---------- 律表完整性与稳定序 ----------

    @Test
    fun `十二律名完整且律序稳定`() {
        // 红点：律名表缺漏 / 顺序被打乱，名序或序号对不上，断言会红。
        val entries = LuliTemperamentContract.Contract.entries()
        assertEquals(12, entries.size)
        assertEquals(LuliTemperamentContract.Contract.ORDERED_NAMES, entries.map { it.name })
        entries.forEachIndexed { i, entry -> assertEquals(i, entry.index) }
    }

    @Test
    fun `黄钟比值为一音分为零`() {
        // 红点：基准律比值被折算偏移，或音分基线不为 0，断言会红。
        val out = LuliTemperamentContract.Contract.byIndex(0) as LuliOutcome.Resolved
        assertEquals("黄钟", out.entry.name)
        assertEquals(1.0, out.entry.ratio, ratioDelta)
        assertEquals(0.0, out.entry.cents, centsDelta)
        assertEquals(0.0, out.entry.avgDeviationCents, centsDelta)
    }

    @Test
    fun `林钟三分损一比值二分之三`() {
        // 红点：损一系数错写成益一，林钟比值不是 3/2，断言会红。
        val out = LuliTemperamentContract.Contract.byName("林钟") as LuliOutcome.Resolved
        assertEquals(1.5, out.entry.ratio, ratioDelta)
        assertEquals("3/2", out.entry.fraction)
        assertEquals(3L, out.entry.numerator)
        assertEquals(2L, out.entry.denominator)
    }

    @Test
    fun `太簇归一八度比八分之九`() {
        // 红点：归八折算漏乘 / 漏除八度，太簇比值偏离 9/8，断言会红。
        val out = LuliTemperamentContract.Contract.byName("太簇") as LuliOutcome.Resolved
        assertEquals(1.125, out.entry.ratio, ratioDelta)
        assertEquals("9/8", out.entry.fraction)
    }

    @Test
    fun `姑洗比值六十四分之八十一`() {
        // 红点：角音律链错位，姑洗比值偏离 81/64，断言会红。
        val out = LuliTemperamentContract.Contract.byName("姑洗") as LuliOutcome.Resolved
        assertEquals(1.265625, out.entry.ratio, ratioDelta)
        assertEquals("81/64", out.entry.fraction)
    }

    @Test
    fun `南吕比值十六分之二十七`() {
        // 红点：羽音律链错位，南吕比值偏离 27/16，断言会红。
        val out = LuliTemperamentContract.Contract.byName("南吕") as LuliOutcome.Resolved
        assertEquals(1.6875, out.entry.ratio, ratioDelta)
        assertEquals("27/16", out.entry.fraction)
    }

    @Test
    fun `仲吕为全表平均律最大偏差`() {
        // 红点：五度圈不闭合位点被改错，最大偏差不落仲吕，或偏差音分数值漂移。
        val (worstName, worstDev) = LuliTemperamentContract.Contract.maxAverageDeviation()
        assertEquals("仲吕", worstName)
        assertEquals(21.505, worstDev, centsDelta)
        val zhonglv = LuliTemperamentContract.Contract.byName("仲吕") as LuliOutcome.Resolved
        assertEquals(1.351524353027, zhonglv.entry.ratio, ratioDelta)
        assertEquals(521.505, zhonglv.entry.cents, centsDelta)
    }

    // ---------- 五音与阴阳 ----------

    @Test
    fun `五音正声配属宫商角徵羽`() {
        // 红点：五音配属错位（如徵羽对调），或备律被硬配五音，断言会红。
        val c = LuliTemperamentContract.Contract
        assertEquals(Tone.GONG, c.byName("黄钟").asResolved().entry.tone)
        assertEquals(Tone.SHANG, c.byName("太簇").asResolved().entry.tone)
        assertEquals(Tone.JUE, c.byName("姑洗").asResolved().entry.tone)
        assertEquals(Tone.ZHI, c.byName("林钟").asResolved().entry.tone)
        assertEquals(Tone.YU, c.byName("南吕").asResolved().entry.tone)
        val backupTone = c.byName("大吕").asResolved().entry.tone
        assertNull(backupTone)
    }

    @Test
    fun `五音反查律条目五行方位齐全`() {
        // 红点：反查表错位，或五行 / 方位字段丢失，断言会红。
        val c = LuliTemperamentContract.Contract
        assertEquals("黄钟", c.toneEntry(Tone.GONG).name)
        // 经 toneEntry 反查条目回读其挂载的 tone 枚举，再取五行 / 方位；
        // 反查表把某律配错音（如徵羽对调）时，条目 tone 随之错位，此处会红。
        assertEquals("土", c.toneEntry(Tone.GONG).tone!!.element)
        assertEquals("中", c.toneEntry(Tone.GONG).tone!!.direction)
        assertEquals("金", c.toneEntry(Tone.SHANG).tone!!.element)
        assertEquals("西", c.toneEntry(Tone.SHANG).tone!!.direction)
        assertEquals("木", c.toneEntry(Tone.JUE).tone!!.element)
        assertEquals("火", c.toneEntry(Tone.ZHI).tone!!.element)
        assertEquals("水", c.toneEntry(Tone.YU).tone!!.element)
    }

    @Test
    fun `六律六吕阴阳各六归属正确`() {
        // 红点：阴阳奇偶位对调，或六律六吕计数不等，断言会红。
        val entries = LuliTemperamentContract.Contract.entries()
        val yang = entries.filter { it.polarity == Polarity.YANG_LV }.map { it.name }
        val yin = entries.filter { it.polarity == Polarity.YIN_LV }.map { it.name }
        assertEquals(6, yang.size)
        assertEquals(6, yin.size)
        assertEquals(listOf("黄钟", "太簇", "姑洗", "蕤宾", "夷则", "无射"), yang)
        assertEquals(listOf("大吕", "夹钟", "仲吕", "林钟", "南吕", "应钟"), yin)
    }

    // ---------- 生律序列与隔八相生 ----------

    @Test
    fun `生律序列按隔八相生先损后益`() {
        // 红点：生律顺位表错位，序列名序或上下生交替被破坏，断言会红。
        val seq = LuliTemperamentContract.Contract.generationSequence()
        assertEquals(
            listOf("黄钟", "林钟", "太簇", "南吕", "姑洗", "应钟", "蕤宾", "大吕", "夷则", "夹钟", "无射", "仲吕"),
            seq.map { it.name },
        )
        assertEquals(Generation.BASE, seq[0].generation)
        assertEquals(Generation.DOWN_SUN, seq[1].generation)
        assertEquals(Generation.UP_YI, seq[2].generation)
        assertEquals(Generation.DOWN_SUN, seq[3].generation)
        assertEquals(Generation.UP_YI, seq[4].generation)
    }

    @Test
    fun `隔八相生下一律黄钟生林钟`() {
        // 红点：相生环接错，黄钟下一律不是林钟，断言会红。
        val out = LuliTemperamentContract.Contract.nextAfter(0) as LuliOutcome.Resolved
        assertEquals("林钟", out.entry.name)
    }

    @Test
    fun `仲吕下一律绕一周回黄钟`() {
        // 红点：满周环接丢失，仲吕下一律未回黄钟，断言会红。
        val zhonglv = LuliTemperamentContract.Contract.byName("仲吕").asResolved().entry
        val out = LuliTemperamentContract.Contract.nextAfter(zhonglv.index) as LuliOutcome.Resolved
        assertEquals("黄钟", out.entry.name)
        assertTrue(out.note.contains("绕一周"))
    }

    // ---------- 序号与律名边界 ----------

    @Test
    fun `律序号零与十一均合法`() {
        // 红点：首尾律位被误判越界，断言会红。
        val c = LuliTemperamentContract.Contract
        assertEquals("黄钟", c.byIndex(0).asResolved().entry.name)
        assertEquals("应钟", c.byIndex(11).asResolved().entry.name)
    }

    @Test
    fun `越界序号负一十二一百落拒绝`() {
        // 红点：越界闸门缺失，-1 / 12 / 100 被就近夹取到默认律而非拒绝，断言会红。
        val c = LuliTemperamentContract.Contract
        assertTrue(c.byIndex(-1) is LuliOutcome.Rejected)
        assertTrue(c.byIndex(12) is LuliOutcome.Rejected)
        assertTrue(c.byIndex(100) is LuliOutcome.Rejected)
    }

    @Test
    fun `律名空串空白与未知名落拒绝`() {
        // 红点：空串放行、未知名被形近猜测，断言会红。
        val c = LuliTemperamentContract.Contract
        assertTrue(c.byName("") is LuliOutcome.Rejected)
        assertTrue(c.byName("   ") is LuliOutcome.Rejected)
        assertTrue(c.byName("清商") is LuliOutcome.Rejected)
    }

    // ---------- 基准频率边界 ----------

    @Test
    fun `基准零负非数无穷均落拒绝`() {
        // 红点：基准合法性闸门缺失，0 / 负 / NaN / 无穷被当作有效基准折算，断言会红。
        val c = LuliTemperamentContract.Contract
        assertTrue(c.byIndex(0, 0.0) is LuliOutcome.Rejected)
        assertTrue(c.byIndex(0, -1.0) is LuliOutcome.Rejected)
        assertTrue(c.byIndex(0, Double.NaN) is LuliOutcome.Rejected)
        assertTrue(c.byIndex(0, Double.POSITIVE_INFINITY) is LuliOutcome.Rejected)
    }

    @Test
    fun `合法基准绝对频率按比折算`() {
        // 红点：绝对频率未乘律比，或基准未透传，林钟 @345Hz 不是 517.5Hz，断言会红。
        val out = LuliTemperamentContract.Contract.byName("林钟", baseHz = 345.0) as LuliOutcome.Resolved
        assertEquals(345.0, out.baseFrequency, ratioDelta)
        assertEquals(517.5, out.absoluteFrequency, ratioDelta)
    }

    @Test
    fun `缺省基准注记相对口径不标定绝对音高`() {
        // 红点：缺省兜底未留痕，或注入基准后仍挂兜底注记，断言会红。
        val fallback = LuliTemperamentContract.Contract.byIndex(0) as LuliOutcome.Resolved
        assertTrue(fallback.note.contains("基准缺省"))
        assertTrue(fallback.note.contains("绝对频率未标定"))
        val injected = LuliTemperamentContract.Contract.byIndex(0, baseHz = 396.0) as LuliOutcome.Resolved
        assertFalse(injected.note.contains("基准缺省"))
    }

    // ---------- 生律步环绕与连续取律 ----------

    @Test
    fun `第十二步以上环绕回指环内位`() {
        // 红点：超十二步被当新律硬生，或环内位映射错，第 12 步不回黄钟，断言会红。
        val c = LuliTemperamentContract.Contract
        val twelfth = c.atGenerationStep(12) as LuliOutcome.Cycled
        assertEquals(12, twelfth.wrappedStep)
        assertEquals("黄钟", twelfth.entry.name)
        val thirteenth = c.atGenerationStep(13) as LuliOutcome.Cycled
        assertEquals("林钟", thirteenth.entry.name)
        assertTrue(thirteenth.note.contains("不闭合"))
    }

    @Test
    fun `负生律步落拒绝`() {
        // 红点：负步号被环绕成末律而非拒绝，断言会红。
        assertTrue(LuliTemperamentContract.Contract.atGenerationStep(-1) is LuliOutcome.Rejected)
    }

    @Test
    fun `连续一万次取律稳定且环内一致`() {
        // 红点：环绕取模不稳（负数 / 大数失配），或压测路径抛异常，断言会红。
        val c = LuliTemperamentContract.Contract
        for (raw in 0 until 10_000) {
            val idx = c.indexCyclic(raw)
            assertTrue(idx in 0..11)
            assertEquals(c.byIndex(idx).asResolved().entry.name, c.entries()[idx].name)
        }
        assertEquals(11, c.indexCyclic(-1))
        assertEquals(0, c.indexCyclic(12))
        assertEquals(4, c.indexCyclic(100))
    }

    // ---------- 与十二平均律对照 ----------

    @Test
    fun `平均律仅作对照不冒充三分损益`() {
        // 红点：生律链被换成平均律等比数列，林钟比值偏离 3/2，对照比与律比混淆，断言会红。
        val c = LuliTemperamentContract.Contract
        val avgG = c.averageTemperamentRatio(7)
        assertEquals(2.0.pow(7.0 / 12), avgG, ratioDelta)
        assertFalse(avgG == c.byName("林钟").asResolved().entry.ratio)
        assertEquals(1.498307076877, avgG, ratioDelta)
    }

    @Test
    fun `全表条目分数口径可回查`() {
        // 红点：分数分子分母与比值不对应，或分数串格式漂移，断言会红。
        val entries = LuliTemperamentContract.Contract.entries()
        val yingzhong = entries.first { it.name == "应钟" }
        assertEquals(243L, yingzhong.numerator)
        assertEquals(128L, yingzhong.denominator)
        assertEquals("243/128", yingzhong.fraction)
        val wuyi = entries.first { it.name == "无射" }
        assertEquals(59049L, wuyi.numerator)
        assertEquals(32768L, wuyi.denominator)
    }

    private fun LuliOutcome.asResolved(): LuliOutcome.Resolved = this as LuliOutcome.Resolved
}

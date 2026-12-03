package io.legado.app.core.lang

import io.legado.app.core.lang.PolyphoneResolver.ResolveResult.BlankInput
import io.legado.app.core.lang.PolyphoneResolver.ResolveResult.EmptyInput
import io.legado.app.core.lang.PolyphoneResolver.ResolveResult.NoChineseChar
import io.legado.app.core.lang.PolyphoneResolver.ResolveResult.OffsetOutOfRange
import io.legado.app.core.lang.PolyphoneResolver.ResolveResult.OversizedInput
import io.legado.app.core.lang.PolyphoneResolver.ResolveResult.Resolved

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [PolyphoneResolver] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/PolyphoneResolver.kt`）：
 * 四级优先 词内 > 邻近 > 特例 > 默认；每条断言同时绑拼音、依据、置信档与可朗读性。
 * 边界：空串 / 全标点 / 纯英文 / 越界 / 超长 / 连续同字 / 最长匹配 / 繁体 / 换行 /
 * 夹英文数字 / 万字长文，逐态落 sealed 分支。
 */
class PolyphoneResolverTest {

    private val resolver = PolyphoneResolver

    /** 取就绪分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun resolved(result: PolyphoneResolver.ResolveResult): PolyphoneResolver.Resolved =
        result as PolyphoneResolver.Resolved

    /** 状态名断言用：把 sealed 分支名落成字符串，避免弱断言。 */
    private fun stateName(result: PolyphoneResolver.ResolveResult): String = when (result) {
        is PolyphoneResolver.Resolved -> "Resolved"
        is PolyphoneResolver.EmptyInput -> "EmptyInput"
        is PolyphoneResolver.BlankInput -> "BlankInput"
        is PolyphoneResolver.NoChineseChar -> "NoChineseChar"
        is PolyphoneResolver.OffsetOutOfRange -> "OffsetOutOfRange"
        is PolyphoneResolver.OversizedInput -> "OversizedInput"
    }

    /** 逐字断言：拼音 + 依据 + 置信档 + 可朗读性四项同时对齐；任一不符即红。 */
    private fun expect(
        text: String,
        offset: Int,
        pinyin: String,
        evidence: PolyphoneResolver.Evidence,
        confidence: PolyphoneResolver.Confidence,
        speakable: Boolean,
    ): PolyphoneResolver.CharReading {
        val reading = resolved(resolver.resolve(text, offset)).readings.first()
        assertEquals(pinyin, reading.pinyin)
        assertEquals(evidence, reading.evidence)
        assertEquals(confidence, reading.confidence)
        assertEquals(speakable, reading.speakable)
        return reading
    }

    // ---- ① 词内定音（HIGH） ----

    @Test fun `银行的行读 háng`() =
        expect("银行", 1, "háng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)

    @Test fun `行走的行读 xíng`() =
        expect("行走", 0, "xíng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)

    @Test fun `生长读 zhǎng 长城读 cháng`() {
        expect("生长", 1, "zhǎng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("长城", 0, "cháng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `重复读 chóng 重量读 zhòng`() {
        expect("重复", 0, "chóng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("重量", 0, "zhòng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `归还读 huán 还有读 hái`() {
        expect("归还", 1, "huán", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("还有", 0, "hái", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `朝气读 zhāo 王朝读 cháo`() {
        expect("朝气", 0, "zhāo", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("王朝", 1, "cháo", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `首都读 dū 都是读 dōu`() {
        expect("首都", 1, "dū", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("都是", 0, "dōu", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `着急读 zháo 看着读 zhe 着陆读 zhuó`() {
        expect("着急", 1, "zháo", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("看着", 1, "zhe", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("着陆", 0, "zhuó", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `得到读 dé 跑得快的得读 de`() {
        expect("得到", 0, "dé", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("跑得快", 2, "de", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `了解的了读 liǎo`() =
        expect("了解", 0, "liǎo", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)

    @Test fun `头发读 fà 出发读 fā`() {
        expect("头发", 1, "fà", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("出发", 1, "fā", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `因为读 wèi 成为读 wéi`() {
        expect("因为", 1, "wèi", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("成为", 1, "wéi", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `互相读 xiāng 照相读 xiàng`() {
        expect("互相", 1, "xiāng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("照相", 0, "xiàng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `数字读 shù 数落读 shǔ`() {
        expect("数字", 0, "shù", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("数落", 0, "shǔ", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `投降读 xiáng 降落读 jiàng`() {
        expect("投降", 1, "xiáng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("降落", 0, "jiàng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `西藏读 zàng 躲藏读 cáng`() {
        expect("西藏", 1, "zàng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("躲藏", 1, "cáng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `音乐读 yuè 快乐读 lè`() {
        expect("音乐", 1, "yuè", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("快乐", 0, "lè", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `厌恶读 wù 凶恶读 è`() {
        expect("厌恶", 1, "wù", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("凶恶", 0, "è", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `出差读 chāi 差别读 chā`() {
        expect("出差", 0, "chāi", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("差别", 0, "chā", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `人参读 shēn 参加读 cān`() {
        expect("人参", 1, "shēn", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("参加", 0, "cān", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `曾经读 céng 曾祖读 zēng`() {
        expect("曾经", 0, "céng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("曾祖", 0, "zēng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `千乘读 shèng 乘车读 chéng`() {
        expect("千乘", 1, "shèng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("乘车", 0, "chéng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `传记读 zhuàn 传说读 chuán`() {
        expect("传记", 0, "zhuàn", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("传说", 0, "chuán", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `效率读 lǜ 率领读 shuài`() {
        expect("效率", 1, "lǜ", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("率领", 0, "shuài", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `关系读 xì 系鞋带读 jì`() {
        expect("关系", 1, "xì", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("系鞋带", 0, "jì", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `反省读 xǐng 节省读 shěng`() {
        expect("反省", 1, "xǐng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("节省", 0, "shěng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `一宿读 xiǔ 住宿读 sù`() {
        expect("一宿", 1, "xiǔ", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("住宿", 0, "sù", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `车骑读 jì 骑马读 qí`() {
        expect("车骑", 1, "jì", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("骑马", 0, "qí", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `游说读 shuì 说话读 shuō`() {
        expect("游说", 1, "shuì", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("说话", 0, "shuō", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    @Test fun `命中读 zhòng 中间读 zhōng`() {
        expect("命中", 1, "zhòng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
        expect("中间", 0, "zhōng", PolyphoneResolver.Evidence.WORD_MATCH, PolyphoneResolver.Confidence.HIGH, true)
    }

    // ---- ② 邻近字定音（MEDIUM） ----

    @Test fun `还书的还凭邻近书字读 huán`() =
        expect("他还书", 1, "huán", PolyphoneResolver.Evidence.NEIGHBOR, PolyphoneResolver.Confidence.MEDIUM, true)

    // ---- ③ 文言 / 成语 / 特例（MEDIUM） ----

    @Test fun `参差的参读 cēn 差读 cī`() {
        expect("参差", 0, "cēn", PolyphoneResolver.Evidence.CLASSICAL, PolyphoneResolver.Confidence.MEDIUM, true)
        expect("参差", 1, "cī", PolyphoneResolver.Evidence.CLASSICAL, PolyphoneResolver.Confidence.MEDIUM, true)
    }

    @Test fun `薄荷的薄读 bò`() =
        expect("薄荷", 0, "bò", PolyphoneResolver.Evidence.CLASSICAL, PolyphoneResolver.Confidence.MEDIUM, true)

    @Test fun `恶心的恶读 ě`() =
        expect("恶心", 0, "ě", PolyphoneResolver.Evidence.CLASSICAL, PolyphoneResolver.Confidence.MEDIUM, true)

    @Test fun `星宿的宿读 xiù`() =
        expect("星宿", 1, "xiù", PolyphoneResolver.Evidence.CLASSICAL, PolyphoneResolver.Confidence.MEDIUM, true)

    @Test fun `不胜的胜旧读 shēng`() =
        expect("不胜枚举", 1, "shēng", PolyphoneResolver.Evidence.CLASSICAL, PolyphoneResolver.Confidence.MEDIUM, true)

    @Test fun `食其的食读 yì 人名特例`() =
        expect("食其", 0, "yì", PolyphoneResolver.Evidence.CLASSICAL, PolyphoneResolver.Confidence.MEDIUM, true)

    // ---- ④ 默认音 / 低置信 ----

    @Test fun `孤立长字落默认 cháng 低置信不可朗读`() =
        expect("长", 0, "cháng", PolyphoneResolver.Evidence.DEFAULT, PolyphoneResolver.Confidence.LOW, false)

    @Test fun `未收录汉字不猜音拼音留空低置信`() {
        val reading = expect("的", 0, "", PolyphoneResolver.Evidence.DEFAULT, PolyphoneResolver.Confidence.LOW, false)
        assertEquals("未收录于多音字表，字音交上层词典补全", reading.detail)
    }

    // ---- 边界 ----

    @Test fun `空串落空文本态`() {
        assertEquals("EmptyInput", stateName(resolver.resolve("")))
    }

    @Test fun `全标点落全非汉字态`() {
        assertEquals("NoChineseChar", stateName(resolver.resolve("，。！？、；：")))
    }

    @Test fun `纯英文落全非汉字态`() {
        assertEquals("NoChineseChar", stateName(resolver.resolve("Hello World 123")))
    }

    @Test fun `负下标落越界态并钳位留痕`() {
        val result = resolver.resolve("银行", -1)
        assertEquals("OffsetOutOfRange", stateName(result))
        val out = result as PolyphoneResolver.OffsetOutOfRange
        assertEquals(-1, out.requestedOffset)
        assertEquals(0, out.clampedOffset)
    }

    @Test fun `超长度下标落越界态`() {
        val result = resolver.resolve("银行", 9)
        assertEquals("OffsetOutOfRange", stateName(result))
        val out = result as PolyphoneResolver.OffsetOutOfRange
        assertEquals(9, out.requestedOffset)
        assertEquals(1, out.clampedOffset)
    }

    @Test fun `超长输入落超长拒绝态`() {
        val raw = "银".repeat(PolyphoneResolver.MAX_INPUT_LENGTH + 1)
        val result = resolver.resolve(raw)
        assertEquals("OversizedInput", stateName(result))
        val out = result as PolyphoneResolver.OversizedInput
        assertEquals(PolyphoneResolver.MAX_INPUT_LENGTH + 1, out.length)
    }

    @Test fun `连续同字无上下文全部落默认低置信`() {
        val result = resolved(resolver.resolve("还还还"))
        assertEquals(3, result.readings.size)
        result.readings.forEach {
            assertEquals("hái", it.pinyin)
            assertEquals(PolyphoneResolver.Evidence.DEFAULT, it.evidence)
            assertEquals(PolyphoneResolver.Confidence.LOW, it.confidence)
            assertEquals(false, it.speakable)
        }
    }

    @Test fun `最长匹配优先命中三字词照相机`() {
        val reading = expect("照相机", 1, "xiàng", PolyphoneResolver.Evidence.WORD_MATCH,
            PolyphoneResolver.Confidence.HIGH, true)
        assertEquals("命中词「照相机」", reading.detail)
    }

    @Test fun `繁体字不崩落未收录低置信`() {
        val reading = resolved(resolver.resolve("長", 0)).readings.first()
        assertEquals("", reading.pinyin)
        assertEquals(PolyphoneResolver.Confidence.LOW, reading.confidence)
    }

    @Test fun `含换行文本两处多音字各自裁决`() {
        val result = resolved(resolver.resolve("长城\n生长"))
        val byOffset = result.readings.associateBy { it.offset }
        assertEquals("cháng", byOffset.getValue(0).pinyin)
        assertEquals("zhǎng", byOffset.getValue(4).pinyin)
    }

    @Test fun `夹英文数字不影响中文裁决`() =
        expect("HTML5 银行", 7, "háng", PolyphoneResolver.Evidence.WORD_MATCH,
            PolyphoneResolver.Confidence.HIGH, true)

    @Test fun `万字长文裁决不炸结论数与汉字数对齐`() {
        val raw = "银行".repeat(2_500)
        val result = resolved(resolver.resolve(raw))
        assertEquals(raw.length, result.text.length)
        assertEquals(raw.length, result.readings.size)
        result.readings.forEach {
            assertEquals(false, it.char.isEmpty())
            assertEquals(false, it.note.isEmpty())
        }
    }

    @Test fun `同输入两次调用结论逐字段一致`() {
        val first = resolved(resolver.resolve("王朝朝气，命中中间"))
        val second = resolved(resolver.resolve("王朝朝气，命中中间"))
        assertEquals(first.readings, second.readings)
    }

    @Test fun `全文裁决原文逐字保留不被改写`() {
        val raw = "郑伯克段于鄢。"
        assertEquals(raw, resolved(resolver.resolve(raw)).text)
    }
}

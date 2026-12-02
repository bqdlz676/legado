package io.legado.app.core.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FontPairing] 三档字体配对与字重取用单测（纯 JVM，只用 org.junit，不引平台 / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：标题 / 正文衬线、注释无衬线、标题比正文大 2sp、三档字号严格递减、
 * 注释按 10/18 缩放并守住 10sp 下限、正文行距 1.8x、偏好族不存在降级默认、字重不支持最近距离
 * 降一档且平手取低、单字重族标记降级、空清单落数据不足、仅拉丁族显式降级、非法字号回 18sp、
 * 竖排遇拉丁族、72sp 极大基准、加粗偏好 700、十万次确定性、拉丁第二族、字重越界等边界逐条锁住；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class FontPairingTest {

    /** 构造族候选夹具：默认衬线、CJK 可承接。 */
    private fun family(
        name: String,
        weights: Set<Int>,
        serif: Boolean = true,
        latinOnly: Boolean = false,
    ) = FontFamilyCandidate(name = name, weights = weights, serif = serif, latinOnly = latinOnly)

    /** 规格默认夹具：宋体正文 + 黑体注释 + 拉丁专用族。 */
    private val song: FontFamilyCandidate = family("Noto Serif SC", setOf(300, 400, 600, 700), serif = true)
    private val hei: FontFamilyCandidate = family("Noto Sans SC", setOf(300, 400), serif = false)
    private val inter: FontFamilyCandidate = family("Inter", setOf(400, 600), serif = false, latinOnly = true)

    /** 按默认口径配对；需要覆盖偏好 / 字号 / 竖排 / 加粗的用例走具名参数。 */
    private fun pairOf(
        available: List<FontFamilyCandidate>,
        preference: FontPreference? = null,
        bodySize: Double = 18.0,
        vertical: Boolean = false,
        bold: Boolean = false,
    ) = FontPairing.pair(PairingInput(available, preference, bodySize, vertical, bold))

    /** 取成功态三档；非成功态直接让断言红，避免假通过。 */
    private fun tiersOf(result: FontPairingResult): List<TierPairing> {
        assertTrue(result is FontPairingResult.PairingSuccess)
        return (result as FontPairingResult.PairingSuccess).tiers
    }

    /** 按角色取单档；夹具缺失时由调用方断言先红。 */
    private fun tier(tiers: List<TierPairing>, role: TierRole): TierPairing =
        tiers.first { it.role == role }

    @Test
    fun `默认三档标题正文衬线注释无衬线字重落规格档`() {
        // 红点：选族口径被改成「一律取首族」或字重被抹平，注释会落宋体、标题字重偏离 600，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei, inter)))
        val title = tier(tiers, TierRole.Title)
        val body = tier(tiers, TierRole.Body)
        val note = tier(tiers, TierRole.Note)
        assertEquals("Noto Serif SC", title.familyName)
        assertEquals("Noto Serif SC", body.familyName)
        assertEquals("Noto Sans SC", note.familyName)
        assertEquals(600, title.weight)
        assertEquals(400, body.weight)
        assertEquals(300, note.weight)
        assertFalse(title.italic)
        assertFalse(body.italic)
        assertFalse(note.italic)
    }

    @Test
    fun `标题档比正文档大两sp`() {
        // 红点：标题增量被改成 0 / 3 或比例缩放，标题字号不再等于正文 +2sp，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei)))
        assertEquals(tier(tiers, TierRole.Body).sizeSp + 2, tier(tiers, TierRole.Title).sizeSp)
    }

    @Test
    fun `三档字号严格递减可同屏共存`() {
        // 红点：注释档被抬到不小于正文，或标题小于正文，同屏层级打架，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei)))
        val title = tier(tiers, TierRole.Title)
        val body = tier(tiers, TierRole.Body)
        val note = tier(tiers, TierRole.Note)
        assertTrue(title.sizeSp > body.sizeSp)
        assertTrue(body.sizeSp > note.sizeSp)
    }

    @Test
    fun `注释档按十八分之十缩落到十sp`() {
        // 红点：注释比例被改成固定值或其它系数，18sp 基准下注释不再是 10sp，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei)))
        assertEquals(10, tier(tiers, TierRole.Note).sizeSp)
    }

    @Test
    fun `正文档行距倍率为规格一点八`() {
        // 红点：正文行距被改成标题 / 注释倍率或自拟系数，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei)))
        assertEquals(1.8, tier(tiers, TierRole.Body).lineHeightRatio, 1e-9)
    }

    @Test
    fun `用户指定存在的族被三档采用`() {
        // 红点：偏好族被忽略、一律走默认选族，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei), preference = FontPreference(familyName = "Noto Sans SC")))
        tiers.forEach { assertEquals("Noto Sans SC", it.familyName) }
    }

    @Test
    fun `用户指定不存在的族回默认族并记降级原因`() {
        // 红点：偏好族查不到时静默取首族且不留原因链，或抛异常，本断言红。
        val result = pairOf(listOf(song, hei), preference = FontPreference(familyName = "青铜刻本体"))
        val success = result as FontPairingResult.PairingSuccess
        assertTrue(success.degradation.isNotEmpty())
        assertTrue(success.degradation.any { it.reason.contains("偏好族不在可用清单内") })
        assertEquals("Noto Serif SC", tier(success.tiers, TierRole.Body).familyName)
    }

    @Test
    fun `请求字重族不支持按最近距离取用平手取较低字重`() {
        // 红点：字重匹配改成取首档 / 取高值，400 在 {300,500} 之间会落到 500，本断言红。
        val weights = setOf(300, 500)
        val family = family("双档体", weights, serif = true)
        val tiers = tiersOf(pairOf(listOf(family), preference = FontPreference(weight = 400)))
        tiers.forEach { assertEquals(300, it.weight) }
    }

    @Test
    fun `族只有一种字重时取用该字重并标记降级`() {
        // 红点：单字重族被当作正常命中、不记降级，或请求越界另造字重，本断言红。
        val single = family("单档体", setOf(400), serif = true)
        val result = pairOf(listOf(single, hei), preference = FontPreference(weight = 600))
        val success = result as FontPairingResult.PairingSuccess
        assertTrue(success.degradation.any { it.reason.contains("族不支持请求字重") })
        assertTrue(tier(success.tiers, TierRole.Body).degraded)
        assertEquals(400, tier(success.tiers, TierRole.Body).weight)
    }

    @Test
    fun `可用清单为空落数据不足态不猜默认族`() {
        // 红点：空清单被静默造一个默认族出成功态，本断言红。
        val result = pairOf(emptyList())
        assertTrue(result is FontPairingResult.InsufficientData)
        assertNotNull((result as FontPairingResult.InsufficientData).reason)
    }

    @Test
    fun `仅拉丁字体不抛异常且三档显式标记降级`() {
        // 红点：全拉丁清单被当成正常 CJK 承接、不标记降级，本断言红。
        val result = pairOf(listOf(inter, family("JetBrains Mono", setOf(400), serif = false, latinOnly = true)))
        val success = result as FontPairingResult.PairingSuccess
        success.tiers.forEach {
            assertTrue(it.degraded)
            assertNotNull(it.reason)
        }
        assertTrue(success.degradation.any { it.reason.contains("拉丁") })
    }

    @Test
    fun `正文基准为零或负数迂回回默认十八sp`() {
        // 红点：非法字号被夹成 0 / 负数或抛异常，本断言红。
        listOf(0.0, -5.0, -0.01).forEach { raw ->
            val result = pairOf(listOf(song, hei), bodySize = raw)
            val success = result as FontPairingResult.PairingSuccess
            assertEquals(18, tier(success.tiers, TierRole.Body).sizeSp)
            assertTrue(success.degradation.any { it.reason.contains("字号基准非法") })
        }
    }

    @Test
    fun `竖排遇仅拉丁清单不承接汉字档并显式标记`() {
        // 红点：竖排把拉丁族当 CJK 主族静默承接，本断言红。
        val result = pairOf(listOf(inter), vertical = true)
        val success = result as FontPairingResult.PairingSuccess
        success.tiers.forEach { assertTrue(it.degraded) }
        assertEquals("Inter", tier(success.tiers, TierRole.Body).familyName)
    }

    @Test
    fun `基准极大七十二sp三档不崩且保持递减`() {
        // 红点：极大基准下字号发散、注释反超正文或抛异常，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei), bodySize = 72.0))
        val title = tier(tiers, TierRole.Title)
        val body = tier(tiers, TierRole.Body)
        val note = tier(tiers, TierRole.Note)
        assertEquals(72, body.sizeSp)
        assertEquals(74, title.sizeSp)
        assertEquals(40, note.sizeSp)
        assertTrue(title.sizeSp > body.sizeSp)
        assertTrue(body.sizeSp > note.sizeSp)
    }

    @Test
    fun `正文加粗偏好取七百字重标题不变`() {
        // 红点：加粗偏好被忽略正文仍 400，或标题字重被一并抬高，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei), bold = true))
        assertEquals(700, tier(tiers, TierRole.Body).weight)
        assertEquals(600, tier(tiers, TierRole.Title).weight)
    }

    @Test
    fun `十万次同输入配对结论确定一致`() {
        // 红点：配对混入集合遍历序 / 时钟 / 系统状态，两次结论出现漂移，本断言红。
        val input = PairingInput(listOf(song, hei, inter), FontPreference("Noto Sans SC", 500), 18.0, false, true)
        val first = FontPairing.pair(input) as FontPairingResult.PairingSuccess
        repeat(100_000) {
            val again = FontPairing.pair(input) as FontPairingResult.PairingSuccess
            assertEquals(first.tiers.map { listOf(it.familyName, it.weight.toString(), it.sizeSp.toString()) },
                again.tiers.map { listOf(it.familyName, it.weight.toString(), it.sizeSp.toString()) })
            assertEquals(first.latinSecondary, again.latinSecondary)
        }
    }

    @Test
    fun `专用拉丁族作为混排第二族回传`() {
        // 红点：拉丁第二族被漏配 / 错配成主族，本断言红。
        val success = pairOf(listOf(song, hei, inter)) as FontPairingResult.PairingSuccess
        assertEquals("Inter", success.latinSecondary)
    }

    @Test
    fun `无专用拉丁族时混排第二族为空`() {
        // 红点：无拉丁族时硬造一个第二族名，本断言红。
        val success = pairOf(listOf(song, hei)) as FontPairingResult.PairingSuccess
        assertNull(success.latinSecondary)
    }

    @Test
    fun `小基准下注释档守住十sp可读下限且仍小于正文`() {
        // 红点：注释随小基准跌破 10sp 可读线，或抬到不小于正文，本断言红。
        val tiers = tiersOf(pairOf(listOf(song, hei), bodySize = 12.0))
        val body = tier(tiers, TierRole.Body)
        val note = tier(tiers, TierRole.Note)
        assertEquals(10, note.sizeSp)
        assertTrue(note.sizeSp < body.sizeSp)
    }

    @Test
    fun `偏好字重越界回该档目标字重并记原因`() {
        // 红点：越界字重被直接下发或抛异常，本断言红。
        val result = pairOf(listOf(song, hei), preference = FontPreference(weight = 1200))
        val success = result as FontPairingResult.PairingSuccess
        assertTrue(success.degradation.any { it.reason.contains("偏好字重越界") })
        assertEquals(400, tier(success.tiers, TierRole.Body).weight)
    }
}

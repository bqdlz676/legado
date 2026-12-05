package io.legado.app.core.campaign

import io.legado.app.core.campaign.BattleOutcomeSummaryContract.DeviationLevel
import io.legado.app.core.campaign.BattleReportComposerContract.ComposerResult
import io.legado.app.core.campaign.BattleReportComposerContract.ReportRequest
import io.legado.app.core.campaign.BattleReportComposerContract.ReportSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 战报文案模板装配契约单测（纯 JVM）。锁定口径：全字段 Composed；可选槽位缺位占位落
 * PartialComposed；四级偏差措辞逐档切换；胜方缺位 / 矛盾 / 等级未知 / 模板未登记 / 类型不符
 * 落 Rejected；空战果落 InsufficientData；超长截断附省略号；确定性、槽位序、不留空括号逐项核对。
 */
class BattleReportComposerTest {

    private val composer = BattleReportComposerContract.Contract

    private fun request(
        templateId: String = BattleReportComposerContract.Contract.DEFAULT_TEMPLATE_ID,
        winnerId: String? = "red",
        winnerName: String? = "红方",
        loserId: String? = "blue",
        loserName: String? = "蓝方",
        sides: List<String> = listOf("红方", "蓝方"),
        casualties: List<String> = listOf("「红方」损耗 20", "「蓝方」损耗 50"),
        cities: List<String> = listOf("城池「成都」归属「红方」"),
        duration: String? = "历时十二回合",
        level: DeviationLevel? = DeviationLevel.MATCH,
        notes: List<String> = emptyList(),
    ) = ReportRequest(
        templateId = templateId,
        winnerSideId = winnerId,
        winnerName = winnerName,
        loserSideId = loserId,
        loserName = loserName,
        sideNames = sides,
        casualtyLines = casualties,
        cityLines = cities,
        durationText = duration,
        deviationLevel = level,
        deviationNotes = notes,
    )

    private fun composed(result: ComposerResult) = result as ComposerResult.Composed

    private fun partial(result: ComposerResult) = result as ComposerResult.PartialComposed

    private fun rejected(result: ComposerResult) = result as ComposerResult.Rejected

    @Test
    fun `全字段装配_Composed成稿含全部槽位取值`() {
        val result = composer.compose(request())
        assertTrue("全字段应装配完成", result is ComposerResult.Composed)
        val text = composed(result).text
        assertTrue(text.contains("红方"))
        assertTrue(text.contains("蓝方"))
        assertTrue(text.contains("损耗 20"))
        assertTrue(text.contains("成都"))
        assertTrue(text.contains("十二回合"))
        assertEquals(
            "全字段槽位应全部填入",
            ReportSlot.entries.size,
            composed(result).slots.size,
        )
    }

    @Test
    fun `缺伤亡槽位_占位措辞装配为PartialComposed`() {
        val result = composer.compose(request(casualties = emptyList()))
        assertTrue("缺可选槽位应落部分装配", result is ComposerResult.PartialComposed)
        val partial = partial(result)
        assertTrue(partial.missing.contains(ReportSlot.CASUALTIES))
        assertTrue(partial.text.contains("伤亡明细未详"))
    }

    @Test
    fun `轻微偏差_切换微偏措辞并附偏差条目`() {
        val result = composer.compose(
            request(
                level = DeviationLevel.MINOR,
                notes = listOf("城池「成都」反复易手，归属多次拉锯"),
            ),
        )
        val text = composed(result).text
        assertTrue(text.contains("史事微偏"))
        assertTrue(text.contains("反复易手"))
        assertFalse(text.contains("史事大谬"))
    }

    @Test
    fun `重大偏差_切换大谬措辞`() {
        val text = composed(composer.compose(request(level = DeviationLevel.SEVERE))).text
        assertTrue(text.contains("史事大谬"))
        assertFalse(text.contains("史事吻合"))
    }

    @Test
    fun `中度偏差_切换相左措辞`() {
        val text = composed(composer.compose(request(level = DeviationLevel.MODERATE))).text
        assertTrue(text.contains("史事相左"))
        assertFalse(text.contains("史事微偏"))
    }

    @Test
    fun `胜负未知_胜方缺位落Rejected`() {
        val result = composer.compose(request(winnerId = null, winnerName = null))
        assertTrue("胜方缺位应硬拒绝", result is ComposerResult.Rejected)
        assertTrue(rejected(result).reason.contains("胜负未知"))
    }

    @Test
    fun `偏差等级未知_落Rejected并注明等级`() {
        val result = composer.compose(request(level = null))
        assertTrue("等级缺位应硬拒绝", result is ComposerResult.Rejected)
        assertTrue(rejected(result).reason.contains("偏差等级"))
    }

    @Test
    fun `模板标识未登记_落模板缺失拒绝`() {
        val result = composer.compose(request(templateId = "no-such-template"))
        assertTrue("未登记模板应硬拒绝", result is ComposerResult.Rejected)
        assertTrue(rejected(result).reason.contains("模板缺失"))
    }

    @Test
    fun `槽位类型不符_列表槽误传文本落Rejected`() {
        val raw: Map<ReportSlot, Any?> = mapOf(
            ReportSlot.WINNER to "红方",
            ReportSlot.LOSER to "蓝方",
            ReportSlot.SIDES to listOf("红方", "蓝方"),
            ReportSlot.CASUALTIES to "我不是条目表",
            ReportSlot.CITIES to emptyList<String>(),
            ReportSlot.DURATION to "历时十二回合",
            ReportSlot.DEVIATION_NOTE to "史事吻合：无偏差条目。",
        )
        val result = composer.composeRaw(BattleReportComposerContract.Contract.DEFAULT_TEMPLATE_ID, raw)
        assertTrue("类型不符应硬拒绝", result is ComposerResult.Rejected)
        assertTrue(rejected(result).reason.contains("槽位类型不符"))
    }

    @Test
    fun `成稿超长_截断至上限并附省略号`() {
        val longCities = List(60) { index -> "城池「寨$index」归属「红方」" }
        val result = composer.compose(request(cities = longCities))
        val text = when (result) {
            is ComposerResult.Composed -> result.text
            is ComposerResult.PartialComposed -> result.text
            else -> {
                fail("应装配成文，实得 $result")
                error("不可达")
            }
        }
        assertTrue(
            "成稿不得超过字数上限",
            text.length <= BattleReportComposerContract.Contract.MAX_REPORT_CHARS,
        )
        assertTrue("截断成稿应以省略号收尾", text.endsWith("……"))
    }

    @Test
    fun `空战果_诸槽皆空落InsufficientData`() {
        val empty = ReportRequest(
            templateId = BattleReportComposerContract.Contract.DEFAULT_TEMPLATE_ID,
            winnerSideId = null,
            winnerName = null,
            loserSideId = null,
            loserName = null,
            sideNames = emptyList(),
            casualtyLines = emptyList(),
            cityLines = emptyList(),
            durationText = null,
            deviationLevel = DeviationLevel.MATCH,
            deviationNotes = emptyList(),
        )
        val result = composer.compose(empty)
        assertTrue("全无条目应落数据不足", result is ComposerResult.InsufficientData)
        assertTrue(
            (result as ComposerResult.InsufficientData).reason.contains("战果为空"),
        )
    }

    @Test
    fun `胜方败方同体_落双胜矛盾拒绝`() {
        val result = composer.compose(request(winnerId = "red", loserId = "red", loserName = "红方"))
        assertTrue("胜败同体应硬拒绝", result is ComposerResult.Rejected)
        assertTrue(rejected(result).reason.contains("双胜矛盾"))
    }

    @Test
    fun `同输入两次装配_文本与槽位确定一致`() {
        assertEquals("同输入两次装配结果应确定一致", composer.compose(request()), composer.compose(request()))
    }

    @Test
    fun `槽位顺序_与封闭枚举行文序一致`() {
        val composed = composed(composer.compose(request()))
        assertEquals(
            "槽位键序须与枚举声明序逐位一致",
            ReportSlot.entries.toList(),
            composed.slots.keys.toList(),
        )
    }

    @Test
    fun `占位措辞_成稿不留空括号`() {
        val result = composer.compose(
            request(
                casualties = emptyList(),
                cities = emptyList(),
                duration = null,
                loserName = null,
            ),
        )
        assertTrue("缺可选槽位应落部分装配", result is ComposerResult.PartialComposed)
        val text = partial(result).text
        assertFalse(text.contains("（）"))
        assertFalse(text.contains("()"))
    }

    @Test
    fun `W38部分汇总_映射为Composer部分装配并随附理由`() {
        val w38Partial = BattleOutcomeSummaryContract.BattleOutcomeResult.Partial(
            summary = emptySummary(),
            missing = listOf("史实基准（伤亡区间 / 城池归属 / 胜方归属 / 目标达成口径）"),
            reason = "未提供史实基准，战果已按现有回合汇总，未做史实偏差比对",
        )
        val result = composer.composeOutcome(w38Partial)
        assertTrue("W38 Partial 应映射部分装配", result is ComposerResult.PartialComposed)
        assertEquals(
            "部分装配理由应随附 W38 原理由",
            "未提供史实基准，战果已按现有回合汇总，未做史实偏差比对",
            partial(result).reason,
        )
    }

    @Test
    fun `W38硬冲突_映射为Rejected并随附冲突条目`() {
        val w38Contradicted = BattleOutcomeSummaryContract.BattleOutcomeResult.Contradicted(
            listOf("胜败颠倒：基准胜方为「blue」，推演胜方为「红方」"),
        )
        val result = composer.composeOutcome(w38Contradicted)
        assertTrue("W38 Contradicted 应映射硬拒绝", result is ComposerResult.Rejected)
        assertTrue(rejected(result).reason.contains("胜败颠倒"))
    }

    @Test
    fun `W38数据不足_映射为InsufficientData`() {
        val w38Insufficient = BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData(
            "回合记录为空，无法汇总战果",
        )
        val result = composer.composeOutcome(w38Insufficient)
        assertTrue("W38 InsufficientData 应平移数据不足", result is ComposerResult.InsufficientData)
    }

    private fun emptySummary() = BattleOutcomeSummaryContract.BattleSummary(
        1, 1, 1, 1, emptyMap(), emptyMap(), emptyMap(), emptyList(),
        emptyMap(), emptyList(), null, null, null,
    )
}

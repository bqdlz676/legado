package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.BattleStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AAR 战报摘要纯函数单测（GOTY M2 断言①–⑥）。
 *
 * 夹具直接构造 [AarReport]，不起控制器、不回跑评分器复算分数；摘要无时钟、无随机、无副作用，
 * 同一报告两次摘要逐字相等，且不改动入参。
 */
class AarDigestTest {

    /** 禁用词表：战报措辞克制，不替玩家下判断、不许诺结果，不借宿命口吻。 */
    private val banned: List<String> =
        listOf("必胜", "命运", "奇迹", "加油", "必将", "宿命", "天意")

    /** 夹具：一份中档、非降级的成绩单；分值为测试真值，断言按这些值逐字核对。 */
    private fun report(
        goal: Int = 82,
        preservation: Int = 70,
        intel: Int = 65,
        tempo: Int = 74,
        total: Int = 73,
        stars: Int = 3,
        degraded: Boolean = false,
    ) = AarReport(
        goal = goal,
        preservation = preservation,
        intel = intel,
        tempo = tempo,
        total = total,
        stars = stars,
        degraded = degraded,
        turnCount = 6,
        finalTurn = 6,
        finalStatus = BattleStatus.VICTORY,
        winnerSide = "own",
        keyTurns = listOf(2, 6),
        notes = listOf("终局状态：VICTORY；胜方：own。"),
    )

    @Test
    fun `① 四维分与总分逐值出现在文案里`() {
        val text = AarDigest.digest(report()).joinToString("\n")
        assertTrue("缺目标达成分值", text.contains("目标达成 82"))
        assertTrue("缺兵力保全分值", text.contains("兵力保全 70"))
        assertTrue("缺节奏效率分值", text.contains("节奏效率 74"))
        assertTrue("缺情报使用分值", text.contains("情报使用 65"))
        assertTrue("缺总分值", text.contains("总分 73"))
    }

    @Test
    fun `② 同一报告两次摘要逐字相等`() {
        val r = report()
        assertEquals(AarDigest.digest(r), AarDigest.digest(r))
    }

    @Test
    fun `③ 空 null 输入不抛且有兜底文案`() {
        val nullLines = AarDigest.digest(null)
        assertTrue("null 入参应回落一行兜底", nullLines.isNotEmpty())
        assertTrue("兜底行不含具体分数判断", nullLines.first().contains("复盘无成绩记录"))

        // 降级空壳：全 0、无终局状态，摘要层仍只出文案，不抛异常。
        val emptyLike = AarReport(
            goal = 0,
            preservation = 0,
            intel = 0,
            tempo = 0,
            total = 0,
            stars = 1,
            degraded = true,
            turnCount = 0,
            finalTurn = -1,
            finalStatus = null,
            winnerSide = null,
            keyTurns = emptyList(),
            notes = emptyList(),
        )
        val lines = AarDigest.digest(emptyLike)
        assertTrue("降级空壳也应出非空战报", lines.isNotEmpty())
    }

    @Test
    fun `④ 禁用词逐行不出现`() {
        val lines = AarDigest.digest(report()) +
            AarDigest.digest(report(total = 20, stars = 1))
        for (line in lines) {
            for (word in banned) {
                assertFalse("行内出现禁用词「$word」：$line", line.contains(word))
            }
        }
    }

    @Test
    fun `⑤ 调用前后入参快照不变`() {
        val r = report()
        val before = r.copy()
        AarDigest.digest(r)
        assertEquals(before, r)
    }

    @Test
    fun `⑥ 低分与高档评语不同`() {
        val low = AarDigest.digest(
            report(
                goal = 15,
                preservation = 20,
                intel = 30,
                tempo = 25,
                total = 20,
                stars = 1,
            ),
        )
        val high = AarDigest.digest(
            report(
                goal = 95,
                preservation = 80,
                intel = 85,
                tempo = 82,
                total = 88,
                stars = 5,
            ),
        )
        assertFalse("低分与高档结尾评语应不同", low.last() == high.last())
        assertTrue("低档战报非空", low.any { it.isNotBlank() })
        assertTrue("高档战报非空", high.any { it.isNotBlank() })
    }
}

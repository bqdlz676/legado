package io.legado.app.core.index

import io.legado.app.core.index.TocDriftRepairer.BodySegment
import io.legado.app.core.index.TocDriftRepairer.Confidence
import io.legado.app.core.index.TocDriftRepairer.DriftType
import io.legado.app.core.index.TocDriftRepairer.ProgressAnchor
import io.legado.app.core.index.TocDriftRepairer.RepairAction
import io.legado.app.core.index.TocDriftRepairer.TocEntry
import io.legado.app.core.index.TocDriftRepairer.TocDriftVerdict
import io.legado.app.core.index.TocDriftRepairer.UserFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TocDriftRepairer] 目录与正文错位检测与自愈裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：六类错位类型、有序修复动作、旧→新 / 新→旧映射取值、进度迁移目标与
 * 证据强度、五态 sealed 结论；边界覆盖空表、条数差 ±3、同名重复、空首行、单字章名、万章、
 * 锚点越界、映射成环、非法计数、缺字段。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TocDriftRepairerTest {

    /** 夹具：由章名清单造目录条目，章号默认按位次，偏移一律缺省（null）。 */
    private fun tocEntries(titles: List<String>, chapterNos: List<Int?>? = null): List<TocEntry> =
        titles.mapIndexed { i, t -> TocEntry(chapterNos?.get(i) ?: i, t, null) }

    /** 夹具：由首行清单造正文段，字数默认每段 100。 */
    private fun bodySegments(lines: List<String>, chars: List<Int>? = null): List<BodySegment> =
        lines.mapIndexed { i, l -> BodySegment(i, l, chars?.get(i) ?: 100) }

    /** 夹具快捷裁决：目录章名 / 正文首行成对传入，其余缺省。 */
    private fun adjudicate(
        titles: List<String>,
        lines: List<String>,
        chars: List<Int>? = null,
        anchor: ProgressAnchor? = null,
        feedback: UserFeedback? = null,
    ): TocDriftVerdict = TocDriftRepairer.adjudicate(tocEntries(titles), bodySegments(lines, chars), anchor, feedback)

    private fun healed(v: TocDriftVerdict) = v as TocDriftVerdict.SelfHealable
    private fun confirmed(v: TocDriftVerdict) = v as TocDriftVerdict.NeedsUserConfirm

    @Test
    fun `无错位：章名与首行同位次对齐，映射为恒等`() {
        val titles = listOf("桃园结义", "捉放曹", "三战吕布")
        val v = healed(adjudicate(titles, titles))
        assertEquals(DriftType.None, v.driftType)
        assertEquals(listOf(0), v.mapping[0])
        assertEquals(listOf(1), v.mapping[1])
        assertEquals(listOf(2), v.mapping[2])
        assertEquals(listOf(0), v.reverseMapping[0])
    }

    @Test
    fun `整体平移：正文后移一位，目录章号映射到后一位`() {
        val titles = listOf("桃园结义", "捉放曹", "三战吕布", "四战合肥")
        val lines = listOf("楔子", "桃园结义", "捉放曹", "三战吕布")
        val v = healed(adjudicate(titles, lines))
        assertEquals(DriftType.WholeShift, v.driftType)
        assertEquals(listOf(1), v.mapping[0])
        assertEquals(listOf(2), v.mapping[1])
        assertEquals(listOf(3), v.mapping[2])
    }

    @Test
    fun `中间缺章：目录比正文多一条，恰有一条目录映射为空列表`() {
        val titles = listOf("桃园结义", "捉放曹", "凤仪亭", "三战吕布")
        val lines = listOf("桃园结义", "捉放曹", "三战吕布")
        val v = healed(adjudicate(titles, lines))
        assertEquals(DriftType.MiddleMissing, v.driftType)
        val emptyTargets = v.mapping.filterValues { it.isEmpty() }
        assertEquals(1, emptyTargets.size)
        assertTrue(v.mapping.values.any { it == listOf(2) })
    }

    @Test
    fun `重复章：两条同名目录并入同一正文段，反查表多对一`() {
        val titles = listOf("同名章节", "同名章节", "第三回")
        val lines = listOf("同名章节", "第三回", "另一回")
        val v = healed(adjudicate(titles, lines))
        assertEquals(DriftType.DuplicateChapter, v.driftType)
        assertEquals(listOf(0, 1), v.reverseMapping[0])
        assertTrue(v.actions.any { it is RepairAction.MergeDuplicateToc })
    }

    @Test
    fun `章名不符：位次对齐但章名相似度不足，结论需用户确认`() {
        val titles = listOf("甲章旧事", "乙章旧闻", "丙章旧录")
        val lines = listOf("风马牛一", "风马牛二", "风马牛三")
        val v = confirmed(adjudicate(titles, lines))
        assertEquals(DriftType.TitleMismatch, v.driftType)
        assertTrue(v.actions.any { it is RepairAction.RequestUserConfirm })
    }

    @Test
    fun `结构崩坏：条数差超过容差，判必须重扫且不出半截映射`() {
        val titles = listOf("一", "二", "三", "四", "五")
        val lines = listOf("一")
        val v = adjudicate(titles, lines)
        assertTrue(v is TocDriftVerdict.MustRescan)
    }

    @Test
    fun `目录为空：落数据不足分支`() {
        val v = adjudicate(emptyList(), listOf("正文一段"))
        assertTrue(v is TocDriftVerdict.InsufficientData)
    }

    @Test
    fun `正文段为空：落数据不足分支`() {
        val v = adjudicate(listOf("目录一章"), emptyList())
        assertTrue(v is TocDriftVerdict.InsufficientData)
    }

    @Test
    fun `目录比正文多三章：差在容差内，判中间缺章而非崩坏`() {
        val titles = listOf("一", "二", "三", "四", "五", "六")
        val lines = listOf("一", "二", "三")
        val v = healed(adjudicate(titles, lines))
        assertEquals(DriftType.MiddleMissing, v.driftType)
    }

    @Test
    fun `正文比目录多三章：多余段进丢弃动作清单`() {
        val titles = listOf("一", "二", "三")
        val lines = listOf("一", "二", "三", "多余甲", "多余乙", "多余丙")
        val v = healed(adjudicate(titles, lines))
        val drops = v.actions.filterIsInstance<RepairAction.DropExtraSegment>().map { it.segmentNo }
        assertEquals(listOf(3, 4, 5), drops)
    }

    @Test
    fun `章名全相同：判重复章，不崩`() {
        val titles = listOf("同名", "同名", "同名")
        val lines = listOf("同名", "别段甲", "别段乙")
        val v = healed(adjudicate(titles, lines))
        assertEquals(DriftType.DuplicateChapter, v.driftType)
    }

    @Test
    fun `首行全为空：章名证据缺失，落需用户确认分支`() {
        val titles = listOf("甲章", "乙章", "丙章")
        val v = confirmed(adjudicate(titles, listOf("", "", "")))
        assertEquals(DriftType.TitleMismatch, v.driftType)
    }

    @Test
    fun `章名字数极短（一字）：相似度仍可计算，恒等对齐不崩`() {
        val titles = listOf("山", "河")
        val v = healed(adjudicate(titles, titles))
        assertEquals(DriftType.None, v.driftType)
        assertEquals(listOf(0), v.mapping[0])
    }

    @Test
    fun `一万章：恒等对齐映射表条数完整`() {
        val titles = (0 until 10000).map { "章节标$it" }
        val v = healed(adjudicate(titles, titles))
        assertEquals(10000, v.mapping.size)
        assertEquals(listOf(9999), v.mapping[9999])
    }

    @Test
    fun `进度锚点越界：迁移落 Unavailable，不抛异常`() {
        val titles = listOf("甲章", "乙章", "丙章")
        val v = healed(adjudicate(titles, titles, anchor = ProgressAnchor(99, 10)))
        assertEquals(Confidence.Unavailable, v.migrated.confidence)
        assertNull(v.migrated.chapterNo)
    }

    @Test
    fun `映射成环：旧 3 指新 4、旧 4 指新 3，判必须重扫`() {
        val titles = listOf("甲A", "乙B", "丙C", "丁D")
        val lines = listOf("乙B", "甲A", "丁D", "丙C")
        val v = adjudicate(titles, lines)
        assertTrue(v is TocDriftVerdict.MustRescan)
    }

    @Test
    fun `进度迁移双证：恒等映射下旧章 100 字偏移 50，按 0 基段下标落同位段`() {
        // 口径拍板：对外 chapterNo 与映射表 / segmentNo 同为 0 基段下标（绿测 mapping[9999]=[9999] 佐证）；
        // 恒等映射旧段 0 → 新段 0，旧新字数均 100，偏移按比例折算仍为 50。
        val titles = listOf("桃园结义", "捉放曹")
        val lines = listOf("桃园结义", "捉放曹")
        val v = healed(adjudicate(titles, lines, chars = listOf(100, 200), anchor = ProgressAnchor(0, 50)))
        assertEquals(Confidence.DoubleVerified, v.migrated.confidence)
        assertEquals(0, v.migrated.chapterNo)
        assertEquals(50, v.migrated.offsetInChapter)
    }

    @Test
    fun `相似度不足且旧章字数为零：落章首兜底并留痕，动作含章首兜底`() {
        val titles = listOf("模糊甲", "捉放曹")
        val lines = listOf("陌生首行一", "捉放曹")
        val v = healed(adjudicate(titles, lines, chars = listOf(0, 100), anchor = ProgressAnchor(0, 50)))
        assertEquals(Confidence.FallbackToStart, v.migrated.confidence)
        assertEquals(0, v.migrated.offsetInChapter)
        assertTrue(v.actions.any { it is RepairAction.AnchorFallbackToStart })
    }

    @Test
    fun `用户反馈所见章名与目录不符：佐证章名不符，需用户确认`() {
        val titles = listOf("甲章旧事", "乙章旧闻", "丙章旧录")
        val feedback = UserFeedback(reportedChapterNo = 1, observedTitle = "完全陌生的另一回")
        val v = confirmed(adjudicate(titles, titles, feedback = feedback))
        assertEquals(DriftType.TitleMismatch, v.driftType)
    }

    @Test
    fun `反查表取值：新章号回查旧章号列表`() {
        val titles = listOf("同名章节", "同名章节", "第三回")
        val lines = listOf("同名章节", "第三回", "另一回")
        val v = healed(adjudicate(titles, lines))
        assertEquals(listOf(0, 1), v.reverseMapping[0])
        assertEquals(listOf(2), v.reverseMapping[1])
    }

    @Test
    fun `负字数：落不可受理分支`() {
        val v = TocDriftRepairer.adjudicate(
            listOf(TocEntry(0, "甲章", null)),
            listOf(BodySegment(0, "甲章", -5)),
            null, null,
        )
        assertTrue(v is TocDriftVerdict.Unacceptable)
    }

    @Test
    fun `章号字段缺失：按位次对齐，映射键取位次`() {
        val titles = listOf("桃园结义", "捉放曹")
        val entries = titles.map { TocEntry(null, it, null) }
        val v = TocDriftRepairer.adjudicate(entries, bodySegments(titles), null, null)
        val h = healed(v)
        assertEquals(listOf(0), h.mapping[0])
        assertEquals(listOf(1), h.mapping[1])
    }

    @Test
    fun `原文偏移字段缺失：不参与打分，恒等对齐不崩`() {
        val titles = listOf("甲章", "乙章")
        val entries = titles.map { TocEntry(0, it, null) }
        val v = TocDriftRepairer.adjudicate(entries, bodySegments(titles), null, null)
        assertEquals(DriftType.None, healed(v).driftType)
    }

    @Test
    fun `空标题条目：归一为空串，规则内兜底不抛异常`() {
        val titles = listOf("", "捉放曹")
        val v = healed(adjudicate(titles, titles))
        assertEquals(DriftType.None, v.driftType)
    }

    @Test
    fun `同输入两次裁决：错位类型与映射表逐项一致（确定性）`() {
        val titles = listOf("桃园结义", "捉放曹", "三战吕布")
        val first = healed(adjudicate(titles, titles))
        val second = healed(adjudicate(titles, titles))
        assertEquals(first.driftType, second.driftType)
        assertEquals(first.mapping, second.mapping)
        assertEquals(first.reverseMapping, second.reverseMapping)
    }

    @Test
    fun `正文多余段：丢弃动作段号与未匹配正文段一致`() {
        val titles = listOf("一", "二")
        val lines = listOf("一", "二", "多余段")
        val v = healed(adjudicate(titles, lines))
        val drops = v.actions.filterIsInstance<RepairAction.DropExtraSegment>()
        assertEquals(1, drops.size)
        assertEquals(2, drops.first().segmentNo)
    }

    @Test
    fun `整体前移：正文前移一位，目录章号映射到前一位`() {
        val titles = listOf("楔子", "桃园结义", "捉放曹", "三战吕布")
        val lines = listOf("桃园结义", "捉放曹", "三战吕布", "尾声")
        val v = healed(adjudicate(titles, lines))
        assertEquals(DriftType.WholeShift, v.driftType)
        assertEquals(listOf(0), v.mapping[1])
    }

    @Test
    fun `负段号：落不可受理分支`() {
        val v = TocDriftRepairer.adjudicate(
            listOf(TocEntry(0, "甲章", null)),
            listOf(BodySegment(-1, "甲章", 100)),
            null, null,
        )
        assertTrue(v is TocDriftVerdict.Unacceptable)
    }

    @Test
    fun `进度锚点缺章号：迁移落 Unavailable`() {
        val titles = listOf("甲章", "乙章")
        val v = healed(adjudicate(titles, titles, anchor = ProgressAnchor(null, 30)))
        assertEquals(Confidence.Unavailable, v.migrated.confidence)
    }

    @Test
    fun `章内偏移缺失：保章号落点，偏移留 null 不猜默认值`() {
        val titles = listOf("桃园结义", "捉放曹")
        val v = healed(adjudicate(titles, titles, anchor = ProgressAnchor(0, null)))
        assertNull(v.migrated.offsetInChapter)
        assertEquals(0, v.migrated.chapterNo)
    }

    @Test
    fun `无错位时不产出用户确认与重扫动作`() {
        val titles = listOf("甲章", "乙章")
        val v = healed(adjudicate(titles, titles))
        assertFalse(v.actions.any { it is RepairAction.RequestUserConfirm })
        assertFalse(v.actions.any { it is RepairAction.RequestFullRescan })
    }
}

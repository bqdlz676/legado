package io.legado.app.core.a2.timelabel2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * timelabel2 三件（TimeLabeler / Model / TimeLabelStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：子时跨 23:00–01:00、交界归后时；干支下标夹取；
 * 年号首年称元年；区间缺侧推定、双缺非法；统计三态分桶对账。
 */
class TimeLabel2Test {

    /** 正例：00:30 落子时，区间文案 23:00–01:00。 */
    @Test
    fun shichenAtZiMidnight() {
        val slot = TimeLabeler.shichen(0, 30)
        assertEquals(0, slot.index)
        assertEquals("子时", slot.label)
        assertEquals("23:00–01:00", slot.rangeText)
        assertEquals(Mark2.PLAIN, slot.mark)
    }

    /** 正例：12:00 落午时，区间文案 11:00–13:00。 */
    @Test
    fun shichenAtNoon() {
        val slot = TimeLabeler.shichen(12, 0)
        assertEquals(6, slot.index)
        assertEquals("午时", slot.label)
        assertEquals("11:00–13:00", slot.rangeText)
    }

    /** 边界：01:00 交界瞬间归后一时辰丑时。 */
    @Test
    fun shichenBoundaryBelongsToLaterBranch() {
        val slot = TimeLabeler.shichen(1, 0)
        assertEquals(1, slot.index)
        assertEquals("丑时", slot.label)
    }

    /** 边界：23:30 仍落子时。 */
    @Test
    fun shichenLateNightIsZi() {
        val slot = TimeLabeler.shichen(23, 30)
        assertEquals(0, slot.index)
        assertEquals("子时", slot.label)
    }

    /** 非法收口：小时越界为负，夹回 0 并标 CLAMPED。 */
    @Test
    fun shichenHourOutOfRangeClamped() {
        val slot = TimeLabeler.shichen(-3, 0)
        assertEquals(Mark2.CLAMPED, slot.mark)
        assertEquals("子时", slot.label)
    }

    /** 边界：分钟越界夹回 59，不改变时辰落桶。 */
    @Test
    fun shichenMinuteOutOfRangeClamped() {
        val slot = TimeLabeler.shichen(12, 75)
        assertEquals(Mark2.CLAMPED, slot.mark)
        assertEquals("午时", slot.label)
    }

    /** 正例：下标 0,0 合写甲子年。 */
    @Test
    fun ganZhiJiaZi() {
        val label = TimeLabeler.ganZhi(0, 0)
        assertEquals("甲", label.stem)
        assertEquals("子", label.branch)
        assertEquals("甲子年", label.label)
        assertEquals(Mark2.PLAIN, label.mark)
    }

    /** 正例：下标 9,11 合写癸亥年。 */
    @Test
    fun ganZhiGuiHai() {
        val label = TimeLabeler.ganZhi(9, 11)
        assertEquals("癸亥年", label.label)
    }

    /** 非法收口：干支下标越界夹回末位并标 CLAMPED。 */
    @Test
    fun ganZhiIndexClamped() {
        val label = TimeLabeler.ganZhi(15, -2)
        assertEquals(Mark2.CLAMPED, label.mark)
        assertEquals("癸亥年", label.label)
    }

    /** 正例：乾隆二十五年，中文数字二十五。 */
    @Test
    fun reignLabelTwentyFifthYear() {
        val label = TimeLabeler.reignYear("乾隆", 25, 1736, 1795)
        assertEquals("二十五", label.reignYearText)
        assertEquals("乾隆二十五年", label.fullLabel)
        assertEquals(Mark2.PLAIN, label.mark)
    }

    /** 边界：年号首年称元年。 */
    @Test
    fun reignLabelFirstYearIsYuan() {
        val label = TimeLabeler.reignYear("乾隆", 1, 1736, 1795)
        assertEquals("元", label.reignYearText)
        assertEquals("乾隆元年", label.fullLabel)
    }

    /** 非法：年号名为空白，判 INVALID，不拼文案。 */
    @Test
    fun reignLabelBlankNameInvalid() {
        val label = TimeLabeler.reignYear("  ", 3, 1736, 1795)
        assertEquals(Mark2.INVALID, label.mark)
        assertEquals("", label.fullLabel)
    }

    /** 非法：纪年小于 1 判 INVALID；起止颠倒同样判非法。 */
    @Test
    fun reignLabelReignYearBelowOneInvalid() {
        assertEquals(Mark2.INVALID, TimeLabeler.reignYear("乾隆", 0, 1736, 1795).mark)
        assertEquals(Mark2.INVALID, TimeLabeler.reignYear("乾隆", 3, 1795, 1736).mark)
    }

    /** 正例：两端齐备的公元区间标签。 */
    @Test
    fun yearSpanBothEndsPlain() {
        val label = TimeLabeler.yearSpan(1736, 1795)
        assertEquals("1736–1795", label.text)
        assertEquals(Mark2.PLAIN, label.mark)
    }

    /** 边界与非法：缺一端按开口推定；双缺判 INVALID。统计快照三态分桶对账。 */
    @Test
    fun yearSpanMissingSideAssumedAndBothNullInvalid() {
        val assumed = TimeLabeler.yearSpan(null, 1795)
        assertEquals("–1795", assumed.text)
        assertEquals(Mark2.ASSUMED, assumed.mark)

        val invalid = TimeLabeler.yearSpan(null, null)
        assertEquals(Mark2.INVALID, invalid.mark)

        val recorder = TimeLabelStats2Recorder()
        recorder.recordSpan(assumed)
        recorder.recordSpan(invalid)
        val snap = recorder.snapshot()
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(TimeLabelStats2.Empty.assumedCount, 0)
    }
}

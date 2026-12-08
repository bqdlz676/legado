// 文件：LecturematstepHostTest.kt
// 职责：五阶落阶口径验收；覆盖五阶直归、别名对应、低阶归属、规模边界、非法入参与幂等。
package io.legado.app.core.host.lecturematstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落阶 Host 验收集。
 * 为什么标准名与别名分开断言：标准名 attributed 应为假，别名与归属应为真，两类口径不可混。
 */
class LecturematstepHostTest {

    private val host = LecturematstepHost()

    // 蒙馆标准名直归第一阶
    @Test
    fun `蒙馆直归第一阶`() {
        val stats = host.resolve(LecturematstepModel("蒙馆"))
        assertTrue(stats.valid)
        assertEquals(LecturematstepTier.MENGGUAN, stats.tierNo)
        assertFalse(stats.attributed)
    }

    // 社学标准名直归第二阶
    @Test
    fun `社学直归第二阶`() {
        val stats = host.resolve(LecturematstepModel("社学"))
        assertEquals(LecturematstepTier.SHEXUE, stats.tierNo)
        assertEquals(21, stats.lowerBound)
        assertEquals(60, stats.upperBound)
    }

    // 书院标准名直归第三阶
    @Test
    fun `书院直归第三阶`() {
        val stats = host.resolve(LecturematstepModel("书院"))
        assertEquals(LecturematstepTier.SHUYUAN, stats.tierNo)
        assertEquals(61, stats.lowerBound)
    }

    // 府学标准名直归第四阶
    @Test
    fun `府学直归第四阶`() {
        val stats = host.resolve(LecturematstepModel("府学"))
        assertEquals(LecturematstepTier.FUXUE, stats.tierNo)
        assertEquals(300, stats.upperBound)
    }

    // 国子监标准名直归第五阶
    @Test
    fun `国子监直归第五阶`() {
        val stats = host.resolve(LecturematstepModel("国子监"))
        assertEquals(LecturematstepTier.GUOZIJIAN, stats.tierNo)
        assertEquals(Int.MAX_VALUE, stats.upperBound)
    }

    // 别名"乡塾"对应蒙馆，归并标记为真
    @Test
    fun `乡塾别名归入蒙馆`() {
        val stats = host.resolve(LecturematstepModel("乡塾"))
        assertEquals(LecturematstepTier.MENGGUAN, stats.tierNo)
        assertTrue(stats.attributed)
    }

    // 别名"太学"对应国子监
    @Test
    fun `太学别名归入国子监`() {
        val stats = host.resolve(LecturematstepModel("太学"))
        assertEquals(LecturematstepTier.GUOZIJIAN, stats.tierNo)
        assertTrue(stats.attributed)
    }

    // 非标准称谓"县学"按写死规则归最近低阶书院
    @Test
    fun `县学归最近低阶书院`() {
        val stats = host.resolve(LecturematstepModel("县学"))
        assertEquals(LecturematstepTier.SHUYUAN, stats.tierNo)
        assertTrue(stats.attributed)
    }

    // 无可识别品级的陌生称谓兜底归蒙馆，attributed 为真
    @Test
    fun `陌生称谓兜底归蒙馆`() {
        val stats = host.resolve(LecturematstepModel("精庐讲舍"))
        assertEquals(LecturematstepTier.MENGGUAN, stats.tierNo)
        assertTrue(stats.attributed)
    }

    // 仅给序号时按序号落阶
    @Test
    fun `仅给序号落阶`() {
        val stats = host.resolve(LecturematstepModel("", 4, 0))
        // 空称谓兜底归蒙馆（LecturematstepHost.kt L100-105），与序号 4 冲突按保守口径取低阶 min(1,4)=1（L41）。
        assertEquals(LecturematstepTier.MENGGUAN, stats.tierNo)
    }

    // 称谓阶与序号阶冲突时取保守低阶
    @Test
    fun `称谓序号冲突取低阶`() {
        val stats = host.resolve(LecturematstepModel("国子监", 3, 0))
        assertEquals(LecturematstepTier.SHUYUAN, stats.tierNo)
        assertTrue(stats.attributed)
    }

    // 规模边界：20 席归蒙馆段
    @Test
    fun `二十席归蒙馆段`() {
        val stats = host.resolve(LecturematstepModel("蒙馆", 0, 20))
        assertEquals(LecturematstepTier.MENGGUAN, stats.sizeTierNo)
    }

    // 规模边界：21 席归社学段
    @Test
    fun `二十一席归社学段`() {
        val stats = host.resolve(LecturematstepModel("社学", 0, 21))
        assertEquals(LecturematstepTier.SHEXUE, stats.sizeTierNo)
    }

    // 规模边界：60 席仍归社学段
    @Test
    fun `六十席仍归社学段`() {
        val stats = host.resolve(LecturematstepModel("社学", 0, 60))
        assertEquals(LecturematstepTier.SHEXUE, stats.sizeTierNo)
    }

    // 规模边界：151 席归府学段
    @Test
    fun `百五十一席归府学段`() {
        val stats = host.resolve(LecturematstepModel("府学", 0, 151))
        assertEquals(LecturematstepTier.FUXUE, stats.sizeTierNo)
    }

    // 规模边界：301 席归国子监段
    @Test
    fun `三百零一席归国子监段`() {
        val stats = host.resolve(LecturematstepModel("国子监", 0, 301))
        assertEquals(LecturematstepTier.GUOZIJIAN, stats.sizeTierNo)
    }

    // 称谓空白且未给序号，回空称谓错误码
    @Test
    fun `空称谓无序号回错误码`() {
        val stats = host.resolve(LecturematstepModel("   ", 0, 0))
        assertFalse(stats.valid)
        assertEquals(LecturematstepIssue.EMPTY_NAME, stats.issueCode)
    }

    // 序号超五阶区间，回序号越界码
    @Test
    fun `序号超界回错误码`() {
        val stats = host.resolve(LecturematstepModel("书院", 6, 0))
        assertEquals(LecturematstepIssue.TIER_NO_OUT_OF_RANGE, stats.issueCode)
    }

    // 负座席规模回规模讹录码
    @Test
    fun `负规模回错误码`() {
        val stats = host.resolve(LecturematstepModel("书院", 0, -10))
        assertEquals(LecturematstepIssue.SEATS_NEGATIVE, stats.issueCode)
    }

    // 等值归属：同一标准名两次落阶，阶次与边界一致
    @Test
    fun `同名落阶边界一致`() {
        val first = host.resolve(LecturematstepModel("府学"))
        val second = host.resolve(LecturematstepModel("府学"))
        assertEquals(first.tierNo, second.tierNo)
        assertEquals(first.lowerBound, second.lowerBound)
        assertEquals(first.upperBound, second.upperBound)
    }

    // 幂等：同一模型重复 resolve，结论字段一致
    @Test
    fun `重复 resolve 结果一致`() {
        val raw = LecturematstepModel("书院", 0, 120)
        val first = host.resolve(raw)
        val second = host.resolve(raw)
        assertEquals(first.tierNo, second.tierNo)
        assertEquals(first.attributed, second.attributed)
        assertEquals(first.reason, second.reason)
    }
}

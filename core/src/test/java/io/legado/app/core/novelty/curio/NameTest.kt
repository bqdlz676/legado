package io.legado.app.core.novelty.curio.name

import io.legado.app.core.novelty.curio.name.NameDecision.Accepted
import io.legado.app.core.novelty.curio.name.NameDecision.Empty
import io.legado.app.core.novelty.curio.name.NameDecision.TooLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NameNormalizer] / [NameCleaner] / [NameValidator] 纯规则单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：全半角 → 异体繁简 → 小写 → 剔空白标点；空名 / 过短 / 过长 /
 * 非法符号落封闭分支；同一输入确定性一致；折叠步骤留痕可回源。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class NameTestLegacy {

    @Test
    fun `空格标点剔除后规范为专名并回传计数`() {
        // 红点：空白 / 标点被保留进规范串，或计数口径错位，cleaned 与计数断言会红。
        val decision = NameNormalizer.normalize(" 偃 月，刀？")
        assertEquals(true, decision is Accepted)
        val record = (decision as Accepted).record
        assertEquals("偃月刀", record.cleaned)
        assertEquals("偃月刀", record.canonical)
        assertEquals(2, record.stats.spaceDropped)
        assertEquals(2, record.stats.punctDropped)
    }

    @Test
    fun `异体字与繁体折叠为规范字形`() {
        // 红点：异体表漏映射或顺序颠倒，规范串与变体计数断言会红。
        val decision = NameNormalizer.normalize("鐙雲鉞")
        assertEquals(true, decision is Accepted)
        val record = (decision as Accepted).record
        assertEquals("镫云钺", record.cleaned)
        assertEquals(3, record.stats.variantFolded)
    }

    @Test
    fun `全角字母折叠半角并小写化`() {
        // 红点：全半角不折叠或大小写保留，规范串与宽度计数断言会红。
        val decision = NameNormalizer.normalize("ＡＢＣ")
        assertEquals(true, decision is Accepted)
        val record = (decision as Accepted).record
        assertEquals("abc", record.cleaned)
        assertEquals(3, record.stats.widthFolded)
    }

    @Test
    fun `拉丁字母统一小写折叠`() {
        // 红点：大小写被保留为区分，规范串不等断言会红。
        val decision = NameNormalizer.normalize("AbC")
        assertEquals(true, decision is Accepted)
        assertEquals("abc", (decision as Accepted).record.cleaned)
    }

    @Test
    fun `空原文落空名态`() {
        // 红点：空串被兜底成零字符新增态，本用例 Empty 断言会红。
        val decision = NameNormalizer.normalize("")
        assertEquals(true, decision is Empty)
        assertTrue((decision as Empty).reason.isNotEmpty())
    }

    @Test
    fun `纯标点空白落空名态`() {
        // 红点：标点被当成有效字符保留，本用例 Empty 断言会红。
        val decision = NameNormalizer.normalize("，！？ 、")
        assertEquals(true, decision is Empty)
    }

    @Test
    fun `超长规范名落过长态且不截断`() {
        // 红点：超长被静默截断成 24 字入库，或上限被抬高，本用例状态与长度断言会红。
        val decision = NameNormalizer.normalize("鼎".repeat(NameCleaner.MAX_NAME_LENGTH + 1))
        assertEquals(true, decision is TooLong)
        val long = decision as TooLong
        assertEquals(NameCleaner.MAX_NAME_LENGTH + 1, long.cleaned.length)
        assertTrue(long.reason.contains(NameCleaner.MAX_NAME_LENGTH.toString()))
    }

    @Test
    fun `单字器物名通过校验`() {
        // 红点：下限被误设为 2，单字名被误判过短，本用例 Accepted 断言会红。
        val decision = NameNormalizer.normalize("鼎")
        assertEquals(true, decision is Accepted)
        assertEquals("鼎", (decision as Accepted).record.canonical)
    }

    @Test
    fun `同一原文两次规范化结果逐字符一致`() {
        // 红点：折叠管线混入顺序依赖 / 随机态，两次结果漂移，相等断言会红。
        val first = NameNormalizer.normalize(" 青 铜 剑！")
        val second = NameNormalizer.normalize(" 青 铜 剑！")
        assertEquals(true, first is Accepted)
        assertEquals((first as Accepted).record.cleaned, (second as Accepted).record.cleaned)
    }

    @Test
    fun `不同器物名规范主键不同`() {
        // 红点：清洗退化到常量或粒度过粗，两名撞同主键，不等断言会红。
        val left = NameNormalizer.normalize("青铜剑")
        val right = NameNormalizer.normalize("铁胎弓")
        assertNotEquals((left as Accepted).record.canonical, (right as Accepted).record.canonical)
    }

    @Test
    fun `折叠步骤留痕且原文保留`() {
        // 红点：留痕步骤丢失或原文被覆盖，trace / raw 断言会红。
        val decision = NameNormalizer.normalize("Ａ鐙")
        assertEquals(true, decision is Accepted)
        val record = (decision as Accepted).record
        assertEquals("Ａ鐙", record.raw)
        assertTrue(record.trace.any { it.startsWith("全角折半角") })
        assertTrue(record.trace.any { it.startsWith("异体 / 繁简折叠") })
    }

    @Test
    fun `校验闸直调拒绝残留符号`() {
        // 红点：非法符号被放行进入规范名，本用例 IllegalSymbol 断言会红。
        val gate = NameValidator.gate("a#b")
        assertEquals(true, gate is NameValidator.Gate.IllegalSymbol)
    }

    @Test
    fun `校验闸直调通过纯字母数字串`() {
        // 红点：合法字母 / 数字被误判非法，Ok 断言会红。
        val gate = NameValidator.gate("yanYueDao1")
        assertEquals(true, gate is NameValidator.Gate.Ok)
        assertEquals(10, (gate as NameValidator.Gate.Ok).length)
    }

    @Test
    fun `通过记录规范串长度不超上限`() {
        // 红点：上限闸被绕过，accepted 记录出现超长串，长度断言会红。
        val decision = NameNormalizer.normalize("玉柄龙纹佩剑")
        assertEquals(true, decision is Accepted)
        val cleaned = (decision as Accepted).record.cleaned
        assertTrue(cleaned.length <= NameCleaner.MAX_NAME_LENGTH)
        assertFalse(cleaned.isEmpty())
    }
}

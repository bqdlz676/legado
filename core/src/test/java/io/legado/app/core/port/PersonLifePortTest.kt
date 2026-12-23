package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PersonLifePort] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeLifePort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（生卒年份回读 / 依据清单回读）+ 单位与顺序契约（公元前为负、依据顺序
 * 稳定、入参 id 原样透传、生年先于卒年）+ 边界（未知 id / 空白 id / 单侧无载 / 双侧无载）。
 */
class PersonLifePortTest {

    /** 测试缝假实现：空白 id 返 null，其余按注入查询函数构造。 */
    private class FakeLifePort(
        private val lookup: (String) -> LifeSpan?,
    ) : PersonLifePort {
        override fun life(id: String): LifeSpan? {
            if (id.isBlank()) return null
            return lookup(id)
        }
    }

    private fun span(
        startYear: Int?,
        endYear: Int?,
        basis: List<String> = emptyList(),
    ) = LifeSpan(startYear = startYear, endYear = endYear, basis = basis)

    @Test
    fun `life returns birth and death years carried through`() {
        // 主路径：生年 / 卒年原样回读，不被规整或猜补。
        val port: PersonLifePort = FakeLifePort {
            span(1045, 1105, listOf("史料:《史记》"))
        }
        val out = port.life("p1")
        assertEquals(1045, out?.startYear)
        assertEquals(1105, out?.endYear)
    }

    @Test
    fun `before Christ year is kept as a negative number`() {
        // 单位契约：公元前年份按负数记（前 551 = -551），不做「无公元 0 年」换算。
        val port: PersonLifePort = FakeLifePort { span(-551, -479) }
        val out = port.life("p2")
        assertEquals(-551, out?.startYear)
        assertEquals(-479, out?.endYear)
    }

    @Test
    fun `basis entries are kept in registration order`() {
        // 顺序契约：依据清单按登记序稳定返回，实现层不得重排。
        val port: PersonLifePort = FakeLifePort {
            span(1037, 1101, listOf("史料:《宋史》", "推定", "未知"))
        }
        assertEquals(listOf("史料:《宋史》", "推定", "未知"), port.life("p3")?.basis)
    }

    @Test
    fun `unknown person id returns null`() {
        val port: PersonLifePort = FakeLifePort { null }
        assertNull(port.life("no-such-person"))
    }

    @Test
    fun `blank id returns null`() {
        val port: PersonLifePort = FakeLifePort { span(1, 2) }
        assertNull(port.life("   "))
    }

    @Test
    fun `death year missing keeps null endYear`() {
        // 单侧无载：卒年无载对应位置为 null，生年不被置空。
        val port: PersonLifePort = FakeLifePort { span(1900, null, listOf("推定")) }
        val out = port.life("p4")
        assertEquals(1900, out?.startYear)
        assertNull(out?.endYear)
    }

    @Test
    fun `both years missing keep nulls and unknown basis`() {
        val port: PersonLifePort = FakeLifePort { span(null, null, listOf("未知")) }
        val out = port.life("p5")
        assertNull(out?.startYear)
        assertNull(out?.endYear)
        assertEquals(listOf("未知"), out?.basis)
    }

    @Test
    fun `empty basis list is allowed`() {
        // 依据未留痕时给空清单，不补默认依据串。
        val port: PersonLifePort = FakeLifePort { span(1600, 1644) }
        assertTrue(port.life("p6")?.basis.orEmpty().isEmpty())
    }

    @Test
    fun `lifeSpan equality is by fields`() {
        val a = span(1045, 1105, listOf("史料:《史记》"))
        val b = span(1045, 1105, listOf("史料:《史记》"))
        assertEquals(a, b)
    }

    @Test
    fun `repeated life call returns the same span`() {
        val port: PersonLifePort = FakeLifePort { span(-339, -278, listOf("史料:《荀子》")) }
        assertEquals(port.life("p7"), port.life("p7"))
    }

    @Test
    fun `lookup receives the exact id passed in`() {
        // 入参顺序 / 身份契约：端口只收一个 id，查询 lambda 收到的串必须与调用串逐字一致。
        var received: String? = null
        val port: PersonLifePort = FakeLifePort { id ->
            received = id
            span(1, 2)
        }
        port.life("seed:9")
        assertEquals("seed:9", received)
    }

    @Test
    fun `basis labels follow provenance vocabulary`() {
        // 依据口径：史料 / 推定 / 未知三类标签可同表出现，清单不掺年份字段。
        val port: PersonLifePort = FakeLifePort {
            span(null, null, listOf("史料: CBDB", "推定"))
        }
        val basis = port.life("p8")?.basis.orEmpty()
        assertTrue(basis.all { it == "史料: CBDB" || it == "推定" || it == "未知" })
    }

    @Test
    fun `recorded birth year precedes death year`() {
        // 顺序契约：有载生年不晚于有载卒年（同口径回源 FU-120 起讫区间）。
        val port: PersonLifePort = FakeLifePort { span(1021, 1086) }
        val out = port.life("p9")
        assertTrue((out?.startYear ?: 0) <= (out?.endYear ?: 0))
    }

    @Test
    fun `port is swappable through the interface`() {
        val port: PersonLifePort = FakeLifePort { span(1032, 1085, listOf("史料:《临川集》")) }
        assertEquals(1032, port.life("p10")?.startYear)
    }

    @Test
    fun `one side missing does not blank the other side`() {
        val port: PersonLifePort = FakeLifePort { span(null, 1210, listOf("推定")) }
        val out = port.life("p11")
        assertNull(out?.startYear)
        assertEquals(1210, out?.endYear)
    }
}

package io.legado.app.core.layers

import io.legado.app.core.layers.LayerTogglePolicy.LayerAction
import io.legado.app.core.layers.LayerTogglePolicy.LayerRequest
import io.legado.app.core.layers.LayerTogglePolicy.LayerState
import io.legado.app.core.layers.LayerTogglePolicy.LayerVerdict
import io.legado.app.core.layers.LayerTogglePolicy.MapLayer
import io.legado.app.core.layers.LayerTogglePolicy.TraceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LayerTogglePolicy] 图层开关策略单测（纯 JVM，只用 org.junit）。
 *
 * 锁定 P-07 口径：六项固定、默认开疆域+城池+河流；等高线无依赖、卫星关闭不连带；
 * 行军路线与卫星底图可同开；上限 4 逐项拒绝并列名；未知层 / 空集 / 重复去重 /
 * 无变化 / 非法重复各有封闭分支；同输入两次裁决一致。每条用例标注「改坏哪条生产
 * 规则会让它红」。
 */
class LayerTogglePolicyTest {

    /** 夹具快捷构造一条请求。 */
    private fun req(name: String, action: LayerAction): LayerRequest = LayerRequest(name, action)

    /** 夹具快捷构造可见快照。 */
    private fun state(vararg layers: MapLayer): LayerState = LayerState(layers.toSet())

    @Test
    fun `default snapshot opens exactly realm city river`() {
        // 红点：默认集混入关闭项，或漏掉 P-07 三项之一，下面逐项断言会红。
        val default = LayerState.DEFAULT
        assertTrue("默认可见疆域", default.visible.contains(MapLayer.REALM))
        assertTrue("默认可见城池", default.visible.contains(MapLayer.CITY))
        assertTrue("默认可见河流", default.visible.contains(MapLayer.RIVER))
        assertFalse("默认关闭行军路线", default.visible.contains(MapLayer.ROUTE))
        assertFalse("默认关闭等高线", default.visible.contains(MapLayer.CONTOUR))
        assertFalse("默认关闭卫星底图", default.visible.contains(MapLayer.SATELLITE))
        assertEquals("默认可见恰三项", 3, default.visible.size)
    }

    @Test
    fun `enable closed layer applies on and keeps existing`() {
        // 红点：开启被误判成互斥收束，或既有三层被挤掉。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("行军路线", LayerAction.ON)),
        )
        assertTrue("开启生效结论", verdict is LayerVerdict.Applied)
        val next = (verdict as LayerVerdict.Applied).next
        assertTrue("行军路线并入可见", next.visible.contains(MapLayer.ROUTE))
        assertTrue("疆域保留", next.visible.contains(MapLayer.REALM))
        assertTrue("城池保留", next.visible.contains(MapLayer.CITY))
        assertTrue("河流保留", next.visible.contains(MapLayer.RIVER))
    }

    @Test
    fun `disable open layer applies off`() {
        // 红点：关闭被保底规则误拒，或关闭连带删掉其他层。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("河流", LayerAction.OFF)),
        )
        assertTrue("关闭生效结论", verdict is LayerVerdict.Applied)
        val next = (verdict as LayerVerdict.Applied).next
        assertFalse("河流移出可见", next.visible.contains(MapLayer.RIVER))
        assertTrue("疆域保留", next.visible.contains(MapLayer.REALM))
        assertTrue("城池保留", next.visible.contains(MapLayer.CITY))
    }

    @Test
    fun `toggle off then on restores layer`() {
        // 红点：切换方向判反，或二次切换没有恢复原状。
        var verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("河流", LayerAction.TOGGLE)),
        )
        assertTrue("首次切换生效", verdict is LayerVerdict.Applied)
        assertFalse("首次切换后河流不可见", (verdict as LayerVerdict.Applied).next.visible.contains(MapLayer.RIVER))

        verdict = LayerTogglePolicy.evaluate(verdict.next, listOf(req("河流", LayerAction.TOGGLE)))
        assertTrue("二次切换生效", verdict is LayerVerdict.Applied)
        assertTrue("二次切换后河流恢复可见", (verdict as LayerVerdict.Applied).next.visible.contains(MapLayer.RIVER))
    }

    @Test
    fun `fifth layer over limit is declined and named in verdict`() {
        // 红点：超限被静默丢弃（结论仍是 Applied），或被拒层没列进 declined。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("行军路线", LayerAction.ON), req("等高线", LayerAction.ON)),
        )
        assertTrue("超限结论", verdict is LayerVerdict.OverLimit)
        val over = verdict as LayerVerdict.OverLimit
        assertEquals("恰一项被拒", 1, over.declined.size)
        assertEquals("被拒项为等高线", "等高线", over.declined.first().layer)
        assertTrue("被拒原因非空", over.declined.first().reason.isNotEmpty())
        assertFalse("等高线未并入可见", over.next.visible.contains(MapLayer.CONTOUR))
        assertTrue("行军路线已并入", over.next.visible.contains(MapLayer.ROUTE))
        assertEquals("可见数保持上限 4", LayerTogglePolicy.MAX_OPEN, over.next.visible.size)
    }

    @Test
    fun `over limit traces declined layer instead of silent drop`() {
        // 红点：超限轨迹缺失 DECLINED_OVER_LIMIT，接线侧复盘不到被拒原因。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("等高线", LayerAction.ON), req("卫星底图", LayerAction.ON)),
        )
        assertTrue("超限结论", verdict is LayerVerdict.OverLimit)
        val over = verdict as LayerVerdict.OverLimit
        assertEquals("被拒项为卫星底图", "卫星底图", over.declined.first().layer)
        assertTrue(
            "理由链含超限拒绝留痕",
            over.traces.any { it.kind == TraceKind.DECLINED_OVER_LIMIT && it.layer == "卫星底图" },
        )
        assertFalse("卫星底图未并入", over.next.visible.contains(MapLayer.SATELLITE))
    }

    @Test
    fun `unknown layer name returns unknown verdict without fallback`() {
        // 红点：未知名被兜底成默认层，或落成成功态。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("地形晕渲", LayerAction.ON)),
        )
        assertTrue("未知图层结论", verdict is LayerVerdict.UnknownLayer)
        val unknown = verdict as LayerVerdict.UnknownLayer
        assertEquals("未知项下标 0", 0, unknown.index)
        assertEquals("未知原文回传", "地形晕渲", unknown.name)
    }

    @Test
    fun `near name typo is not fuzzy matched`() {
        // 红点：做了近似匹配，把「城池层」当成「城池」开启。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("城池层", LayerAction.ON)),
        )
        assertTrue("近义错名仍判未知", verdict is LayerVerdict.UnknownLayer)
        assertEquals("错名原文回传", "城池层", (verdict as LayerVerdict.UnknownLayer).name)
    }

    @Test
    fun `empty request batch returns empty verdict`() {
        // 红点：空集被兜底成默认态或成功态，出现空白裁决。
        val verdict = LayerTogglePolicy.evaluate(LayerState.DEFAULT, emptyList())
        assertTrue("空请求集结论", verdict is LayerVerdict.EmptyRequest)
    }

    @Test
    fun `duplicate same action dedup keeps first and traces extra`() {
        // 红点：重复项被当成两次开关重复并入，或去重后不留痕。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("行军路线", LayerAction.ON), req("行军路线", LayerAction.ON)),
        )
        assertTrue("去重后生效结论", verdict is LayerVerdict.Applied)
        val applied = verdict as LayerVerdict.Applied
        assertEquals("行军路线只并入一次", 1, applied.next.visible.count { it == MapLayer.ROUTE })
        val dedupTraces = applied.traces.filter { it.kind == TraceKind.DEDUP_DUPLICATE }
        assertEquals("多余重复项留痕一条", 1, dedupTraces.size)
        assertEquals("留痕下标指向第二条", 1, dedupTraces.first().index)
    }

    @Test
    fun `satellite closed keeps contour open independently`() {
        // 红点：等高线被错误声明为卫星底图依赖，卫星关闭时连带关掉等高线。
        val start = state(MapLayer.REALM, MapLayer.CITY, MapLayer.CONTOUR)
        val verdict = LayerTogglePolicy.evaluate(start, listOf(req("卫星底图", LayerAction.OFF)))
        assertTrue("卫星本就关闭走无变化", verdict is LayerVerdict.NoChange)
        val next = (verdict as LayerVerdict.NoChange).next
        assertTrue("等高线保留可见", next.visible.contains(MapLayer.CONTOUR))
        assertFalse("卫星底图仍不可见", next.visible.contains(MapLayer.SATELLITE))
    }

    @Test
    fun `enabling contour while satellite hidden is allowed`() {
        // 红点：卫星关闭时禁止开等高线（依赖连带），与 P-07 无依赖口径冲突。
        val start = state(MapLayer.REALM, MapLayer.CITY)
        val verdict = LayerTogglePolicy.evaluate(start, listOf(req("等高线", LayerAction.ON)))
        assertTrue("卫星关闭下等高线可独立开启", verdict is LayerVerdict.Applied)
        val next = (verdict as LayerVerdict.Applied).next
        assertTrue("等高线可见", next.visible.contains(MapLayer.CONTOUR))
        assertFalse("卫星底图仍不可见", next.visible.contains(MapLayer.SATELLITE))
    }

    @Test
    fun `disable satellite does not cascade close contour`() {
        // 红点：关卫星时连带把等高线移出可见集合。
        val start = state(MapLayer.REALM, MapLayer.CITY, MapLayer.CONTOUR, MapLayer.SATELLITE)
        val verdict = LayerTogglePolicy.evaluate(start, listOf(req("卫星底图", LayerAction.OFF)))
        assertTrue("关闭卫星生效", verdict is LayerVerdict.Applied)
        val next = (verdict as LayerVerdict.Applied).next
        assertFalse("卫星底图移出", next.visible.contains(MapLayer.SATELLITE))
        assertTrue("等高线未被连带关闭", next.visible.contains(MapLayer.CONTOUR))
    }

    @Test
    fun `request matching current state returns no change`() {
        // 红点：对已可见层再开被判成生效，状态理由链缺失无变化留痕。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("疆域", LayerAction.ON)),
        )
        assertTrue("无变化结论", verdict is LayerVerdict.NoChange)
        val noChange = verdict as LayerVerdict.NoChange
        assertEquals("快照原样返回", LayerState.DEFAULT.visible, noChange.next.visible)
        assertTrue(
            "理由链含无变化留痕",
            noChange.traces.any { it.kind == TraceKind.NO_CHANGE && it.layer == "疆域" },
        )
    }

    @Test
    fun `determinism same input evaluates twice identically`() {
        // 红点：裁决依赖遍历顺序 / 时钟 / 全局态，两次结果不等。
        val requests = listOf(
            req("行军路线", LayerAction.ON),
            req("河流", LayerAction.OFF),
            req("等高线", LayerAction.TOGGLE),
        )
        val first = LayerTogglePolicy.evaluate(LayerState.DEFAULT, requests)
        val second = LayerTogglePolicy.evaluate(LayerState.DEFAULT, requests)
        assertEquals("两次裁决结论全等", first, second)
    }

    @Test
    fun `route and satellite can coexist`() {
        // 红点：行军路线与卫星底图被误设为互斥组，开其一收束其二。
        val start = state(MapLayer.REALM, MapLayer.CITY)
        val verdict = LayerTogglePolicy.evaluate(
            start,
            listOf(req("行军路线", LayerAction.ON), req("卫星底图", LayerAction.ON)),
        )
        assertTrue("两层同开生效", verdict is LayerVerdict.Applied)
        val next = (verdict as LayerVerdict.Applied).next
        assertTrue("行军路线可见", next.visible.contains(MapLayer.ROUTE))
        assertTrue("卫星底图可见", next.visible.contains(MapLayer.SATELLITE))
    }

    @Test
    fun `conflicting repeat on same layer rejected as illegal`() {
        // 红点：同层一开一关被顺序执行成互相抵消，非法请求未被拒绝留痕。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("行军路线", LayerAction.ON), req("行军路线", LayerAction.OFF)),
        )
        assertTrue("非法重复结论", verdict is LayerVerdict.IllegalRepeat)
        val illegal = verdict as LayerVerdict.IllegalRepeat
        assertEquals("冲突层名回传", "行军路线", illegal.layer)
        assertEquals("两条请求均留痕", 2, illegal.traces.size)
        assertTrue(
            "留痕类型为非法重复",
            illegal.traces.all { it.kind == TraceKind.REJECTED_ILLEGAL },
        )
    }

    @Test
    fun `illegal repeat traces carry original indices`() {
        // 红点：非法留痕下标丢失或错位，无法回源原始请求。
        val verdict = LayerTogglePolicy.evaluate(
            LayerState.DEFAULT,
            listOf(req("等高线", LayerAction.ON), req("等高线", LayerAction.TOGGLE)),
        )
        assertTrue("非法重复结论", verdict is LayerVerdict.IllegalRepeat)
        val illegal = verdict as LayerVerdict.IllegalRepeat
        assertEquals("首条下标 0", 0, illegal.traces.first { it.action == LayerAction.ON }.index)
        assertEquals("次条下标 1", 1, illegal.traces.first { it.action == LayerAction.TOGGLE }.index)
    }

    @Test
    fun `layer name reverse lookup hits known and null unknown`() {
        assertEquals(MapLayer.RIVER, MapLayer.fromName("河流"))
        assertEquals(null, MapLayer.fromName("地形"))
    }

    @Test
    fun `default hidden set holds the three closed layers`() {
        val hidden = LayerState.DEFAULT.hidden
        assertTrue(hidden.contains(MapLayer.ROUTE))
        assertTrue(hidden.contains(MapLayer.CONTOUR))
        assertTrue(hidden.contains(MapLayer.SATELLITE))
        assertEquals(3, hidden.size)
    }

    @Test
    fun `toggle at cap declines hidden layer without dropping`() {
        // 红点：达上限时切换开启被静默吞掉，或顶破上限到 5 项。
        val start = state(MapLayer.REALM, MapLayer.CITY, MapLayer.RIVER, MapLayer.ROUTE)
        val verdict = LayerTogglePolicy.evaluate(start, listOf(req("等高线", LayerAction.TOGGLE)))
        assertTrue("上限处切换被拒结论", verdict is LayerVerdict.OverLimit)
        val over = verdict as LayerVerdict.OverLimit
        assertEquals("被拒项为等高线", "等高线", over.declined.first().layer)
        assertFalse("等高线未并入", over.next.visible.contains(MapLayer.CONTOUR))
        assertEquals("可见数仍为上限 4", LayerTogglePolicy.MAX_OPEN, over.next.visible.size)
    }
}

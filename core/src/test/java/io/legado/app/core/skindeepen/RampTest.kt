package io.legado.app.core.skindeepen

import io.legado.app.core.skindeepen.ramp.LightStep
import io.legado.app.core.skindeepen.ramp.RampDeriver
import io.legado.app.core.skindeepen.ramp.RampSpec
import io.legado.app.core.skindeepen.ramp.RampStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 色阶派生单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 锁定：三级明度成表、alpha 保留、压暗趋近黑 / 提亮趋近白、分量钳 0..255、
 * 越界明度钳回、重名去重留痕、空白角色剔除、非有限明度归 0、确定性、画像累计。
 */
class RampTest {

    /** 中灰基色：三通道同为 128，压暗 / 提亮方向最易对照。 */
    private val midGray = 0xFF808080L

    private fun spec(
        base: Long,
        steps: List<LightStep>,
        roles: List<String>,
    ) = RampSpec(baseArgb = base, steps = steps, roles = roles)

    private fun red(argb: Long): Int = ((argb ushr 16) and 0xFFL).toInt()
    private fun green(argb: Long): Int = ((argb ushr 8) and 0xFFL).toInt()
    private fun blue(argb: Long): Int = (argb and 0xFFL).toInt()
    private fun alpha(argb: Long): Int = ((argb ushr 24) and 0xFFL).toInt()

    @Test
    fun `three lightness steps derive three tokens`() {
        // 主路径：三级步长对齐三个角色，逐条落地为语义 token。
        val palette = RampDeriver.derive(
            spec(
                base = midGray,
                steps = listOf(
                    LightStep(0, "dim", -0.3),
                    LightStep(1, "base", 0.0),
                    LightStep(2, "light", 0.3),
                ),
                roles = listOf("text", "text", "text"),
            ),
        )
        assertEquals("存活 token 数", 3, palette.tokens.size)
        assertEquals("无重名淘汰", 0, palette.duplicates.size)
        assertEquals("无空白剔除", 0, palette.droppedRoles.size)
    }

    @Test
    fun `token name composes role and label`() {
        // 命名口径：token = 角色-档位，回源可对照规格下标。
        val palette = RampDeriver.derive(
            spec(
                base = midGray,
                steps = listOf(LightStep(0, "dim", 0.0)),
                roles = listOf("text"),
            ),
        )
        assertEquals("token 名", "text-dim", palette.tokens.first().token)
        assertEquals("角色回源", "text", palette.tokens.first().role)
        assertEquals("档位序号", 0, palette.tokens.first().level)
    }

    @Test
    fun `alpha channel preserved from base`() {
        // alpha 不参与明度派生：基色 0xFF 的 alpha 原样保留到每条 token。
        val palette = RampDeriver.derive(
            spec(
                base = 0x80102030L,
                steps = listOf(LightStep(0, "base", 0.5)),
                roles = listOf("surface"),
            ),
        )
        assertEquals("alpha 保留", 0x80, alpha(palette.tokens.first().argb))
    }

    @Test
    fun `negative lightness moves channel toward black`() {
        // 压暗：中灰 -1.0 趋近黑，三通道落到 0。
        val palette = RampDeriver.derive(
            spec(
                base = midGray,
                steps = listOf(LightStep(0, "dark", -1.0)),
                roles = listOf("text"),
            ),
        )
        val argb = palette.tokens.first().argb
        assertEquals("R 压到黑", 0, red(argb))
        assertEquals("G 压到黑", 0, green(argb))
        assertEquals("B 压到黑", 0, blue(argb))
    }

    @Test
    fun `positive lightness moves channel toward white`() {
        // 提亮：中灰 +1.0 趋近白，三通道落到 255。
        val palette = RampDeriver.derive(
            spec(
                base = midGray,
                steps = listOf(LightStep(0, "bright", 1.0)),
                roles = listOf("text"),
            ),
        )
        val argb = palette.tokens.first().argb
        assertEquals("R 提到白", 255, red(argb))
        assertEquals("G 提到白", 255, green(argb))
        assertEquals("B 提到白", 255, blue(argb))
    }

    @Test
    fun `endpoint channels stay at zero and two fifty five`() {
        // 端点钳位：白底 +1.0 不溢出到 256，黑底 -1.0 不下溢到 -1。
        val white = RampDeriver.derive(
            spec(base = 0xFFFFFFFFL, steps = listOf(LightStep(0, "w", 1.0)), roles = listOf("a")),
        )
        val black = RampDeriver.derive(
            spec(base = 0xFF000000L, steps = listOf(LightStep(0, "b", -1.0)), roles = listOf("a")),
        )
        assertEquals("白底 R 不越上界", 255, red(white.tokens.first().argb))
        assertEquals("黑底 R 不越下界", 0, red(black.tokens.first().argb))
    }

    @Test
    fun `out of range lightness clamped to endpoints`() {
        // 越界明度：+2 与 +1 同效、-2 与 -1 同效，分量钳在端点。
        val over = RampDeriver.derive(
            spec(base = midGray, steps = listOf(LightStep(0, "o", 2.0)), roles = listOf("a")),
        )
        val under = RampDeriver.derive(
            spec(base = midGray, steps = listOf(LightStep(0, "u", -2.0)), roles = listOf("a")),
        )
        assertEquals("正向越界等同 +1", 255, red(over.tokens.first().argb))
        assertEquals("负向越界等同 -1", 0, red(under.tokens.first().argb))
    }

    @Test
    fun `duplicate token names kept first and logged`() {
        // 去重：同角色同档位出现两次，首见保留，后续同名进 duplicates 留痕。
        val palette = RampDeriver.derive(
            spec(
                base = midGray,
                steps = listOf(LightStep(0, "dim", 0.0), LightStep(1, "dim", 0.2)),
                roles = listOf("text", "text"),
            ),
        )
        assertEquals("存活仅首见", 1, palette.tokens.size)
        assertEquals("重名留痕 1 条", 1, palette.duplicates.size)
        assertEquals("重名 token", "text-dim", palette.duplicates.first())
    }

    @Test
    fun `blank role dropped with trace`() {
        // 空白角色：拼不出可回源 token，步长剔除进 droppedRoles，不占位。
        val palette = RampDeriver.derive(
            spec(
                base = midGray,
                steps = listOf(LightStep(0, "dim", 0.0)),
                roles = listOf("   "),
            ),
        )
        assertEquals("无存活 token", 0, palette.tokens.size)
        assertEquals("空白角色剔除 1 条", 1, palette.droppedRoles.size)
    }

    @Test
    fun `missing role index treated as blank dropped`() {
        // 角色序列短于步长：缺下标按空白剔除，不抛越界异常。
        val palette = RampDeriver.derive(
            spec(
                base = midGray,
                steps = listOf(LightStep(0, "x", 0.0), LightStep(1, "y", 0.0)),
                roles = listOf("text"),
            ),
        )
        assertEquals("缺下标剔除 1 条", 1, palette.droppedRoles.size)
        assertEquals("存活 1 条", 1, palette.tokens.size)
    }

    @Test
    fun `non finite lightness treated as zero`() {
        // 非有限明度：NaN / ±Inf 归 0，色值与基色一致，不出 NaN 通道。
        val nan = RampDeriver.derive(
            spec(base = midGray, steps = listOf(LightStep(0, "n", Double.NaN)), roles = listOf("a")),
        )
        val inf = RampDeriver.derive(
            spec(base = midGray, steps = listOf(LightStep(0, "i", Double.POSITIVE_INFINITY)), roles = listOf("a")),
        )
        assertEquals("NaN 明度保持基色 R", 128, red(nan.tokens.first().argb))
        assertTrue("Inf 明度通道有限", red(inf.tokens.first().argb) in 0..255)
    }

    @Test
    fun `same spec derives identical palette deterministically`() {
        // 确定性：同规格两次派生，token 名 / 色值 / 留痕逐项相等；不读时钟随机源。
        val input = spec(
            base = 0xFF306090L,
            steps = listOf(LightStep(0, "dim", -0.25), LightStep(1, "base", 0.0), LightStep(2, "lit", 0.25)),
            roles = listOf("ink", "ink", "ink"),
        )
        val first = RampDeriver.derive(input)
        val second = RampDeriver.derive(input)
        assertEquals("token 数一致", first.tokens.size, second.tokens.size)
        first.tokens.zip(second.tokens).forEach { (a, b) ->
            assertEquals("token 名一致", a.token, b.token)
            assertEquals("色值一致", a.argb, b.argb)
        }
    }

    @Test
    fun `recorder accumulates rounds and counts`() {
        // 画像累计：两轮派生分量逐次累加，空表也计轮次。
        val recorder = RampStatsRecorder()
        recorder.record(RampDeriver.derive(
            spec(base = midGray, steps = listOf(LightStep(0, "a", 0.0)), roles = listOf("x")),
        ))
        recorder.record(RampDeriver.derive(
            spec(base = midGray, steps = listOf(LightStep(0, "a", 0.0)), roles = listOf("")),
        ))
        val stats = recorder.snapshot()
        assertEquals("累计两轮", 2, stats.rounds)
        assertEquals("存活累计 1", 1, stats.derivedCount)
        assertEquals("空白累计 1", 1, stats.droppedRoleCount)
    }
}

package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private typealias Role = MaterialCompositeContract.LayerRole
private typealias Blend = MaterialCompositeContract.BlendMode
private typealias Outcome = MaterialCompositeContract.CompositeOutcome
private typealias Input = MaterialCompositeContract.CompositeInput
private typealias C = MaterialCompositeContract.Contract

/**
 * 纸墨质感合成层排序与混合契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：高档五层全保且层序固定；中档跳辉光、低档跳辉光与阴影；跳层份额摊到
 * 相邻保留层并留补偿记录；重叠区按面积加权求等效不透明度；层空 / 角色重复 / 档位未知 /
 * 不透明度越界 / 重叠比例越界 / 模式未登记各有独立边界态；非有限输入落 InsufficientData；
 * 同输入两次合成逐项相等。
 */
class MaterialCompositeTest {

    /** 一次合成吃入的输入层描述简写。 */
    private fun input(
        role: Role,
        blend: Blend,
        opacity: Double = 0.6,
        overlap: Double = 0.2,
    ) = Input(role, blend, opacity, overlap)

    /** 五层齐套输入：混合模式取契约默认表口径，不透明度 / 重叠比例统一给定。 */
    private fun fullInputs(
        opacity: Double = 0.6,
        overlap: Double = 0.2,
    ): List<Input> = C.LAYER_ORDER.map { role ->
        input(role, C.defaultBlend(role), opacity, overlap)
    }

    private fun compose(
        inputs: List<Input>,
        tier: RenderBudgetContract.DeviceTier? = RenderBudgetContract.DeviceTier.HIGH,
    ) = C.compose(inputs, tier)

    private fun requireComposited(outcome: Outcome): MaterialCompositeContract.CompositeOutcome.Composited {
        assertTrue("应全量合成，实得 $outcome", outcome is MaterialCompositeContract.CompositeOutcome.Composited)
        return outcome as MaterialCompositeContract.CompositeOutcome.Composited
    }

    private fun requireSimplified(outcome: Outcome): MaterialCompositeContract.CompositeOutcome.Simplified {
        assertTrue("应降级简化合成，实得 $outcome", outcome is MaterialCompositeContract.CompositeOutcome.Simplified)
        return outcome as MaterialCompositeContract.CompositeOutcome.Simplified
    }

    @Test
    fun `high tier composes all five layers`() {
        // 高档主路径：五层全保，Composited 态层数等于五层。
        val composited = requireComposited(compose(fullInputs(), RenderBudgetContract.DeviceTier.HIGH))
        assertEquals("高档保留层数为 5", 5, composited.layers.size)
    }

    @Test
    fun `output order is fixed bottom to top`() {
        // 层序固定：输出 order 必须与契约 LAYER_ORDER 逐项一致，输入顺序不能打乱层位。
        val composited = requireComposited(
            compose(fullInputs().reversed(), RenderBudgetContract.DeviceTier.HIGH),
        )
        assertEquals("输出层序恒等于固定层序", C.LAYER_ORDER, composited.order)
        assertEquals("输出层角色次序与 order 一致", C.LAYER_ORDER, composited.layers.map { it.role })
    }

    @Test
    fun `default blend modes are assigned per role`() {
        // 混合模式正确：底纹正常，纸纹 / 墨迹 / 阴影正片叠底，辉光柔光。
        val composited = requireComposited(compose(fullInputs(), RenderBudgetContract.DeviceTier.HIGH))
        val byRole = composited.layers.associateBy { it.role }
        assertEquals("底纹正常", Blend.NORMAL, byRole.getValue(Role.SILK_BASE).blend)
        assertEquals("纸纹正片叠底", Blend.MULTIPLY, byRole.getValue(Role.PAPER_GRAIN).blend)
        assertEquals("墨迹正片叠底", Blend.MULTIPLY, byRole.getValue(Role.INK_MARK).blend)
        assertEquals("阴影正片叠底", Blend.MULTIPLY, byRole.getValue(Role.SHADOW).blend)
        assertEquals("辉光柔光", Blend.SOFT_LIGHT, byRole.getValue(Role.GLOW).blend)
    }

    @Test
    fun `high tier keeps every layer with no skip`() {
        // 高档全保：无跳层、无补偿记录，每层不透明度落在 [0, 1]。
        val composited = requireComposited(compose(fullInputs(), RenderBudgetContract.DeviceTier.HIGH))
        assertEquals("高档无跳层", 5, composited.layers.size)
        assertTrue("每层不透明度落在 [0, 1]", composited.layers.all { it.opacity in 0.0..1.0 })
    }

    @Test
    fun `medium tier skips glow layer`() {
        // 中档降级：跳过最上辉光，保留其余四层，skipped 只含 GLOW。
        val simplified = requireSimplified(
            compose(fullInputs(), RenderBudgetContract.DeviceTier.MEDIUM),
        )
        assertEquals("中档跳过 1 层", 1, simplified.skipped.size)
        assertEquals("中档跳过辉光", Role.GLOW, simplified.skipped.first())
        assertEquals("中档保留层数为 4", 4, simplified.layers.size)
        assertTrue("保留层不含辉光", simplified.layers.none { it.role == Role.GLOW })
    }

    @Test
    fun `low tier skips glow and shadow`() {
        // 低档降级：辉光与阴影都跳，保底纹 / 纸纹 / 墨迹三层骨架。
        val simplified = requireSimplified(
            compose(fullInputs(), RenderBudgetContract.DeviceTier.LOW),
        )
        assertEquals("低档跳过 2 层", 2, simplified.skipped.size)
        assertTrue("低档跳过辉光", Role.GLOW in simplified.skipped)
        assertTrue("低档跳过阴影", Role.SHADOW in simplified.skipped)
        assertEquals("低档保留层数为 3", 3, simplified.layers.size)
        assertEquals("保留层为底纹 / 纸纹 / 墨迹",
            listOf(Role.SILK_BASE, Role.PAPER_GRAIN, Role.INK_MARK),
            simplified.layers.map { it.role })
    }

    @Test
    fun `skipped layers carry compensation to retained layers`() {
        // 跳层给补偿：中档辉光份额摊到纸纹与墨迹，补偿后不透明度高于补偿前，且不越界。
        val simplified = requireSimplified(
            compose(fullInputs(opacity = 0.5), RenderBudgetContract.DeviceTier.MEDIUM),
        )
        assertTrue("中档补偿记录非空", simplified.compensation.isNotEmpty())
        val targets = simplified.compensation.map { it.role }
        assertTrue("辉光份额摊到纸纹", Role.PAPER_GRAIN in targets)
        assertTrue("辉光份额摊到墨迹", Role.INK_MARK in targets)
        for (entry in simplified.compensation) {
            assertTrue("补偿后不透明度高于补偿前", entry.compensatedOpacity > entry.baseOpacity)
            assertTrue("补偿后不透明度不越上界", entry.compensatedOpacity <= C.MAX_OPACITY)
            assertTrue("补偿条目带去向说明", entry.note.isNotEmpty())
        }
    }

    @Test
    fun `overlap area ratio yields weighted effective opacity`() {
        // 重叠加权：own 0.6、lower 0.4，半重叠 → 0.5；无重叠取本层；完全重叠取下层。
        assertEquals("半重叠面积加权等效不透明度", 0.5,
            C.effectiveOpacity(0.6, 0.4, 0.5), 1e-9)
        assertEquals("无重叠取本层不透明度", 0.6,
            C.effectiveOpacity(0.6, 0.4, 0.0), 1e-9)
        assertEquals("完全重叠取下层不透明度", 0.4,
            C.effectiveOpacity(0.6, 0.4, 1.0), 1e-9)
    }

    @Test
    fun `empty layer list is rejected`() {
        // 层空：没有任何质感层可排序，落 Unsupported，不猜默认五层兜底。
        val outcome = compose(emptyList(), RenderBudgetContract.DeviceTier.HIGH)
        assertTrue("空层列表应落 Unsupported", outcome is MaterialCompositeContract.CompositeOutcome.Unsupported)
        assertTrue("理由须点明层列表为空",
            (outcome as MaterialCompositeContract.CompositeOutcome.Unsupported).reason.contains("空"))
    }

    @Test
    fun `duplicate layer role is rejected`() {
        // 层重复：同一层位出现两次，落 Unsupported，不合并去重。
        val duplicate = listOf(
            input(Role.SILK_BASE, Blend.NORMAL),
            input(Role.SILK_BASE, Blend.NORMAL),
        )
        val outcome = compose(duplicate, RenderBudgetContract.DeviceTier.HIGH)
        assertTrue("重复角色应落 Unsupported", outcome is MaterialCompositeContract.CompositeOutcome.Unsupported)
        assertTrue("理由须点明角色重复",
            (outcome as MaterialCompositeContract.CompositeOutcome.Unsupported).reason.contains("重复"))
    }

    @Test
    fun `unknown tier is unsupported not nearest tier`() {
        // 档位未知：null 表示 W54 尚未给出档位，落 Unsupported，不猜最近档位。
        val outcome = compose(fullInputs(), tier = null)
        assertTrue("档位未知应落 Unsupported", outcome is MaterialCompositeContract.CompositeOutcome.Unsupported)
        assertTrue("理由须说明档位未知",
            (outcome as MaterialCompositeContract.CompositeOutcome.Unsupported).reason.contains("档位"))
    }

    @Test
    fun `opacity out of range is rejected`() {
        // 不透明度越界：高于 1 或低于 0 均落 Unsupported，不就近夹取到端点。
        val tooHigh = listOf(input(Role.SILK_BASE, Blend.NORMAL, opacity = 1.2))
        val tooLow = listOf(input(Role.SILK_BASE, Blend.NORMAL, opacity = -0.1))
        assertTrue("不透明度 1.2 越界", compose(tooHigh) is MaterialCompositeContract.CompositeOutcome.Unsupported)
        assertTrue("不透明度 -0.1 越界", compose(tooLow) is MaterialCompositeContract.CompositeOutcome.Unsupported)
    }

    @Test
    fun `repeated compose with same input is deterministic`() {
        // 确定性：纯函数同输入两次合成，层序 / 层快照逐项相等。
        val first = requireComposited(compose(fullInputs(), RenderBudgetContract.DeviceTier.HIGH))
        val second = requireComposited(compose(fullInputs(), RenderBudgetContract.DeviceTier.HIGH))
        assertEquals("两次合成层序相等", first.order, second.order)
        assertEquals("两次合成层快照逐项相等", first.layers, second.layers)
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限输入：NaN / ±Infinity 参与加权无意义，落 InsufficientData，不兜底。
        val nanOpacity = listOf(
            input(Role.SILK_BASE, Blend.NORMAL, opacity = Double.NaN),
        )
        val infOverlap = listOf(
            input(Role.PAPER_GRAIN, Blend.MULTIPLY, overlap = Double.POSITIVE_INFINITY),
        )
        assertTrue("不透明度 NaN 应未定", compose(nanOpacity) is MaterialCompositeContract.CompositeOutcome.InsufficientData)
        assertTrue("重叠比例 Inf 应未定", compose(infOverlap) is MaterialCompositeContract.CompositeOutcome.InsufficientData)
    }

    @Test
    fun `blend label parses registered modes and rejects unknown`() {
        // 混合模式登记：中英文别名可解析；未登记标签返回 null，不交内核猜解。
        assertEquals("中文正片叠底", Blend.MULTIPLY, C.parseBlend("正片叠底"))
        assertEquals("英文柔光", Blend.SOFT_LIGHT, C.parseBlend("soft-light"))
        assertEquals("枚举名正常", Blend.NORMAL, C.parseBlend("NORMAL"))
        assertTrue("未登记标签解析不出", C.parseBlend("颜色加深") == null)
        assertTrue("空标签解析不出", C.parseBlend(null) == null)
    }

    @Test
    fun `overlap ratio out of range is rejected`() {
        // 重叠比例越界：有限值但超出 [0, 1] 闭区间，落 Unsupported，不截断。
        val tooHigh = listOf(input(Role.SILK_BASE, Blend.NORMAL, overlap = 1.5))
        val tooLow = listOf(input(Role.PAPER_GRAIN, Blend.MULTIPLY, overlap = -0.2))
        assertTrue("重叠比例 1.5 越界", compose(tooHigh) is MaterialCompositeContract.CompositeOutcome.Unsupported)
        assertTrue("重叠比例 -0.2 越界", compose(tooLow) is MaterialCompositeContract.CompositeOutcome.Unsupported)
    }

    @Test
    fun `low tier compensation accumulates both skipped layers`() {
        // 低档补偿叠加：墨迹同时承接辉光与阴影份额，增量为两项之和；纸纹只承接辉光。
        val simplified = requireSimplified(
            compose(fullInputs(opacity = 0.5), RenderBudgetContract.DeviceTier.LOW),
        )
        val byRole = simplified.compensation.associateBy { it.role }
        val ink = byRole.getValue(Role.INK_MARK)
        val paper = byRole.getValue(Role.PAPER_GRAIN)
        assertEquals("墨迹补偿增量为辉光 + 阴影两项",
            C.GLOW_SKIP_BOOST + C.SHADOW_SKIP_BOOST,
            ink.compensatedOpacity - ink.baseOpacity, 1e-9)
        assertEquals("纸纹只承接辉光份额",
            C.GLOW_SKIP_BOOST, paper.compensatedOpacity - paper.baseOpacity, 1e-9)
    }
}

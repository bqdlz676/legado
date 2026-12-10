package io.legado.app.ui.skin.spec

import io.legado.app.core.host.bindgap.BindgapHost
import io.legado.app.core.host.bindgap.BindgapInput
import io.legado.app.core.host.bindgap.BindgapResult
import io.legado.app.core.host.bindstitch.BindstitchHost
import io.legado.app.core.host.bindstitch.BindstitchInput
import io.legado.app.core.host.bindstitch.BindstitchResult
import io.legado.app.core.host.bracketangle.AngleEvent
import io.legado.app.core.host.bracketangle.AngleHost
import io.legado.app.core.host.bracketangle.AngleStage
import io.legado.app.core.host.meanderblank.MeanderBlankHost
import io.legado.app.core.host.meanderblank.MeanderBlankModel
import io.legado.app.core.host.meanderblank.MeanderBlankState
import io.legado.app.core.host.meandergap.MeanderGapHost
import io.legado.app.core.host.meandergap.MeanderGapModel
import io.legado.app.core.host.meandergap.MeanderGapState
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneEvent
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneHost
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonEvent
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonHost
import io.legado.app.core.host.silverblank.BlankInput
import io.legado.app.core.host.silverblank.BlankResult
import io.legado.app.core.host.silverblank.SilverBlankHost
import io.legado.app.core.host.silverrule.RuleInput
import io.legado.app.core.host.silverrule.RuleResult
import io.legado.app.core.host.silverrule.SilverRuleHost

/**
 * 装帧规格展览 · 桥层（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：每条规格条目由一条 [SpecHostBridge] 把内置种子参数翻译成 core Host 调用，
 * 回读 core 快照折算展示行；尺寸 / 比率 / 角度 / 间距 / 顶点数规则单一源留在 core，
 * 本层不重复实现第二份。桥内 Host 为私有字段，构造缝可在测试替换；探针计数用于
 * 断言「桥被调」，面板侧不绕桥直调 core。
 */

/** 单条规格桥：调用对应 core Host，回读一条 [SpecEntry] 快照。 */
interface SpecHostBridge {

    /** 调用 core Host 并回读快照条目；重复调用探针累加。 */
    fun invoke(): SpecEntry

    /** 本桥已被调用次数。 */
    fun probes(): Int
}

/** 桥层共用格式化与状态名归一。 */
internal object SpecBridgeFormat {

    /** 布尔归一为「是 / 否」。 */
    fun yesNo(flag: Boolean): String = if (flag) "是" else "否"

    /** 校验有效态归一为「有效 / 无效」（校验行专用，不与是/否判定混用）。 */
    fun validText(valid: Boolean): String = if (valid) "有效" else "无效"

    /** 比率保留两位小数；NaN / 无穷不出现（core 已钳到 [0,1]）。 */
    fun ratio(value: Float): String = String.format("%.2f", value)

    /** core 四态名归一为中文展示态。 */
    fun stageName(ready: Boolean, degraded: Boolean, empty: Boolean, failed: Boolean): String = when {
        failed -> "失败"
        empty -> "空态"
        degraded -> "降级"
        ready -> "就绪"
        else -> "就绪"
    }
}

/** 回纹边饰 · 空态归集桥（core `MeanderBlankHost`）：边宽 / 单元边长 / 线宽。 */
class MeanderBlankSpecBridge(
    private val host: MeanderBlankHost = MeanderBlankHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        val state = host.resolve(
            MeanderBlankModel(borderWidth = 24, unitSide = 12, lineWidth = 2, nowMs = 0L),
        )
        val (rows, stage, reason) = when (state) {
            is MeanderBlankState.Ready -> Triple(
                listOf(
                    SpecRow("边宽", "24"),
                    SpecRow("单元边长", "12"),
                    SpecRow("线宽", "2"),
                    SpecRow("校验", SpecBridgeFormat.validText(state.stats.valid)),
                ),
                "就绪",
                null,
            )
            is MeanderBlankState.Degraded -> Triple(
                emptyList(),
                "降级",
                state.reason,
            )
            is MeanderBlankState.Empty -> Triple(
                emptyList(),
                "空态",
                state.reason,
            )
            is MeanderBlankState.Failed -> Triple(
                emptyList(),
                "失败",
                state.reason,
            )
        }
        return SpecEntry(
            key = "meander-blank",
            label = "回纹空态归集",
            familyId = SpecFamily.MEANDER.id,
            hostName = "MeanderBlankHost",
            rows = rows,
            stage = stage,
            reason = reason,
            probes = probes,
        )
    }
}

/** 回纹边饰 · 间隙测算桥（core `MeanderGapHost`）：间隙 / 线宽 / 建议隙 / 单格占宽。 */
class MeanderGapSpecBridge(
    private val host: MeanderGapHost = MeanderGapHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        val state = host.resolve(MeanderGapModel(gap = 6, lineWidth = 2, nowMs = 0L))
        val (rows, stage, reason) = when (state) {
            is MeanderGapState.Ready -> Triple(
                listOf(
                    SpecRow("单元间隙", "6"),
                    SpecRow("线宽", "2"),
                    SpecRow("建议间隙", state.stats.suggestedGap.toString()),
                    SpecRow("单格占宽", state.stats.totalOccupiedWidth.toString()),
                    SpecRow("笔画粘连", SpecBridgeFormat.yesNo(state.stats.stuck)),
                ),
                "就绪",
                null,
            )
            is MeanderGapState.Degraded -> Triple(
                emptyList(),
                "降级",
                state.reason,
            )
            is MeanderGapState.Empty -> Triple(emptyList(), "空态", state.reason)
            is MeanderGapState.Failed -> Triple(emptyList(), "失败", state.reason)
        }
        return SpecEntry(
            key = "meander-gap",
            label = "回纹间隙测算",
            familyId = SpecFamily.MEANDER.id,
            hostName = "MeanderGapHost",
            rows = rows,
            stage = stage,
            reason = reason,
            probes = probes,
        )
    }
}

/** 烫银边线 · 空态分诊桥（core `SilverBlankHost`）：版心宽 / 线距 / 转折点。 */
class SilverBlankSpecBridge(
    private val host: SilverBlankHost = SilverBlankHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        val result = host.diagnose(BlankInput(pageWidth = 120, lineGap = 10, turns = 4, nowMs = 0L))
        val (rows, stage, reason) = when (result) {
            is BlankResult.Ready -> Triple(
                listOf(
                    SpecRow("版心宽", result.snapshot.pageWidth.toString()),
                    SpecRow("线距", result.snapshot.lineGap.toString()),
                    SpecRow("转折点", result.snapshot.turns.toString()),
                    SpecRow("校验", SpecBridgeFormat.validText(result.snapshot.valid)),
                ),
                "就绪",
                null,
            )
            is BlankResult.Degraded -> Triple(
                listOf(
                    SpecRow("版心宽", result.snapshot.pageWidth.toString()),
                    SpecRow("线距", result.snapshot.lineGap.toString()),
                    SpecRow("转折点", result.snapshot.turns.toString()),
                ),
                "降级",
                result.reasonKey,
            )
            is BlankResult.Empty -> Triple(emptyList(), "空态", result.reasonKey)
            is BlankResult.Failed -> Triple(emptyList(), "失败", result.reasonKey)
        }
        return SpecEntry(
            key = "silver-blank",
            label = "烫银空态分诊",
            familyId = SpecFamily.SILVER.id,
            hostName = "SilverBlankHost",
            rows = rows,
            stage = stage,
            reason = reason,
            probes = probes,
        )
    }
}

/** 烫银边线 · 版心排规桥（core `SilverRuleHost`）：线距 / 线条数 / 余量 / 边距。 */
class SilverRuleSpecBridge(
    private val host: SilverRuleHost = SilverRuleHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        val result = host.diagnose(RuleInput(pageWidth = 118, lineGap = 10, nowMs = 0L))
        val (rows, stage, reason) = when (result) {
            is RuleResult.Ready -> Triple(
                listOf(
                    SpecRow("版心宽", result.snapshot.pageWidth.toString()),
                    SpecRow("线距", result.snapshot.lineGap.toString()),
                    SpecRow("可排线条", result.snapshot.lines.toString()),
                    SpecRow("余量", result.snapshot.remainder.toString()),
                    SpecRow("首边距", result.snapshot.headMargin.toString()),
                    SpecRow("末边距", result.snapshot.tailMargin.toString()),
                    SpecRow("较小边距", result.snapshot.sideMargin.toString()),
                    SpecRow("需缩线距", SpecBridgeFormat.yesNo(result.snapshot.needShrinkGap)),
                ),
                "就绪",
                null,
            )
            is RuleResult.Degraded -> Triple(
                listOf(
                    SpecRow("版心宽", result.snapshot.pageWidth.toString()),
                    SpecRow("线距", result.snapshot.lineGap.toString()),
                    SpecRow("可排线条", result.snapshot.lines.toString()),
                    SpecRow("余量", result.snapshot.remainder.toString()),
                    SpecRow("首边距", result.snapshot.headMargin.toString()),
                    SpecRow("末边距", result.snapshot.tailMargin.toString()),
                    SpecRow("较小边距", result.snapshot.sideMargin.toString()),
                    SpecRow("需缩线距", SpecBridgeFormat.yesNo(result.snapshot.needShrinkGap)),
                ),
                "降级",
                result.reasonKey,
            )
            is RuleResult.Empty -> Triple(emptyList(), "空态", result.reasonKey)
            is RuleResult.Failed -> Triple(emptyList(), "失败", result.reasonKey)
        }
        return SpecEntry(
            key = "silver-rule",
            label = "烫银版心排规",
            familyId = SpecFamily.SILVER.id,
            hostName = "SilverRuleHost",
            rows = rows,
            stage = stage,
            reason = reason,
            probes = probes,
        )
    }
}

/** 装订 · 帖间缝隙桥（core `BindgapHost`）：帖厚 / 张力 / 缝隙 / 衬条数。 */
class BindgapSpecBridge(
    private val host: BindgapHost = BindgapHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        val result = host.resolve(BindgapInput(sigThickness = 20, tension = 400))
        val (rows, stage, reason) = when (result) {
            is BindgapResult.Ready -> Triple(
                listOf(
                    SpecRow("单帖厚", "20"),
                    SpecRow("张力", "400"),
                    SpecRow("帖间缝", result.gap.toString()),
                    SpecRow("需加衬", SpecBridgeFormat.yesNo(result.needInsert)),
                    SpecRow("衬条数", result.insertCount.toString()),
                    SpecRow("松弛千分比", result.relaxedMilli.toString()),
                ),
                "就绪",
                null,
            )
            is BindgapResult.Degraded -> Triple(
                listOf(SpecRow("帖间缝", result.gap.toString())),
                "降级",
                result.reasonKey,
            )
            is BindgapResult.Empty -> Triple(emptyList(), "空态", result.reasonKey)
            is BindgapResult.Failed -> Triple(emptyList(), "失败", result.reasonKey)
        }
        return SpecEntry(
            key = "bind-gap",
            label = "装订帖间缝隙",
            familyId = SpecFamily.BIND.id,
            hostName = "BindgapHost",
            rows = rows,
            stage = stage,
            reason = reason,
            probes = probes,
        )
    }
}

/** 装订 · 针孔排布桥（core `BindstitchHost`）：脊高 / 针距 / 针孔数 / 孔位 / 余量。 */
class BindstitchSpecBridge(
    private val host: BindstitchHost = BindstitchHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        val result = host.resolve(BindstitchInput(spineHeight = 120, stitchPitch = 15))
        val (rows, stage, reason) = when (result) {
            is BindstitchResult.Ready -> Triple(
                listOf(
                    SpecRow("书脊高", "120"),
                    SpecRow("针距", "15"),
                    SpecRow("针孔数", result.holeCount.toString()),
                    SpecRow("末孔余量", result.tailRemainder.toString()),
                    SpecRow("需补一针", SpecBridgeFormat.yesNo(result.needExtraStitch)),
                    SpecRow("末孔位", result.holeY.lastOrNull().toString()),
                ),
                "就绪",
                null,
            )
            is BindstitchResult.Degraded -> Triple(
                listOf(
                    SpecRow("针孔数", result.holeCount.toString()),
                    SpecRow("单孔位", result.soleY.toString()),
                ),
                "降级",
                result.reasonKey,
            )
            is BindstitchResult.Empty -> Triple(emptyList(), "空态", result.reasonKey)
            is BindstitchResult.Failed -> Triple(emptyList(), "失败", result.reasonKey)
        }
        return SpecEntry(
            key = "bind-stitch",
            label = "装订针孔排布",
            familyId = SpecFamily.BIND.id,
            hostName = "BindstitchHost",
            rows = rows,
            stage = stage,
            reason = reason,
            probes = probes,
        )
    }
}

/** 拱顶石桥（core `ShelfkeystoneHost`）：石数 / 嵌紧度 / 合拢应力 / 错位判定。 */
class KeystoneSpecBridge(
    private val host: ShelfkeystoneHost = ShelfkeystoneHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        host.dispatch(ShelfkeystoneEvent.SetCount(5))
        host.dispatch(ShelfkeystoneEvent.SetFit(0.8f))
        val state = host.state
        val degraded = host.stage == io.legado.app.core.host.shelfkeystone.ShelfkeystoneStage.Degraded
        val empty = host.stage == io.legado.app.core.host.shelfkeystone.ShelfkeystoneStage.Empty
        val failed = host.stage == io.legado.app.core.host.shelfkeystone.ShelfkeystoneStage.Failed
        val rows = listOf(
            SpecRow("拱顶石数", state.spec.stoneCount.toString()),
            SpecRow("嵌紧度", SpecBridgeFormat.ratio(state.spec.wedgeFit)),
            SpecRow("合拢应力", SpecBridgeFormat.ratio(state.stressFit)),
            SpecRow("错位", SpecBridgeFormat.yesNo(state.slipped)),
        )
        return SpecEntry(
            key = "construction-keystone",
            label = "拱顶石嵌紧",
            familyId = SpecFamily.CONSTRUCTION.id,
            hostName = "ShelfkeystoneHost",
            rows = rows,
            stage = SpecBridgeFormat.stageName(!degraded && !empty && !failed, degraded, empty, failed),
            reason = host.reason,
            probes = probes,
        )
    }
}

/** 滑轮组（core `ShelfpolyspastonHost`）：绳数 / 轮径 / 提升力 / 卡死判定。 */
class PolyspastonSpecBridge(
    private val host: ShelfpolyspastonHost = ShelfpolyspastonHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        host.dispatch(ShelfpolyspastonEvent.SetRopes(4))
        host.dispatch(ShelfpolyspastonEvent.SetSheave(120))
        val state = host.state
        val degraded = host.stage == io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStage.Degraded
        val empty = host.stage == io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStage.Empty
        val failed = host.stage == io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStage.Failed
        val rows = listOf(
            SpecRow("承重绳数", state.spec.ropes.toString()),
            SpecRow("轮径", "${state.spec.sheaveMm} mm"),
            SpecRow("提升力", SpecBridgeFormat.ratio(state.lift)),
            SpecRow("卡死", SpecBridgeFormat.yesNo(state.jammed)),
        )
        return SpecEntry(
            key = "construction-polyspaston",
            label = "滑轮组提升",
            familyId = SpecFamily.CONSTRUCTION.id,
            hostName = "ShelfpolyspastonHost",
            rows = rows,
            stage = SpecBridgeFormat.stageName(!degraded && !empty && !failed, degraded, empty, failed),
            reason = host.reason,
            probes = probes,
        )
    }
}

/** 托架倾角（core `AngleHost`）：进深 / 书高 / 倾角 / 倾倒与前挡判定。 */
class BracketAngleSpecBridge(
    private val host: AngleHost = AngleHost(),
) : SpecHostBridge {

    private var probes = 0

    override fun probes(): Int = probes

    override fun invoke(): SpecEntry {
        probes += 1
        host.dispatch(AngleEvent.Measure(depth = 100, bookHeight = 60, nowMs = 0L))
        val state = host.state
        val degraded = host.stage is AngleStage.Degraded
        val empty = host.stage is AngleStage.Empty
        val failed = host.stage is AngleStage.Failed
        val rows = listOf(
            SpecRow("格板进深", state.depth.toString()),
            SpecRow("书高", state.bookHeight.toString()),
            SpecRow("倾角", "${state.angleDegrees}°"),
            SpecRow("倾倒", SpecBridgeFormat.yesNo(state.tipping)),
            SpecRow("需前挡", SpecBridgeFormat.yesNo(state.needFrontStop)),
        )
        return SpecEntry(
            key = "bracket-angle",
            label = "托架倾角",
            familyId = SpecFamily.BRACKET.id,
            hostName = "AngleHost",
            rows = rows,
            stage = SpecBridgeFormat.stageName(!degraded && !empty && !failed, degraded, empty, failed),
            reason = state.suggestion.ifEmpty { null },
            probes = probes,
        )
    }
}

/**
 * 展览聚合桥：按登记顺序逐条经各自 [SpecHostBridge] 调 core，回读全部规格快照。
 *
 * 面板 / 模型只经本桥取数，不直接持有任一 core Host；测试可替换桥列表断言分桥探针。
 */
class SpecBookBridge(
    private val bridges: List<SpecHostBridge> = defaultSpecBridges(),
) {

    /** 全量规格快照：逐条调 core，返回与桥同序的条目。 */
    fun load(): List<SpecEntry> = bridges.map { it.invoke() }
}

/**
 * 默认九条装饰几何规格桥，覆盖回纹 / 烫银 / 装订 / 拱架 / 托架五族；
 * 构造缝可在测试注入替身桥列表。
 */
internal fun defaultSpecBridges(): List<SpecHostBridge> = listOf(
    MeanderBlankSpecBridge(),
    MeanderGapSpecBridge(),
    SilverBlankSpecBridge(),
    SilverRuleSpecBridge(),
    BindgapSpecBridge(),
    BindstitchSpecBridge(),
    KeystoneSpecBridge(),
    PolyspastonSpecBridge(),
    BracketAngleSpecBridge(),
)

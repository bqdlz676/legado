package io.legado.app.ui.map.view.astro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.YueLingCardPhase
import io.legado.app.ui.map.host.YueLingCardState

/**
 * FU-239 月令卡视觉层（乙-3 天球与历法盘，挂载 D17；规格 §FU-239）。
 *
 * 卡面字段：月令名 / 节气段（当日节气 + 下一节气）/ 卦 / 中气 / 误差说明。
 * 硬门槛：误差说明必须卡面可见（[YueLingCardRenderFrame.errorNoteVisible] = true 且
 * [YueLingCardRenderFrame.errorNote] 非空），不许只进日志；失败态原因同样卡面可见。
 *
 * 数据来源：只读消费甲-3 纯算门面 `MonthLingCompute2.resolve`，结论由 host 快照回写；
 * 渲染层不直调纯算、不持 View、不读历书文件。
 *
 * 命名避让：既有 host 件 `YueLingCardView` 已占名，本视觉件以 Render 后缀落位，不覆盖。
 */

/** 月令卡视觉帧：由 [YueLingCardState] 纯算拆出卡面行清单。 */
data class YueLingCardRenderFrame(
    val phase: YueLingCardPhase,
    val lingLabel: String,
    val season: String,
    val termName: String,
    val nextTermName: String,
    val guaName: String,
    val zhongQi: String,
    val errorToleranceDays: Double,
    val errorNote: String,
    val errorNoteVisible: Boolean,
    val showMessage: Boolean,
    val message: String?,
)

/** FU-239 月令卡视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object YueLingCardRenderPlan {

    /** 由 host 快照推导卡面帧；误差说明可见位做硬门槛收口。 */
    fun build(state: YueLingCardState): YueLingCardRenderFrame {
        val errorVisible = state.phase == YueLingCardPhase.READY &&
            state.errorNoteVisible &&
            state.errorNote.isNotBlank()
        return YueLingCardRenderFrame(
            phase = state.phase,
            lingLabel = state.lingLabel,
            season = state.season,
            termName = state.termName,
            nextTermName = state.nextTermName,
            guaName = state.guaName,
            zhongQi = state.zhongQi,
            errorToleranceDays = state.errorToleranceDays,
            errorNote = state.errorNote,
            errorNoteVisible = errorVisible,
            showMessage = state.phase != YueLingCardPhase.READY,
            message = state.message,
        )
    }

    /** 误差说明文案：平气近似锚点，日级容差，不做钟点精度。 */
    fun buildErrorNote(toleranceDays: Double): String =
        "平气近似锚点：交节日误差 ±${toleranceDays} 天（日级，不做钟点精度）"

    /** 卦名标签；查表未命中留空时落占位，不臆配卦名。 */
    fun guaLabel(guaName: String): String = guaName.ifEmpty { "卦位未命中" }

    /** 节气段标签：当日节气 → 下一节气。 */
    fun termSegmentLabel(termName: String, nextTermName: String): String =
        if (termName.isEmpty()) "节气段未解得" else "$termName → $nextTermName"

    /** 卡面标题：月令名 + 所属季；未解得回落占位。 */
    fun titleLabel(lingLabel: String, season: String): String =
        if (lingLabel.isEmpty()) "月令未就绪" else "$lingLabel · $season"
}

/**
 * FU-239 月令卡 Composable。
 *
 * @param state host 侧不可变快照。
 * @param modifier 外层修饰符。
 */
@Composable
fun YueLingCardRender(
    state: YueLingCardState,
    modifier: Modifier = Modifier,
) {
    val frame = YueLingCardRenderPlan.build(state)
    Column(modifier = modifier.padding(12.dp)) {
        BasicText(YueLingCardRenderPlan.titleLabel(frame.lingLabel, frame.season))
        BasicText("节气段：" + YueLingCardRenderPlan.termSegmentLabel(frame.termName, frame.nextTermName))
        BasicText("消息卦：" + YueLingCardRenderPlan.guaLabel(frame.guaName))
        BasicText("中气：" + frame.zhongQi.ifEmpty { "未解得" })

        // 硬门槛：误差说明只在可见位为真时上屏；隐藏态不渲染该行，不进日志兜底。
        if (frame.errorNoteVisible) {
            BasicText(frame.errorNote)
        }

        if (frame.showMessage) {
            frame.message?.let { BasicText(it) }
        }
    }
}

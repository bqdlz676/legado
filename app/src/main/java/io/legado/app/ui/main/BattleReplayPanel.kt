package io.legado.app.ui.main

import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.legado.app.ui.map.crossing.model.Morale

/**
 * 战役回放面板 · 原生控件渲染层（不引 Compose）。
 *
 * 职责：把桥接层 [ReplayDeck] 逐回合铺成卡片行——关键帧 / 终局判定 / 每回合阵营兵力·折损·
 * 士气·补给 / 兜底告警逐项可见。纯渲染：不补假战果、不猜胜负；空态与缺件标注由调用侧串传入。
 *
 * 配色口径沿用既有战役面板：深墨底 [BG_PANEL]、米色正文 [TEXT_MAIN]、云灰备注 [TEXT_MUTED]；
 * 不在此另造色值或圆角动效。
 */
object BattleReplayPanel {

    private const val BG_PANEL = 0xCC1B1410.toInt()
    private const val TEXT_MAIN = 0xFFE8D9B8.toInt()
    private const val TEXT_MUTED = 0xFF9A8F76.toInt()

    /** 装配整局回放视图；[deck] 任一列表为空都出对应兜底行，不留空白。 */
    fun build(context: Context, deck: ReplayDeck): ScrollView {
        val scroll = ScrollView(context)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 18, 24, 24)
            setBackgroundColor(BG_PANEL)
        }
        scroll.addView(
            column,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        // 关键帧带：开战 / 转折 / 失守 / 终局，逐帧一行。
        if (deck.keyframes.isNotEmpty()) {
            column.addView(sectionTitle(context, "战局关键帧"))
            deck.keyframes.forEach { column.addView(noteLine(context, it)) }
        }

        // 终局判定：命中终局口径才出，无终局不冒充「战果吻合」。
        deck.outcomeLabel?.let {
            column.addView(sectionTitle(context, "终局判定"))
            column.addView(bodyLine(context, it))
        }

        // 逐回合卡片：一回合一张，兵力 / 折损 / 士气 / 补给按阵营成行。
        deck.cards.forEach { card ->
            column.addView(sectionTitle(context, "第 ${card.turn} 回合"))
            card.sideLines.forEach { line ->
                val text = "${line.sideName}　兵力 ${fmt(line.strengthBefore)}→" +
                    "${fmt(line.strengthAfter)}　折损 ${fmt(line.strengthLoss)}" +
                    "　士气 ${line.moraleBefore.label()}→${line.moraleAfter.label()}" +
                    "　补给 ${fmt(line.supplyBefore)}→${fmt(line.supplyAfter)}"
                column.addView(bodyLine(context, text))
            }
            card.note?.let { column.addView(noteLine(context, it)) }
            card.stateLabel?.let { column.addView(noteLine(context, it)) }
        }

        // 兜底告警：缺回合 / 内核阻断 / 数据不足逐项明示，不跳过、不抹平。
        deck.warnings.forEach { column.addView(noteLine(context, "⚠ $it")) }

        // 整局无卡片且无告警：显式空态行，不允许面板留空白。
        if (deck.cards.isEmpty() && deck.warnings.isEmpty()) {
            column.addView(noteLine(context, "回合推演暂缺，沙盘推演为准"))
        }
        return scroll
    }

    private fun sectionTitle(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(TEXT_MAIN)
        textSize = 13f
        setPadding(0, 12, 0, 4)
    }

    private fun bodyLine(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(TEXT_MAIN)
        textSize = 12.5f
        setPadding(0, 2, 0, 2)
    }

    private fun noteLine(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(TEXT_MUTED)
        textSize = 12f
        setPadding(0, 2, 0, 2)
    }

    private fun fmt(value: Double): String = "%.1f".format(value)

    private fun Morale.label(): String = when (this) {
        Morale.HIGH -> "高昂"
        Morale.STEADY -> "平稳"
        Morale.WAVERING -> "动摇"
        Morale.BROKEN -> "溃散"
    }
}

package io.legado.app.ui.map.crossing.shell

import androidx.compose.ui.graphics.Color
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale

/**
 * 壳层共享小工具（纯 JVM / 配色口径）。
 *
 * 为什么单列：对比壳、名册表壳、军图画布都消费同一套势力配色与中文短标；抽到公共件后，
 * 各子壳拆出时不再各自复制一份 `when` 分支，调手感 / 改文案只改这里。
 */

/** 势力棋子底色：己方暖金 / 敌方灰青 / 盟友古铜 / 中立灰褐。 */
internal fun pieceColor(role: FactionRole): Color = when (role) {
    FactionRole.OWN -> Color(CrossingTokens.brandGold)
    FactionRole.ENEMY -> Color(CrossingTokens.stoneBlue)
    FactionRole.ALLY -> Color(CrossingTokens.brandCopper)
    FactionRole.NEUTRAL -> Color(CrossingTokens.textTertiary)
}

/** 色弱形状编码：与底色 [pieceColor] 并列的第二区分维度，色盲 / 低对比下阵营仍可辨。 */
internal enum class FactionShape { CIRCLE, TRIANGLE, SQUARE, DIAMOND }

/** 阵营 → 形状：己方圆 / 敌方三角 / 盟友方块 / 中立菱形；图例与棋子内标同源同形。 */
internal fun FactionRole.shape(): FactionShape = when (this) {
    FactionRole.OWN -> FactionShape.CIRCLE
    FactionRole.ENEMY -> FactionShape.TRIANGLE
    FactionRole.ALLY -> FactionShape.SQUARE
    FactionRole.NEUTRAL -> FactionShape.DIAMOND
}

/** 行军路线色：己方朱砂主线 / 敌方灰青 / 盟友古铜 / 中立灰褐。 */
internal fun routeColor(role: FactionRole): Color = when (role) {
    // 己方行军主线走朱砂（军图「朱砂标注路径」口径；绢帛纸白底对比达标）；
    // 棋子营寨仍留暖金，路线与营寨靠色相分层，不挤在同一色里。
    FactionRole.OWN -> Color(CrossingTokens.textAccent)
    FactionRole.ENEMY -> Color(CrossingTokens.stoneBlue)
    FactionRole.ALLY -> Color(CrossingTokens.brandCopper)
    FactionRole.NEUTRAL -> Color(CrossingTokens.textTertiary)
}

/** 兵力取一位小数展示（截断到 0.1，与既有壳层口径一致）。 */
internal fun Double.round1(): Double = (this * 10).toInt() / 10.0

/** 意图中文短标：与手势映射表共用同一套命名。 */
internal fun Intent.label(): String = when (this) {
    Intent.FIGHT -> "应战"
    Intent.ROUT -> "溃逃"
    Intent.BREAKOUT -> "突围"
    Intent.AMBUSH -> "设伏"
    Intent.RETREAT -> "撤退"
    Intent.SUPPORT -> "支援"
    Intent.ADVANCE -> "进军"
    Intent.FLANK -> "包抄"
    Intent.SEIZE -> "夺隘"
    Intent.RAPID -> "急行军"
    Intent.CONTINUE -> "续进"
    Intent.HOLD -> "据守"
}

/** 士气档位中文短标。 */
internal fun Morale.label(): String = when (this) {
    Morale.HIGH -> "高昂"
    Morale.STEADY -> "平稳"
    Morale.WAVERING -> "动摇"
    Morale.BROKEN -> "溃散"
}

/** 盲区文案缺省占位：引擎未下发 blindZoneLabel 时的中文兜底，不留空白。 */
internal const val DEFAULT_BLIND_ZONE_LABEL = "情报空白区：方位不明"

/** 终局档位中文短标。 */
internal fun BattleStatus.label(): String = when (this) {
    BattleStatus.ONGOING -> "进行中"
    BattleStatus.VICTORY -> "胜"
    BattleStatus.DEFEAT -> "败"
    BattleStatus.DRAW -> "平"
}

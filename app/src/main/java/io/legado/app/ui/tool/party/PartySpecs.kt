package io.legado.app.ui.tool.party

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.legado.app.ui.card.CardTokens

/**
 * D19「党史（仅四渡赤水反事实）」模块常量单源（切片-25 :32–:33「马克思/党史卡片」、:65 边框判据）。
 *
 * 为什么收口到本对象：验收判据 2 要求色值 / 圆角 / 间距 / 字号只在 token 处定义一份；
 * 本模块不新造裸色值，颜色一律在卡片组件内引用 [CardTokens] 既有语义色，本对象只转发既有数值
 * 或注明与哪个既有值同值。适用条件：仅服务 `ui/tool/party/` 内的模型、时间线纯函数与党史卡片，
 * 非本模块场景不要跨包引用。
 */
object PartySpecs {

    // ─────────────────────────── 边框 / 外形 ───────────────────────────

    /**
     * 党史卡边框宽度 1dp（切片-25 :33「党史卡同尺寸，边框换朱砂 #C23B2E」、:65 边框合规判据）。
     * 基座 [CardTokens.cardBorderWidth] 为 0（默认卡 0 边框），本变体属原文指定边框例外，由卡片内容层自补。
     */
    val borderWidth: Dp = 1.dp

    /**
     * 党史卡边框色：朱砂 0xFFC23B2E 本体在 [CardTokens.cinnabar]（卡域单源），本处只转发。
     * 为什么不把色值搬进本对象：`ui/tool/party` 依赖 `ui/card`，若把卡域色搬下来，
     * `ui/card` 反过来要依赖工具模块，依赖方向就倒挂了。故色值只能转发、不能新建。
     */
    val cpcBorderColor: Color = CardTokens.cinnabar

    /** 马克思卡边框色：暖金 0xFFD4A54A 本体在 [CardTokens.warmGold]，同上只转发不新建。 */
    val marxBorderColor: Color = CardTokens.warmGold

    /** 卡片圆角：与基座卡片圆角 16dp 同值，直接转发 [CardTokens.cardRadius]，不另造 dp。 */
    val cardRadius: Dp = CardTokens.cardRadius

    /** 卡片内边距：与基座卡片间距 12dp 同值，直接转发 [CardTokens.cardGap]，保证文字不贴 1px 边框。 */
    val cardGap: Dp = CardTokens.cardGap

    // ─────────────────────────── 字号阶梯（转发基座既有 sp） ───────────────────────────

    /** 竖排主标题 18sp：规格五「竖排标题 18sp 暖金 Bold」；同口径 [CardTokens.text18]。 */
    val titleSize: TextUnit = CardTokens.text18

    /** 副标题 12sp：规格五「副标题 12sp 石青」；同口径 [CardTokens.text12]。 */
    val subtitleSize: TextUnit = CardTokens.text12

    /** 条目正文 11sp：条目名 / 决策要点；同口径 [CardTokens.text11]。 */
    val bodySize: TextUnit = CardTokens.text11

    /** 辅助标注 10sp：日期 / 地点 / 时间线两端年份；同口径 [CardTokens.text10]。 */
    val auxSize: TextUnit = CardTokens.text10

    // ─────────────────────────── 底面与磨砂 ───────────────────────────

    /** 深墨透底透明度 15%：规格五「底色毛玻璃 + 深墨 15% 透底」；与发现页马克思卡深墨 15% 同值。 */
    const val inkTintAlpha: Float = 0.15f

    /** 磨砂模糊半径 18dp：口径同发现页其他磨砂卡（马克思卡 heroFrostBlur），旧版系统不挂模糊层时由深墨透底兜底。 */
    val frostBlurRadius: Dp = 18.dp

    /** 时间线横线透明度 0.6：与马克思卡时间线同档，避免横线抢标题视觉。 */
    const val timelineLineAlpha: Float = 0.6f

    // ─────────────────────────── 文案兜底（文件域内，不改 strings.xml） ───────────────────────────

    /** 节点无数据待核文案：未接入公开源时上卡渲染，不留白、不占位假条目。 */
    const val pendingNodeText: String = "节点待核 · 未接入公开源"

    /** 时间线年份缺源兜底文案：两端日期空白时渲染，不显示示例年份。 */
    const val pendingYearText: String = "时间待核"

    /** 反事实结论标签：凡由推演引擎结算出的分支结论必须显式带此标记「非史实」（契约 D19 口径）。 */
    const val nonFactualTag: String = "非史实 · 反事实推演"

    /** 竖排标题字数上限：口径同典籍竖卡 / 马克思卡（6 字以内逐字换行，超出前五字加省略号），规格未另给上限。 */
    const val titleMaxChars: Int = 6
}

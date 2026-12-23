package io.legado.app.ui.components.material

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 三层视觉材质统一 token（磨砂毛玻璃 / 暖金辉光 / 纸面颗粒）。
 *
 * 口径：色值全部回既有 token 单源（[io.legado.app.ui.components.EasternTokens] /
 * [io.legado.app.ui.components.ComponentTokens]），本件只立材质档位（种子 / 平铺块 / 透明度系数 /
 * 辉光半径比例），不内联裸色值；护栏测试 `DesignTokenGuardTest` 对新文件夹同样禁 8 位 hex 字面量。
 *
 * 选用表（什么场景用哪一层）：
 *  - [FrostMaterial]：悬浮于彩色 / 图文背景之上的浮层——对话框背板、半屏 Sheet 背板、底栏、
 *    悬浮工具条；要求背后内容可透见并被柔化，不用于实心卡片（卡片走 `ui/card/` 域）。
 *  - [WarmGoldGlow]：节点 / 按钮 / 标题的外圈光晕——中心节点、选中态、呼吸提示；要求光由核心
 *    向外衰减，不用于描边（描边走 `EasternTokens.goldStroke`）。
 *  - [PaperGrain]：纸面 / 雾面之上的颗粒叠层——阅读页纸底、磨砂面补充质感、封面卡片纸纹；
 *    只做叠层装饰，不承担底色。
 */
object MaterialTokens {

    // ── 纸面颗粒 ─────────────────────────────────────────────────────────────

    /** 颗粒种子：固定种子保证跨组合 / 跨帧颗粒位置稳定，不闪烁；换种子才换纸纹。 */
    const val GRAIN_SEED: Long = 20261213L

    /** 颗粒平铺块边长（dp）；块内逐像素随机，ImageShader 按 Repeated 平铺。 */
    val GRAIN_TILE_DP: Dp = 128.dp

    /** 纸面颗粒强度（叠层 alpha 系数，0f..1f）。 */
    const val PAPER_GRAIN_ALPHA: Float = 0.05f

    /** 磨砂面颗粒强度（比纸面略弱，避免雾面起噪）。 */
    const val FROST_GRAIN_ALPHA: Float = 0.04f

    // ── 磨砂分层底色（透明度派生点，调用侧不再裸写 alpha） ──────────────────────

    /** 磨砂暖染：暖金 8%，压在绢帛底之上的一层暖雾。 */
    const val FROST_WASH_ALPHA: Float = 0.08f

    /** 磨砂顶部受光：白 6%，线性渐变到中部消失，模拟案上斜照。 */
    const val FROST_SHEEN_ALPHA: Float = 0.06f

    // ── 辉光三层（半径为面短边的比例；衰减档位收口此处） ────────────────────────

    /** 外层辉光半径比例：最远一圈柔光，罩住整个面。 */
    const val GLOW_OUTER_RADIUS: Float = 1.0f

    /** 中层辉光半径比例：暖雾主晕。 */
    const val GLOW_MID_RADIUS: Float = 0.66f

    /** 内层核心半径比例：紧贴内容的亮芯。 */
    const val GLOW_CORE_RADIUS: Float = 0.34f

    /** 外层辉光强度系数（叠 colorGlow 基准 alpha）。 */
    const val GLOW_OUTER_ALPHA: Float = 0.55f

    /** 中层辉光强度系数。 */
    const val GLOW_MID_ALPHA: Float = 0.8f

    /** 内层核心强度系数。 */
    const val GLOW_CORE_ALPHA: Float = 1.0f

    /** 内层核心金的底色 alpha（金本身不带透明，核心单独压一档弱金）。 */
    const val GLOW_CORE_GOLD_ALPHA: Float = 0.18f
}

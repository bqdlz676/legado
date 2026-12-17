package io.legado.app.ui.main.chrono

import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.InkParticleCaps

/**
 * 落文 · 纪年页视觉 token（ui/main/chrono 独占）。
 *
 * 颜色取 12 色语义契约在暗底下的派生值；纪年页材质为「gradient mesh 暗底暖光渐变」，
 * 不用绢帛纸白铺满。底栏几何 / 模糊参数取微交互契约「纪年页毛玻璃底栏」原文数值。
 *
 * 单源收口（D23）：可对齐的语义色 / 共享时长转发到唯一真值源
 * io.legado.app.ui.components.ComponentPalette，本对象只做 Compose 类型转换
 * （Long → [Color]、Int → [Long]）。暗底派生色（深底 / 暖光面 / 暗底浅字分隔线等）
 * 在源端无对应档位，保留本地副本；弹簧规格、底栏几何与粒子 / 帧率预算属本域专属参数，
 * 同样本地保留。
 */
object ChronoTokens {

    // —— 暗底暖光配色（语义对齐 12 色契约，暗底派生）——
    /** 暗底：深墨暖褐（暗底派生，源端无对应档位，本地保留） */
    val bgDeep: Color = Color(0xFF12100D)
    /** 暖光 mesh：左上烛光暖褐（暗底派生，源端无对应档位，本地保留） */
    val bgWarm: Color = Color(0xFF2A2118)
    /** 卡片 / 行底：暖绢 8% 透明（暗底派生，源端 BG_SURFACE 为纸面浅色，不同档，本地保留） */
    val bgSurface: Color = Color(0x14F2EADB)
    /** 茶玻遮罩 */
    val bgOverlay: Color = Color(ComponentPalette.BG_OVERLAY)
    /** 主文字：暗底浅字（反色派生，源端 TEXT_PRIMARY 为墨色，不同档，本地保留） */
    val textPrimary: Color = Color(0xFFF2EADB)
    /** 副文字：暗底浅茶褐（派生色，源端 TEXT_SECONDARY 为纸面茶褐，不同档，本地保留） */
    val textSecondary: Color = Color(0xFFB9AD94)
    val textTertiary: Color = Color(ComponentPalette.TEXT_TERTIARY)
    val textAccent: Color = Color(ComponentPalette.TEXT_ACCENT)
    val brandGold: Color = Color(ComponentPalette.BRAND_GOLD)
    val brandCopper: Color = Color(ComponentPalette.BRAND_COPPER)
    val colorLink: Color = Color(ComponentPalette.COLOR_LINK)
    /** 暗底浅字分隔线 8%（派生色，源端 COLOR_DIVIDER 为墨色细线，不同档，本地保留） */
    val colorDivider: Color = Color(0x14F2EADB)
    val colorGlow: Color = Color(ComponentPalette.COLOR_GLOW)

    /** 朱砂按压泛色（InkButton 基类：0 → 8%，120ms 回落）。
     *  与源端 [ComponentPalette.PRESS_HOVER_ACCENT_ALPHA] 同口径；按 A8 收口口径
     *  墨触覆盖透明度本批保留本地副本，不在本单委托。 */
    const val PRESS_ALPHA: Float = 0.08f
    val MICRO_MS: Long = ComponentPalette.DURATION_MICRO.toLong()

    // —— 毛玻璃底栏几何（微交互契约第 3 项，值不可变）——
    /** 底栏宽 338dp */
    const val BAR_WIDTH_DP: Float = 338f
    /** 底栏高 64dp */
    const val BAR_HEIGHT_DP: Float = 64f
    /** 胶囊圆角 32dp */
    const val BAR_RADIUS_DP: Float = 32f
    /** 背面地图实时模糊半径 18px */
    const val BAR_BLUR_PX: Float = 18f
    /** 背面亮度压到 0.62 */
    const val BAR_BRIGHTNESS: Float = 0.62f
    /** 升起面板高度 400dp */
    const val PANEL_HEIGHT_DP: Float = 400f
    /** 收起落回时的过冲回弹 10px */
    const val PANEL_OVERSHOOT_PX: Float = 10f
    /** 面板拖拽超过 1/3 高度或快速下甩即关闭 */
    const val CLOSE_DRAG_FRACTION: Float = 1f / 3f

    // —— 曲线 / 时长 ——
    /**
     * 面板升降弹簧：契约气泡 spring cubic-bezier(.34,1.56,.64,1)（overshoot 回弹）。
     * Compose Spring 口径按回弹感映射：低阻尼出 overshoot，质量取 0.64；刚度取常用中值，
     * 真机手感待荣耀 WIN 验证后微调。源端弹簧档（气泡 / Sheet / 浮入）无同档阻尼刚度，
     * 质量系数源端未收录，本地保留。
     */
    const val SPRING_DAMPING: Float = 0.34f
    const val SPRING_STIFFNESS: Float = 380f
    const val SPRING_MASS: Float = 0.64f
    /** 微交互 120ms */
    val BAR_PRESS_MS: Long = ComponentPalette.DURATION_MICRO.toLong()

    // —— 粒子 / 帧率预算（纪年金环：环形粒子 + 流动数字粒子，上限 80，55fps；档位转发切片-03 共享上限）——
    const val RING_COUNT: Int = 48
    const val FLOW_COUNT: Int = 32

    /** 环 48 + 流 32 = 80，对齐切片-03 纪年金环档 [InkParticleCaps.CHRONO]。 */
    const val PARTICLE_CAP: Int = InkParticleCaps.CHRONO

    /** 帧率底线 55fps，对齐切片-03 纪年金环档 [InkParticleCaps.CHRONO_FPS_FLOOR]。 */
    const val FPS_FLOOR: Int = InkParticleCaps.CHRONO_FPS_FLOOR
    /** 单帧预算 16ms（源端 FRAME_BUDGET_MS 为 Long 档，本地按 Float 口径保留） */
    const val FRAME_BUDGET_MS: Float = 16f
}

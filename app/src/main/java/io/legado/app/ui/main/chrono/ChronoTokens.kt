package io.legado.app.ui.main.chrono

import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentPalette

/**
 * 落文 · 纪年页视觉 token（ui/main/chrono 独占）。
 *
 * 材质定稿（G-9）：纪年页与全应用墨纸皮肤一致，根屏铺绢帛纸白 [ComponentTokens.bgPage]，
 * 条目 / 卡片面取 [ComponentTokens.bgSurface]，字色三级走 ComponentTokens 语义槽，随深浅皮肤
 * 自动切换；本对象不另立暗底暖光 mesh 口径。可对齐的语义色 / 共享时长一律转发唯一真值源
 * io.legado.app.ui.components.ComponentPalette，本对象只做 Compose 类型转换
 * （Long → [Color]、Int → [Long]）；弹簧规格、底栏几何与粒子 / 帧率预算属本域专属参数，本地保留。
 *
 * 遗留基线保留：下方 [bgSurface] / [textPrimary] / [textSecondary] / [colorDivider] 为旧暗底
 * 派生副本，登记在 DesignTokenGuardTest 遗留基线清单内；本槽按规矩不改测试文件，待契约基线
 * 清单同步摘除后整组删除。新代码请取 [io.legado.app.ui.components.ComponentTokens] 同名槽，
 * 不要再引用本组旧副本。
 */
object ChronoTokens {

    // —— 遗留基线保留（旧暗底派生副本，待契约同步摘除；新代码勿引用）——
    /** 卡片 / 行底：暖绢 8% 透明（旧暗底派生，源端 BG_SURFACE 为纸面浅色，本地副本待摘除） */
    val bgSurface: Color = Color(0x14F2EADB)
    /** 主文字：暗底浅字（旧暗底派生，源端 TEXT_PRIMARY 为墨色，本地副本待摘除） */
    val textPrimary: Color = Color(0xFFF2EADB)
    /** 副文字：暗底浅茶褐（旧暗底派生，源端 TEXT_SECONDARY 为纸面茶褐，本地副本待摘除） */
    val textSecondary: Color = Color(0xFFB9AD94)
    /** 暗底浅字分隔线 8%（旧暗底派生，源端 COLOR_DIVIDER 为墨色细线，本地副本待摘除） */
    val colorDivider: Color = Color(0x14F2EADB)

    /** 茶玻遮罩 */
    val bgOverlay: Color = Color(ComponentPalette.BG_OVERLAY)
    val textTertiary: Color = Color(ComponentPalette.TEXT_TERTIARY)
    val textAccent: Color = Color(ComponentPalette.TEXT_ACCENT)
    val brandGold: Color = Color(ComponentPalette.BRAND_GOLD)
    val brandCopper: Color = Color(ComponentPalette.BRAND_COPPER)
    val colorLink: Color = Color(ComponentPalette.COLOR_LINK)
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

    // —— 粒子 / 帧率预算（纪年金环：环形粒子 + 流动数字粒子，上限 80，55fps）——
    const val RING_COUNT: Int = 48
    const val FLOW_COUNT: Int = 32
    const val PARTICLE_CAP: Int = 80
    const val FPS_FLOOR: Int = 55
    /** 单帧预算 16ms（源端 FRAME_BUDGET_MS 为 Long 档，本地按 Float 口径保留） */
    const val FRAME_BUDGET_MS: Float = 16f
}

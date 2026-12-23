package io.legado.app.ui2.settingspage

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.contract.ComponentSystemParams

/**
 * 设置行版式 token 单源（切片-25 §十二「设置行卡片」:56 逐字落地）。
 *
 * 纯数值、零 Compose / Android 依赖，普通 JVM 单测可直接断言；渲染层只取本表，
 * 不在组件里另写同名字面量（dp / sp 档位漂移由单测兜住）。
 *
 * 规格原文（docs/落文-规格切片/切片-25-卡片设计规格.md:56）：
 * 「每行 48dp：标题竖排 14sp 墨色 + 当前值 12sp 石青 + 箭头；分组间隔 16dp，无卡片框只靠云灰细线分隔」。
 */
object SettingsRowTokens {

    /**
     * 每行高度 dp：48dp（切片-25:56「每行 48dp」）。
     * 转发 [ComponentSystemParams.MIN_TOUCH_TARGET_DP]：该常量注释已锚定同一条设置行口径，
     * 触控下限与行高共用一个真值，不另立第二份 48。
     */
    const val ROW_HEIGHT_DP: Int = ComponentSystemParams.MIN_TOUCH_TARGET_DP

    /**
     * 分组间隔 dp：16dp（切片-25:56「分组间隔 16dp」）。
     * 转发共享间距 XL 档 [ComponentPalette.SPACE_XL_DP]，不在设置域自造间距阶梯。
     */
    const val GROUP_GAP_DP: Int = ComponentPalette.SPACE_XL_DP

    /** 行标题字号 sp：14sp 墨色（切片-25:56「标题竖排 14sp 墨色」）。 */
    const val TITLE_FONT_SP: Int = 14

    /** 当前值 / 副标题字号 sp：12sp 石青（切片-25:56「当前值 12sp 石青」）。 */
    const val VALUE_FONT_SP: Int = 12
}

package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 尺寸 / 间距 / 圆角 / 字号 / 几何常量单源（纯 JVM，无 Android 依赖）。
 *
 * 出处：切片-27 §4.2（279–291 行）逐条量化；既有同值先例在 KDoc 内标注，
 * 本层只增不改 `SkyParams` / `GlobeParams` / `ComponentPalette` 既有冻结值（§2.2 第 3 条）。
 * 适用条件：道相（国学相位）全部屏幕 UI 与球面叠加图元取这里的常量；
 * 换算成 dp / sp 的工作留在 S2 绘制单，本对象只存纯数值，不碰 Compose 与资源。
 */
object CosmoParams {

    /** 直射点视觉直径 8dp；既有 `SUN_DISC_DIAMETER=8f` 是世界单位，屏幕视觉直径单列本常量，不混用单位（§4.2.1）。 */
    const val SUBSOLAR_DOT_DIAMETER_DP: Float = 8f

    /** 五方锚点视觉直径 8dp = 既有标记点 4dp 的 2 倍（§4.2.2 / 冲突 15）。 */
    const val ANCHOR_DOT_DIAMETER_DP: Float = 8f

    /** 可点热区下限 48dp；挂件 / 律徽 / 速度点 / 盘心轻点全部 ≥48dp，不设更小可点区（§4.2.1、§4.7.5）。 */
    const val HIT_ZONE_SIDE_DP: Float = 48f

    /** 回归线线宽 ≤2dp（§4.2.3）；与经纬网格并入同一条 Path 一次描边，不另开 pass（冲突 3）。 */
    const val TROPIC_LINE_WIDTH_DP: Float = 2f

    /** 物候线宽 2dp（§4.2.3）；雪线不画线，走既有积雪阈值着色，本层不造白色线条。 */
    const val HOU_LINE_WIDTH_DP: Float = 2f

    /** 物候线 alpha 0.20；刻度层不抢主角，仅作纬度带提示（§4.2.3、§4.3 第 8 条）。 */
    const val HOU_LINE_ALPHA: Float = 0.20f

    /** 五方锚点灰态 alpha 0.35；非当令挂 `textTertiary`，当令转 `brandGold`（§4.2.2、§4.3 第 4 条）。 */
    const val ANCHOR_ALPHA_DORMANT: Float = 0.35f

    /** 卦名字号 14sp，与既有 `STAR_LABEL_FONT_SP=14f` 同值；字号下限 14sp，不随缩放变小（§4.2.4、§4.7.6）。 */
    const val GUA_LABEL_FONT_SP: Float = 14f

    /** 历法牌正文 14sp，与既有 `SHEET_BODY_FONT_SP=14f` 同值（§4.2.5）。 */
    const val PANEL_BODY_FONT_SP: Float = 14f

    /** 月令卡标题 16sp，与既有 `SHEET_TITLE_FONT_SP=16f` 同值（§4.2.7）。 */
    const val PANEL_TITLE_FONT_SP: Float = 16f

    /** 月令卡圆角 20dp，复用 Sheet 壳圆角，不新增卡片圆角档位（§4.2.7、§4.7.1）。 */
    const val CARD_RADIUS_DP: Float = 20f

    /** 卡内列表间距 8dp，与既有 `LIST_SPACING_DP=8f` 同值；间距下限 8dp（§4.2.7、§4.7.7）。 */
    const val LIST_SPACING_DP: Float = 8f

    /** 标签距球面标记 8dp，与既有 `LABEL_GAP_DP=8f` 同值（§4.2.8/9）。 */
    const val LABEL_GAP_DP: Float = 8f

    /** 节气盘盘径 ≥96dp；小屏遮挡观感列真机待验 🟢黄（§4.2.6）。 */
    const val PANEL_MIN_DIAMETER_DP: Float = 96f

    /** 悬停外扩倍率 1.3×，120ms 回弹，抬手无残留（§4.4 第 2 条）。 */
    const val HOVER_SCALE: Float = 1.3f

    /** 按下首阶段放大倍率 1.6×，60ms 起手后接 1200ms 呼吸，两阶段可分辨（§4.4 第 3 条）。 */
    const val PRESS_SCALE: Float = 1.6f

    /** 悬停 / 点触反馈时长 120ms，复用既有 `DURATION_MICRO=120`（§4.2.8、§4.7.4）。 */
    const val HOVER_DURATION_MS: Long = 120L

    /** 签切换 / 拨盘吸附 spring 时长 250ms，复用既有 `DURATION_CARD=250`（§4.2.8、§4.7.4）。 */
    const val SWITCH_DURATION_MS: Long = 250L

    /** 标记呼吸周期 1200ms，与既有 `MARKER_PULSE_PERIOD_MS=1200L` 同值（§4.4 第 3 条）。 */
    const val PULSE_PERIOD_MS: Long = 1200L

    /** 禁用态 alpha 0.30，复用既有 `DISABLED_OPACITY=0.30f`；未接线 chip 置灰，无假点击（§4.3 第 10 条）。 */
    const val DISABLED_OPACITY: Float = 0.30f

    /** 雪线白复用 `bgPage`，alpha 0.85；不造新白色值（§4.3 第 7 条）。 */
    const val SNOW_WHITE_ALPHA: Float = 0.85f

    /**
     * 五方锚点允许落点的中国区示意盒：纬度 18–45N、经度 73–135E（冲突 15 / T1 第 5 条单测锚点）。
     * 用途：常量自检断言五锚点都在盒内；盒界是示意范围，不绑定政权边界轮廓（冲突 11）。
     */
    const val CHINA_BOX_MIN_LAT: Double = 18.0
    const val CHINA_BOX_MAX_LAT: Double = 45.0
    const val CHINA_BOX_MIN_LNG: Double = 73.0
    const val CHINA_BOX_MAX_LNG: Double = 135.0

    /** 视觉地轴倾角 23.5°（既有模型口径，历算 23.44 与视觉 23.5 双轨沿用，冲突 5 第 3 条）。 */
    const val AXIAL_TILT_VISUAL_DEG: Double = 23.5

    /** 历算地轴倾角 23.44°，直射赤纬公式 `arcsin(sin 23.44° · sin λ)` 用此值（§4.6.2.3）。 */
    const val AXIAL_TILT_ASTRONOMICAL_DEG: Double = 23.44

    /** 定气黄经步长 15°：太阳视黄经每 15° 一气，立春 315° 起（冲突 5 / T2）。 */
    const val SOLAR_LONGITUDE_SPACING_DEG: Double = 15.0

    /** 一日毫秒数；纯函数做本地日历换算时用，不读系统时钟以外的源。 */
    const val DAY_MS: Long = 86_400_000L

    /** 历法换算默认时区偏移：北京时间 UTC+8；干支 / 月建 / 换日一律按本地日历，不直接用 utcMillis 推（冲突 6）。 */
    const val DEFAULT_ZONE_OFFSET_HOURS: Int = 8
}

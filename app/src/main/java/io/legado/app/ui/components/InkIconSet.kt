package io.legado.app.ui.components

import androidx.annotation.DrawableRes
import io.legado.app.R

/**
 * 落文 · 功能图标登记表（切片-24 的代码侧唯一索引）。
 *
 * 为什么需要这张表：2026-12-12 的 `27ed605b5`「摘除零引用死资源」把 62 枚已画好的图标
 * 当死资源删掉了——因为当时界面还没接，`app/src/main` 里确实一处都没引用它们。
 * 资源在位但没有引用，任何一次「零引用清理」都会再删一次；所以图标必须先有代码侧索引。
 *
 * 口径：
 *  - 本表是**引用锚**：新增图标先登记到这里，再谈接到哪个界面；
 *  - 分组与规格的 13 域命名一一对应（名物/颜色/画板/地图/地球仪/音频/弹窗/推演/排版/状态/同步/主题/批注）；
 *  - 只登记 `R.drawable.*`，不在这里画图、不在这里定尺寸；线宽 1.5px、暗铜 #8B6914、
 *    选中暖金 #D4A54A、24×24dp 这些口径在 VectorDrawable 文件本体里。
 *
 * 接线口径：各域分组（[NAME_CATEGORIES] / [PAINT_TOOLS] / [MAP_MODES] / [AUDIO_STATES] /
 * [SYSTEM_COLORS] 等）由对应界面适配器取用；「已上屏 / 未上屏」的唯一对账清单在
 * `InkIconSetTest` 的 `NOT_WIRED`（已上屏由 `ALL - NOT_WIRED` 派生），本表不另写会漂移的待接线清单。
 * 导航 3 Tab 走 main 既有 `ic_tab_*` 资源，不在本表 62 枚内。
 */
object InkIconSet {

    // ── 名物 17 类（EntityProvider 的 category → 图标） ──
    @DrawableRes val CAT_ALLUSION = R.drawable.ic_cat_allusion
    @DrawableRes val CAT_ANIMAL = R.drawable.ic_cat_animal
    @DrawableRes val CAT_DAOIST = R.drawable.ic_cat_daoist
    @DrawableRes val CAT_FOOD = R.drawable.ic_cat_food
    @DrawableRes val CAT_HORSE = R.drawable.ic_cat_horse
    @DrawableRes val CAT_INSTRUMENT = R.drawable.ic_cat_instrument
    @DrawableRes val CAT_LANDSCAPE = R.drawable.ic_cat_landscape
    @DrawableRes val CAT_MEDICINE = R.drawable.ic_cat_medicine
    @DrawableRes val CAT_PERSON = R.drawable.ic_cat_person
    @DrawableRes val CAT_PLACE = R.drawable.ic_cat_place
    @DrawableRes val CAT_PLANT = R.drawable.ic_cat_plant
    @DrawableRes val CAT_STAR = R.drawable.ic_cat_star
    @DrawableRes val CAT_SWORD = R.drawable.ic_cat_sword
    @DrawableRes val CAT_TEMPLE = R.drawable.ic_cat_temple
    @DrawableRes val CAT_TOWER = R.drawable.ic_cat_tower
    @DrawableRes val CAT_VESSEL = R.drawable.ic_cat_vessel
    @DrawableRes val CAT_WINE = R.drawable.ic_cat_wine

    // ── 画板 11 件 ──
    @DrawableRes val PAINT = R.drawable.ic_paint
    @DrawableRes val PAINT_ARROW = R.drawable.ic_paint_arrow
    @DrawableRes val PAINT_BRUSH = R.drawable.ic_paint_brush
    @DrawableRes val PAINT_CIRCLE = R.drawable.ic_paint_circle
    @DrawableRes val PAINT_ERASER = R.drawable.ic_paint_eraser
    @DrawableRes val PAINT_EXPORT = R.drawable.ic_paint_export
    @DrawableRes val PAINT_LINE = R.drawable.ic_paint_line
    @DrawableRes val PAINT_RECT = R.drawable.ic_paint_rect
    @DrawableRes val PAINT_REDO = R.drawable.ic_paint_redo
    @DrawableRes val PAINT_TEXT = R.drawable.ic_paint_text
    @DrawableRes val PAINT_UNDO = R.drawable.ic_paint_undo

    // ── 地图三态 + 地球仪 2 件 ──
    @DrawableRes val MAP_2D = R.drawable.ic_map_2d
    @DrawableRes val MAP_3D = R.drawable.ic_map_3d
    @DrawableRes val MAP_GLOBE = R.drawable.ic_map_globe
    @DrawableRes val GLOBE_ATMOS = R.drawable.ic_globe_atmos
    @DrawableRes val GLOBE_CLOUD = R.drawable.ic_globe_cloud

    // ── 音频三态 ──
    @DrawableRes val AUDIO_ON = R.drawable.ic_audio_on
    @DrawableRes val AUDIO_OFF = R.drawable.ic_audio_off
    @DrawableRes val AUDIO_EFFECTS = R.drawable.ic_audio_effects

    // ── 气泡弹窗 4 件 ──
    @DrawableRes val POPUP_COPY = R.drawable.ic_popup_copy
    @DrawableRes val POPUP_HIGHLIGHT = R.drawable.ic_popup_highlight
    @DrawableRes val POPUP_SEARCH = R.drawable.ic_popup_search
    @DrawableRes val POPUP_SHARE = R.drawable.ic_popup_share

    // ── 推演 5 件 ──
    @DrawableRes val SIM_AUTOROT = R.drawable.ic_sim_autorot
    @DrawableRes val SIM_NEXT = R.drawable.ic_sim_next
    @DrawableRes val SIM_PAUSE = R.drawable.ic_sim_pause
    @DrawableRes val SIM_PLAY = R.drawable.ic_sim_play
    @DrawableRes val SIM_ROUTE = R.drawable.ic_sim_route

    // ── 字体文件类型 3 件 ──
    @DrawableRes val TYPE_EPUB = R.drawable.ic_type_epub
    @DrawableRes val TYPE_PDF = R.drawable.ic_type_pdf
    @DrawableRes val TYPE_TXT = R.drawable.ic_type_txt

    // ── 体系色 6 件（12 色 token 的可视图示） ──
    @DrawableRes val COLOR_VERMILLION = R.drawable.ic_color_vermillion
    @DrawableRes val COLOR_WARM_GOLD = R.drawable.ic_color_warm_gold
    @DrawableRes val COLOR_INK_GRAY = R.drawable.ic_color_ink_gray
    @DrawableRes val COLOR_STONE_BLUE = R.drawable.ic_color_stone_blue
    @DrawableRes val COLOR_FLOWER_BLUE = R.drawable.ic_color_flower_blue
    @DrawableRes val COLOR_VINE_YELLOW = R.drawable.ic_color_vine_yellow

    // ── 推演别名（切片-24:79/:80 注明与既有文件同图：图层同画板图层、BGM 同音乐图标；
    // 别名 R 条目由 `values/drawables.xml` 的官方 resource alias 指向源图，不落物理副本；
    // 此处登记锚住别名条目，避免再被零引用清理删掉） ──
    @DrawableRes val SIM_LAYERS = R.drawable.ic_sim_layers
    @DrawableRes val SIM_BGM = R.drawable.ic_sim_bgm

    // ── 单件 ──
    @DrawableRes val ANNOTATE = R.drawable.ic_annotate
    @DrawableRes val SYNC = R.drawable.ic_sync
    @DrawableRes val THEME_SWATCH = R.drawable.ic_theme_swatch
    @DrawableRes val TOGGLE_LAYOUT = R.drawable.ic_toggle_layout
    @DrawableRes val TOPIC_BATTLE = R.drawable.ic_topic_battle
    @DrawableRes val TOPIC_MARX = R.drawable.ic_topic_marx
    @DrawableRes val STATE_EMPTY = R.drawable.ic_state_empty
    @DrawableRes val STATE_NOTFOUND = R.drawable.ic_state_notfound
    @DrawableRes val STATE_OFFLINE = R.drawable.ic_state_offline

    /**
     * 组装：界面按域取一组图标。
     *
     * 为什么用 List 而不是数组：Compose 侧 `LazyRow`/`forEach` 直接可用；
     * 也更方便单测断言「一组里枚数与规格一致」。
     */
    val NAME_CATEGORIES: List<Int> = listOf(
        CAT_ALLUSION, CAT_ANIMAL, CAT_DAOIST, CAT_FOOD, CAT_HORSE, CAT_INSTRUMENT,
        CAT_LANDSCAPE, CAT_MEDICINE, CAT_PERSON, CAT_PLACE, CAT_PLANT, CAT_STAR,
        CAT_SWORD, CAT_TEMPLE, CAT_TOWER, CAT_VESSEL, CAT_WINE,
    )

    val PAINT_TOOLS: List<Int> = listOf(
        PAINT, PAINT_ARROW, PAINT_BRUSH, PAINT_CIRCLE, PAINT_ERASER,
        PAINT_EXPORT, PAINT_LINE, PAINT_RECT, PAINT_REDO, PAINT_TEXT, PAINT_UNDO,
    )

    val MAP_MODES: List<Int> = listOf(MAP_2D, MAP_3D, MAP_GLOBE)
    val GLOBE_LAYERS: List<Int> = listOf(GLOBE_ATMOS, GLOBE_CLOUD)
    val AUDIO_STATES: List<Int> = listOf(AUDIO_ON, AUDIO_EFFECTS, AUDIO_OFF)
    val POPUP_ACTIONS: List<Int> = listOf(POPUP_COPY, POPUP_HIGHLIGHT, POPUP_SEARCH, POPUP_SHARE)
    val SIM_CONTROLS: List<Int> = listOf(SIM_AUTOROT, SIM_NEXT, SIM_PAUSE, SIM_PLAY, SIM_ROUTE)
    val FILE_TYPES: List<Int> = listOf(TYPE_EPUB, TYPE_PDF, TYPE_TXT)
    val SYSTEM_COLORS: List<Int> = listOf(
        COLOR_VERMILLION, COLOR_WARM_GOLD, COLOR_INK_GRAY,
        COLOR_STONE_BLUE, COLOR_FLOWER_BLUE, COLOR_VINE_YELLOW,
    )

    /** 全量：单测拿它钉「一枚都不能再被零引用清理删掉」。 */
    val ALL: List<Int> = NAME_CATEGORIES + PAINT_TOOLS + MAP_MODES + GLOBE_LAYERS +
        AUDIO_STATES + POPUP_ACTIONS + SIM_CONTROLS + FILE_TYPES + SYSTEM_COLORS +
        listOf(ANNOTATE, SYNC, THEME_SWATCH, TOGGLE_LAYOUT, TOPIC_BATTLE, TOPIC_MARX,
            STATE_EMPTY, STATE_NOTFOUND, STATE_OFFLINE)

    /** 别名锚点：不计入 [ALL]（图形与既有文件重复，去重断言不纳入），仅保证别名 R 条目有代码引用。 */
    val ALIAS_REFS: List<Int> = listOf(SIM_LAYERS, SIM_BGM)
}

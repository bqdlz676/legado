锚点卡：docs/锚点/I视觉色号违规.md

# 修复 · I 视觉色号违规存量清理（I1 / I2 / I3）

## 守则回执

- 指纹：docs/机制-总控必读.md=8b699785475d；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:17）
- 逐字引用 2：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:18）
- 逐字引用 3：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:16）
- 适用条款：R48 一次性（不接追加任务）；禁 git 写操作（未 add/commit/push）；禁本地编译（未跑 gradle/kotlinc/javac）；文件域独占（未碰工作区他人未提交改动）；R57 一条缺陷一单（范围外半透明 overlay 记交接债，不动手）；证据链要求改前/改后对照、grep 回证、未验证项显式声明。

监察复核：无监察位（2026-12-01 用户令撤除）

## 一、总结论

**有条件通过（静态自检 PASS；未编译、未跑单测、未真机，观感验收待云端 CI + 真机）。**

- I1（XML 纯黑/纯白）：基线四字面量口径下，剔除白名单后违规 **0 文件**。
- I2（XML gradient / linear-gradient）：违规 **0 文件**。
- I3（Kotlin `Color.Black` / `Color.White`）：违规 **0 处**（含全仓 `app/src/main` Kotlin 备查，0 命中）。
- 改动面：`app/src/main/res` 下 85 个 XML + 3 个 UI Kotlin（`ShareCard.kt`、`ChronoGlassDock.kt`、`SplashScene.kt`）+ 本单两份文档；未新增色号。

## 二、基线与实测计数

- I1：清单基线 **83 文件**；本单开工时按原命令复跑为 **69 文件**（清单生成后已有一部分旧图标/布局被前序批次删除，附录逐文件清单为过期快照）；收口后裸字面量残留 6 文件，全部落入第八节白名单，违规 0。
- I2：清单基线 **12 文件**；开工实测 **8 文件**；收口 **0 文件**。
- I3：清单基线 **6 处**；开工实测 **8 处**（`ShareCard.kt` 2 处为前序新增）；收口 **0 处**。

## 三、既有色板梳理（第一步：先摸清令牌，不许自造）

本单取值全部来自仓库既有 12 色令牌与其 XML 别名，未新开任何色号：

- 墨（替代纯黑，纸面墨线/浅底文字）：`ink_text_primary` #1A1410，定义见 `app/src/main/res/values/colors_ink.xml:26`；Compose 对应 `CardTokens.ink`（`app/src/main/java/io/legado/app/ui/card/CardTokens.kt:41`）、`ChronoTokens.bgDeep` #12100D 深墨（`app/src/main/java/io/legado/app/ui/main/chrono/ChronoTokens.kt:18`）。
- 绢帛纸白（替代冷纯白，深底图标/文字/镂空）：`ink_bg_page` #F7F1E6，`app/src/main/res/values/colors_ink.xml:24`；Compose 对应 `ChronoTokens.textPrimary` #F2EADB（`ChronoTokens.kt:25`）、`LuowenSplash.glyphPaper` #F2EADB（`app/src/main/java/io/legado/app/ui/welcome/LuowenSplashTokens.kt:37`）。
- 绢帛面（纯白卡片/弹窗底）：`ink_bg_surface` #EFE8D8，`app/src/main/res/values/colors_ink.xml:25`。
- 茶玻遮罩（黑 scrim 替代）：`ink_bg_overlay` #731A1410，`app/src/main/res/values/colors_ink.xml:30`。
- 细分墨线（黑分隔/压影替代）：`ink_divider` #141A1410，`app/src/main/res/values/colors_ink.xml:31`。

语义判定原则：按资源名与上下文区分——图标描/填、浅底文字取墨；深底上的图标/文字/白镂空取纸白；卡片/弹窗底取绢帛面；遮罩取茶玻；分隔/压影取细分墨线。不做一刀切。

## 四、I1 逐处替换明细（文件:行 / 原值 / 新值 / 依据）

> 明细由 `git diff` 逐行提取；行号为收口后现行文件行号。`ShareCard.kt:56` 一行为 KDoc 注释内的旧符号表述（随代码行一同改写，非可执行色值）；`bg_book_info_scrim.xml:6` 为 I2 渐变层重写时的配对行，详见第五节。

### 新值 `CardTokens.ink` — 暗色底纯黑派生目标 → 墨色 ink #1A1410

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/java/io/legado/app/ui/card/ShareCard.kt:56 | `Color.Black` | `CardTokens.ink` |
| app/src/main/java/io/legado/app/ui/card/ShareCard.kt:61 | `Color.Black` | `CardTokens.ink` |

### 新值 `ChronoTokens.textPrimary` — 玻璃高光/浅边白 → 暖纸白 textPrimary #F2EADB

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:179 | `Color.White` | `ChronoTokens.textPrimary` |
| app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:218 | `Color.White` | `ChronoTokens.textPrimary` |
| app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:221 | `Color.White` | `ChronoTokens.textPrimary` |

### 新值 `ChronoTokens.bgDeep` — 压暗黑 → 深墨 bgDeep #12100D

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:361 | `Color.Black` | `ChronoTokens.bgDeep` |
| app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:374 | `Color.Black` | `ChronoTokens.bgDeep` |

### 新值 `LuowenSplash.glyphPaper` — 白雾 → 暖纸色 glyphPaper #F2EADB

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/java/io/legado/app/ui/welcome/SplashScene.kt:141 | `Color.White` | `LuowenSplash.glyphPaper` |

### 新值 `@color/ink_bg_overlay` — 黑遮罩 → 茶玻遮罩 bg-overlay #731A1410

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/res/drawable/bg_book_info_scrim.xml:6 | `#000000` | `@color/ink_bg_overlay` |

### 新值 `@color/ink_bg_surface` — 纯白卡片/弹窗底 → 绢帛面 bg-surface #EFE8D8

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/res/drawable/bg_eink_border_bottom.xml:13 | `@color/white` | `@color/ink_bg_surface` |
| app/src/main/res/drawable/bg_eink_border_dialog.xml:3 | `@color/white` | `@color/ink_bg_surface` |
| app/src/main/res/drawable/bg_eink_border_top.xml:13 | `@color/white` | `@color/ink_bg_surface` |
| app/src/main/res/values/colors_material_design.xml:21 | `@color/md_white_1000` | `@color/ink_bg_surface` |
| app/src/main/res/values/colors_material_design.xml:22 | `@color/md_white_1000` | `@color/ink_bg_surface` |

### 新值 `@color/ink_text_primary` — 纯黑图标描/填、浅底文字 → 墨色 text-primary #1A1410

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/res/drawable/ic_arrow_back.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_arrow_drop_down.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_arrow_drop_up.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_baseline_sort_24.xml:1 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_bug_report.xml:7 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_about.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_about.xml:10 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_about.xml:13 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_backup.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_other.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_other.xml:10 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_replace.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_replace.xml:10 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_source.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_source.xml:10 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_theme.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_cfg_web.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_check.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_clear.xml:12 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_description.xml:8 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_exit.xml:3 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_expand_less.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_expand_more.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_folder.xml:8 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_folder_open.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_folder_outline.xml:2 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_help.xml:7 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_help.xml:10 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_image.xml:9 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_image.xml:12 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:10 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:15 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:20 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:25 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:30 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:35 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:40 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:45 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:50 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:55 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher2.xml:60 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher3.xml:142 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher3.xml:145 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher_mono_sphere.xml:6 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_launcher_mono_sphere.xml:8 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_lock_outline.xml:1 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_menu.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_more_vert.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_outline_delete.xml:2 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_list_end_stop.xml:11 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_list_end_stop.xml:14 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_list_loop.xml:11 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_list_loop.xml:14 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_random.xml:11 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_random.xml:14 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_random.xml:17 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_single_loop.xml:11 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_single_loop.xml:14 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_single_loop.xml:17 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_play_mode_single_loop.xml:20 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_praise.xml:3 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_praise.xml:4 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_praise.xml:5 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_praise.xml:6 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_reduce.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_restore.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_review_like.xml:8 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_share.xml:9 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_skip_previous.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_star.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_star_border.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_swap_horiz.xml:2 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_toc.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_visibility_off.xml:7 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/drawable/ic_web_service_noti.xml:8 | `#FF000000` | `@color/ink_text_primary` |
| app/src/main/res/layout/video_layout_controller.xml:28 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/layout/video_layout_controller_full.xml:29 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/layout/view_read_menu.xml:134 | `@color/white` | `@color/ink_text_primary` |
| app/src/main/res/values/colors.xml:64 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/values/colors_material_design.xml:36 | `@color/md_black_1000` | `@color/ink_text_primary` |
| app/src/main/res/values/colors_material_design.xml:335 | `#000000` | `@color/ink_text_primary` |
| app/src/main/res/values/styles.xml:122 | `#000` | `@color/ink_text_primary` |
| app/src/main/res/values/styles.xml:171 | `#FFFFFF` | `@color/ink_text_primary` |

### 新值 `@color/ink_bg_page` — 深底图标/文字、白镂空 → 绢帛纸白 bg-page #F7F1E6

| 文件:行 | 原值 | 新值 |
|---|---|---|
| app/src/main/res/drawable/ic_brightness_auto.xml:9 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_cat_daoist.xml:33 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_custom.xml:3 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_custom.xml:5 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_download.xml:7 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_float_window.xml:3 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_float_window.xml:5 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_fullscreen.xml:3 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:9 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:14 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:19 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:24 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:29 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:34 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:39 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:44 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:49 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:54 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:59 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:72 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher2.xml:75 | `#fff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_launcher4_b.xml:8 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_network_check.xml:7 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_pause_24dp.xml:7 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_play_24dp.xml:7 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_refresh_white_24dp.xml:7 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_screen.xml:9 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_skip_next.xml:7 | `#FFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_speed_control.xml:10 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_stop_black_24dp.xml:7 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_time_add_24dp.xml:9 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_volume_up.xml:7 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/drawable/ic_web_service_noti.xml:2 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/layout/activity_manga.xml:60 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:31 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:39 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:57 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:68 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:79 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:98 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:110 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:120 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:139 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:151 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/dialog_click_action_config.xml:162 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/item_book_manga_page.xml:31 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/item_book_manga_page.xml:32 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/item_book_manga_page.xml:33 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/item_book_manga_page.xml:46 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/item_book_manga_page.xml:49 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/item_book_manga_page.xml:59 | `@color/white` | `@color/ink_bg_page` |
| app/src/main/res/layout/switch_video_dialog_item.xml:12 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller.xml:47 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller.xml:70 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller.xml:79 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller_full.xml:50 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller_full.xml:60 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller_full.xml:70 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller_full.xml:121 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller_full.xml:135 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/layout/video_layout_controller_full.xml:147 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/values-night/colors.xml:35 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/values/colors.xml:65 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/values/colors.xml:68 | `#ffffff` | `@color/ink_bg_page` |
| app/src/main/res/values/colors.xml:111 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/values/colors_material_design.xml:34 | `#FFFFFF` | `@color/ink_bg_page` |
| app/src/main/res/values/colors_material_design.xml:336 | `#FFFFFF` | `@color/ink_bg_page` |

## 五、I2 渐变改非线形明细（8 个 XML，禁用 linear-gradient）

规格要求渐变按非线性呈现：纯色 / 分层 / 遮罩替代，不留 `linear-gradient` 与 `<gradient>`。

1. `app/src/main/res/drawable/bg_book_info_scrim.xml`：原 `<gradient angle=270 start=#00000000 center=#5C000000 end=#E6000000 type=linear>`（封面底 0→36%→90% 黑遮罩）→ 改 `layer-list` 两层纯色：下层 `@color/ink_bg_overlay` 茶玻铺底，下层之上贴底一层 `@color/ink_divider` 细分墨线压边。依据：封面遮罩语义=压暗托字，茶玻遮罩是既有遮罩令牌；分层代替线形过渡。
2. `app/src/main/res/drawable/bg_shadow_bottom.xml`：原渐变 `#17000000 → #00000000`（底部 9% 黑压影）→ 纯色 `@color/ink_divider`。依据：边缘压影=细分墨线语义。
3. `app/src/main/res/drawable/bg_shadow_top.xml`：同上，顶部压影 → 纯色 `@color/ink_divider`。
4. `app/src/main/res/drawable/bg_shadow_bottom_night.xml`：原渐变 `#17303030 → #00FFFFFF`（夜间底部压影）→ 纯色 `@color/ink_divider`。夜间专属压影色板随 I4 主题重做另立，本轮不新造色号。
5. `app/src/main/res/drawable/bg_shadow_top_night.xml`：原渐变 `#17FFFFFF → #00FFFFFF`（夜间顶部压影）→ 纯色 `@color/ink_divider`，同上说明。
6. `app/src/main/res/drawable/bg_ink_bottom.xml`：保留顶部 1dp 古铜金线层；原深墨渐变 `#1E1A14 → #12100C` → 纯色 `@color/ink_text_primary` 墨底。
7. `app/src/main/res/drawable/bg_ink_campaign_card.xml`：原暖米渐变 `#F4EEE0 → #E7DCC4` → 纯色 `@color/ink_bg_surface` 绢帛面；保留古铜描边 `#598B6914`。
8. `app/src/main/res/drawable/bg_ink_classic_card.xml`：原深褐渐变 `#241F17 → #17130E` → 纯色 `@color/ink_text_primary` 墨底；保留暖金描边 `#33D4A54A`。

## 六、I3 Kotlin 直用改令牌明细

1. `app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:179`：`Color.White.copy(alpha = 0.10f)` 玻璃顶部高光 → `ChronoTokens.textPrimary.copy(alpha = 0.10f)`（暖纸白高光替代冷白）。
2. `app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:218`：`Color.White.copy(alpha = 0.12f)` 1px 浅边 → `ChronoTokens.textPrimary.copy(alpha = 0.12f)`。
3. `app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:221`：`Color.White.copy(alpha = 0.18f)` 顶部内高光 → `ChronoTokens.textPrimary.copy(alpha = 0.18f)`。
4. `app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:361`：`Color.Black.copy(alpha = 1f - BAR_BRIGHTNESS)` 截图压暗层 → `ChronoTokens.bgDeep.copy(alpha = 1f - ChronoTokens.BAR_BRIGHTNESS)`（深墨替代纯黑）。
5. `app/src/main/java/io/legado/app/ui/main/chrono/ChronoGlassDock.kt:374`：占位暗底暖光兜底后的压暗层，同上 → `ChronoTokens.bgDeep.copy(...)`；同文件未再使用的 `androidx.compose.ui.graphics.Color` import 已清理。
6. `app/src/main/java/io/legado/app/ui/welcome/SplashScene.kt:141`：山腰云雾 `Color.White.copy(alpha = alpha * 0.35f)` → `LuowenSplash.glyphPaper.copy(alpha = alpha * 0.35f)`（黑底暖纸色替代冷白）。
7. `app/src/main/java/io/legado/app/ui/card/ShareCard.kt:61`：暗色底 `lerp(CardTokens.ink, Color.Black, 0.35f)` → `CardTokens.ink`。既有色板无更深派生令牌，墨色本身即 12 色最深档，不再向纯黑派生；KDoc 与行内注释同步改写，不再出现 `Color.Black` 符号。暗色卡正文/出处翻 `cardPaper` 纸白（`ShareCard.kt:112`/`:115`），对比度方向不变。

## 七、改坏推演（C 节：二阶三阶影响 + 反例自查）

### 7.1 暗色模式对比度会不会崩

- 新色板 12 色为浅色绢帛模式（纸白底 + 墨字），夜间主题目前是旧 Material 残留（I4 未重做）。本单只把夜间主文字 `values-night/colors.xml:35` 的冷纯白翻成 `ink_bg_page` 暖纸白，深底亮字的角色未变；夜间面/压影/次级文字的专属夜间色板不在本单范围，随 I4 另立。
- 分享卡暗色底由原 `lerp(ink, Black, 0.35)`（约 #110E0B）改为 `CardTokens.ink` #1A1410，底色略浅半档；正文是 `cardPaper` #F7F1E6 纸白，纸白 on 墨色对比度仍充足，但具体对比度数值未在本环境实测，列入真机核验项。
- 反例自查：若把深底白字误翻成墨色，会直接不可见——本单逐处核对了宿主背景（视频/音频控制器、漫画页、点击动作弹窗均为深色半透明底），深底元素取纸白；只有 `view_read_menu.xml:134` 宿主是浅纸面，该处取墨色。

### 7.2 被别的主题/定义继承的地方

- 色名定义翻转、引用方自动跟随：`values/colors.xml:64` `black` → 墨、`:65` `white` → 纸白、`:68` `btn_write` → 纸白、`:111` `ate_primary_text_dark` → 纸白；`values/colors_material_design.xml:335` `md_black_1000` → 墨、`:336` `md_white_1000` → 纸白、`:34` `md_dark_primary_text` → 纸白、`:21`/`:22` 卡片/弹窗 → 绢帛面、`:36` 深色状态栏 → 墨。
- 继承方已点名核对：`app/src/main/java/io/legado/app/utils/MenuExtensions.kt:121-122` 明暗分支 `Dark→md_white_1000` / `Light→md_black_1000`，翻转后角色保持（深底亮字、浅底深字）；`app/src/main/java/io/legado/app/help/JsExtensions.kt`、`AnalyzeRule.kt` 不在本单文件域，未改。
- `app/src/main/java/io/legado/app/utils/ThemeStore.kt`、`ThemeChecker.kt` 若按色名读取主题色，读到的是翻后的墨/纸白值；主题判定（深浅色）逻辑未触碰，待 CI + 真机核。
- 布局层 `activity_audio_play.xml` / `activity_audio_play`（land）仍引用 `@color/md_white_1000` 别名，随定义翻转继承纸白，未在布局散落改引用；别名间接层属 I4 清理范围。

### 7.3 通知栏与旧栈控制器风险

- 通知小图标由系统做白色剪影遮罩，填色改纸白不影响剪影判定；通知动作图标按原始位图渲染在深色通知栏，纸白近白，观感待真机。涉及 `ic_volume_up`、`ic_play_24dp`、`ic_pause_24dp`、`ic_stop_black_24dp`、`ic_time_add_24dp`、`ic_network_check`、`ic_download`、`ic_skip_next`。
- 旧视频/音频栈控制器（`video_layout_controller.xml`、`video_layout_controller_full.xml`、`switch_video_dialog_item.xml` 等）黑底翻墨色、白字翻纸白，明暗方向不变；墨底比纯黑略暖略浅，叠加在视频画面上的遮罩观感待真机。
- 启动图标：`ic_launcher2.xml` 被 `mipmap-anydpi-v26/launcher2.xml` 引用（Manifest 别名 `:74`），描边墨/填色纸白；`ic_launcher3`、`ic_launcher4_b` 为候选前景，桌面实际图标观感待真机。

### 7.4 复杂度与维护成本

- 本单未新增令牌、未新增配色分支；XML 一律引用既有 `ink_*` 别名，后续 I4 夜间主题重做时只需在 `colors_ink` / 夜间值集一处调整，消费方跟随。
- 风险点：旧 Material 别名（`md_*_1000`、`ate_*`、`btn_write`）仍保留旧名以兼容既有引用，属过渡别名；彻底改名删层归 I4。

## 八、例外申请（白名单 11 条，检出脚本显式计入，未偷漏）

以下命中基线字面量口径，但属功能性透明或设计时属性，按任务要求不硬改，单列待裁决：

1. `app/src/main/res/values/colors.xml:16` `#00000000`（`night_mask`）：全透明遮罩初始态，alpha=0 非可见黑。
2. `app/src/main/res/values/colors.xml:23` `#00000000`（`transparent`）：全透明基色定义，透明原语，等同 `@android:color/transparent`。
3. `app/src/main/res/drawable/bg_ink_row_line.xml:5` `#00000000`：行底默认态全透明；1dp 墨线层已走 `ink_divider`。
4. `app/src/main/res/drawable/bg_ink_text_press.xml:11` `#00000000`：按压 selector 常态全透明；按压态朱砂 8% 已走令牌。
5. `app/src/main/res/layout/switch_episode_video_dialog.xml:24` `#00000000`：`cacheColorHint` 全透明缓存提示（功能属性，非可见色）。
6. `app/src/main/res/layout/switch_episode_video_dialog.xml:25` `#00000000`：`divider` 全透明分隔（功能属性）。
7. `app/src/main/res/layout/switch_episode_video_dialog.xml:29` `#00000000`：`listSelector` 全透明选择态（功能属性）。
8. `app/src/main/res/layout/switch_speed_video_dialog.xml:22` `#00000000`：`cacheColorHint` 全透明。
9. `app/src/main/res/layout/switch_speed_video_dialog.xml:23` `#00000000`：`divider` 全透明。
10. `app/src/main/res/layout/switch_speed_video_dialog.xml:25` `#00000000`：`listSelector` 全透明。
11. `app/src/main/res/layout/view_fastscroller.xml:17` `#ffffff`：`tools:` 命名空间设计时属性，不编译进运行时资源。

未发现二维码底色 / 图片占位类必须保留纯白的场景；通知栏剪影见 7.3 风险说明，未列入硬保留白名单。

## 九、证零命令与真实输出

判据复刻自 `data_scripts/gen-issue-appendix.sh:38-40`。

I1 原命令（基线大小写敏感）：

```
grep -rlE '#(000000|FFFFFF|FF000000|FFFFFFFF)' app/src/main/res --include=*.xml | wc -l
```

输出：`5`（5 个文件全部为第八节白名单的 `#00000000` 全透明；从严大小写不敏感复跑为 `6`，多出 `view_fastscroller.xml:17` 的 tools: 属性，亦在白名单）。

I2 原命令：

```
grep -rl 'linear-gradient\|<gradient' app/src/main/res --include=*.xml | wc -l
```

输出：`0`。

I3 原命令（UI 口径 + 全仓备查）：

```
grep -rE 'Color\.(Black|White)' app/src/main/java/io/legado/app/ui --include=*.kt | wc -l
grep -rE 'Color\.(Black|White)' app/src/main --include=*.kt | wc -l
```

输出：`0` / `0`。

带白名单的复核脚本（剔除全透明 alpha=0 与 tools: 后）：I1 违规 0 文件、I2 违规 0 文件、I3 违规 0 处，退出码 0。

## 十、连带自检

- 改动面：`git -c core.quotepath=false status --porcelain` 核对，本单改动限于 `app/src/main/res` XML、3 个 UI Kotlin 与本单两份文档；工作区内前序未提交的他人改动（`association/Import*Dialog.kt`、`help/JsExtensions.kt`、`model/analyzeRule/AnalyzeRule.kt`、`data_scripts/*`、既有 `docs/*`）未删、未改、未提交。
- Kotlin 语法预检：`python3 data_scripts/kotlin-syntax-lint.py` 对 3 个改动 Kotlin 文件 → `KOTLIN-LINT: PASS（3 个文件）`。
- XML 良构：Python `xml.etree.ElementTree` 全量解析 `app/src/main/res/**/*.xml`，坏文件 0。
- 设计令牌闸：`python3 data_scripts/check-design-tokens.py` 色板类条目全部 `[OK]`；输出中 54 项 FAIL 为 globe 帧率/绘制调用前序遗留（`GlobeConfig.kt:119` 等），与本单色号改动无关。
- 报告字段闸：`python3 data_scripts/check-report-fields.py docs/修复-I视觉色号违规.md` → `PASS docs/修复-I视觉色号违规.md`。
- 守则回执闸：`python3 data_scripts/check-onboarding.py docs/修复-I视觉色号违规.md` → `ONBOARD: PASS`。
- 锚点卡闸：`python3 data_scripts/check-anchor-card.py --strict docs/修复-I视觉色号违规.md` → `PASS=1 FAIL=0`。
- 新发现问题闸：`python3 data_scripts/check-problem-finding.py docs/修复-I视觉色号违规.md` → `PROBLEM-FINDING: PASS`。

## 十一、交接债（R57 范围外，未动手）

- 半透明黑/白 overlay 残留：`colors.xml`、`colors_material_design.xml`、`values-night/colors.xml` 中 `#1F000000`、`#4DFFFFFF` 一类 alpha 过渡色，不在基线四字面量口径内，随 I4 Material 主题清理另立。
- 旧 Material 别名层（`md_black_1000` / `md_white_1000` / `ate_primary_text_dark` / `btn_write`）：本单只翻转定义值，未删旧名；别名收敛归 I4。
- `app/src/main/java/io/legado/app/ui/book/manga/ReadMangaActivity.kt:136-137` `R.color.white`、`app/src/main/java/io/legado/app/lib/theme/TintHelper.kt:74` `ate_primary_text_dark`：经定义翻转继承纸白，调用点未改，待 I4 主题重做时一并核。
- `app/src/main/java/io/legado/app/ui/widget/ShadowLayout.kt:65` `android.R.color.black`：框架自带色，非本仓资源，范围外。
- `app/src/main/res/layout/activity_main.xml:23-24` 引用 `@color/ink_bottom_icon`、`@color/ink_bottom_text`，两色名在 `colors_ink.xml` 无定义（前序遗留，非本单引入）；属底部栏令牌补齐事项，随底部栏重做另立。

## 新发现问题

- 无新发现：本单范围内未发现需另立缺陷的新问题（已闭环）；范围外事项已记入第十一节交接债（半透明 overlay 残留、Material 别名层、`ink_bottom_icon`/`ink_bottom_text` 缺定义），待对应批次收口。

## 十二、未验证项声明

- 本环境**不能编译**（禁 gradlew/gradle/javac/kotlinc，编译只走云端 CI），**不能真机看效果**。
- 通知栏剪影、旧视频/音频栈控制器、漫画/阅读页、启动图标的实际观感与对比度，须待云端 CI 出包后真机核验；本报告不自评观感验收通过。
- 半透明 overlay 残留、夜间专属色板、Material 别名收敛，见第十一节交接债。

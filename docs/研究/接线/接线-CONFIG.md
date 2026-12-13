# 接线 CONFIG：设置主门面 ConfigActivity 自绘壳换肤（顶栏 / 分组 / 行容器 / 开关色槽）

## 概览

- 交付引用：`refs/heads/integ/CONFIG`（tip 以提交时刻 `git rev-parse refs/heads/integ/CONFIG` 为准）；父提交锚定 `origin/main` 实测 tip `ed06f11d3d382e63ed458a9a3bb8338fd1356683`（单父，`commit-tree -p origin/main`）。
- 写回口径：单树索引 `GIT_INDEX_FILE=docs/研究/接线/工作区/idx-CONFIG`；`rm -f` 索引与 `.lock` → `git read-tree origin/main` → `git hash-object -w` → `git update-index --add --cacheinfo 100644,<blob>,<路径>` → `git write-tree` → `git commit-tree <tree> -p origin/main -m "..."` → `git update-ref refs/heads/integ/CONFIG`；未用 checkout / worktree / merge / reset，未跑全仓 `git status`。
- 差异面（`git -c core.quotePath=false diff --name-status $(git merge-base origin/main integ/CONFIG) integ/CONFIG`）两件：
  - `M app/src/main/java/io/legado/app/ui/config/settings/SettingControls.kt`
  - `A docs/研究/接线/接线-CONFIG.md`（本回执）
- 范围：设置壳自绘控件四件收口——顶栏（`SettingScaffold` + 私有 `BackButton`）、分组（`GroupHeader`）、行容器（`SettingRowShell`）、开关色槽（`InkSwitch`）；同文件内搜索条 / 标题块 / 取值文 / 取色样片 / 分隔线一并去皮到当前皮肤色板，签名一律未动。
- 边界：未碰偏好读写与回调链路（在 `SettingList.kt` 及各 Section）；未改资源文案；未加依赖；未引 Material3 主题；未跑本地编译。

## 一、区块清单（新文件，`SettingControls.kt`）

基线通读自 `git show origin/main:app/src/main/java/io/legado/app/ui/config/settings/SettingControls.kt`（468 行，旧 `EasternTokens` 取色）。新文件 484 行，区块：

1. `SettingScaffold` L67-115 — 页面骨架：`rememberSpringEnter(visible = true)` 进场弹簧；纸底取 `LocalSkin.current.palette.paperBase`；顶栏返回钮 + 衬线标题；可选搜索条；`LocalSettingSearchQuery` 搜索词向下透传；内容槽 `Box { content() }`。
2. `InkSearchField` L123-209 — 自绘搜索条：纸面圆角槽；放大镜 / 清除叉 Canvas 矢量；输入字 `textPrimary`，占位与清除叉 `textTertiary`。
3. `BackButton` L212-248 — 顶栏返回钮：48dp 触达区；箭头 `textSecondary`；按压浸染 `accent`；`rememberInkPress` 手势保留。
4. `GroupHeader` L251-265 — 分组标题：14sp `info` 信息青，字距 1.5sp，上下呼吸距保留。
5. `SettingRowShell` L268-299 — 行容器：最小高 56dp；禁用透明度 `ComponentTokens.disabledAlpha`；纵向内边距 `ComponentTokens.spaceLg`；按压浸染 `accent`；`RowScope` 内容槽不变。
6. `RowTitleBlock` L302-329 — 标题 + 说明列：危险态 `accent`，常态 `textPrimary`；说明 `textSecondary`；右端间距 `spaceLg`。
7. `ColorSwatchBlock` L332-340 — 24dp 圆形取色样片；圆角 `ComponentTokens.pillRadius`；传入 `Int` 色值原样渲染。
8. `RowValueText` L343-374 — 取值文 + 箭头：`textTertiary`；无值不占位。
9. `InkSwitch` L377-425 — 自绘开关：选中轨道 `gold1`，未选 / 禁用轨道 `textTertiary` 35% 透明度；滑块 `paperBase`；thumb 位移动画档位（`DampingRatioMediumBouncy` / `StiffnessMediumLow`）原样保留。
10. `SettingDivider` L428-438 — 分组发丝线：`strokeHairline`。
11. `rememberInkPress` / `InkPressState` L441-472 — 墨触手势：悬浮 8% / 按下 16% 浸染，120ms 回落，缓动 `ComponentTokens.cardEnterEasing`；禁用态不响应。
12. `BasicText` L475-481 / `tokenColor()` L484-485 — 兜底基础文本；`tokenColor()` 为非 Composable 取不到 `LocalSkin`，回落 `ComponentTokens.textPrimary`。

## 二、取色映射（旧 `EasternTokens` → 新皮肤槽位 / 组件 token）

- `paper`（页面 / 搜索槽 / 开关滑块）→ `Color(palette.paperBase)`。
- `ink`（主标题 / 主文）→ `Color(palette.textPrimary)`。
- `muted`（次阶笔画 / 说明文）→ `Color(palette.textSecondary)`。
- `mutedSoft`（三级字 / 占位 / 箭头 / 未选轨道）→ `Color(palette.textTertiary)`。
- `accent`（按压浸染 / 危险标题）→ `Color(palette.accent)`。
- `stone`（分组标题石青）→ `Color(palette.info)`。
- `gold`（选中开关轨道）→ `Color(palette.gold1)`。
- `inkDivider`（分组细线）→ `Color(palette.strokeHairline)`。
- 圆角：`RoundedCornerShape(50)` → `ComponentTokens.pillRadius`；按钮槽圆角沿用 `ComponentTokens.buttonRadius`。
- 间距：行内纵向 / 标题右端 12dp → `ComponentTokens.spaceLg`；禁用透明度 `ComponentTokens.disabledAlpha`；按压 alpha 与微时时长仍取 `ComponentPalette` 常量。
- 全文件无裸 `Color(0x...)`、无内联 hex；`ColorSwatchBlock(color: Int)` 入参是外部传入的取色值，不在屏内造色。

## 三、能力等价逐条（基线回调 / 入口 / 默认值全保留）

1. 骨架参数：`title` / `onBack` / `modifier` / `showSearch` / `searchQuery` / `onSearchQueryChange` / `content` 签名与默认值原样保留；`ConfigActivity` 路由到五个 Section 的 `when (tag)` 分支未在本单改动。
2. 返回入口：`onBack` 仍由 `BackButton` 触发 → Activity `finish()`；48dp 触达区保留。
3. 搜索词：`LocalSettingSearchQuery` CompositionLocal 透传口径不变；空串零过滤；切换分区清空逻辑在 `ConfigActivity`，未动。
4. 开关读写：`InkSwitch(checked, enabled, onCheckedChange, modifier)` 签名不变；`SettingList.SwitchRowItem` 的 `rememberPrefBoolean(row.key, row.def)` 回读、`putPrefBoolean(row.key, next)` 落盘、`row.onChange?.invoke(next)` 回吐链路未动（`SettingList.kt` 本单未改）。
5. 行容器：`onClick` 可空、`enabled` 禁用态不响应、`RowScope.content` 等分标题列与右侧控件的用法未变；禁用整体透明度档位保留。
6. 列表行类型：`SwitchRow` / `ValueRow` / `ListRow` / `ColorSwatchRow` / `GroupHeader` 模型与 `SettingList` 分发未动；`RowValueText` 的 `arrow` 默认 `true`、`RowTitleBlock` 的 `danger` 默认 `false`、搜索条 `hint` 默认「搜索设置」均保留。
7. 取色样片：24dp 圆形，外部 `Int` 色值直渲；描边 / 槽位口径未新增。
8. 未新增任何跳转入口，未删除既有控件；本件不直连 Room / DAO / 网络 / 平台服务。

## 四、手感做法

- 进场：壳根 Column 挂 `rememberSpringEnter(visible = true)` + `Modifier.springEnter(enter)`，透明度 / 0.96→1.0 缩放 / 14dp 上浮位移由弹簧进度派生；复用仓内既有 `EasternSpring.kt` 先例，不另造补间曲线。
- 按压：`rememberInkPress` 悬浮 8% / 按下 16% 强调色浸染，120ms 微回落；所有可点区域不挂 Material ripple。
- 开关：thumb 横向位移动画仍走 `spring(DampingRatioMediumBouncy, StiffnessMediumLow)`，回弹档位未换。

## 五、未做项 / 偏差如实登记

- 未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结论以云端 CI 复跑为准，本地不做编译判定。
- 同域其余弹层 / 分区仍取旧 `EasternTokens`，不在本单迁移（第二域只收口设置门面壳）：`settings/SettingSheets.kt`、`sections/CoverFontSection.kt`、`checksource/CheckSourceSheet.kt`、`coverrule/CoverRuleSheet.kt`、`directlink/DirectLinkUploadSheet.kt`、`themelist/ThemeListSheet.kt`。
- 20dp 页边距在间距阶梯中无精确对应档，保留原值；字号阶梯无 token，保留原 sp 值。
- 存量预检噪声 `SettingRowCard` / `WallpaperTheme` / `TtsReaderHost` 既存缺 import 条目，非本单引入，未顺手改。
- `tokenColor()` 非 Composable 无法读 `LocalSkin`，回退静态 `ComponentTokens.textPrimary`；仓内无 Kotlin 调用方，仅作兜底占位保留。
- 未加 Gradle 依赖、未改测试断言、未删既有帧、未加 `@Ignore`、未做架构迁移。

## 六、PRECHECK

- 命令：`python3 docs/tools/precheck.py --diff origin/main..integ/CONFIG`
- 结果：`PRECHECK OK  files=1 ref=integ/CONFIG`（退出码 0；差异面内唯一 `.kt` 为 `SettingControls.kt`，无 MISSING_IMPORT / WRONG_IMPORT / WRONG_PACKAGE / NO_SUCH_PACKAGE）。
- import 逐条回源核实：`ComponentPalette` / `ComponentTokens` 在 `ui/components/`；`rememberSpringEnter` / `springEnter` 在 `ui/components/EasternSpring.kt`；`LocalSkin` 在 `ui2/skin/compose/LocalSkin.kt`；所用 token 成员 `buttonRadius` / `pillRadius` / `spaceLg` / `disabledAlpha` / `cardEnterEasing` 均在 `ComponentTokens.kt` 声明。

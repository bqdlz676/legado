# wip/READFS2 交付报告 · READFS 未闭合项收口（字号显式标志）

## 两布尔
- HEAD commit：`c0f60956d95781571fe7fc9bb89e0213d90656f9`（父提交 `e3864a69b3a6792a27bf33ccebe049cf32b7bf83`）。
- CI：未复核（本单未触发 / 未复核云端 CI；本地按 R1 禁编译、禁跑单测）。

## 基线
- 分支 `wip/READFS2`，基于 `origin/wip/integ-zr` tip `e3864a69b`（该 tip 父提交 `4bd16d31d`，即 READFS 报告所记基线；tip 增量仅 `TocDriftRepairer.kt`，与本单改动零重叠）。
- 一次 push：`git push origin HEAD:wip/READFS2`；对账以 `git ls-remote origin wip/READFS2` 为准。

## 收口背景（承接 READFS 报告未闭合项）
- READFS 报告「用户已有自定义字号兼容」段：旧安装配置层没有「字号是否被用户改过」的显式标志，用户在滑杆上显式选过 20sp 与未自定义无法区分，按 A 口径视同未自定义回 18sp。
- 本单补：配置层独立 SP 布尔标志；用户字号回调置 true；消费点改读标志（OR 数值不等，兼容旧安装）。

## 口径与迁移理由
- 「已自定义」判定（`VerticalPxResolver.resolveBodySp`）：`explicitlySet || safeConfigured != legacyDefaultSp`。
  - 显式标志为真：即使用户选回基线 20sp，也保留用户值，不被规格 18sp 覆盖。
  - 标志缺失且等于 legacy 基线 20sp：视为未自定义，竖排出规格 token 18sp。
  - 旧安装无标志、数值不同于基线（如 24sp）：OR 数值不等分支保留用户值，既有已自定义用户不被覆盖。
- 为什么标志走独立 SP 而不是并入 Config 数据类：Config 体参与备份 / 导出 JSON 序列化；独立 SP 布尔与既有 `verticalEnabled`（键 `readVerticalEnabled`）同键族，避免老键族串味，也便于后续单独调整备份口径。
- 迁移不需要代码：旧安装升级后标志缺省为 false，靠「数值不等基线」分支兜底保留既有自定义；唯一残余边界（旧安装上此前恰好显式选过 20sp 的用户）升级后竖排先按 18sp 出号，再次触碰字号滑杆即置标志并保留 20sp。

## 改动 file:line
- `app/src/main/java/io/legado/app/help/config/ReadBookConfig.kt:61`：新增 SP 键 `PREF_TEXT_SIZE_EXPLICIT_SET = "readTextSizeExplicitSet"`（字面量键，不挂 PreferKey 族）。
- `app/src/main/java/io/legado/app/help/config/ReadBookConfig.kt:478-481`：新增 `var textSizeExplicitlySet: Boolean`，get 走 `getPrefBoolean(..., false)`，set 走 `putPrefBoolean(...)`；注释载明仅用户回调置位、初始化 / 导入 / 回填 / 迁移不置位。
- `app/src/main/java/io/legado/app/ui/book/read/vertical/VerticalPxResolver.kt:57-63`：`resolveBodySp` 增 `explicitlySet: Boolean = false` 形参（默认 false 兼容既有两参调用）；自定义判定改 OR 口径；纯 JVM，不引用任何 `android.*`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:505`：竖排消费点传入 `explicitlySet = ReadBookConfig.textSizeExplicitlySet`。
- `app/src/main/java/io/legado/app/ui/book/read/typography/TypographyPanel.kt:105-110`：新壳排版面板字号滑杆 `onValueChange` 回写配置后置 `ReadBookConfig.textSizeExplicitlySet = true`。
- `app/src/main/java/io/legado/app/ui/book/read/config/ReadStyleDialog.kt:140-143`：旧壳字号滑杆回调 `applyTextSize` 同置标志（当前旧壳内部已委派 Compose，保留语义防重接漏置位）。
- `app/src/test/java/io/legado/app/ui/book/read/vertical/VerticalPxResolverTest.kt:88-102`：新增纯 JVM 用例「显式标志为真 选回基线二十sp 也保留 用户值」。
- `app/src/test/java/io/legado/app/config/TextSizeExplicitFlagContractTest.kt:1-60`：新增接线契约测试（配置层声明 SP 键与 get/put 接线、竖排消费点引用标志、两处回调置 true、标志不进 Config 备份 JSON 映射）。

## 二阶三阶影响
- 旧安装迁移口径：见上「口径与迁移理由」。无一次性迁移任务；升级后首读按缺省 false 走 OR 兜底。
- 标志写入失败 / 首次启动默认：SP 写入极端失败时 getter 仍回缺省 false，走数值不等基线兜底，不崩、不白屏；全新安装首次启动标志缺省 false、现值等于 20 → 竖排出 18sp，符合规格默认。
- SharedPreferences 读写热路径：标志仅在竖排 `resolveBodySizePx()` 取号时读一次（竖排开关分支内，横排保留件链路不触碰）；单次 `getPrefBoolean`，无新增高频读写；写仅发生在用户回调瞬间。未引入热路径回归。
- 对既有单测影响：`resolveBodySp` 新增形参带默认值，既有两参调用点与断言未删未改，编译签名向后兼容；既有 `VerticalPxResolverTest` 用例口径不变；`ReadConfigImportTest` 构造 `Config(textSize = 20)` 不受影响（标志不进 Config 体）。
- 备份 / 云同步字段覆盖：标志为本地 SP，不随 Config JSON 导出 / 导入；从旧备份恢复时，非基线字号由 OR 数值不等分支保留，基线 20 恢复后按未自定义回 18sp。若后续要求标志跨设备同步，需把标志纳入导出映射并补导入回填，属后续单独立项。
- 横向阅读无影响证明：标志读取仅在竖排 `resolveBodySizePx()`；横排 `ChapterProvider` / `ContentTextView` 直读 `ReadBookConfig.textSize` 链路未改动；`ReadBookConfig.Config.textSize` legacy 默认 20 未动，`InkTypesetParams.DEFAULT` 快照未动。
- 预设布局回填边界：`BgTextConfigDialog.restoreDefault()` 整体拷贝预设 Config，不经字号回调、不清标志；预设字号非基线时由 OR 分支保留，预设为基线 20 时若标志残留 true 会保留 20，直到下次滑杆动作。当前无「一键恢复字号默认」入口，该边界暂不展开。

## 测试与执行状态
- 本地编译：未执行（R1 禁跑 gradlew / gradle / javac / kotlinc）。
- 本地单测：未执行（R1 本地不跑单测）。新增断言为纯 JVM：resolver 用例仅依赖 JUnit + Kotlin stdlib；契约测试读源码文本断言，不引 Android / Compose 依赖。
- 云端 CI：未复核。

## 未闭合项
- 旧安装上此前恰好显式选过 20sp 的用户，升级后竖排先按 18sp 出号（残余边界，见上）；再次滑杆即纠正。
- 标志暂不随备份 / 云同步跨设备携带；如需同步，后续立项补导出映射与导入回填。
- 真机 / 密度缩放接线沿用既有路径，本单未在真机复验；未触碰烛光 2800K、卷轴 M2 等其它条目；未改既有测试断言。

# wip/CANDLE 交付单 · 烛光 2800K 色温常量单源化（M1）+ 卷轴模式只读核对（M2）

## 一、基线与范围

- 基线 commit：`195e59d91dcb0397fbb8e347d7c70c23f33d6d7d`（wip/READFS，含 GUARDTYPO `df1f91ece` 与 18sp 收口）。
- worktree：`scratch/wt-candle`，分支 `wip/CANDLE`，基于基线新建，未切分支、未删 worktree、未碰主仓 index。
- 本单只动 3 个源码/测试文件 + 本报告；不碰 18sp 逻辑、不碰 GUARDTYPO 既有断言、不做 M2 功能实现。

## 二、M1：烛光 2800K 色温常量单源化

### 规格锚点（逐字回源）

- 切片-09:7「左上角暖光渐变（模拟烛光 2800K），左上方微暖微亮，右下角略暗」。
- 切片-03:101「`gradient mesh` 左上暖光渐变（烛光 2800K）、`noise texture` 宣纸颗粒全覆盖、页边朱砂竖线 `subtle border`」。

### 现状（基线核对）

- 基线无 Kelvin 色温常量：`git grep 2800 / kelvin` 仅命中注释，无数值 token。
- 烛光暖色叠层已实现，两条着色路径：
  - Compose 新壳：`CandlelightOverlay.kt` 色温轴为皮肤 `gold1 ↔ gold3` 两站插值（`plan.warmth` 斜坡），注释明确「不自拟色温 hex」。
  - 旧 View 引擎：`VerticalPageView.drawCandlelight()` 取 `InkTokens.BRAND_GOLD` 金辉 + `TEXT_PRIMARY` 墨色薄纱，半径/透明度走 `InkTokens.CANDLELIGHT_*` 转发常量。
- 纯数值模型在 `help/candlelight/`（零 Android / Compose 依赖，可离线单测）：`CandlelightParams` companion 已持有 `DEFAULT_BRIGHTNESS / DEFAULT_WARMTH / DEFAULT_VIGNETTE / DEFAULT_GRAIN` 等烛光纯数值常量。

### 改动（实接判定：锚点级实接，非完整色温换算）

1. `app/src/main/java/io/legado/app/help/candlelight/CandlelightModel.kt`
   - 在 `CandlelightParams` companion 新增单源常量：
     `const val CANDLE_KELVIN: Int = 2800`
   - KDoc 带双切片锚点（切片-09:7 + 切片-03:101，原文逐字摘录），并注明：暖色仍取皮肤金轴，本常量只作规格色温单源锚点与守卫目标，不按 Kelvin 自拟 hex。
2. `app/src/main/java/io/legado/app/ui/book/read/ink/CandlelightOverlay.kt`
   - 在真实着色点（`warmColor = lerp(Color(palette.gold1), Color(palette.gold3), plan.warmth)`）上方注释锚定 `CandlelightParams.CANDLE_KELVIN`（2800K，切片-09:7 / 切片-03:101）：本金轴即该烛光色温的皮肤取色实现；锚点不参与插值、不按 Kelvin 反推 hex。
   - 取色表达式零改动：`warmColor` 仍由皮肤 `gold1/gold3` 插值，外观与基线逐像素一致。
3. 守卫断言：`app/src/test/java/io/legado/app/ui2/reading/VerticalLayoutGuardTest.kt`
   - 新增 1 条用例 `烛光暖光色温锚定 2800K`：`assertEquals(2800, CandlelightParams.CANDLE_KELVIN)`，行末注释带切片-09:7 / 切片-03:101 原文锚点；方法名（反引号串）不含 `. : ; / [ ] \ < >`。

### 判定

- **M1 为锚点级实接**：2800K 数值已单源进入烛光纯数值模型，并在 Compose 着色点挂接锚点注释；守卫断言钉住 2800 口径。
- **未做 Kelvin→RGB 换算**：基线既定口径是暖色跟随皮肤金轴、不自拟 hex；按 Kelvin 反推色值会改变现值外观，违反「不改变现值外观」约束，故本单不做。2800K 当前是规格口径锚点 / 守卫目标，不是渲染层实时色温映射输入。

## 三、M2：卷轴长卷模式（§3.4）只读核对

- 规格原文一句（切片-09:7）：「3.4 卷轴模式（可选）正文变成横向长卷，手指横划 = 画卷滚动展开。两侧边缘有卷轴木质纹理。」
- 现状核对：
  - `ReaderLayoutMode.kt` 枚举仅 `Vertical / Horizontal` 两个分页方向；`PageTurnStyle` 仅 `PeelCorner / Slide`。
  - `InkPageAnim.Scroll(3, isContinuousScroll = true)` 是旧 Legado 上下连续滚动动画枚举，属纵向滑动，不是横向长卷画卷展开。
  - 全仓未检索到卷轴连续横卷排版通道、横划画卷展开手势，或卷轴木质纹理 token / 绘制。
- 结论：**整功能缺口，不是只差一个 token 或一个开关，不可拆小单**。落地至少需要：模式枚举/开关新增、横向长卷排版通道、横划连续滚动手势、两侧卷轴木纹纹理（含纹理 token 与绘制）四块，建议另立功能单排期。规格标注「可选」，本单不立数值断言。

## 四、二阶 / 三阶影响分析

1. 对夜间护眼观感
   - 本单不改取色、不改强度轴，夜间/暗色档观感与基线零变化；2800K 锚点不参与插值。
   - 后续若真做 Kelvin→暖色映射：2800K 偏暖橙，叠在暗色底上易加重黄染与对比度压暗，需在暗色档补对比度复核（参照 R60 对比度审计口径），不能直接套用纸白档金轴。
2. 对现有暖色配色一致性
   - 金轴 `gold1↔gold3`、暗角 `surfaceOverlay`、颗粒全部未动；皮肤切换时烛光层仍随皮肤色板走，不被钉成静态暖色。
   - 2800 口径单源后，后续任何烛光色温文案/调参收口到 `CANDLE_KELVIN`，避免再散落第二个 2800 字面量；旧 View 路径 `VerticalPageView.drawCandlelight()` 注释里的「2800K」仍是散文措辞，未引常量（见未闭合项）。
3. 对 token 命名撞车风险
   - 基线已 grep 无 `CANDLE_KELVIN / COLOR_TEMP_K / KELVIN` 同名符号，无撞车。
   - 命名前缀 `CANDLE_` 与既有 `InkTokens.CANDLELIGHT_RADIUS_RATIO / CANDLELIGHT_ALPHA` 相近但分层不同（纯数值模型层 vs Compose 薄封装层）；后续若按 S1 建议把 InkTokens 烛光常量上移纯数值层，需统一前缀命名，避免两套烛光常量并存。
4. 回归面与维护成本
   - 新增符号无既有调用面，不改任何基线类签名；守卫只纯读常量，不构造 View / Context，对渲染管线零侵入。
   - 断言独立成方法，失败信息直接指向切片行号；规格若调整色温，先改单源常量，再同步守卫期望值与注释锚点。

## 五、执行与编译口径

- 本地编译 / 单测：**未执行**（R1，禁本地编译：未跑 gradlew / gradle / javac / kotlinc，未跑本地单测）。
- CI 绿红：未复核（以云端 CI 结果为准，本单不预判）。

## 六、push 对账

- 提交：父提交 `195e59d91dcb0397fbb8e347d7c70c23f33d6d7d`；本提交 sha 以 `git rev-parse HEAD` / 远端分支 HEAD 为准（提交对象无法自填自身 sha）。
- 推送：仅执行一次 `git push origin HEAD:wip/CANDLE`；推送前 `git ls-remote origin wip/CANDLE` 对账为空（远端无同名分支）。
- 对账：推送后以 `git ls-remote origin wip/CANDLE` 与本地 HEAD 复核，结果见最终汇报。
- 提交文件：3 个代码/测试文件 + 本报告；无删除项。

## 七、未闭合项

- 旧 View 路径 `VerticalPageView.drawCandlelight()` 仍用 `InkTokens.BRAND_GOLD` 金辉与散文注释「2800K」，未引用 `CANDLE_KELVIN`；是否随旧引擎退役或一并收口，留后续。
- Kelvin→RGB 实时色温映射未做（基线口径取皮肤金轴，外观零变优先）；暗色档暖色对比度复核待后续。
- M2 卷轴长卷模式（横卷排版 / 横划画卷 / 木纹纹理）整功能缺口，待另立功能单。
- 云端 CI 结果未出；本单测试是否全绿以 CI 为准。

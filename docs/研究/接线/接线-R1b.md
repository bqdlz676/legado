# 接线 R1b：InkExplosion.kt / GlowMaterial.kt 编译错最小修红

## 概览

- 交付引用：`refs/heads/integ/R1b`；开工实测 `git rev-parse main` =
  `235a70532c0d607207c5bef05a4b3777dffc2a46`（与基线 235a70532 一致）。
  提交时 main 已被并行批次推进至 `adf8cac464ddd9dcc8b90091984685937384c7d3`
  （R1a/R3a/R3b 并入），本提交 parent = `adf8cac46`。复核：本两件在
  235a70532 → adf8cac46 之间 blob 未变（InkExplosion `9163cc75…`、
  GlowMaterial `8d6cde53…`），所修原文与基线一致；并行批次仅触及 `dialog/`、
  `list/` 包与对应回执，与本两件路径无重叠。
- 收口对象（仅这 2 个文件）：
  - `app/src/main/java/io/legado/app/ui/components/effect/InkExplosion.kt`
  - `app/src/main/java/io/legado/app/ui/components/material/GlowMaterial.kt`
- 错误清单来源：`docs/研究/接线/工作区/err-R1b.txt`，逐条对照当前 main 原文复核；
  行号以 main 上原文为准。
- 修法口径：同名声明消解取改动面最小的标准写法；常量定义 main 上本就存在，属冲突连锁
  未解析，不臆造新预算档；vararg/List 类型匹配按 Compose 标准调用形最小修正；
  不删粒子 / 辉光功能、不改回调签名、不留新旧双轨兼容层、不引入新依赖。
- 纪律：未跑 gradlew / gradle / javac / kotlinc / 任何本地编译（编译验证只走云端 CI）；
  未 checkout / worktree / merge / reset / 工作树 rm；未动 `refs/heads/main`；未 push；
  未改排版引擎（文本解析 / 分章 / 分页 / 渲染 / 翻页）、PageView、Manifest、Room/DAO、测试断言。

## 一、逐条错误对照（main 原文行号为准）

### 1. err：`InkExplosion.kt:89:12` 与 `:106:8` Redeclaration（同名重复声明）

- 根因：同一件内「一轮墨爆的粒子几何」被同时声明为顶层 `data class InkExplosionModel`
  （89–93 行，持 blots / halos / flecks 三列表）与顶层 `object InkExplosionModel`
  （106–157 行，持预算常量与 `build(config)` 工厂）。Kotlin 顶层类型名与对象名同名互相
  冲突，两处互相报 Redeclaration。
- 改前写法：
  ```kotlin
  data class InkExplosionModel(
      val blots: List<InkBlot>,
      val halos: List<InkHalo>,
      val flecks: List<InkFleck>,
  )

  object InkExplosionModel {
      const val MAX_TOTAL: Int = 60
      private const val BLOT_COUNT: Int = 7
      private const val HALO_COUNT: Int = 3

      fun build(config: InkExplosionConfig): InkExplosionModel { ... }
  }
  ```
- 改后写法：数据类名保留 `InkExplosionModel` 不动；工厂与预算常量收敛进该数据类的
  `companion object`，不再保留第二个顶层同名对象：
  ```kotlin
  data class InkExplosionModel(
      val blots: List<InkBlot>,
      val halos: List<InkHalo>,
      val flecks: List<InkFleck>,
  ) {
      companion object {
          const val MAX_TOTAL: Int = 60
          private const val BLOT_COUNT: Int = 7
          private const val HALO_COUNT: Int = 3

          fun build(config: InkExplosionConfig): InkExplosionModel { ... }
      }
  }
  ```
- 依据：Kotlin 伴生对象承载静态工厂与类级常量是标准写法。数据类名在本件 114 行返回类型、
  155 行构造调用、168 行形参类型、263 行 `remember` 结果类型多处被引用；改名数据类波及面
  大，而把工厂收进伴生对象后，调用点 `InkExplosionModel.build(config)` 一字未动。
  仓库内角色命名工厂先例（`object HalfSheetMapper`、`object InkSlateSvg`）保留备查，
  本件按最小改动优先消解同名冲突。

### 2. err：`InkExplosion.kt:117:22` / `:117:34` / `:117:47` / `:121:26` / `:131:26`
  Unresolved reference `MAX_TOTAL` / `BLOT_COUNT` / `HALO_COUNT`

- 根因：连锁未解析。三个常量在 main 原文 109 / 111 / 112 行**定义存在**，并非真缺失；
  因 err 1 的同名冲突，承载常量的 `object InkExplosionModel` 悬挂不可解析，其成员常量
  一并报 Unresolved。
- 改前写法：常量挂在冲突对象体内：
  ```kotlin
  val budget = MAX_TOTAL - BLOT_COUNT - HALO_COUNT
  val blots = List(BLOT_COUNT) { ... }
  val halos = List(HALO_COUNT) { ... }
  ```
- 改后写法：常量随工厂一并移入伴生对象，三处引用表达式逐字未动。
- 依据：预算语义保持原值——`MAX_TOTAL = 60`、`BLOT_COUNT = 7`、`HALO_COUNT = 3`，
  与件首 KDoc「粒子上限默认 52（墨斑 7 + 墨晕 3 + 墨碎点 34 + 金碎点 8），总量钳在 60
  以内」一致；未按臆测新增档位、未改钳位算法。可见性保持原状：`MAX_TOTAL` public，
  `BLOT_COUNT` / `HALO_COUNT` private。

### 3. err：`InkExplosion.kt:265:17` Cannot infer type for type parameter 'T'

- 根因：连锁。266 行 `InkExplosionModel.build(config)` 因 err 1 未解析，`remember { }`
  lambda 返回 error 类型，`remember` 的类型参数 T 无锚点可推。
- 改前写法：
  ```kotlin
  val model = remember(config.inkCount, config.goldCount, config.seed) {
      InkExplosionModel.build(config)
  }
  ```
- 改后写法：lambda 体不动；err 1 消解后 `build` 解析为伴生对象工厂，显式返回
  `InkExplosionModel`，T 推断成立。

### 4. err：`InkExplosion.kt:266:27` Unresolved reference 'build'

- 根因：同名冲突下编译器把 `InkExplosionModel` 解析到 data class，数据类没有 `build`
  成员；工厂对象那份同名声明因冲突不可见。
- 改前写法：`InkExplosionModel.build(config)`
- 改后写法：调用点不变；`build` 由数据类伴生对象提供，解析成立。
- 依据：同 err 1。

### 5. err：`InkExplosion.kt:279:26` Unresolved reference 'draw'

- 根因：`object InkExplosionDraw` 内声明的是成员扩展 `fun DrawScope.draw(...)`
  （分发接收者 `InkExplosionDraw`、扩展接收者 `DrawScope`）。Canvas lambda 内以
  `InkExplosionDraw.draw(...)` 限定形式调用，双接收者不匹配，成员扩展在该位置不可见。
- 改前写法：
  ```kotlin
  object InkExplosionDraw {
      private const val DISSIPATE_START: Float = 0.58f

      fun DrawScope.draw(progress: Float, config: InkExplosionConfig, model: InkExplosionModel) { ... }

      private fun easeOutCubic(u: Float): Float = ...
  }
  ...
  Canvas(modifier = modifier) {
      InkExplosionDraw.draw(progress.value, config, model)
  }
  ```
- 改后写法：按仓库内已编译先例（inkslate/InkSlateCanvas.kt:170/180/225/249 的
  `private fun DrawScope.drawSlate/drawStroke/drawBrush/drawArrowHead` 顶层私有扩展，
  Canvas 内裸调用），降为文件级顶层私有扩展：
  ```kotlin
  private const val DISSIPATE_START: Float = 0.58f

  private fun DrawScope.drawInkExplosion(
      progress: Float,
      config: InkExplosionConfig,
      model: InkExplosionModel,
  ) { ... }

  private fun easeOutCubic(u: Float): Float = 1f - (1f - u) * (1f - u) * (1f - u)
  ...
  Canvas(modifier = modifier) {
      drawInkExplosion(progress.value, config, model)
  }
  ```
- 依据：全仓 grep 复核，`InkExplosionDraw` 仅在本件 160 行声明、279 行调用，main 源码、
  test、androidTest 均无外部引用；对象撤除后无悬挂引用。扩展与辅助函数均为 private，
  可见性不出本文件；绘制体（墨晕 / 冲击环 / 墨斑 / 碎点四层顺序、alpha 衰减、缓动）
  逐字保留，视觉算法语义不变。

### 6. err：`GlowMaterial.kt:44:30` / `:53:30` / `:61:30`
  Argument type mismatch: actual `List<Pair<Float, Color>>`, expected
  `Array<out Pair<Float, Color>>`；以及 Assigning single elements to varargs in named form is prohibited

- 根因：Compose 1.11.4 `Brush.radialGradient` 的 `colorStops` 形参是 vararg
  `Array<out Pair<Float, Color>>`；该 API 族只有 vararg 与 `List<Color>` 两族重载，
  没有 `List<Pair<Float, Color>>` 重载。原代码 `colorStops = listOf(...)` 既把 List
  传给 vararg 数组形参，又以命名实参形式传 vararg（Kotlin 禁止命名形式传 vararg，
  必须 spread 或位置实参），三处同型报错。
- 改前写法（外层 / 中层 / 内层三档同型）：
  ```kotlin
  val outer = Brush.radialGradient(
      colorStops = listOf(
          0f to base.copy(alpha = ...),
          0.55f to base.copy(alpha = ...),
          1f to Color.Transparent,
      ),
      center = center,
      radius = short * MaterialTokens.GLOW_OUTER_RADIUS,
  )
  ```
- 改后写法：去掉 `listOf` 包装与 `colorStops` 标签，色停对按 vararg 位置实参直传，
  后置 `center` / `radius` 命名实参保留：
  ```kotlin
  val outer = Brush.radialGradient(
      0f to base.copy(alpha = ...),
      0.55f to base.copy(alpha = ...),
      1f to Color.Transparent,
      center = center,
      radius = short * MaterialTokens.GLOW_OUTER_RADIUS,
  )
  ```
  中层、内层两处同型处理。
- 依据：Compose `Brush.radialGradient(vararg colorStops: Pair<Float, Color>, center, radius)`
  标准调用形。旁证：同目录 FrostMaterial.kt:66 的 `Brush.verticalGradient(colors = listOf(...))`
  能成立，是因为 `verticalGradient` 有 `List<Color>` 重载；`radialGradient` 无对应
  `List<Pair>` 重载，该写法不可照搬。三档色停数值、alpha 表达式、半径档位逐字未改。

## 二、二阶 / 三阶影响推演

### 2.1 对外暴露符号清点

- `InkExplosion` composable 签名未动：`trigger: Int`、`config: InkExplosionConfig`、
  `onFinished: () -> Unit`、`modifier: Modifier` 及默认值全部保留；`InkExplosionConfig`、
  `InkBlot`、`InkHalo`、`InkFleck` 数据类签名未动。
- `InkExplosionModel` 由「data class + 同名 object」变为「data class + companion」，
  类型名、构造参数、解构成分不变；伴生 `build` 与 `MAX_TOTAL` 对外仍可经
  `InkExplosionModel.build(...)` / `InkExplosionModel.MAX_TOTAL` 访问。
- `InkExplosionDraw` 对象撤除，其能力改为文件级私有扩展；grep 复核 main 源码与测试树
  无任何外部引用，不存在悬挂调用点。

### 2.2 引用方清点

- `BookshelfScreen.kt:77` import、`:439` 调用 `InkExplosion(trigger = inkBurstTrigger,
  modifier = Modifier.fillMaxSize())`：只传 trigger 与 modifier，config / onFinished
  走默认值；本批签名与默认值未变，调用口径零改动。
- 本件引用的 token 均已在 main 上核到定义：`ComponentTokens.textPrimary /
  textSecondary / brandGold / colorGlow`、`EasternTokens.gold / goldGlow`、
  `MaterialTokens.GLOW_OUTER_ALPHA / GLOW_OUTER_RADIUS / GLOW_MID_ALPHA /
  GLOW_MID_RADIUS / GLOW_CORE_GOLD_ALPHA / GLOW_CORE_ALPHA / GLOW_CORE_RADIUS`。

### 2.3 二阶影响与边界

- 粒子预算钳位（`budget = MAX_TOTAL - BLOT_COUNT - HALO_COUNT`、ink/gold coerceIn）、
  种子化 LCG 序列、三段进度（起爆 / 扩散 / 消散）衰减、缓动函数、向上偏置 0.12f、
  金点判定与配色，全部一行未动；同一种子产出的粒子序列与改前一致。
- GlowMaterial 三档径向渐变的色停位置、颜色 copy alpha、半径系数逐字保留；仅去掉中间
  `listOf` 包装，未改衰减曲线与叠层顺序（outer → mid → core，onDrawBehind 内
  drawRect 顺序不变）。
- 三阶：书架浮层墨爆、辉光材质被后续卡片 / 半屏 Sheet 复用；本批未动 ComponentTokens、
  EasternTokens、MaterialTokens，若后续批次调整这些 token 档位，需回归本两件视觉。

## 三、跨模块观察（登记交接，不在本件改动范围）

- 无「被调用组件根本不存在」的阻塞点；两件引用的公共 token / Compose API 均已核到。
- 旁注（预存在 warning，非 err-R1b 清单条目，本批按最小改动保留）：InkExplosion.kt:9
  `import androidx.compose.runtime.getValue` 在原文件即未被 `by` 属性委托使用
  （本件状态读取走 `progress.value` 显式属性），属未用 import，不构成编译错误；
  留待后续清未用 import 批次一并处置。
- 本批未触碰排版引擎、PageView、Manifest、Room/DAO、测试断言；未新增任何文件外改动。

## 四、阻塞项

- 无组件缺失类阻塞；err 清单 16 条均为同名冲突、连锁未解析、vararg 形参类标准修法，
  已在本两件内闭合。
- 编译结论以云端 CI 为准；本环境未做任何本地编译验证。

## 五、差异面文件清单（integ/R1b 相对 main）

1. `app/src/main/java/io/legado/app/ui/components/effect/InkExplosion.kt`
   —— 改后 blob `6e583fdcb41f1ebc267ff6c47100af76e53c3133`。
2. `app/src/main/java/io/legado/app/ui/components/material/GlowMaterial.kt`
   —— 改后 blob `9fe87c83928e3f6fced06a1c148658cb046459ce`。
3. `docs/研究/接线/接线-R1b.md`（本回执，随同一分支入库）。

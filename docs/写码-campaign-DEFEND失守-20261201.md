# 写码-campaign-DEFEND 判目标点失守（A 段写码期 · W02）

> 守则回执指纹：`docs/机制-总控必读.md=c9a65081a7d9；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43`
>
> 本段为 A 段（写码期）：不派验收、不跑 CI、不做门禁与问题发现；质量靠单测 + 纯函数 + sealed 边界钉在代码结构里。

## §交付

- 新增 `core/src/main/java/io/legado/app/core/campaign/DefendHoldContract.kt`（270 行）：DEFEND 守备指令目标点失守判定内核。含不可变守备快照 `DefendSnapshot`（守军规模 / 士气 / 目标点 / 已守日数 / 包围达成度 / 是否仍在点位）、指令枚举 `DefendDirective`、失守 sealed 结果 `DefendOutcome`（Holding / Lost.Withdrawn / Lost.Routed / Lost.TimeoutUnencircled / Unspecified）与纯函数 `Contract.evaluate`、标签解析 `Contract.parseDirective`；门面对象 `DefendHoldAdvisor`。
- 新增 `core/src/test/java/io/legado/app/core/campaign/DefendHoldContractTest.kt`（215 行）：12 个 `@Test`，覆盖三态主路径各一、守军为 0、包围度 0、日数为 0、未知指令、多态优先级、满值合围、快照越界、别名解析。
- 新增代码合计 485 行（含单测）。阈值集中在 `Contract` 对象一处：`MAX_HOLD_DAYS=12`、`REQUIRED_ENCIRCLEMENT=1.0`、`ROUTED_MORALE=BROKEN`，均带 KDoc 依据，函数体内无散落魔法数；新增公开符号均带一句 KDoc。
- 既有 `MapFocusContract.kt`、`MapLayerContract.kt`、`WeatherRoadwaySpeedContract.kt`、`MarchAdvancePolicy.kt` 只读未改；未碰 `app/src/main`、未碰 `ui/`；未跑本地编译（gradlew / gradle / javac / kotlinc 一次未跑）；未做 git 写操作。
- 只读衔接：目标点实体复用 `MapFocusContract.FocusEntity` 公开字段；`MapLayerContract` 关闭语义为渲染闸门，不参与失守判定。士气枚举因既有 `Morale` 在 app/ui 包、core 纯度闸禁反向依赖，故内建同序镜像 `MoraleGrade`，自建理由写在文件头注释与枚举 KDoc。

## §自检

机检一：`python3 data_scripts/kotlin-syntax-lint.py <两件新文件>`，末行原文：

```
KOTLIN-LINT: PASS（2 个文件）
```

机检二：`python3 data_scripts/check-core-purity.py`（全量 core），末行原文：

```
✓ core 纯净：91 个 .kt 无平台/androidx 与 ui 反向依赖
```

复跑口径：lint 两文件合并调用、rc=0；纯度闸 rc=0。纯度闸文件计数为全量 core 扫描口径，随并行落件浮动；本单两件新文件本身无平台 / ui 反向依赖。另扫：两新文件无 `import android.*` / `io.legado.app.ui.*`、无 `@Ignore`、无恒真断言、未删既有测试。

## §未验证项与交接

**未验证项（待 B 段验证）**

- 未编译：沙箱禁本地编译，类型解析、可见性传递、sealed 分支穷尽性留待云端 CI 验证。
- 单测只写未跑：12 个 `@Test` 未在 JVM 执行，断言方向与期望值待 B 段测试轮验。
- 阈值为推演值：`MAX_HOLD_DAYS=12` 是内核先取的守备时限推演档；旧引擎 `VictoryChecker` 的时限由战役定义 `duration` 传入，B 段接上战役定义端口后应把该常量替换为端口入参。`MoraleGrade` 与 app 侧 `Morale` 的枚举映射留给接线单。

**交接（发现但本单未改的跨模块事项）**

- 旧 app 侧 `VictoryChecker.kt:86-101` DEFEND 分支仍自带一套失守口径（据点被非友方占据 / 守军无可战 / 撑满回合判胜），本 core 内核尚未替换它；后续接线单对齐三态口径时需避免两套判定并存。
- `DefendHoldAdvisor` 门面当前无 `app/main` 调用方，属新增内核层待接线；core 内由同包契约测试直连消费。
- 开工时工作区另有两件非本单改动（`core/src/main/java/io/legado/app/core/compute/WindowAggregates.kt`、`core/src/test/java/io/legado/app/core/host/card/CardListReducerTest.kt`），本单未触碰，由主控批次提交收口。

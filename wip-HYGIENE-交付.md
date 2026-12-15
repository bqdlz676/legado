# wip-HYGIENE 交付报告（消假缺口单）

- 基线：`43ebc9abd`（分支 `wip/HYGIENE`）
- 性质：只回写口径、归位命名地雷；**不新增功能**，不改 core/campaign 类名，不做本地编译。
- 范围检索：仅限 `app/src/main/java/io/legado/app/ui/card`、`app/src/main/java/io/legado/app/ui2`、`app/src/test/java/io/legado/app`、`docs/`；树内缺失件用 `git show 43ebc9abd:<路径>` 取。

---

## 一、三处口径回写（改前原文 → 改后原文，逐字对照）

### 1. 作者色：唯一口径云灰 11sp，裁定 §二.2 石青说作废

**定位过程**：`grep` 关键词「作者 / 云灰 / 石青 / 裁定」命中 `docs/落文-规格切片/切片-10-书架页.md:9`（云灰色 11sp）与 `docs/裁定-命名与字号-20261213.md` §二.2（石青 11sp）。收口证据：commit `eda8277`（S-10 作者行颜色改云灰 `TEXT_TERTIARY`，锚点 S-10:18）、`ffaf68813`（书架卡按切片-10 收口：作者云灰 11sp、触摸前倾 5°）；验收留痕 `docs/验收-接线批次-独立复核.md` §三.B：「作者色收口 `eda8277`：`textSecondary` → `textTertiary`，溯源锚点 S-10:18「云灰色 11sp = #9B9687（TEXT_TERTIARY）」，口径成立。」两笔提交均 `git cat-file -t` 实测为 `commit`。

**改前原文**（切片-10:9，文档无作废说明，与裁定 §二.2 两说并存）：

> `│  杜预 注 · 孔颖达 疏      │       │  云灰色 11sp`

**改后原文**（切片-10 尾部就地新增一段；第 9 行原文逐字未动）：

> ## 作者行口径裁定（2026-12-15 收口）
>
> - **唯一口径**：作者行云灰色 11sp（`TEXT_TERTIARY` `#9B9687`），以本切片原文为准。
> - **另一说已作废**：「石青 11sp」出自《裁定-命名与字号-20261213》§二.2「书架卡作者：11sp，石青」，该说**作废**，不再作为实现口径。
> - **作废依据**：作者行收口 commit `eda8277`（S-10 书架作者行颜色改云灰 `TEXT_TERTIARY`，锚点 S-10:18）与 `ffaf68813`（书架卡按切片-10 收口：作者云灰 11sp、触摸前倾 5°）；验收留痕见《验收-接线批次-独立复核.md》§三.B：「作者色收口 `eda8277`：`textSecondary` → `textTertiary`，溯源锚点 S-10:18「云灰色 11sp = #9B9687（TEXT_TERTIARY）」，口径成立。」裁定 §二.2 的石青条随该收口作废；本切片不两说并存。

**裁定 §二.2 同步标注**（`docs/裁定-命名与字号-20261213.md`，小节标题下就地插一行引注）：

> 〔2026-12-15 作废〕本条「石青 11sp」已被后续作者行收口推翻，回归切片-10 原文云灰 11sp（`TEXT_TERTIARY` `#9B9687`）；依据：commit `eda8277` / `ffaf68813`，验收留痕《验收-接线批次-独立复核.md》§三.B。本条不再作为实现口径，仅留档备查。

### 2. 音效项数：12 可播 + 2 无声 = 触发表 14 行；散文「13 项」为历史口径

**事实核对**：切片-23 触发表 14 行（气泡消失、放大镜消失 2 项明确无声）；代码 12 个可播键；散文「13 项」为历史口径。

**改前原文**（`docs/落文-规格切片/切片-23-全App音效.md:76`）：

> `1. 13 项逐个可达 + 时长上限（20/80+40/60+30/0/100/80/50/0/15/80/30/40/120/50ms ±20%）；`

**改后原文**（同文件 :76 就地改）：

> `1. 触发表 14 行逐项可达：12 个可播键 + 2 项明确无声（气泡消失、放大镜消失），时长上限（20/80+40/60+30/0/100/80/50/0/15/80/30/40/120/50ms ±20%）；散文旧称「13 项」为历史口径，以本表 14 行为准（12 可播 + 2 无声）；`

**留痕三处同步收口**（原「待裁」状态改为「已收口」，逐字对照）：

- `docs/锚点/D27-音效.md:35-36`
  - 改前：`## 口径留痕（待裁）` / `- 切片-23:76 与契约索引:222 散文称「13 项」，触发点表实为 14 行（含 2 项无声）；写码以表内 14 行 + 12 个可播键为准，项数差异待裁决层确认（docs/路线-D27-全App音效.md:82）。`
  - 改后：`## 口径留痕（已收口）` / `- 项数口径已收口：**12 可播 + 2 无声 = 触发表 14 行**；散文旧称「13 项」为历史口径，以本表 14 行为准（切片-23:76 已就地改）。写码按表内 14 行 + 12 个可播键执行（docs/路线-D27-全App音效.md:82）。`
- `docs/路线-D27-全App音效.md:82`
  - 改前：`- 项数口径冲突留痕：:76 称「13 项」，表内为 14 行（含 2 项无声）；写码以**表内 14 行 + 12 个键**为准，项数差异回裁决层确认（锚点卡 :50 已记）。`
  - 改后：`- 项数口径已收口：散文旧称「13 项」为历史口径，以**表内 14 行（12 可播 + 2 无声）+ 12 个可播键**为准；切片-23:76 已就地改（锚点卡 :36 已记）。`
- `docs/路线-D27-全App音效.md:255`
  - 改前：`  7. 项数口径冲突（:76「13 项」 vs 表内 14 行），待裁决层确认。`
  - 改后：`  7. 项数口径已收口：:76 散文旧称「13 项」为历史口径，以表内 14 行（12 可播 + 2 无声）为准。`
- `docs/索引-机制.md:57`（F-34，命中既有条目就地扩写，未另立文档）
  - 改前：`- F-34 [人工] 音效清单 13 项，逐项时长有上限；气泡消失…`
  - 改后：`- F-34 [人工] 音效清单 14 行（12 可播 + 2 无声；散文旧称「13 项」为历史口径，以切片-23:76 表内 14 行为准），逐项时长有上限；气泡消失…`

### 3. 四渡赤水命名：规格名 ↔ 实现名对照表（职责在、名字不同，以本表为准）

**改前状态**：`docs/落文-规格切片/落文-原文-06-四渡赤水引擎.md` 无对照表；规格称谓 `Pathfinder` / `VictoryChecker` / `EventTrigger` 在 `core/campaign/` 零命中。未改 38 个 core/campaign 类名。

**实现侧核对依据**：逐个 `git show 43ebc9abd:core/.../<文件>` 读接口声明与 KDoc；表内符号名均为实测存在的接口名（`DuelAdjudicationContract` 在文件 `DuelAdjudication.kt` 内）。

**改后原文**（原文-06 尾部就地新增整节，逐字如下）：

> ## 规格名 ↔ 实现名 对照表（重写层命名双轨，以本表为准）
>
> > 背景：规格原文以 `Pathfinder` / `VictoryChecker` / `EventTrigger` 三个角色称谓（见本文 `:110` 胜利判定、`:125` 事件触发器、`:135` `Pathfinder.js`）；重写期 core 侧把这些职责拆到 `core/src/main/java/io/legado/app/core/campaign/` 下 38 个文件（其中 13 个 `*Contract.kt`），**职责在、名字不同，以本表为准**；不改 core/campaign 现有类名。
>
> | 规格名（原文称谓） | 规格职责（本文出处） | 实现名（core/campaign 实际承接） |
> |---|---|---|
> | `Pathfinder`（`Pathfinder.js`，A* 128×128 二叉堆） | A* 寻路、行军路线可行进性、侧翼通路与路况速度（`:64-65`、`:79`、`:135`；设计规格 §6.3 寻路 A*） | `MarchRouteContract`（行军路线多段可行进性与宿营决策）；`FlankSightContract`（侧翼包抄通视/通路判定）；`WeatherRoadwaySpeedContract`（天候路况→行军速度系数）；`MarchAdvancePolicy`（按日行军里程修正）；`MarchScheduleContract`（行军日程与辎重消耗推演） |
> | `VictoryChecker`（胜利条件判定） | 每回合胜负与终局裁决、据点失守判定（`:100-110`「胜利判定不是最后一回合才查——每回合都查，达到即结束」） | `TurnAdvanceContract`（回合推进与终局判定内核，五类终局逐条比对）；`DefendHoldContract`（DEFEND 目标点失守判定，原 `VictoryChecker` DEFEND 分支拆出）；`DuelAdjudicationContract`（两将对位单次裁决，文件 `DuelAdjudication.kt`）；`BattleOutcomeSummaryContract`（整局战果汇总与史实偏差标注） |
> | `EventTrigger`（脚本事件触发器） | 条件触发 → 指令/动作作用后果（`:38-51` JSON `events` 按条件 `if-trigger`；`:125`「事件触发器」） | `InstructionExecutionContract`（W04 指令→执行后果纯函数，原 `CampaignController.applyEvent` 抽出）；`InstructionExecutionBatch2Contract`（W05 批次指令执行后果） |
>
> - 同族非映射：`SupplyLineContract`（补给线/断粮）、`SiegeReliefContract`（围点打援节奏）、`SupplyDispatchContract`（补给调度）等属同一 campaign 契约族，不在上述三角色一一映射内。
> - 旧 U12 栈 `ui/map/crossing/engine/`、`help/sim/` 下同名 `Pathfinder` / `VictoryChecker` / `EventTrigger` / `TriggerEngine` 为历史实现件；重写层的承接关系以本表为准，两侧不互为改名依据。

---

## 二、两处命名地雷归位（代码）

### 1. 归位对照（改前 → 改后）

| 文件 | 改前装载内容 | 改后装载内容 |
|---|---|---|
| `app/src/main/java/io/legado/app/ui/card/CardTextFit.kt` | `fun SettingRowCard(...)` 及私有 `SettingToggle` / `SettingChevron` / `VerticalText`（322 行） | `object CardTextFit`（纯 JVM 文本截断件，113 行） |
| `app/src/main/java/io/legado/app/ui/card/SettingRowCard.kt` | `object CardTextFit`（113 行） | `fun SettingRowCard(...)` 及私有 `SettingToggle` / `SettingChevron` / `VerticalText`（322 行） |

### 2. 引用清单（动手前全量盘点，基线 `43ebc9abd` 树内检索）

**`SettingRowCard` 外部引用共 29 行**，分布如下（符号名、包路径 `io.legado.app.ui.card` 均未变，归位后仍全部可解析，无需改引用）：

- `ui/config/b3/B3SettingGroups.kt:18`（KDoc 注释）
- `ui/config/b3/B3SettingModels.kt:14`（KDoc 注释）
- `ui/config/b3/B3SettingScreen.kt:33`（import）；`:68`、`:434`、`:472`、`:474`（KDoc 注释）；`:373`、`:386`、`:396`、`:405`、`:414`、`:422`（调用）
- `ui/config/checksource/CheckSourceSheet.kt:21`（import）；`:35`（KDoc 注释）；`:77`、`:83`、`:89`、`:97`、`:103`、`:109`、`:115`（调用）
- `ui/config/coverrule/CoverRuleSheet.kt:20`（import）；`:32`（KDoc 注释）；`:59`（调用）
- `ui/config/datamanage/DataManagePanel.kt:44`（KDoc 注释）
- `ui/config/directlink/DirectLinkUploadSheet.kt:22`（import）；`:42`（KDoc 注释）；`:125`（调用）

**`CardTextFit` 外部引用：0 处**（基线树内除 card 包两件外无任何引用）。

**测试 / UI2 目录**：`grep -rn 'CardTextFit\|SettingRowCard' app/src/test/ app/src/main/java/io/legado/app/ui2/` 结果为空。

**注释符号名更新 1 处**：`docs/tools/precheck.py:251` 注释举例由 `SettingRowCard` 改为 `CardTextFit`（`clip(text, keep)` 归位后真实归属 `object CardTextFit`）：

- 改前：`# 同文件自己声明了同名函数/属性 → 这是本地件不是 Compose API（实测 SettingRowCard 有 fun clip(text, keep)）。`
- 改后：`# 同文件自己声明了同名函数/属性 → 这是本地件不是 Compose API（实测 CardTextFit 有 fun clip(text, keep)）。`

### 3. 零残留自检（实际命令输出）

**命令 1：按类名 find 声明文件（工作树允许目录）**

```
$ for sym in CardTextFit SettingRowCard; do echo "-- $sym:"; grep -rln "object $sym\b\|fun $sym\b\|class $sym\b" app/src/main/java/io/legado/app/ui/card app/src/main/java/io/legado/app/ui2 app/src/test/java/io/legado/app; done
-- CardTextFit:
app/src/main/java/io/legado/app/ui/card/CardTextFit.kt
-- SettingRowCard:
app/src/main/java/io/legado/app/ui/card/SettingRowCard.kt
```

两个类名均**唯一命中**与名字相符的文件。

**命令 2：错位残留扫描（预期全空）**

```
$ grep -n 'fun SettingRowCard\|class SettingRowCard' app/src/main/java/io/legado/app/ui/card/CardTextFit.kt
(空)
$ grep -n 'object CardTextFit\|class CardTextFit' app/src/main/java/io/legado/app/ui/card/SettingRowCard.kt
(空)
```

**命令 3：测试 / UI2 两符号引用**

```
$ grep -rn 'CardTextFit\|SettingRowCard' app/src/test/java/io/legado/app/ app/src/main/java/io/legado/app/ui2/
(空)
```

**命令 4：互换完整性逐字校验**（防搬移过程丢行/改字；路径相对仓根）

```
$ diff <(git show 43ebc9abd:app/src/main/java/io/legado/app/ui/card/SettingRowCard.kt) \
       app/src/main/java/io/legado/app/ui/card/CardTextFit.kt
对象件逐字一致
$ diff <(git show 43ebc9abd:app/src/main/java/io/legado/app/ui/card/CardTextFit.kt) \
       app/src/main/java/io/legado/app/ui/card/SettingRowCard.kt
组合件逐字一致
```

说明：`SettingRowCard.kt:303` 仍保留 `CardTextFit.units(text)` 调用——这是同包兄弟件的合法跨件引用，不是错位残留；归位后解析路径不变。

---

## 三、未改动项与残留说明

1. `docs/落文-规格切片/切片-25-发现页.md:19`「作者竖排 11sp 石青」为规格原文留档，本单未改；作者行实现口径以切片-10 为准（见本报告 §一.1）。
2. `docs/落文-模块契约索引.md:33`、`:222` 的「13 项」为登记快照原文，本单未在该两行改写；下一棒如需对齐，就地扩写这两行即可，不另立文档。
3. `docs/问题清单.md` 中 `Pathfinder` / `VictoryChecker` / `EventTrigger` 条目均为旧 U12 栈历史事故记录（含已关闭项），非新架构缺口，未改写。
4. 历史过程文档（`口径冻结-2026-11-24`、`规则全集`、`规则总账`、`规则逻辑链`、`全部规则清单`、`规则拆分/M6` 等）中的旧计数与旧称未逐一回溯；本单只收口上述现行留痕条目。

## 四、约束遵守自检

- 只在本工作树改；未建/删 worktree，未切分支，未碰主仓 index，未动他人分支。
- 未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；编译只认云端 CI。
- 未使用 `git reset --hard` / `--mixed`。
- 未新建平行文档：三处口径均就地改既有切片 / 既有留痕条目；唯一新增文件是本交付报告。

## 五、推送对账

- 基线：`43ebc9abd`
- 本单 commit SHA：（提交后回填）
- 远端 `wip/HYGIENE` HEAD：推送后 `git ls-remote origin wip/HYGIENE` 对账回填；只 push 一次，不重推。

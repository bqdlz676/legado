锚点卡：docs/锚点/修复-CI红-GlobePick类型推断-2026-11-30.md

# 修复 CI 红 · GlobePickContract 选择算子类型推断失败（2026-11-30）

> 版本：v2（2026-11-30 本单覆盖上一单残留报告；上一单源码未真实落盘——调度层复核磁盘文件与 HEAD 二进制一致，本报告所有证据以当前磁盘实跑输出为准，不沿用其快照）。

总结论：PASS（`choose()` 内两处选择逻辑已改为类型可推断写法并真实落盘，语义逐条不变；编译与单测真值只由云端 CI 给出，本地未编译、未跑单测）。

- 被改文件数：1 份生产件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`；测试件 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt` 只读核对、零改动；`data_scripts/`、`.github/`、`app/src/` 未碰。
- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，基线 HEAD `92d46316943760023093a09a94592098156260e3`；本代理未做任何 git 写操作（未 add / commit / push / revert / checkout）。

## 一、任务与范围

- 任务首行逐字：把 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt` 的两处 `minBy`/`maxBy` 改为类型可推断写法，真正落盘并自证。
- 三条绝对路径：
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/ReadingHost.kt`
- 范围限定：只改 `choose()` 里 NEAREST 与 TOPMOST 两处选择逻辑；语义严禁改变；`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112` 的 `minByOrNull`（键为 `Float`，不在报错面）按需保留，不顺手改；测试件只读核对，断言本身写错则登记交总控裁，不自行改期望值。

## 二、根因（错误原文 + 文件:行）

根因（任务书已核实口径，直接采用）：`minBy`/`maxBy` 的选择键必须是 `Comparable`；原写法把 `distSq(...) to index`（`Pair<Float, Int>`）与 `c.rank to index`（`Pair<Int, Int>`）当选择键，`kotlin.Pair` 未实现 `Comparable`，类型参数 R 推不出上界、返回值又不满足 `Comparable<R>`，CI 报 6 条类型推断 / 返回类型不匹配错误，全集中在 `choose()` 两处。

改前源文（基线 HEAD 版本，`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:143-149`，逐字）：

```kotlin
// NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
GlobePickMode.NEAREST -> within.minBy { (index, c) ->
    // 距离为主键，索引为并列次序键；元组比较先距离后索引。
    distSq(touchX, touchY, c) to index
}

// TOPMOST：rank 最大；并列取索引靠后（后列为准）。
GlobePickMode.TOPMOST -> within.maxBy { (index, c) -> c.rank to index }
```

同文件 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112` 的 `minByOrNull { (_, c) -> distSq(...) }` 选择键是 `Float`（Comparable），本就不触发该错，本次保留未动。

> 未验证项：6 条编译器报错的逐条文案、CI run / job 编号本单未在云端复核，未在本报告转写；以任务书「CI 6 条错误、Pair 非 Comparable」口径为准。

## 三、改动前后对照（逐处逐字）

### 处 1 · NEAREST（改前 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:143-146` → 改后 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:143-147`）

Before（改前基线，逐字）：

```kotlin
// NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
GlobePickMode.NEAREST -> within.minBy { (index, c) ->
    // 距离为主键，索引为并列次序键；元组比较先距离后索引。
    distSq(touchX, touchY, c) to index
}
```

After（改后当前磁盘，逐字）：

```kotlin
// NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
// minWith 收 Comparator；compareBy 两级选择键均为 Comparable（Float / Int），
// 不再把 Pair 当选择键（Pair 非 Comparable，旧选择算子类型推断失败）。
GlobePickMode.NEAREST -> within.minWith(
    compareBy({ distSq(touchX, touchY, it.second) }, { it.first })
)
```

### 处 2 · TOPMOST（改前 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:149` → 改后 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:149-152`）

Before（改前基线，逐字）：

```kotlin
// TOPMOST：rank 最大；并列取索引靠后（后列为准）。
GlobePickMode.TOPMOST -> within.maxBy { (index, c) -> c.rank to index }
```

After（改后当前磁盘，逐字）：

```kotlin
// TOPMOST：rank 最大；并列取索引靠后（后列为准）。
GlobePickMode.TOPMOST -> within.maxWith(
    compareBy({ it.second.rank }, { it.first })
)
```

改动面：仅 `choose()` 内这两处选择逻辑。函数签名、`pick`/`pickByName`、降级兜底（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:111-119`）、空候选哨兵（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:57-65`）一行未动。未新增 import：`minWith`/`maxWith`/`compareBy` 为 `kotlin.collections` / `kotlin.comparisons` stdlib 默认扩展；core 内同型先例 `core/src/main/java/io/legado/app/core/campaign/EraTimelineContract.kt:94`、`core/src/main/java/io/legado/app/core/campaign/MapFocusContract.kt:176` 均无显式 `kotlin.comparisons` 导入（全 core `grep "kotlin.comparisons"` 零命中）。

## 四、语义保持证明（并列次序逐条）

候选由 `mapIndexed { index, c -> index to c }` 生成（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:94`），`index` 在 `within` 内唯一；两级选择器主键 + 次序键，比较结果确定可复测。stdlib 行为口径：`minWith` 仅当 `comparator.compare(e, best) < 0` 才替换；`maxWith` 仅当 `comparator.compare(e, best) > 0` 才替换；相等（`=0`）保留先遍历到者。

1. **NEAREST 距离主键**：改前意图键 = `(distSq, index)` 字典序升序取最小；改后 `compareBy({ distSq(...) }, { it.first })` 升序 + `minWith` 取最小。距离平方小者胜；距离平方相等时，索引小者比较值 `<0`，`minWith` 保留索引靠前（列表先出现）者。与契约注释「NEAREST 距离最小、并列取列表靠前」（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:18-19`）一致，次序未反转。
2. **TOPMOST rank 主键**：改前意图键 = `(rank, index)` 字典序取最大；改后 `compareBy({ it.second.rank }, { it.first })` 升序 + `maxWith` 取最大。rank 大者胜；rank 相等时，索引大者比较值 `>0`，`maxWith` 替换为索引靠后（列表后出现）者。与契约注释「TOPMOST rank 大者胜、并列取列表靠后」（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:21-22`）一致，次序未反转。
3. **并列边界再推演**：两候选距离平方完全相等且索引一先一后 → 第二选择器 `index` 升序，`minWith` 留前者；两候选 rank 完全相等且索引一先一后 → 第二选择器 `index` 升序，`maxWith` 留后者。与旧意图的元组字典序方向一一对应。
4. **测试件逐条核对**（`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`，只读）：
   - `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:19-29` nearest：id1 距离 0、id2 距离 25，主键不等 → 新写法仍选 id1。
   - `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:32-43` topmost：id1 rank 1、id3 rank 2，主键不等 → 新写法仍选 id3，alternatives 为 id1。
   - `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:46-56` 同名最近：id2 距离 25、id3 距离 16，主键不等 → 新写法仍选 id3。
   - `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:59-69` 降级兜底：走 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112` `minByOrNull`，本单未改。
   - `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:72-78` 空候选：返回 `EMPTY`，不进 `choose()`。
   - 五个用例均非并列场景，不存在需要改期望值的并列断言；断言本身未见写错，测试文件零改动，无事项交总控裁。

## 五、二阶三阶影响 / 反例边界 / 认知成本

### 二阶三阶影响

- 直接效果：两处选择调用的键只返回 `Float` / `Int` 标量（Comparable），类型参数不再悬置，编译期类型检查可落到 `Pair<Int, GlobePickCandidate>`。
- 连带影响：`choose()` 为 `private`（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:136`），唯一调用方是 `pick()`（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:98`）；`pick`/`pickByName` 公开签名与返回快照 `GlobePickResult` 结构未变，上层无需跟随改。`alternatives` 由 `within` 过滤后保持原列表序（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:99-101`），排序口径未受影响。
- 调用方排查：全仓 `grep -rn "GlobePickMode\|GlobePickContract"` 仅命中测试件 `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:13/24/37/51/63/73`；`core/src/main/java/io/legado/app/core/host/ReadingHost.kt` 无 `GlobePick` / `choose` 引用（grep rc=1）。
- 长期维护：`compareBy` 把主键 / 次序键显式拆成两个选择器，比元组键更易读；未新增抽象层、未新增概念。

### 自查反例 / 改坏推演

- 反例一：若漏掉第二选择器（只 `compareBy { distSq }`），并列时胜负退化为依赖 `minWith`/`maxWith` 对相等元素的首尾保留策略，并列次序不再确定可复测。状态：本单两个选择器均在位（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:146`、`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:151`）。
- 反例二：若 TOPMOST 误用 `compareByDescending` 或把索引写成降序，并列时会取索引靠前，与「后列为准」契约反转。状态：现写法 rank、索引均升序，`maxWith` 取末位，方向已逐条核对。
- 反例三：空候选 / 半径内无候选——`pick()` 在 `candidates.isEmpty()`（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:89`）与 `within.isEmpty()`（`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:97`）两条早退通路返回，`choose()` 不会被空列表调用；`minWith`/`maxWith` 对空列表抛 `NoSuchElementException` 的前提与旧 `minBy`/`maxBy` 相同，均被 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:97` 守卫挡住，行为不变。
- 反例四（止损边界）：若根因被判定为 `GlobePickCandidate` 本身不可比较或数据类设计问题，本单应停手上报；实际根因是选择键类型选错，候选定义无需改动，未扩大改动面。

### 认知成本

接手者只需认得 stdlib `compareBy`/`minWith`/`maxWith` 三枚既有 API；两处选择器主键与次序键分行书写，比旧元组键更容易一眼看出并列口径。未引入新命名、未引入新类型，阅读成本不升反降。

### 未验证项（显式声明）

- 未本地编译：按禁本地编译纪律，未跑 gradlew / gradle / javac / kotlinc；编译真值待云端 CI。
- 未跑单测：`GlobePickContractTest.kt` 未在沙箱执行；测试期望值未改，是否全绿由 CI 单测给。
- 未真机、未走视觉走查：本单为 core 纯函数层，无渲染产物。
- 6 条 CI 报错的逐条编译器文案与 run/job 编号未在本单复核。

### 交接（发现但未改的跨模块问题）

- 候选坐标为 `NaN` / 无穷大时，`distSq` 比较行为未在 `pick()` 入口拦截（入口只拦触点 `touchX/touchY`，见 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:88`）；旧实现同样未兜，本单按 R57 一条缺陷一单未动，建议另单评估是否在入口一并校验候选坐标有限性。
- `git status` 中他人未提交的 `app/src/` 改动（字体、卡片、地图解析等）未触碰、未删除、未提交。

## 六、自检真实输出（本单落盘后实跑）

### 6.1 md5 前后对照

改前（基线 HEAD 版本，开工首跑）：

```
52eaaa1076730bdcc99a691f76ba252e  core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
```

改后（当前磁盘，本单收尾复跑）：

```
f133cbd890ebac1a298346ec5a3279db  core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt
```

前后 md5 不同，改动确已落盘（上一单残留报告声称改过但磁盘 md5 与基线一致，本单不复蹈）。

### 6.2 `sed -n '136,162p'` 当前磁盘原文

```
    private fun choose(
        within: List<Pair<Int, GlobePickCandidate>>,
        mode: GlobePickMode,
        touchX: Float,
        touchY: Float,
    ): Pair<Int, GlobePickCandidate> = when (mode) {
        // NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
        // minWith 收 Comparator；compareBy 两级选择键均为 Comparable（Float / Int），
        // 不再把 Pair 当选择键（Pair 非 Comparable，旧选择算子类型推断失败）。
        GlobePickMode.NEAREST -> within.minWith(
            compareBy({ distSq(touchX, touchY, it.second) }, { it.first })
        )

        // TOPMOST：rank 最大；并列取索引靠后（后列为准）。
        GlobePickMode.TOPMOST -> within.maxWith(
            compareBy({ it.second.rank }, { it.first })
        )
    }

    private fun distSq(touchX: Float, touchY: Float, c: GlobePickCandidate): Float {
        val dx = c.x - touchX
        val dy = c.y - touchY
        return dx * dx + dy * dy
    }
}
```

### 6.3 grep 新旧符号

命令：`grep -n "minBy\|maxBy\|minWith\|maxWith" core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`

```
112:        val nearest = scored.minByOrNull { (_, c) -> distSq(touchX, touchY, c) }!!
143:        // minWith 收 Comparator；compareBy 两级选择键均为 Comparable（Float / Int），
145:        GlobePickMode.NEAREST -> within.minWith(
150:        GlobePickMode.TOPMOST -> within.maxWith(
```

命令：`grep -c "minBy\|maxBy" core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`

```
1
```

计数 1，唯一命中 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112` 的 `minByOrNull`（`Float` 键，保留）；裸 `minBy {` / `maxBy {` 选择器写法清零。

### 6.4 纯度闸 / 语法预检

命令：`python3 data_scripts/check-core-purity.py`

首跑（本单改动落盘后）输出：

```
✓ core 纯净：33 个 .kt 无平台/androidx 与 ui 反向依赖
```

收尾复跑输出：

```
✓ core 纯净：35 个 .kt 无平台/androidx 与 ui 反向依赖
```

两次均 rc=0。计数 33→35 的增量 2 个 `.kt` 为他人未跟踪件（`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt`、`core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt`），本单未碰；HEAD 基线 `core/` 下 `.kt` 恰 33 个，与任务书口径一致。

命令：`python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`

```
KOTLIN-LINT: PASS（1 个文件）
```

### 6.5 报告字段闸 / 回执闸

命令：`python3 data_scripts/check-report-fields.py docs/修复-CI红-GlobePick类型推断-2026-11-30.md`

```
PASS docs/修复-CI红-GlobePick类型推断-2026-11-30.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
```

字段闸 rc=0。

命令：`python3 data_scripts/check-report-receipt.py docs/修复-CI红-GlobePick类型推断-2026-11-30.md`

```
PASS docs/修复-CI红-GlobePick类型推断-2026-11-30.md
REPORT-RECEIPT: PASS（1 份报告均含守则回执块）
```

回执闸 rc=0。

## 七、守则回执块

- 指纹（当前磁盘实算，sha256 前 12 位）：`docs/机制-子代理必读.md=393f2d9f249f`；`docs/规范-工作模范样板.md=6ed1f64fac43`
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（`docs/机制-子代理必读.md:13`）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（`docs/机制-子代理必读.md:14`）
- 逐字引用 3：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（`docs/机制-子代理必读.md:15`）
- 适用条款：
  - R57 一条缺陷一单：只修本单两处选择逻辑，发现的候选坐标有限性问题记入交接未动手（`docs/机制-子代理必读.md:10`）。
  - 禁 git 写操作：未 add / commit / push / revert / checkout（`docs/机制-子代理必读.md:13`）。
  - 禁本地编译：未跑 gradlew / gradle / javac / kotlinc，编译只走云端 CI（`docs/机制-子代理必读.md:14`）。
  - 文件域独占：只碰白名单内这一个生产件；他人工作树改动未碰（`docs/机制-子代理必读.md:15`）。
  - 证据链：每处改动附 `grep -n` / `sed -n` 真实输出，未验证项显式声明（`docs/机制-子代理必读.md:17-22`）。
- 闸末行真实输出（本报告落盘后实跑，命令与输出原文）：
  - `python3 data_scripts/check-core-purity.py` → rc=0：首跑 `✓ core 纯净：33 个 .kt …`，收尾复跑 `✓ core 纯净：35 个 .kt …`（增量 2 个为他人未跟踪件，本单未碰）
  - `python3 data_scripts/check-report-fields.py docs/修复-CI红-GlobePick类型推断-2026-11-30.md` → rc=0：`REPORT-FIELDS: PASS（1 份，0 份不合格）`
  - `python3 data_scripts/check-report-receipt.py docs/修复-CI红-GlobePick类型推断-2026-11-30.md` → rc=0：`REPORT-RECEIPT: PASS（1 份报告均含守则回执块）`


## 新发现问题（按机制 §55 状态词登记）

1. 候选坐标 NaN / 无穷大入口未拦截：`GlobePickContract.kt` 的 distSq 对 NaN 输入会得到 NaN 比较结果，当前无防守。**已入队**（另单评估入口校验）。
2. 前序单 s_000vK2SWZPN 虚报改动已落盘（md5 与 HEAD 一致），属无效交付：**已处置**（改派新单重做并强制 md5 + sed 双证，本次 md5 52eaaa…→f133cbd… 已复核）。
3. 该报告首版锚点写裸行号被门禁误配到 md 文件：**已闭环**（正文锚点已补全路径与文件来源）。

# 实现 · core 无测试件补测 TextNormalizer 与 ShelfState（2026-11-30）

锚点卡：`docs/锚点/实现-core无测试件补测-TextNormalizer与ShelfState-2026-11-30.md`

## 0. ANCHOR-ACK（首段逐字）

1. 任务首行逐字：为 core 两件无测试文件 TextNormalizer 与 ShelfState 各新建测试（只增不改，禁碰生产件）。
2. 三条绝对路径：
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/`
   - `/home/user/Doubao/chats/38454122521460994/legado/docs/审计-core测试覆盖盘点-2026-11-30.md`
   - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/`
3. 第一步命令：`cd /home/user/Doubao/chats/38454122521460994/legado && find core/src/main/java -name 'TextNormalizer.kt' -o -name 'ShelfState.kt' | xargs wc -l && find core/src/main/java -name 'TextNormalizer.kt' -o -name 'ShelfState.kt' | head -2`

> 必读件：`docs/机制-子代理必读.md`，sha256 前 12 位 `393f2d9f249f`。三条逐字引用：
> - 第 13 行：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」
> - 第 14 行：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」
> - 第 73 行：「**Kotlin 语法预检必跑**：`python3 data_scripts/kotlin-syntax-lint.py <你的文件>` 必须 PASS。它会抓：括号不配平、`if(...),)` 条件尾逗号、`BasicText/Text` 直传 `fontFamily`（应进 `TextStyle`）、新增文件 ≥600 行。为什么：沙箱禁编译，这几类错只能靠 CI 抓，一次错两路 CI 同红。」

## 1. 任务与范围

- 缺口来源：`docs/审计-core测试覆盖盘点-2026-11-30.md` §2 / §4-1 / §4-6，core 六件完全无测试中本单只做两件：`TextNormalizer`、`ShelfState`。
- 范围外（本单不碰）：CardAppearanceProvider、ClockPort、FontSourcePort、EntityProvider。
- 动作：只新增两个测试文件，生产件只读；未做任何 git add / commit / push，未跑本地编译链。

## 2. 改动清单（只增不改）

| 文件 | 动作 | 行数 |
| --- | --- | --- |
| `core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt` | 新增 | 69 |
| `core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt` | 新增 | 133 |

生产件 `core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt`（22 行）、`core/src/main/java/io/legado/app/core/shelf/ShelfState.kt`（119 行）零改动（见 §5 git 证据）。

## 3. 源码读出的实际能力清单（非假设）

### 3.1 TextNormalizer（`compute/TextNormalizer.kt`，22 行）

`sed -n '1,40p'` 真实输出（全文即 22 行）：

```
package io.legado.app.core.compute

/**
 * Compute 类接口（纯计算）。
 ...
 */
interface TextNormalizer {
    /** 把连续空白折叠为单个空格并去掉首尾空白；空输入返回空串。 */
    fun normalize(raw: String): String
}

/**
 * 默认纯函数实现：只做空白规整，不触碰任何 Android 上下文。
 ...
 */
class DefaultTextNormalizer : TextNormalizer {
    override fun normalize(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")
}
```

实际能力（仅两条，回源 `:20-21` 单行表达式）：
1. 首尾空白剥除：`raw.trim()`；
2. 连续空白折叠为单个半角空格：`replace(Regex("\\s+"), " ")`。

**源码明确不做的事**（测试不假设它做了）：全角半角转换、标点规整、Unicode 归一、大小写转换；`\s+` 在 JVM 正则口径下匹配 ASCII 空白（空格 / 制表符 / 换行 / 回车 / 换页 / 纵向制表符），全角空格 U+3000 的折叠行为未在源码注释中承诺，本单不写对应断言（见 §7 未验证项）。

### 3.2 ShelfState（`shelf/ShelfState.kt`，119 行）

`sed -n '1,40p'` 真实输出：

```
package io.legado.app.core.shelf

/**
 * 书架生命周期态（七态，对齐老书架 `ShelfState` 枚举）。
 ...
 */
enum class ShelfLifecycle {
    CONTENT,
    INIT_LOADING,
    REFRESHING,
    EMPTY,
    ERROR,
    DISABLED,
    OFFLINE,
}

/**
 * 滚动锚点：首项索引 + 该项内偏移。
 ...
 */
data class ShelfAnchor(
    val index: Int,
    val offset: Int,
)

/**
 * 空态 / 降级引导入口键：空书架不许空白屏，必须挂一条可回动作的引导。
 ...
 */
enum class ShelfGuidance {
    NONE,
    IMPORT_LOCAL,
    DISCOVER_SOURCE,
}

/**
 * 书架状态快照（不可变）：当前分组、排序键、滚动锚点、选中集合、有效书籍列表。
 ...
 */
data class ShelfState(
    val lifecycle: ShelfLifecycle,
    val orderKey: ShelfOrderKey,
    val groupMode: ShelfGroupMode,
    val anchor: ShelfAnchor?,
    val selectedIds: Set<String>,
    val books: List<ShelfBookEntry>,
    val guidance: ShelfGuidance,
) {
    companion object {
        fun initial(): ShelfState = ShelfState( ... )
        fun emptyGuided(orderKey: ShelfOrderKey, groupMode: ShelfGroupMode): ShelfState = ...
    }
}
```

实际能力：
1. `ShelfLifecycle` 七态枚举（`:12`）；
2. `ShelfAnchor` 锚点 data class：index + offset（`:42`）；
3. `ShelfGuidance` 三态枚举（`:53`）；
4. `ShelfState` 不可变快照 data class，七字段（`:78`）；
5. 工厂 `initial()`（`:90`）：INIT_LOADING / LAST_READ / NONE / anchor=null / 空选中 / 空书 / NONE；
6. 工厂 `emptyGuided(orderKey, groupMode)`（`:106`）：EMPTY / 保留传入排序键与分组 / anchor=null / 空选中 / 空书 / IMPORT_LOCAL。

**源码明确不在本件上的能力**：加入、移除、重复加入、选中翻转、锚点越界裁剪、排序重算——这些归 `ShelfReducer` 纯函数，已由 `ShelfReducerTest` 覆盖；本件是纯数据快照，没有迁移方法，本单不为它硬凑增删用例（止损口径）。

## 4. 逐条用例对照（含「改哪一行会红」）

### 4.1 TextNormalizerTest（8 条 @Test，≥6 达标）

| # | 测试名（中文） | 断言绑的真实值 | 红点推演（改哪一行生产代码会红） |
| --- | --- | --- | --- |
| 1 | 空串归一返回空串 | `normalize("")` == `""` | `:21` `raw.trim()` 若对空串返回非空、或 replace 给空串补空格 |
| 2 | 纯空白串归一返回空串 | `normalize("   \t\n  ")` == `""` | trim 未剥除首尾空白，或 `\s+` 折叠后残留空格 |
| 3 | 首尾空白被剥除文字本体保留 | `normalize("  春秋  ")` == `"春秋"` | 删掉 `raw.trim()` 只留 replace，首尾空格残留 |
| 4 | 连续内部空格折叠为单个空格 | `normalize("春  秋")` == `"春 秋"` | 删掉 `replace(Regex("\\s+"), " ")`，多空格原样保留 |
| 5 | 制表符换行回车折叠为单个空格 | `normalize("春\t秋\n冬\r")` == `"春 秋 冬"` | 正则若只匹配空格（如 `" +"`），`\t \n \r` 不被折叠 |
| 6 | 混合连续空白折叠为单个空格 | `normalize("春 \t\n  秋")` == `"春 秋"` | trim 或折叠任一环节漏处理混合空白，出现双空格 / 残留 |
| 7 | 无空白文字原样返回不改动 | `normalize("周易")` == `"周易"` | 归一化额外改动非空白字符（全角转半角 / 标点替换等） |
| 8 | 接口类型引用默认实现归一行为一致 | 接口引用调 `normalize(" 案上 无书 ")` == `"案上 无书"` | `DefaultTextNormalizer` 未实现接口（编译红）；实现类换规则则结果不符 |

### 4.2 ShelfStateTest（8 条 @Test，≥6 达标）

| # | 测试名（中文） | 断言绑的真实值 | 红点推演（改哪一行生产代码会红） |
| --- | --- | --- | --- |
| 1 | 首帧工厂初始态字段全部落默认值 | lifecycle=INIT_LOADING、orderKey=LAST_READ、groupMode=NONE、anchor=null、selectedIds 空、books 空、guidance=NONE | `:90` `initial()` 任一字段改绑别的枚举 / 非空锚点 / 非空集合 |
| 2 | 空书架工厂保留传入的排序键与分组模式 | 传 TITLE/TAG，读回 TITLE/TAG | `:106` `emptyGuided` 把 orderKey / groupMode 复位成默认值 |
| 3 | 空书架工厂降级为空态带导入引导且集合清空 | lifecycle=EMPTY、guidance=IMPORT_LOCAL、anchor=null、选中空、书空 | 工厂未落 EMPTY / IMPORT_LOCAL，或锚点 / 选中 / 书籍残留 |
| 4 | 生命周期枚举七态逐一名录齐全 | entries.size=7，名称集合含 CONTENT/INIT_LOADING/REFRESHING/EMPTY/ERROR/DISABLED/OFFLINE | `:12` 七态任一被改名 / 删除 / 合并 |
| 5 | 引导枚举三态逐一名录齐全 | entries.size=3，名称集合含 NONE/IMPORT_LOCAL/DISCOVER_SOURCE | `:53` 三态任一被改名 / 删除 |
| 6 | 滚动锚点按索引与偏移结构相等 | Anchor(3,12)==Anchor(3,12)；与 (3,9)、(4,12) 不等 | `:42` 改成普通 class 失去结构相等；或 offset/index 被排除出 equals |
| 7 | 状态快照同字段结构相等书籍不同则不等 | 同字段 `copy()` 相等；books 换成另一份后不等 | `:78` 失去 data class 结构相等；或 books 被排除出 equals |
| 8 | 快照原样保留书籍列表顺序与选中集合 | books id 次序 [a,b,c]；selectedIds={b,c} | 构造快照时对 books 重排，或改写 selectedIds 集合 |

## 5. 自检真实输出

### 5.1 find 与 wc -l

```
$ find core/src/main/java -name 'TextNormalizer.kt' -o -name 'ShelfState.kt' | xargs wc -l
  22 core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt
 119 core/src/main/java/io/legado/app/core/shelf/ShelfState.kt
 141 total
$ find core/src/main/java -name 'TextNormalizer.kt' -o -name 'ShelfState.kt' | head -2
core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt
core/src/main/java/io/legado/app/core/shelf/ShelfState.kt
```

### 5.2 两个新测试文件 @Test 计数（各 ≥6）

```
$ grep -n "@Test" core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:20:    @Test
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:26:    @Test
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:32:    @Test
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:38:    @Test
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:44:    @Test
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:50:    @Test
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:56:    @Test
core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt:62:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:36:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:49:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:57:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:68:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:79:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:87:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:96:    @Test
core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt:117:    @Test
```

TextNormalizerTest 8 条、ShelfStateTest 8 条。

### 5.3 生产件零改动

```
$ git status --porcelain -- core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt core/src/main/java/io/legado/app/core/shelf/ShelfState.kt
（空输出）
$ git diff -- core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt core/src/main/java/io/legado/app/core/shelf/ShelfState.kt
（空输出）
```

说明：`git status --porcelain -- core/src/main/` 整体输出里另有一条 ` M core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`，属工作树上其他代理的未提交改动，**本单未读未写**，按 R57 记交接（§8），不在本单文件域内。

### 5.4 四个门禁脚本

```
$ python3 data_scripts/kotlin-syntax-lint.py core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt
KOTLIN-LINT: PASS（2 个文件）
rc=0

$ python3 data_scripts/check-core-purity.py
✓ core 纯净：39 个 .kt 无平台/androidx 与 ui 反向依赖
rc=0

$ python3 data_scripts/check-test-fun-names.py
TEST-FUN-NAME: PASS（无反引号函数名含 . : [ ] / ; < >）
rc=0

$ python3 data_scripts/check-test-source.py core/src
ERROR：0
WARN：0
ERROR=0 WARN=0
rc=0
```

### 5.5 改动文件范围

新测试文件均为未跟踪状态（`??`）：

```
$ git status --porcelain -- core/src/test/
?? core/src/test/java/io/legado/app/core/compute/
?? core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt
```

`git diff --stat` 中出现的其余 70 余文件（app/ui、data_scripts、docs、其他 core 测试）均为工作树上其他代理的既有改动与本单无关；本单新增仅上述 2 个测试文件，未执行任何 git add。

## 6. 二阶三阶影响 / 反例边界 / 认知成本

### 6.1 二阶三阶影响

- 直接效果：两件零测试生产件补上回归断言，后续改归一规则或状态工厂字段会被单测拦住。
- 连带影响：测试只依赖 core 自身类型与 JUnit，不引入新的 main 侧符号；`DefaultTextNormalizer` 当前 app 侧无调用点（审计 §4-1 注明 0 引用），测试为后续接线预留回归网，不改接线状态。
- 长期后果：新增两个测试类，命名与既有 `ShelfReducerTest` / `ComponentInteractionContractTest` 同包同风格；无新抽象、无新公开入口。

### 6.2 反例与边界（至少 3 个）

1. 空数据：空串、纯空白串、空书架均有用例兜住（用例 1/2、用例 1/3）；工厂不会返回 null。
2. 极端参数：超长连续空白、混合 `\t\n\r` 已覆盖；`ShelfAnchor` 越界索引不在本件职责内（归 Reducer 夹界，已有 ReducerTest 用例③④），本件不越权测。
3. 同名碰撞：app 侧 `ExploreShowViewModel.kt:388` 另有私有同名 `ShelfState`（审计 §4-6 已记）；本测试 import 的是 `io.legado.app.core.shelf.ShelfState`，包名隔离，不会绑错。
4. Unicode 边界：全角空格 U+3000 与全角标点的归一行为源码未承诺，本单不写断言；若后续实现补全角规整，需另加用例。

### 6.3 认知成本

- 接手人看测试即可反推两件的真实契约：TextNormalizer 只有空白规整；ShelfState 是快照 + 两工厂 + 三枚举。
- 未新增概念；唯一需要注意的命名：`ShelfState`（core 快照）与 app 侧同名私有类碰撞，报告 §8 已交接。

## 7. 未验证项声明

- 未在本地跑编译 / 单测（沙箱禁本地编译，禁 gradle / kotlinc）；四条用例行为结论来自源码直读，编译与绿红以云端 CI 为准。
- `\s+` 对全角空白 U+3000 的实际折叠结果未断言、未验证；JVM 正则 `\s` 口径以 CI 运行环境为准。
- 测试未接 app 侧真实调用链（两件当前均无 app 代码消费，审计已注明）。

## 8. 交接（发现但未改的跨模块问题）

1. `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt` 在工作树有未提交修改（`git status` 显示 ` M`），非本单产物，已原样保留；请总控核对归属。
2. 审计 §4-2 / §4-3 / §4-4 / §4-5 四件（CardAppearanceProvider / ClockPort / FontSourcePort / EntityProvider）仍无专属测试，按本单范围未动；是否补测由后续派单定。
3. app 侧 `ExploreShowViewModel.kt:388` 私有 `ShelfState` 与 core `ShelfState` 同名碰撞，接线单须先消歧（审计 §4-6 已记）。

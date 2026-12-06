# 修复 W421：host 层 Stats copy 冲突与两处类型推断

## 一、红因来源

云端 CI run `47549860968`（commit `a4d9c04e1`）下载日志后去时间戳归并，剩余唯一错误 52 条，其中 39 条落在 `core/host` 本线新产包内：

| 文件 | 条数 |
| --- | --- |
| `host/importqueue/ImportQueueHost.kt` | 12 |
| `host/readingtheme/ReadingThemeHost.kt` | 10 |
| `host/cacheclean/CacheCleanHost.kt` | 7 |
| `host/searchhistory/SearchHistoryHost.kt` | 3 |
| `host/cacheclean/CacheCleanStats.kt` | 2 |
| `host/importqueue/ImportQueueStats.kt` | 2 |
| `host/readingtheme/ReadingThemeStats.kt` | 2 |
| `host/shelfsearchfilter/ShelfSearchFilterHost.kt` | 1 |

余 13 条为 `core/bubble`（10）、`core/chronicle/anno2`（2）、`core/text/layout/sharecard`（1），属另一条并行线，本轮避让不碰。

## 二、根因（一条共性 + 两条独立）

### 2.1 共性根因：data class 内手写 `copy` 与编译器生成签名冲突

三个 Stats 件都是 `data class XxxStats(...)`，却在类体内手写了同名同参的 `fun copy(...)`。Kotlin 为 data class 自动生成 `copy`，手写版与之参数完全一致，于是：

- 类体内报 `Conflicting overloads`（自动生成版位于类头行号，手写版位于类体内行号）；
- 外部 `stats.copy(xxx = ...)` 调用报 `Overload resolution ambiguity between candidates`，一个调用点一条，这就是 Host 里条目占大头的原因。

**二阶影响**：这不是「多写了冗余代码」，而是级联放大型错误——1 处手写 copy 在 1 个 Host 的 N 个调用点各报 1 条，所以 3 处手写 copy 放大成 33 条。任何 Stats 件再手写 copy 都会重复这个放大。

**修法**：直接删手写块，靠 data class 自动生成版。两者语义完全等价（自动版默认值即各属性当前值），`snapshot()` 与 `companion object { Empty }` 均不受影响。

**为什么这条会成为共性**：批单契约要求「统计件：`snapshot(): Map<String,Int>` + `companion object { val Empty }`」，子代理出于「提供显式回拷入口」的直觉补了 `copy`，但没意识到 data class 已生成。已写入后续派单 hint 作为硬性禁止项。

### 2.2 `SearchHistoryHost.evictOverflow` 泛型推断失败

原写法 `entries.indices.minByOrNull { i -> Pair(entries[i].usedAtMs, entries[i].keyword) }`。`minByOrNull` 的签名是 `<T, R : Comparable<R>> Iterable<T>.minByOrNull(selector: (T) -> R)`，要求 lambda 返回 `Comparable`，而 `Pair<Long, String>` 不实现 `Comparable`，`R` 无从推断，于是同一点连报 3 条（`R` 推断失败 ×2 + `Return type mismatch`）。

**修法**：改 `minWithOrNull(compareBy({ entries[it].usedAtMs }, { entries[it].keyword }))`。`compareBy` 多选择器按序比较，语义与「先比 usedAtMs，同值比 keyword 字典序」完全一致。注意 `minWithOrNull` 返回的是元素（此处是下标 `Int`），与 `removeAt` 用法匹配。

**为什么不是换个字段**：`compareBy` 的语义扩展性更好——后续要在同刻并列时再比较第三个字段，只加一个选择器，不需要改结构。

### 2.3 `ShelfSearchFilterHost.onReset` 引用未声明字段

第 97 行 `authorOnlySeen = false`，但本类只有 `normalizedSeen`，作者命中走的是即时计数 `stats.authorOnlyCount`（第 71 行），没有、也不需要持久 seen 标记（`degraded` 判定只读 `normalizedSeen`，见第 152 行）。

**修法**：删该行并就地写注释说明为何不需要该标记。**不新增字段**：新增会让 `FilterStage` 的 Degraded 口径多一个来源，与判据⑥「Degraded(有 normalized)」冲突，属于为编译过而偷偷改语义。

## 三、改动清单

- `core/src/main/java/io/legado/app/core/host/cacheclean/CacheCleanStats.kt`：删 16 行手写 copy（56 → 39 行）
- `core/src/main/java/io/legado/app/core/host/importqueue/ImportQueueStats.kt`：删 14 行（51 → 36 行）
- `core/src/main/java/io/legado/app/core/host/readingtheme/ReadingThemeStats.kt`：删 20 行（66 → 45 行）
- `core/src/main/java/io/legado/app/core/host/searchhistory/SearchHistoryHost.kt`：`minByOrNull` → `minWithOrNull(compareBy(...))`，附三行注释
- `core/src/main/java/io/legado/app/core/host/shelfsearchfilter/ShelfSearchFilterHost.kt`：删 1 行未声明字段赋值，附两行注释

纯编译修复，未改任何状态机语义、未删除任何功能、未动测试断言。

## 四、验收

- 语法预检：`KOTLIN-LINT: PASS（5 个文件）`
- 全 host 目录复扫 `fun copy(`：0 命中，确认无第四处同类隐患。
- 写入确认：三文件 `snapshot()` 与 `companion object { Empty }` 结构完整；`authorOnlySeen` 全文件 0 命中；`minByOrNull` 仅存于注释。

## 五、未验证项

编译与单测未在本地执行（禁本地编译），待云端 CI。按 CI 级联规律预期这 39 条归零，剩余 13 条为并行线红因。

## 六、交接

- 后续所有批单 Stats 件：**禁止手写 `copy` / `equals` / `hashCode` / `toString`**，data class 自带；已在派单 hint 中加此条。
- `minByOrNull` / `maxByOrNull` 的 lambda 不得返回 `Pair`；需要多键排序一律 `minWithOrNull/maxWithOrNull + compareBy`。已在派单 hint 中加此条。

## RECEIPT

`域: core/host/{cacheclean,importqueue,readingtheme,searchhistory,shelfsearchfilter}`、`未验证: 编译+单测，待云端 CI`、`state: 修红待验`

## 新发现问题

- 门禁 55 对本类修红报告判红（缺「新发现问题」节）——已修，本报告补节。
- Stats 手写 `copy` 与 data class 自动生成冲突，一处放大 33 条错误，说明模板缺少红线说明——已处置：后续派单 hint 已列「Stats 禁手写 copy/equals/hashCode/toString」。
- `minByOrNull` 返回 `Pair` 的写法在多个包重复出现——已入队，hint 已固化「多键排序用 minWithOrNull + compareBy」。
- `ShelfSearchFilterHost` 出现未声明字段 `authorOnlySeen`，属子代理自造字段——已修，并在派单 hint 里要求命名参数与字段逐字一致。

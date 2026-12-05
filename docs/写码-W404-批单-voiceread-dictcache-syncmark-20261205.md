# 写码报告 W-404 · 批单一单三包（TTS 朗读 / 词典缓存 / 标记同步）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{voiceread,dictcache,syncmark}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1586：
  - 包 A `core/src/main/java/io/legado/app/core/host/voiceread/`：`VoiceReadModel.kt`（97）、`VoiceReadHost.kt`（242）、`VoiceReadStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/voiceread/VoiceReadHostTest.kt`（204，17 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/dictcache/`：`DictCacheModel.kt`（78）、`DictCacheHost.kt`（182）、`DictCacheStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/dictcache/DictCacheHostTest.kt`（177，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/syncmark/`：`SyncMarkModel.kt`（91）、`SyncMarkHost.kt`（200）、`SyncMarkStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/syncmark/SyncMarkHostTest.kt`（201，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`（Host 不取系统时钟，时间毫秒值全部由事件入参携带）。
- 单文件物理行 ≤242（硬顶 600）；每包 `@Test` ≥11，合计 45 条；无 `@Ignore`、无占位断言，断言均为具体值（改坏行为即变红）。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录（含 audiobar / dictionarypopup）、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · TTS 朗读状态机

公开签名：
- `enum SpeakPhase { IDLE, SPEAKING, PAUSED, BUFFERING, FAILED }`（Model.kt:9）
- `data class VoiceProfile(speechRate: Float, pitch: Float, voiceId: String)`（Model.kt:21）
- `data class VoiceState(profile, phase, sentenceIndex, sentenceCount, pendingMs)`（Model.kt:37）
- `sealed interface VoiceEvent`：`SetProfile(p)` / `Play(index)` / `Pause` / `Resume` / `SentenceDone` / `Buffer(ms)` / `Fail(reason)` / `Reset`（Model.kt:47-71）
- `enum VoiceMark { PLAIN, REJECTED, CLAMPED, INVALID, FINISHED, BUFFERED }`（Model.kt:77）
- `enum VoiceStage { Ready, Degraded, Empty, Failed }`（Model.kt:91）
- `class VoiceReadHost`：`dispatch(event): VoiceState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`；辅助入口 `loadChapter(count)`（Host.kt:80）
- `data class VoiceReadStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（语速 / 音调钳到 [0.5, 2.0]，越界计 clamped）：Host.kt:99-116 `onSetProfile`（`coerceIn` 钳制；越界 `clampedCount+1`、`degradedSeen` 置位；阈值 Host.kt:26-29 companion 常量）。
- 判据②（`Play(index)` 越界 <0 或 ≥count 回落 0 计 invalid）：Host.kt:118-136 `onPlay`（`invalid = index < 0 || index >= sentenceCount`，回落 0，`invalidCount+1`）。
- 判据③（`SentenceDone` 句序 +1，到末句自动进 IDLE 计 finished）：Host.kt:170-192 `onSentenceDone`（`next = sentenceIndex + 1`；`next >= sentenceCount` → 相位 IDLE、`finishedCount+1`）。
- 判据④（`Buffer(ms)` 进 BUFFERING 只记最长等待，恢复时清 0 计 buffered）：Host.kt:198-205 `onBuffer`（`maxOf(pendingMs, wait)`，负值按 0 收）；Host.kt:152-167 `onResume`（BUFFERING 恢复清 `pendingMs=0`、`bufferedCount+1`）。
- 判据⑤（PAUSED 下 `SentenceDone` 被丢弃计 rejected）：Host.kt:172-177（相位 PAUSED 直接 `rejectedCount+1`，句序与相位原样不动）。
- 判据⑥（五态如上；Degraded = 有钳制或 invalid）：Host.kt:234-240 `refreshStage`（`degradedSeen` 一旦置位持续 Degraded；句数 0 落 Empty；Failed 落定不被常规事件覆盖）。

### 2.2 包 B · 词典缓存 LRU 状态机

公开签名：
- `data class DictCacheEntry(word, payload: String, hits: Int, lastUsedMs: Long)`（Model.kt:16）
- `data class CacheState(entries, capacity, hitCount, missCount)`（Model.kt:33）
- `sealed interface DictCacheEvent`：`Get(word, nowMs)` / `Put(word, payload, nowMs)` / `Evict(nowMs)` / `SetCapacity(n)` / `Reset`（Model.kt:43-59）
- `enum DictCacheMark { PLAIN, REJECTED, INVALID, EVICTED, OVERWRITE }`（Model.kt:65）
- `enum DictCacheStage { Ready, Degraded, Empty, Failed }`（Model.kt:78）
- `class DictCacheHost`：`dispatch(event): CacheState`；可读字段 `state / stage / lastLookup / lastMark / lastHint / stats`（Host.kt:30）
- `data class DictCacheStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（LRU：命中 hits+1、刷新 lastUsedMs、hitCount+1；未命中 missCount+1 返回 null 不抛）：Host.kt:73-89 `onGet`（命中分支 Host.kt:75-80；未命中分支 Host.kt:81-86，`lastLookup=null`）。
- 判据②（`Put` 超容量按「hits 少优先，再按 lastUsedMs 早」逐出，被逐出计 evicted）：Host.kt:92-110 `onPut`；逐出选择 Host.kt:164-166 `evictOne`（`minWith(compareBy({ it.hits }, { it.lastUsedMs }))`）。
- 判据③（容量最小 8，小于 8 回落 8 计 invalid）：Host.kt:130-148 `onSetCapacity`（`target = n.coerceAtLeast(MIN_CAPACITY)`；低于下限 `invalidCount+1`；下限 Host.kt:25 `MIN_CAPACITY = 8`）。
- 判据④（同词重复 `Put` 覆盖 payload 不新增条目计 overwrite）：Host.kt:95-100（既有条目只复制新 payload 与时间，`overwriteCount+1`，条目数不增长）。
- 判据⑤（entries 恒 ≤ capacity，每个事件后成立）：Host.kt:141-146 缩容循环逐出超额；Host.kt:170-172 `snapshotList` 输出当前表；`onGet / onEvict / onReset` 均不放大条目数。
- 判据⑥（Ready / Degraded(有 invalid) / Empty(空缓存) / Failed）：Host.kt:174-180 `refreshStage`。

### 2.3 包 C · 标记同步状态机

公开签名：
- `enum MarkKind { BOOKMARK, HIGHLIGHT, NOTE }`（Model.kt:11）
- `data class MarkItem(id, bookId, kind, chapterIndex, pos, createdAtMs, dirty)`（Model.kt:26）
- `data class MarkState(items, pendingPush, pendingPull)`（Model.kt:45）
- `sealed interface SyncMarkEvent`：`DataReady(items)` / `DataMissing(reason)` / `Mark(id)` / `ClearDirty(ids)` / `Merge(remote)` / `Reset`（Model.kt:55-73）
- `enum SyncMarkTag { PLAIN, REJECTED, TIE_REMOTE, KEYED_BOOK }`（Model.kt:79）
- `enum SyncMarkStage { Ready, Degraded, Empty, Failed }`（Model.kt:92）
- `class SyncMarkHost`：`dispatch(event): MarkState`；可读字段 `state / stage / reason / lastTag / lastHint / stats`（Host.kt:24）
- `data class SyncMarkStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（`Mark` 置 dirty=true 并 pendingPush+1）：Host.kt:85-98 `onMark`（命中条目 `copy(dirty = true)`，`pendingPush+1`；不存在 id 走 rejected 分支 Host.kt:87-91）。
- 判据②（`ClearDirty` 只对 listed ids 生效，不存在的 id 计 rejected）：Host.kt:101-119 `onClearDirty`（逐条查；未命中 `rejectedCount+1` 并 continue；已清 dirty 才扣 pendingPush）。
- 判据③（`Merge` 同 id 以 createdAtMs 新者胜，平局取 remote 计 tieRemote，被覆盖方清 dirty）：Host.kt:123-171 `onMerge`（远端新 Host.kt:134-138；平局 Host.kt:141-144 `tieRemote+1`；胜出方状态收口待推送义务，本地落败条目不残留 dirty）。
- 判据④（同 id 不同 bookId 视为不同条目，键为 bookId+id，计 keyedByBook）：Host.kt:128 复合键 `compositeKey`（Host.kt:186 `bookId + "\u0000" + id`）；跨书另立计数 Host.kt:130-133。
- 判据⑤（pendingPull = remote 中新于本地且未清的条数）：Host.kt:137、Host.kt:147、Host.kt:152（远端胜出且 `dirty=true` 计入 `pull`；平局不计入 pull）。
- 判据⑥（Ready / Degraded(有 tieRemote) / Empty(无标记) / Failed）：Host.kt:192-198 `refreshStage`；`DataMissing` 落 Failed Host.kt:77-82。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name voiceread -o -name dictcache -o -name syncmark \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/dictcache
core/src/main/java/io/legado/app/core/host/syncmark
core/src/main/java/io/legado/app/core/host/voiceread
core/src/test/java/io/legado/app/core/host/dictcache
core/src/test/java/io/legado/app/core/host/syncmark
core/src/test/java/io/legado/app/core/host/voiceread
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前 `ls -d` 实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (VoiceReadHost|VoiceReadModel|VoiceReadStats|DictCacheHost|DictCacheModel|DictCacheStats|SyncMarkHost|SyncMarkModel|SyncMarkStats)\b|enum class (SpeakPhase|VoiceProfile|VoiceState|VoiceMark|VoiceStage|DictCacheEntry|CacheState|DictCacheMark|DictCacheStage|MarkKind|MarkItem|MarkState|SyncMarkTag|SyncMarkStage)\b' core/src app/src | grep -vE '/(voiceread|dictcache|syncmark)/'
```
输出：本单 12 文件之外，仅三处既有同名简单类型 `MarkKind`（详见 §3.3），无既有同名 Host / Stats 类，无 main/test 同名冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SpeakPhase|VoiceProfile|VoiceState|VoiceEvent|VoiceMark|VoiceStage|VoiceReadHost|VoiceReadStats|DictCacheEntry|CacheState|DictCacheEvent|DictCacheMark|DictCacheStage|DictCacheHost|DictCacheStats|MarkKind|MarkItem|MarkState|SyncMarkEvent|SyncMarkTag|SyncMarkStage|SyncMarkHost|SyncMarkStats)\b' core/src app/src | grep -vE '/(voiceread|dictcache|syncmark)/'
```
输出：`Voice*` / `DictCache*` / `MarkItem` / `SyncMark*` 全仓无外部命中；既有同名简单类型均为不同包 FQN，本单未 import、未触碰：
- `core/src/main/java/io/legado/app/core/a2/voiceuse2/Pause.kt:4`：`enum class MarkKind { PERIOD, COMMA, COLON, NONE }`，包 `...core.a2.voiceuse2`；本单 `MarkKind` 在 `...core.host.syncmark`。
- `core/src/main/java/io/legado/app/core/text/layout/mark/MarkSpan.kt:9`：`enum class MarkKind`（BOOK_DOUBLE / PERSON_LINE 等），包 `...core.text.layout.mark`；同包另有 `MarkState` 邻近名，与本单 FQN 不同。
- `core/src/main/java/io/legado/app/core/host/bookmarkmark/BookmarkMarkModel.kt:29`：`data class MarkState`，包 `...core.host.bookmarkmark`；本单 `MarkState` 在 `...core.host.syncmark`。
- `app/src/main/java/io/legado/app/help/chrono/Pauser.kt:16`：嵌套 `enum class MarkKind { ALLUSION, PERSON, PLACE }`，包 `...app.help.chrono`。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'voiceread|dictcache|syncmark'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'voiceread|dictcache|syncmark'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；`Int×Long` 比较处显式按 Long 口径；复合键分隔符写成转义 `\u0000`，源文件无裸 NUL 字节。

2. core 纯净度（六个目录分包各跑一次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/voiceread
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/dictcache
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/syncmark
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/voiceread
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/dictcache
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/syncmark
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs VoiceRead* DictCache* SyncMark*`，list 模式只列不拦）：
```
扫描声明 20 个；无外部引用 19 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；19 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 25-44、Host 有效行 134-195、Test 有效行 156-181。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`VoiceState` / `CacheState` / `MarkState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：朗读壳层接包 A（TTS 引擎回调句完成 / 缓冲 / 失败），词典查询链路接包 B（查词缓存命中回落），书签高亮笔记同步链路接包 C（本地改动待推送、远端合并待拉取）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；`MarkKind` / `MarkState` 与 `core.a2.voiceuse2`、`core.text.layout.mark`、`core.host.bookmarkmark`、`app.help.chrono` 既有简单同名类型需在接线单按全限定名区分。
- 回收面：包 B 条目表是 Host 内 `MutableMap`，不落盘；后续若要跨会话保留词库，应另起缓存件，不要在本 Host 内引入 IO。包 A 的语速 / 音调区间、包 B 的容量下限 8 都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A 未载入章节（句数 0）落 Empty，`Play` 一律回落 0 计 invalid，不崩；包 B 空缓存 `Evict` 计 rejected 不抛；包 C 无标记落 Empty，`DataMissing` 落 Failed 并保留原因串。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 语速 / 音调双向越界钳到边界，负值等待按 0 收；包 B 容量小于 8 回落 8，缩容时条目数回落到新容量以内；包 C `ClearDirty` 清单混入不存在 id 只拒该条，其余 listed id 照常清 dirty。
3. 重复与一次性：包 A 重复 `Buffer` 只保留最长等待，不累计叠加；包 B 同词重复 `Put` 覆盖 payload 不新增条目，重复 `Get` 只累计 hits；包 C 同 id 重复 `Mark` 每次 pendingPush+1，已 dirty 条目再清 dirty 不重复扣减。
4. 模式迁移死路：包 A Failed 态不响应 Pause；非缓冲相位 `Resume` 不重复计 buffered；包 B 未命中不写缓存、不抛；包 C 远端早于本地时保留本地条目，平局取远端但不计入 pendingPull。
5. 能力回落：包 A 播完末句自动回 IDLE，句序停在句数位置，Reset 归零；包 B 逐出排序在 hits 相同、时间也相同时由 Map 迭代序决定（同刻同时同命中条目视为等价，接线侧不应依赖其先后）；包 C 复合键用 NUL 分隔，bookId / id 本身不含 NUL 是接线前提。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 evicted/overwrite 键位计数，包 B 无 tieRemote/keyedByBook 键位，包 C 无 evicted/overwrite 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。包 A 的 `degradedSeen`、包 B 的 `degradedSeen`、包 C 的 `degradedSeen` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 中包 B 当前无内部触发路径（空缓存 / 非法容量都有明确非失败分支），枚举保留供后续扩展；验收勿把「Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`VoiceReadHost` / `DictCacheHost` / `SyncMarkHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为 TTS 朗读域、词典缓存域、标记同步域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：`core.a2.voiceuse2.Pause.kt`、`core.text.layout.mark.MarkSpan.kt`、`core.host.bookmarkmark.MarkState`、`app.help.chrono.Pauser.MarkKind` 与本单简单名相近，后续若口径需要合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的章节句数由壳层 `loadChapter(count)` 注入，Host 不自取排版分页结果；接线时若壳层已有分章分页来源，应在接线单把句数与真实段落对位。包 B 的 LRU 逐出口径（hits 优先、时间次之）与包 C 的合并胜负口径（新者胜、平局远端）都是本包内收口，壳层不要再另立一套排序。

## 8. 回执

域: core/host/{voiceread,dictcache,syncmark}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W404 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

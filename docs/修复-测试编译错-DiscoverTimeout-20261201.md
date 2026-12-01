锚点卡：docs/锚点/修复-测试编译错-DiscoverTimeout-20261201.md

ANCHOR-ACK 开工前必读（按序，只读这三份）

# 修复 · 测试编译错 DiscoverTimeout（2026-12-01，Q-896 线收尾夹具）

## 1. 任务与范围

- 基线：云端 CI 在 commit `1c63e155` 上 `app:compileAppDebugUnitTestKotlin` 编译失败，唯一一处：
  `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:174:39`
  `Cannot access 'constructor(message: String): TimeoutCancellationException': it is internal in 'kotlinx.coroutines.TimeoutCancellationException'`。
- 范围（任务书划死）：只改这 1 个测试文件；不动 `app/src/main`、不动 `data_scripts/`、不动 `docs/派单队列.md`/`docs/派单台账.md`/`docs/当前状态.md`/`docs/交接-*.md`；禁反射、禁 git 写操作、禁本地编译。
- 生产侧真值（主控已核，不再猜）：`app/src/main/java/io/legado/app/ui/main/discover/DiscoverViewModel.kt:285-286` 的 `isTimeoutLike()` 把 `TimeoutCancellationException` 与 `SocketTimeoutException` 等价识别为弱网超时。

## 2. 改法选择与理由

**选择：首选方案（真实产生的 `TimeoutCancellationException` 实例）。**

理由：
1. 仓内既有先例：`app/src/test/java/io/legado/app/model/jsSource/JsSourceConfigTest.kt:476-481` 已在 `runBlocking { withTimeout(500) { ... } }` 里由真实超时抛出 `TimeoutCancellationException` 并 `assertThrows` 接住，证明 coroutines-core 在测试 classpath 上、且 `runBlocking` 不会把 TCE 包成别的类型。
2. 保留了对 `TimeoutCancellationException` 分支本身的覆盖（不是退到只测 `SocketTimeoutException`），与生产 `DiscoverViewModel.kt:285` 的 `is TimeoutCancellationException` 判据一一对应。
3. 未用反射、未触碰 internal 构造函数；辅助方法捕获真实实例后再在端口里抛出。
4. 次选（改抛公开 `SocketTimeoutException`）作为备选未启用；若 CI 复验发现 `runBlocking/withTimeout/delay` 在测试 classpath 不可用，再按次选回退（生产两类等价识别，断言不依赖异常文案）。

## 3. 改动清单（文件:行 + before/after）

### 3.1 新增 import（测试文件 12 行后追加 3 行）

文件：`app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt`

改前（HEAD 原文，12 行）：

```kotlin
import kotlinx.coroutines.TimeoutCancellationException
```

改后（现行 12-15 行）：

```kotlin
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
```

### 3.2 新增私有辅助方法（现行 68-78 行）

改前：该位置为空（`return vm` 之后直接接「初始状态」注释段）。

改后：

```kotlin
    // TimeoutCancellationException 的主构造函数在 kotlinx.coroutines 中为 internal，
    // 测试侧无法直接 new；这里用真实的 withTimeout 超时跑出一个实例再抛出，
    // 避免反射与内部 API。生产 DiscoverViewModel.kt 的 isTimeoutLike 按类型识别，实例来源不影响判据。
    private fun realTimeoutException(): TimeoutCancellationException {
        var caught: TimeoutCancellationException? = null
        try {
            runBlocking { withTimeout(1L) { delay(50) } }
        } catch (t: TimeoutCancellationException) {
            caught = t
        }
        return caught ?: error("withTimeout(1L) 应当先抛 TimeoutCancellationException")
    }
```

### 3.3 替换故障抛出行（原 174 行 → 现行 190-192 行）

改前（HEAD 第 174 行逐字）：

```kotlin
                if (!recovered) throw TimeoutCancellationException("hero source timed out")
```

改后（现行 190-192 行逐字）：

```kotlin
                // 用真实超时实例（构造函数为 internal，见 realTimeoutException 注释）；
                // 生产侧 TCE 与 SocketTimeoutException 等价识别为弱网超时。
                if (!recovered) throw realTimeoutException()
```

## 4. diff 统计（现场实测）

`git diff --stat app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt` 原文：

```
 .../app/ui/main/discover/DiscoverViewModelTest.kt    | 20 +++++++++++++++++++-
 1 file changed, 19 insertions(+), 1 deletion(-)
```

改动面：仅这 1 个文件；19 增、1 删。

## 5. grep 回证（真实输出）

命令：`grep -n "TimeoutCancellationException\|SocketTimeoutException\|withTimeout\|runBlocking\|delay(\|realTimeoutException" app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt`

```
9:import java.net.SocketTimeoutException
12:import kotlinx.coroutines.TimeoutCancellationException
14:import kotlinx.coroutines.runBlocking
15:import kotlinx.coroutines.withTimeout
68:    // TimeoutCancellationException 的主构造函数在 kotlinx.coroutines 中为 internal，
69:    // 测试侧无法直接 new；这里用真实的 withTimeout 超时跑出一个实例再抛出，
71:    private fun realTimeoutException(): TimeoutCancellationException {
72:        var caught: TimeoutCancellationException? = null
74:            runBlocking { withTimeout(1L) { delay(50) } }
75:        } catch (t: TimeoutCancellationException) {
78:        return caught ?: error("withTimeout(1L) 应当先抛 TimeoutCancellationException")
164:        // 弱网抖动：端口连接存在但读取超时（SocketTimeoutException），与完全离线同落待核
166:        val heroPort = HeroSourcePort { throw SocketTimeoutException("read timed out") }
190:                // 用真实超时实例（构造函数为 internal，见 realTimeoutException 注释）；
191:                // 生产侧 TCE 与 SocketTimeoutException 等价识别为弱网超时。
192:                if (!recovered) throw realTimeoutException()
```

直接构造清零回证：`grep -n "TimeoutCancellationException(" <该文件>` 零命中（退出码 1），文件内不再有「用 `TimeoutCancellationException(...)` 直接构造」的写法。

## 6. 断言完整性核对（三条原断言一字未减）

恢复用例现行断言逐行：

```
204:        assertEquals(RegionStatus.OFFLINE, model.heroState().status)
205:        assertEquals(SourceOrigin.WEAK_NETWORK, model.heroState().origin)
209:        assertEquals(RegionStatus.CONTENT, state.status)
210:        assertEquals(1, state.items.size)
211:        assertEquals("合成马克思卡", state.items.first().title)
212:        assertEquals(SourceOrigin.NORMAL, state.origin)
213:        assertFalse(state.offline)
214:        assertEquals("", state.errorMessage)
```

- 弱网首刷：OFFLINE + WEAK_NETWORK（204/205）保留；
- 恢复后：CONTENT + 1 条目 + 标题「合成马克思卡」+ NORMAL + offline 位假 + errorMessage 空（209-214）保留；
- 未删测试、未 `@Ignore`、未降低断言强度。

## 7. 语法自检

命令：`python3 data_scripts/kotlin-syntax-lint.py app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt`

末行原文：`KOTLIN-LINT: PASS（1 个文件）`（退出码 0）。

受禁本地编译约束：未跑 gradle/gradlew/javac/kotlinc、未跑单测；编译与运行期真值只以云端 CI 为准。

## 8. 二阶 / 三阶影响

- 直接效果：消除 internal 构造可见性编译错，恢复用例仍走 TCE 分支覆盖。
- 连带影响：辅助方法只在本测试类内 `private`，无公开入口、无跨文件调用；生产 `isTimeoutLike()` 按异常类型分流，对实例来源（真实超时 vs 桩构造）无感知。同文件另一 `SocketTimeoutException` 用例（166 行）及其「read timed out」文案断言未动。
- 对用户行为 / 系统复杂度 / 维护成本：新增 1 个私有夹具方法与 3 个 coroutines import，无新抽象、无新状态；后续接手人按方法名 `realTimeoutException` 即可理解用途。
- 三阶推演：若将来 coroutines 版本升级、`TimeoutCancellationException` 类型或抛出点变动，夹具与生产判据需同批复核；本单已在注释写明「实例来源不影响判据」，并在边界节列了落空兜底。

## 9. 反例与边界（含「改坏会怎样红」）

1. **withTimeout 在过载 runner 上未掐断**：`delay(50)` 50ms 远大于 `withTimeout(1L)` 1ms，正常必先超时；兜底：`caught` 为 null 时 `error(...)` 直接让测试红，不会静默落入非超时分支伪装成通过。
2. **未来升级改抛基类 `CancellationException`**：`catch (t: TimeoutCancellationException)` 落空 → `caught` 为 null → 第 78 行 `error(...)` 红，及早暴露类型漂移，不会假绿。
3. **生产判据收紧为只认 `SocketTimeoutException`**：本用例的 TCE 覆盖会与生产脱节；现状 `DiscoverViewModel.kt:285-286` 两类并列识别，该反例当前不成立，仅作登记。
4. **异常文案丢失**：原桩构造带 `"hero source timed out"`，真实实例消息是协程默认超时文案；本用例不断言该分支 errorMessage（只断 status/origin），同文件 SocketTimeout 用例仍断 `"read timed out"` 原文，文案面无回归。
5. **改坏推演一**：删掉辅助方法、回退 `throw TimeoutCancellationException(...)` → CI `compileAppDebugUnitTestKotlin` 复现原 174:39 internal 可见性红。
6. **改坏推演二**：抛成 `RuntimeException` 替代 → 生产归 OFFLINE 来源（非 WEAK_NETWORK），第 205 行 `WEAK_NETWORK` 断言红。
7. **改坏推演三**：删掉 204/205 任一断言 → 弱网分流回归失去夹具拦截，验收口径判断言不齐。

## 10. 认知成本

- 新增概念：0；新增抽象层：0；仅 1 个私有夹具方法，命名自解释。
- 接手人需知的一条：`TimeoutCancellationException` 类公开但构造函数 internal，测试侧要取实例只能走真实超时（或次选改用 `SocketTimeoutException`）；此条已写进辅助方法注释。

## 11. 未验证项（如实声明）

- 未本地编译、未跑单元测试（禁本地编译红线）；TCE 实例在 CI JVM 上的实际抛出、被 `isTimeoutLike()` 识别、两条刷新路径状态流转，均待云端 CI 复验。
- 未真机、未做并发时序压测；本用例为纯 JVM 编排单测，不触 Android/Compose。
- 语法自检仅跑 `kotlin-syntax-lint.py`（括号配平 + 条件尾逗号），不替代编译期类型检查。

## 12. 交接（发现但未改的跨模块问题）

- 工作区另有三个测试文件被其他线改动，本单未碰、未读其改动内容：`app/src/test/java/io/legado/app/help/http/CrossGateNestingContractTest.kt`、`app/src/test/java/io/legado/app/ui/association/FileAssociationLoadingStateTest.kt`、`app/src/test/java/io/legado/app/ui/association/HighlightRuleImportTest.kt`。归属各自主线，不在本单文件域。
- 本单未发现新的生产侧缺陷。

## 13. 产物路径

- 本报告：`/home/user/Doubao/chats/38454122521460994/legado/docs/修复-测试编译错-DiscoverTimeout-20261201.md`
- 锚点卡：`/home/user/Doubao/chats/38454122521460994/legado/docs/锚点/修复-测试编译错-DiscoverTimeout-20261201.md`

## 守则回执

守则回执：
- 指纹：docs/机制-总控必读.md=8b699785475d；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**R57 一条缺陷一单**：只修任务书点名的那一条。发现别的缺陷 → 记进报告"交接"节，**不要动手改**。」（docs/机制-子代理必读.md:14）
- 逐字引用 2：「**编数字**：不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:39）
- 逐字引用 3：「**每条销项须给证据**：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据的销项视为未验，判 FAIL。」（docs/机制-验收代理必读.md:66）
- 适用条款：R57 一条缺陷一单（只改 `DiscoverViewModelTest.kt` 一处，其余测试件与 `docs/.no-wait-since` 均未碰）；编数字不许（行号、19 增 1 删、lint 末行均为实跑取数）；每条销项给证据（grep 回证 + `git diff --stat`）；禁本地编译（未跑 gradle/javac/kotlinc，`KOTLIN-LINT: PASS` 属 Python 静态脚本）；禁 git 写操作（提交由主控统一做）。

## 新发现问题

1. **测试源集编译错与主源集编译错是两条独立红灯**：同一轮 CI 里 `Core unit tests` 已 success（主源集通过），而 `app:compileAppDebugUnitTestKotlin` 因测试侧一处 `internal` 构造调用单点失败，连带红掉 Discover/Rhino/Slow bench 三辆车。教训：只验主源集编译会漏掉测试源集整整一类红。处置状态：已修（本单），并建议把「测试源集编译」单列为一类自查项。证据：run `46655554203` 三辆车同一行 `DiscoverViewModelTest.kt:174:39`。
2. **`TimeoutCancellationException` 构造函数为 internal 属库行为，不可在测试里 new**：仓内既有可借鉴写法 `JsSourceConfigTest.kt` 用 `runBlocking { withTimeout(...) }` 取真实实例。处置状态：已修（本单夹具 `realTimeoutException()`）。
3. **派单模板缺项（主控侧）**：本单任务书未附 `check-onboarding.py --emit` 指纹块、未点名「新发现问题」节，导致报告初稿缺两节、须回补。处置状态：已入队（改 `docs/模板-派单三件套.md` 与后续派单前置）。

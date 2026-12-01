# 锚点卡 · 测试编译错 DiscoverTimeout（2026-12-01）

> 用途：Q-896 线收尾夹具修复回源。每条锚点 `文件全路径:行号`，行号为改动后现行真值，已 `sed -n` 逐条自证；引文逐字禁转述。

## 一、生产判据（等价识别出处）

- `app/src/main/java/io/legado/app/ui/main/discover/DiscoverViewModel.kt:281`：`private fun Throwable.isTimeoutLike(): Boolean {`
- `app/src/main/java/io/legado/app/ui/main/discover/DiscoverViewModel.kt:285`：`is TimeoutCancellationException -> return true`
- `app/src/main/java/io/legado/app/ui/main/discover/DiscoverViewModel.kt:286`：`is SocketTimeoutException -> return true`
- `app/src/main/java/io/legado/app/ui/main/discover/DiscoverViewModel.kt:181`：`.copy(origin = if (failure.isTimeoutLike()) SourceOrigin.WEAK_NETWORK else SourceOrigin.OFFLINE)`

## 二、测试改动落点（改后现行）

- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:12`：`import kotlinx.coroutines.TimeoutCancellationException`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:13`：`import kotlinx.coroutines.delay`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:14`：`import kotlinx.coroutines.runBlocking`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:15`：`import kotlinx.coroutines.withTimeout`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:71`：`private fun realTimeoutException(): TimeoutCancellationException {`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:74`：`runBlocking { withTimeout(1L) { delay(50) } }`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:75`：`} catch (t: TimeoutCancellationException) {`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:78`：`return caught ?: error("withTimeout(1L) 应当先抛 TimeoutCancellationException")`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:192`：`if (!recovered) throw realTimeoutException()`

## 三、保留断言（恢复用例，未减一字）

- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:204`：`assertEquals(RegionStatus.OFFLINE, model.heroState().status)`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:205`：`assertEquals(SourceOrigin.WEAK_NETWORK, model.heroState().origin)`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:209`：`assertEquals(RegionStatus.CONTENT, state.status)`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:210`：`assertEquals(1, state.items.size)`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:211`：`assertEquals("合成马克思卡", state.items.first().title)`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:212`：`assertEquals(SourceOrigin.NORMAL, state.origin)`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:213`：`assertFalse(state.offline)`
- `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:214`：`assertEquals("", state.errorMessage)`

## 四、仓内先例（同写法回源）

- `app/src/test/java/io/legado/app/model/jsSource/JsSourceConfigTest.kt:476`：`assertThrows(TimeoutCancellationException::class.java) {`
- `app/src/test/java/io/legado/app/model/jsSource/JsSourceConfigTest.kt:478`：`runBlocking {`
- `app/src/test/java/io/legado/app/model/jsSource/JsSourceConfigTest.kt:479`：`withTimeout(500) {`

## 五、改前故障行（HEAD `2e9c1e4f`，原 174 行）

- 改前原文：`if (!recovered) throw TimeoutCancellationException("hero source timed out")`
- 故障性质：`TimeoutCancellationException` 主构造函数为 internal，测试侧不可直接构造；CI 报错 `DiscoverViewModelTest.kt:174:39`。

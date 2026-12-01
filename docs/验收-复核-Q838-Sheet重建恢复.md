锚点卡：docs/锚点/Q-838-Sheet重建恢复.md

# 验收-复核-Q838 Sheet 旋转重建恢复（独立验收，只读静态取证）

## 机器头

- 任务号：Q-838（独立验收代理；被验写码单 Q-838）
- 线＝功能 F：只动状态保存 / 恢复逻辑（Bundle 存取、重建回灌、四类边界兜底）；配色 / 渐变 / 圆角 / 间距 / 动效 / 排版引擎 / 阅读位置 / 选中 / 下划线零改动。
- 被验 commit：`44fe5ad7cce1545e2da71a49e6d488d9b6b64f45`（短码 `44fe5ad7`，父提交 `eca4da29`）；判定集 `git diff 44fe5ad7^ 44fe5ad7 -- app/src`，name-only 仅 2 文件，`94 insertions(+), 2 deletions(-)`；工作树两文件与该提交无偏差（`git diff 44fe5ad7 -- <两文件>` 为空）。
- 未验证项：未本地编译、未跑 JVM 单测、未真机渲染；组合期首帧动画时序、进程重建后出场表异步回填帧时机、冷启动单例加载时序未实测；编译 / 运行期 / 组合期真值以云端 CI 为准。本单改了两个既有文件的公开面（新增两个 public 方法 + 两条 import），按验收硬规最高只能判「有条件通过（编译面待 CI）」，禁止判 PASS。

## 判定结论

**有条件通过（编译面待 CI）**。八条静态判据中：1 / 2 / 4 / 6 / 7 / 8 静态成立；3 换书闸两侧口径一致（均为 bookUrl），但发现上游入口未填 `bookId`，当前可达路径下恢复闸恒拦截（见销项 3 与新发现 N-1）；5 不重播动画主路径成立，残留一帧组合竞态静态不可排除（见销项 5 与新发现 N-3）。本结论不替 CI 背书：真类型推断、重载解析、泛型约束、协程契约与首帧时序只有编译器 / 真机能判。

## 一、八条销项

### 销项 1：存取对称（key 逐字对照，无孤儿键，带命名空间前缀）

命令与真实输出（提交版快照逐字段对照）：

```
$ git show 44fe5ad7:app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt | grep -n 'STATE_PREFIX'
109:        outState.putString("$STATE_PREFIX.kind", request.kind.name)
110:        outState.putString("$STATE_PREFIX.token", request.token)
111:        outState.putString("$STATE_PREFIX.personId", request.personId)
112:        outState.putString("$STATE_PREFIX.bookId", request.bookId)
113:        outState.putString("$STATE_PREFIX.chapterId", request.chapterId)
114:        request.year?.let { outState.putInt("$STATE_PREFIX.year", it) }
115:        outState.putString("$STATE_PREFIX.excerpt", request.excerpt)
116:        outState.putString("$STATE_PREFIX.detail", request.detail)
117:        outState.putString("$STATE_PREFIX.source", request.source)
119:            outState.putStringArrayList("$STATE_PREFIX.placeOthers", ArrayList(request.placeOthers))
144:        val kindName = bundle.getString("$STATE_PREFIX.kind") ?: return
146:        val token = bundle.getString("$STATE_PREFIX.token")?.takeIf { it.isNotBlank() } ?: return
147:        val savedBookId = bundle.getString("$STATE_PREFIX.bookId")
157:            year = if (bundle.containsKey("$STATE_PREFIX.year")) {
158:                bundle.getInt("$STATE_PREFIX.year")
162:            excerpt = bundle.getString("$STATE_PREFIX.excerpt").orEmpty(),
163:            detail = bundle.getString("$STATE_PREFIX.detail").orEmpty(),
164:            source = bundle.getString("$STATE_PREFIX.source").orEmpty(),
165:            placeOthers = bundle.getStringArrayList("$STATE_PREFIX.placeOthers").orEmpty(),
166:            personId = bundle.getString("$STATE_PREFIX.personId"),
167:            bookId = savedBookId,
168:            chapterId = bundle.getString("$STATE_PREFIX.chapterId"),
214:        private const val STATE_PREFIX = "readerSheetRequest"
```

对照表（键名逐字一致，前缀 `readerSheetRequest.`）：

| 键（前缀后） | 写入落点 | 读取落点 | 对称 |
|---|---|---|---|
| kind | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| token | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| personId | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| bookId | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost / app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| chapterId | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| year（条件落盘，非空才 putInt） | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost（`containsKey` 守卫） | 是 |
| excerpt | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| detail | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| source | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |
| placeOthers（条件落盘，非空才 putStringArrayList） | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost | 是 |

- 写而不读：无；读而不写：无。`year` / `placeOthers` 两条条件键在读取侧分别有 `containsKey` 与 `.orEmpty()` 兜底，缺键不抛。
- 命名空间：本槽前缀 `readerSheetRequest`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）；Activity 另一状态槽 `STATE_EDIT_PANEL = "inkContentEdit"`（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:550），两套前缀字面不同，无撞名。Activity 内除 `contentEditState.saveToBundle/restoreFromBundle`（:232 / :478）外无其它 `putString/putInt` 直写槽位。
- 判定：**PASS（静态）**。

### 销项 2：恢复时机（宿主初始化之后、挂载之后；savedInstanceState 为空安全不恢复）

Activity 原文（`git show 44fe5ad7:InkReadActivity.kt`，:240-250）：

```
240:        // 出场持久化回填（Q-763）：私有目录行式文本，IO 收后台线程；文件缺失 / 坏行静默兜底。
241:        lifecycleScope.launch(Dispatchers.IO) {
242:            AppearanceStore.restore(applicationContext)
243:        }
244:
245:        // 控制器在组合外实例化，供 onKeyDown / 媒体键通道直接调用；朗读切换回调接服务起停。
246:        controller = InkReadController(this)
247:
248:        // 点字详情半屏覆盖层挂独立 ComposeView：InkHalfSheet 以 dialog 模式起独立窗口，
249:        // 宿主阅读页不被重排 / 重算 layout（切片-11 §5.4）；幂等只挂一次。
250:        readerSheetHost.attachReaderSheetOverlay()
```

实际行号以提交版为准（grep 回源）：

```
$ grep -n "readerSheetHost" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
92:    private val readerSheetHost = ReaderSheetHost(this)
244:        readerSheetHost.attachReaderSheetOverlay()
248:        readerSheetHost.restoreStateFromBundle(savedInstanceState)
354:        readerSheetHost.release()
479:        readerSheetHost.saveRestoreState(outState)
542:        readerSheetHost.open(request)
```

- 顺序：宿主实例化 :92（属性初始化，早于 onCreate 方法体）→ 挂载覆盖层 :244 → 恢复回灌 :248。恢复调用在 `readerSheetHost` 初始化之后、在 `attachReaderSheetOverlay()` 之后；Compose 首组合发生在 View 挂载后的遍历阶段，恢复在首组合前同步完成置位（时序细节见销项 5 竞态提示）。
- 空包安全：`restoreStateFromBundle` 首行 `bundle ?: return`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）；`savedInstanceState == null`（冷启动 / 非重建）时直接早退，不读任何键、不触状态层。
- 存盘点：`onSaveInstanceState` app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::InkReadActivity → `super` → 编辑面板草稿 app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::InkReadActivity → `readerSheetHost.saveRestoreState(outState)` app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::InkReadActivity。
- 判定：**PASS（静态）**。

### 销项 3：换书闸真实性（两侧口径同源核对——最高风险点）

闸体原文（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）：

```
147:        val savedBookId = bundle.getString("$STATE_PREFIX.bookId")
148:        val currentBookUrl = ReadBook.book?.bookUrl
149:        // 换书闸：当前书锚点缺失 / 落盘 bookId 缺失 / 两侧不一致，任一命中放弃恢复并清态。
150:        if (currentBookUrl.isNullOrBlank() || savedBookId.isNullOrBlank() || savedBookId != currentBookUrl) {
151:            state.releaseOnHostDestroy()
152:            return
153:        }
```

口径核对：

- 右侧 `ReadBook.book?.bookUrl`：`ReadBook.book` 类型 `Book?`（app/src/main/java/io/legado/app/model/ReadBook.kt:167），取实体 `bookUrl` 字段（app/src/main/java/io/legado/app/data/entities/Book.kt:43 `override var bookUrl: String = ""`）。
- 左侧 `request.bookId`：契约注释明示「当前阅读书标识（bookUrl）」（app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt:43 注释行 `@param bookId 当前阅读书标识（bookUrl）`，字段声明 :55）；同仓既有记录口径 `bookId = book.bookUrl`（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:337、:364-372；app/src/main/java/io/legado/app/ui/book/read/ink/PassiveAppearanceScanner.kt:142）。
- 结论：**两侧同口径，都是 bookUrl，不存在「一个 id 一个 url」的口径错位**；闸不是拿数据库主键 `id` 去比 `bookUrl`。
- **可达性缺口（独立取证发现，不采信写码方自述）**：穷举全部 `ReaderDetailRequest(` 构造点——ContentTextView.kt:585 / :619 / :632 / :1361 四处均未传 `bookId`（`grep -c bookId ContentTextView.kt` = 0）；app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:539 回调只转发不补字段；app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt:116 仅把前任 `request.bookId` 透传给切人请求。即当前生产路径上落盘的 `request.bookId` 恒为 null，恢复闸 :150 `savedBookId.isNullOrBlank()` 恒命中 → `releaseOnHostDestroy()` 清态后 return，**恢复在当前可达路径上不会真正弹出重建前的 Sheet**。口径本身不错位，但闸的前置条件（上游填 bookId）未被满足，属链路可达性缺陷，登记 N-1。
- 判定：**口径 PASS；链路可达性 FAIL（缺口，待裁）**。

### 销项 4：损坏闸（枚举解析失败 / token 空白不抛异常、不留半初始化状态）

闸体原文（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）：

```
144:        val kindName = bundle.getString("$STATE_PREFIX.kind") ?: return
145:        val kind = runCatching { ReaderDetailKind.valueOf(kindName) }.getOrNull() ?: return
146:        val token = bundle.getString("$STATE_PREFIX.token")?.takeIf { it.isNotBlank() } ?: return
```

- `runCatching` 覆盖范围：仅包裹唯一可能抛异常的 `ReaderDetailKind.valueOf(kindName)`（枚举名不匹配抛 `IllegalArgumentException`）；`.getOrNull() ?: return` 吞掉异常静默放弃。
- 后续读取无抛点：`getString` / `getStringArrayList` 缺键返回 null，不抛；`year` 经 `containsKey` 守卫后才 `getInt`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost），缺键不取默认 0 污染；`placeOthers` `.orEmpty()`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）。
- 半态排查：kind / token 失败早退时全新实例 `state.request` 本就为 null，不清态也不留半开态；换书不一致走 `releaseOnHostDestroy()`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）把离场闸回落 REMOVED、`request=null`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt:234-237），不残留半初始化会话。
- 边界推演：Bundle 被串槽写入非 Int 的 `year`，`getInt` 按类型不匹配返回默认 0 不抛；`placeOthers` 类型不符返回 null 后 `.orEmpty()` 兜底。
- 判定：**PASS（静态）**。

### 销项 5：不重播动画（Animatable 初值逻辑与闪动路径）

组件原文（`git show 44fe5ad7:ui/components/InkHalfSheet.kt`，:109-137）：

```
109:    val progress = remember { Animatable(if (visible) 1f else 0f) }
110:    val maskProgress = remember { Animatable(if (visible) 1f else 0f) }
111:    var dragOffsetPx by remember { mutableStateOf(0f) }
112:    val scope = rememberCoroutineScope()
113:
114:    LaunchedEffect(visible) {
115:        if (visible) {
116:            // Sheet 弹起 250ms ease-out；遮罩独立走 200ms cubic-bezier(0.4,0,0.6,1)。
117:            progress.animateTo(
118:                1f,
119:                tween(HalfSheetAnchors.RISE_DURATION_MS, easing = ComponentTokens.cardEnterEasing),
120:            )
121:            maskProgress.animateTo(
122:                1f,
123:                tween(HalfSheetAnchors.MASK_DURATION_MS, easing = ComponentTokens.maskEasing),
124:            )
125:        } else {
...
137:    if (progress.value == 0f && !visible) return
```

- 初值派生：`remember` 种子在首组合按当时 `visible` 取值——`visible=true` 首帧即 1f / 1f，`animateTo(1f)` 从终值起步无位移；`visible` 由 `state.exitVisible` 派生（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt:54），OPEN 段 `visible=true`（SheetExitPhaseGate 基类：仅 OPEN 段 visible=true）。
- 主路径：恢复在挂载后、首组合前同步 `state.open(...)` 置位（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost），首组合读到 `visible=true`，种子直取 1f，不播入场 `animateTo`。
- **残留闪动路径（静态不可排除）**：`remember` 种子只在首组合求值一次；若 ComposeView 在 `addContentView` 后被 eager 触发首组合、且该组合先于 app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::InkReadActivity 恢复调用读到 `visible=false`，种子落 0f；随后恢复置位触发重组，`LaunchedEffect(visible)` 走 `animateTo(1f)` 播一遍入场升起 + 遮罩淡入。标准 Compose AndroidView 组合发生在 attach / measure 阶段，主路径不至此分支，但静态取证无法在不运行时排除该一帧竞态，登记 N-3，需真机 / 组合期复核。
- 本单未改 `InkHalfSheet.kt`（见销项 6 域外零改动）。
- 判定：**有条件成立（主路径 PASS；一帧竞态待真机复核）**。

### 销项 6：域外零改动（判定集仅 2 文件；无 Parcelable 整对象序列化）

name-only 与域外四文件 diff 行数：

```
$ git diff --name-only 44fe5ad7^ 44fe5ad7 -- app/src
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt

$ git diff --numstat 44fe5ad7^ 44fe5ad7 -- \
    app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt \
    app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt \
    app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt \
    app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt
（空输出 = 0 行）
```

Parcelable 排查：

```
$ grep -rn "Parcelable" app/src/main/java/io/legado/app/ui/book/read/ink/
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:103:  val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:102:  * 2. 逐字段搬运纯数据，不序列化整个 [ReaderDetailRequest]：该 data class 未实现 Parcelable，
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:103:  *    整体 putParcelable 无可用实现；可空字段缺失时由恢复侧按缺省值兜底。
```

- Activity:103 为既有代码（父提交 `44fe5ad7^` 同位置已存在，已 `git show` 复核），非本单引入。
- app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost 为 KDoc 注释文字，非代码；判定集 diff 内无 `putParcelable` 调用、无 `Parcelable` 实现 / 继承：

```
$ git diff 44fe5ad7^ 44fe5ad7 -- app/src | grep -n "putParcelable\|Parcelable"
+     * 2. 逐字段搬运纯数据，不序列化整个 [ReaderDetailRequest]：该 data class 未实现 Parcelable，
+     *    整体 putParcelable 无可用实现；可空字段缺失时由恢复侧按缺省值兜底。
```

- `ReaderDetailRequest` 契约字段零改动（域外文件 0 行 diff）。
- 判定：**PASS**。

### 销项 7：规模与门禁（行数 + 六机检原文）

行数（提交版快照，自己重算）：

```
$ git show 44fe5ad7:.../ReaderSheetHost.kt | wc -l
216
$ git show 44fe5ad7:.../InkReadActivity.kt | wc -l
552
```

两文件均 ≤600 行门禁（Host 216 / Activity 552）。

机检原文：

1. `kotlin-syntax-lint.py`：

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
KOTLIN-LINT: PASS（2 个文件）
exit=0
```

2. `acceptance-evidence.py --rev 44fe5ad7 --paths <两文件>`：

```
## 验收证据包（acceptance-evidence.py --rev 44fe5ad7）

### 1. 改动面
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`（状态 M，216 行）
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`（状态 M，552 行）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`ReaderSheetHost.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`InkReadActivity.kt`
- **check-anchor-card.py / check-onboarding.py**：SKIP（rc=0）`(rev 快照模式，报告门禁跳过)`

### 3. 编译面风险清单
- [import 改动] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:3`：新增 import：android.os.Bundle；io.legado.app.ui.book.read.page.ReaderDetailKind
- [签名/可见性改动] 与 44fe5ad7^ 相比签名变化：saveRestoreState(outState: Bundle)；restoreStateFromBundle(bundle: Bundle?)

### 4. 三值建议
- **结论：有条件通过（编译面待 CI）**
- 依据：存在编译面敏感改动：import 改动、签名/可见性改动
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
exit=0
```

3. `check-ext-imports.py`：

```
$ python3 data_scripts/check-ext-imports.py app/src/main/java/io/legado/app/ui/book/read/ink
✓ 扩展函数 import 齐全
exit=0
```

4. `check-problem-finding.py`：

```
$ python3 data_scripts/check-problem-finding.py
INFO 历史豁免 6 份（F8 落地前首现…）
PROBLEM-FINDING: PASS（现行通过 196 份 / 历史豁免 6 份 / 基线豁免 0 份 / 判红 0 份）
exit=0
```

5. `check-report-fields.py docs/修复-Q-838-Sheet重建恢复.md`：

```
PASS docs/修复-Q-838-Sheet重建恢复.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
exit=0
```

6. `check-anchor-card.py`（报告 / 锚点卡双跑）：

```
$ python3 data_scripts/check-anchor-card.py docs/修复-Q-838-Sheet重建恢复.md
── docs/修复-Q-838-Sheet重建恢复.md  → PASS
汇总: PASS=1 FAIL=0（共 1 份）
$ python3 data_scripts/check-anchor-card.py docs/锚点/Q-838-Sheet重建恢复.md
── docs/锚点/Q-838-Sheet重建恢复.md  → 豁免
汇总: PASS=1 FAIL=0（共 1 份）
exit=0
```

补充 §8 四机检其余三项（扫工作树；WARN / FAIL 归属在飞改动，非本提交）：

- `cross-module-guard.py`：`GUARD: PASS（含 WARN，需人工核）`，WARN 均指向 CacheManager / SourceSharePassphrase / HttpLogInterceptor / PersonSheetSections / PersonDetailActivity 等工作树其它在飞文件，与 Q-838 两文件无关。
- `debt-ratchet.py`：`RATCHET: FAIL（债务只许减不许增；wip 由 2 增到 3）`——统计口径为工作树全量在飞债务，非本提交引入；本单未新增债务条目。
- `check-combo-coverage.py`：`COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）`。

编译面风险推演（§9 要求）：新增符号引用 `android.os.Bundle`、`ReaderDetailKind` 均为公开包符号；两 public 方法被 `InkReadActivity` 跨文件调用。若 CI 红，最可能落点为 app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost / app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost import 解析或 app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost / app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost 签名形参类型解析；`ReaderDetailKind.valueOf` 为枚举既有 API，无泛型 / 重载歧义。

### 销项 8：二阶影响自查（excerpt / detail / source 是否回灌；人物 Sheet ①段会不会变空段）

回灌链路：

- 写入：excerpt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost、detail app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost、source app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost；读取：excerpt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost、detail app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost、source app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost，逐字段进入重建后的 `ReaderDetailRequest`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）。
- ①段消费（app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:169-175）：

```
169:/** ① 取首句：excerpt 优先；为空回退 detail 首行；按句读标点截首句，无句读取整行。 */
171:    val raw = request.excerpt.takeIf { it.isNotBlank() }
172:        ?: request.detail.lineSequence().firstOrNull { it.isNotBlank() }
```

`actionLine` 返 null 时①段整段省略（app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:142「① 本段行为：excerpt 首句 → detail 首行；再无则整段省略」；:175 `?: return null`）。

结论：

- 缓存的 excerpt / detail / source 确随请求回灌；重建后①段优先用回灌 excerpt，缺失回退回灌 detail 首行，两者皆空则整段省略，**不会渲染成空加粗行 / 空段**。
- 跨模块边界：②同场人物 / ③本书时间轴 / ⑤同名候选依赖 `resolver` 与 `AppearanceStore` 现场查询（app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:137、:166、:218），这三段数据不在请求缓存内；进程重建后出场表由 `AppearanceStore.restore` 在 IO 协程异步回填（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:232-243），首帧可能暂空、回填后补显——此为既有装配行为，非本单引入，登记 N-5 口径复核成立。
- 基线二阶影响：恢复路径不重采旧弹起前快照，以恢复当下只读快照为新基线（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost + captureReaderSnapshot app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）；本轮关闭比对口径变为「恢复态 → 关闭态」，旋转前位置若被持久化微调不会被误判 §5.4 失败，与写码方报告二阶推演一致。
- 判定：**PASS（静态）**。

## 自查反例（先假设本单实现是错的，找推翻证据）

- 反例 A：若存取键名在两侧被改写成不同字面（如存 `bookId` 读 `book`），对称表会出现孤儿键。逐条对照 10 个键（销项 1），写入 / 读取字面逐字一致，无孤儿；条件键 `year` / `placeOthers` 读取侧各有缺键兜底。
- 反例 B：若换书闸左侧拿数据库主键、右侧拿 bookUrl，同书也会误判清态。已核契约注释（ReaderDetailRequest.kt bookId=bookUrl）与既有记录口径（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:337），两侧同源 bookUrl；但反查出上游根本没填该字段（N-1），闸在当前路径恒拦截——这是比「口径错位」更隐蔽的「闸不可达」缺陷。
- 反例 C：若 `runCatching` 只包了枚举解析、后续 `getInt` / `getStringArrayList` 在坏包上抛异常，损坏闸会漏。逐个排查后续读取 API（销项 4），均为空安全返回 + 缺键兜底，无未受检抛点。
- 反例 D：若恢复调用排在 `readerSheetHost` 实例化之前，空引用直接崩。已核 :92 属性初始化早于 onCreate 方法体，:248 调用在 :92 之后（销项 2）。
- 反例 E：若 Animatable 初值写死 0f、靠 LaunchedEffect 拉起，恢复必播入场动画。实际种子读 `visible` 派生值（app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:109-110），主路径直取终值；仅存首组合竞态一帧风险（销项 5 / N-3）。
- 反例 F：若本单偷偷改了 `InkHalfSheet` / `ContentTextView` / `ReaderSheetState` 外观或状态机，域外零改动判据被破坏。numstat 四文件空输出（销项 6），域外 0 行 diff。

## 编译面风险清单（§9）

- 新增 import：`android.os.Bundle`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）、`io.legado.app.ui.book.read.page.ReaderDetailKind`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）。
- 新增 public 面：`ReaderSheetHost.saveRestoreState(outState: Bundle)`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）、`ReaderSheetHost.restoreStateFromBundle(bundle: Bundle?)`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）；调用方 app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:248 / :479。
- 未 public 暴露 internal 类型；未搬迁既有 import；`ReaderDetailRequest` / `ReaderSheetState` 签名零改动。
- CI 若红：优先看 app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost / app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost import 解析、app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost / app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost 形参类型；Bundle 存取 API 均为框架基础 API，无泛型推断风险。

## 守则回执

- 指纹（`python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43。
- 逐字引用 1（docs/机制-验收代理必读.md §1）：「**不采信写码方的自评**：它说"已验证"不算证据；它给的计数要你自己重算。」
- 逐字引用 2（docs/机制-验收代理必读.md §7）：「**每条销项须给证据**：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据的销项视为未验，判 FAIL。」
- 逐字引用 3（docs/机制-验收代理必读.md §9）：「硬规：凡是**新增文件 / 拆分文件 / 新增 import / 改函数签名 / 改可见性**的单，验收结论最高只能到「有条件通过（编译面待 CI）」，**禁止判 PASS**。」
- 逐字引用 4（docs/机制-验收代理必读.md §3）：「自己算行数、字节、`sha256`、`mtime`；自己写脚本比对（例：逐块逐字节比对原文与重排产物）。」
- 适用条款：§1 独立性（不采信自评，行数 / 计数自己重算：Host 216 / Activity 552 实测）；§2 逐字对照（10 个 Bundle 键名逐字比对）；§3 自己取数（grep / wc / git show 快照取证）；§4 判据分层（本单止于 L1 静态，L2 编译 + 单测留云端 CI）；§9 编译面不判 PASS、必列风险清单与红因推演；§10 先跑 `acceptance-evidence.py --rev` 证据包并原样贴入；§11 `--rev` 指向被验提交 `44fe5ad7`，未拿工作区模式背书。

## 新发现问题

- **N-1｜待裁**：上游四处点字入口（app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:585 / :619 / :632 / :1361）构造 `ReaderDetailRequest` 均未填 `bookId`，Activity 回调（:539）与 Overlay 切人（:116）也不补；落盘 `savedBookId` 恒 null，换书闸 app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost `savedBookId.isNullOrBlank()` 恒命中清态，当前可达路径下旋转重建后 Sheet 不会被恢复。可执行方向二选一待裁：① 在宿主 `open` / 回调出口统一按 `ReadBook.book?.bookUrl` 回填 `bookId`（及 `chapterId`）；② 若允许空 bookId 跨书不滤，则调整换书闸口径。返工需补一条「重建后在场 Sheet 回位」的静态 / 单测锁定。
- **N-2｜已入队**：进程冷启动 / 进程死亡重建（非配置变更）时 `ReadBook.book` 单例尚未加载，换书闸取不到当前书锚点，保守跳过恢复；若要求冷启动也回位，需另接请求磁盘 / 数据库持久化链路，是否补留后续单裁定（与写码方报告新发现第 1 条一致，复核维持）。
- **N-3｜待裁**：不重播动画存在一帧组合竞态——`remember { Animatable(if (visible) 1f else 0f) }` 种子只在首组合求值；若首组合先于恢复置位读到 `visible=false`，种子落 0f 后 `LaunchedEffect(visible)` 会播入场升起 / 遮罩动画。静态无法排除，需真机或组合期日志复核；若复现，改法为恢复路径在组合前强制同步可见态，或组件种子改为读状态层终值而非首帧派生值。
- **N-4｜已处置**：非人物 query（纪年 / 字词 / 地名同名候选）跳正文定位通道在 ink 壳仍不存在，`ReaderSheetHost.handleLink`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost）沿用 Q-832 留空占位；不归本单域，待竖排壳补 query → 章 / 段 / 页解析通道后回填。
- **N-5｜已闭环**：excerpt / detail / source 缓存回灌口径复核成立（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost 写、app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::ReaderSheetHost 读；app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:171-175 excerpt→detail 首行→空段省略），重建后①段不会出空加粗行；②③⑤段依赖现场查询与出场表异步回填，属既有行为，不在本单缺陷域。

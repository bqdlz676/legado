# 锚点卡 · Q-838 Sheet 重建恢复（旋转 / 配置变更后半屏 Sheet 回灌）

> 前置：Q-832（`ReaderSheetHost` 接线）、Q-836（验收复核 Q-832，N-2 登记「快照基线跨重建恢复槽位未桥接，旋转重建后 Sheet 不恢复、首份基线不回位比对」）。本单收口旋转 / 配置变更后 Sheet 直接消失、人物 / 纪年 / 字词 / 地名信息全丢：Bundle 逐字段存取在场请求，重建后回灌；换书 / 损坏 / 多次旋转 / 关闭中旋转四类边界静默兜底。不改配色 / 渐变 / 圆角 / 间距 / 动效。
> 文件域：`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`；`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`。红线：不碰 `ContentTextView`、`InkHalfSheet`、`ReaderSheetState` 纯状态层、`ReaderDetailRequest` 契约字段；不 commit / push；禁本地编译。

## 一、逐字引文（文件::符号）

- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:107`：`fun saveRestoreState(outState: Bundle) {`；`:142`：`fun restoreStateFromBundle(bundle: Bundle?) {`。
- `ReaderSheetHost.kt:108`：`val request = state.request ?: return`（只存 OPEN 在场段，离场段不落盘）。
- `ReaderSheetHost.kt:145`：`runCatching { ReaderDetailKind.valueOf(kindName) }.getOrNull() ?: return`（字段损坏闸）；`:146`：`val token = bundle.getString("$STATE_PREFIX.token")?.takeIf { it.isNotBlank() } ?: return`。
- `ReaderSheetHost.kt:150`：`if (currentBookUrl.isNullOrBlank() || savedBookId.isNullOrBlank() || savedBookId != currentBookUrl) {`（换书闸）；`:151`：`state.releaseOnHostDestroy()`（不一致清态）。
- `ReaderSheetHost.kt:172`：`state.open(request, captureReaderSnapshot())`（回灌走既有 open 闸，不绕过代次 / exitGate / B20 守卫）。
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:248`：`readerSheetHost.restoreStateFromBundle(savedInstanceState)`；`:476`：`override fun onSaveInstanceState(outState: Bundle) {`；`:479`：`readerSheetHost.saveRestoreState(outState)`。
- `app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt:47`：`val kind: ReaderDetailKind`；`:48`：`val token: String`；`:54`：`val personId: String? = null`；`:55`：`val bookId: String? = null`。

## 二、机械判据（≥5，全部可被 grep / lint 命中）

1. **存取点可 grep**：`grep -n "onSaveInstanceState\|saveRestoreState\|restoreStateFromBundle" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt` 命中 Activity `:248`（恢复调用）/ `:476`（`onSaveInstanceState`）/ `:479`（落盘调用），Host `:107`（`saveRestoreState` 定义）/ `:142`（`restoreStateFromBundle` 定义）。
2. **只存 OPEN 在场段**：`grep -n "state.request ?: return" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt` 命中 `:108`；离场段（EXITING）`request=null`，保留请求属两段式动画瞬态，不落盘、重建后不恢复。
3. **字段损坏闸可 grep**：`grep -n "ReaderDetailKind.valueOf\|isNotBlank" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt` 命中 `:145`（enum 解析 runCatching 兜底）/ `:146`（token 空白早退）；坏包静默放弃，不抛异常、不崩。
4. **换书闸可 grep**：`grep -n "savedBookId != currentBookUrl\|releaseOnHostDestroy" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt` 命中 `:150`（bookUrl 比对）/ `:151`（不一致清态）；不显示别书的 Sheet。
5. **幂等判据可 grep**：`grep -n "sheetHost != null\|state.isOpen || state.isExiting" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt` 命中 `:61`（挂载幂等，重复进入 onCreate 不叠第二层 ComposeView）/ `:51`（open 入口闸，在场 / 离场段拒收重复请求）；多次旋转不叠层。
6. **无 Parcelable 整体序列化**：`grep -n "putParcelable\|Parcelable" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt` 零命中；请求逐字段 `putString` / `putInt` / `putStringArrayList` 搬运，不依赖 data class 未实现的 Parcelable。
7. **行数与 lint 门禁**：生产件 Activity 552 行、Host 216 行（均 ≤600）；`kotlin-syntax-lint.py` 双文件 PASS；`check-problem-finding.py` PASS；`check-ext-imports.py` 齐全；无 internal 符号 import、无内联 8 位十六进制。

## 三、口径与取舍

- **方案 A**：Bundle 桥接收口在宿主接线件 `ReaderSheetHost`；纯状态层 `ReaderSheetState` 不引入 Android 类型，保持普通 JVM 可测。方案 B（State 侧导出 / 导入轻量快照）被否，反例见修复报告「方案选型对比」节。
- **基线口径**：不重采弹起前快照；重建前那份基线随旧实例销毁，恢复时以恢复当下 ReadBook 真值采一次只读快照作为新基线，§5.4 后续关闭比对以恢复态为准。
- **动画口径**：恢复直接进 OPEN 在场态；覆盖层 `InkHalfSheet` Animatable 初值随 `visible=true` 取 1f，首组合 `animateTo(1f)` 从 1f 起步无位移，不重播入场动画。
- **取数口径**：恢复不触发重复查询；内容装配仍走既有 Overlay 链路，缓存的 `excerpt` / `detail` / `source` 随请求一并回灌，首帧不等后台重查。

## 四、兜底边界

- **换书**：落盘 `bookId` 与当前 `ReadBook.book?.bookUrl` 不一致（或当前书 / 落盘锚点为空）→ 放弃恢复并清态，不显示别书 Sheet。
- **字段损坏**：`kind` 无法解析回枚举、或 `token` 空白 → 静默不恢复；全新实例本就未开，不清态、不崩。
- **多次旋转**：挂载幂等（`sheetHost` 判空）+ open 闸（`isOpen` / `isExiting`）双层拒收，重复旋转不叠第二层。
- **关闭中旋转**：离场段不落盘；新宿主以 REMOVED 安全态起手，不留残影、不回播离场动画。

## 五、不做

- 不改 `ReaderSheetState` 纯层方法签名与既有快照基线 / 离场两段式链路；不改 `InkHalfSheet` 外观、动画时长与参数；不补非人物 query 正文定位通道（沿用 Q-832 留空占位口径）。
- 未本地编译、未跑 JVM 单测、未真机渲染；编译 / 运行期 / 组合期真值以云端 CI 为准。

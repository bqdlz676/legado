# 修复回执 · Q-838 Sheet 重建恢复（旋转 / 配置变更后半屏 Sheet 回灌）
锚点卡：docs/锚点/Q-838-Sheet重建恢复.md
任务号: Q-838
线=功能 F（只动状态保存与恢复逻辑，禁改配色 / 渐变 / 圆角 / 间距 / 动效）
改动文件: `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`；`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`
未验证项: 未本地编译、未跑 JVM 单测、未真机渲染；编译 / 运行期 / 组合期 / 真机时序真值以云端 CI 为准；本单未 commit / push（基线 `git rev-parse --short HEAD` = `eca4da29`）。

## 总结论

**有条件通过（编译 / 运行期真值待云端 CI）**：已实证缺口收口——旋转 / 配置变更 Activity 重建后，在场点字详情半屏 Sheet 不再直接消失：宿主 Activity 经 `onSaveInstanceState` 把当前请求逐字段落进 Bundle，重建后由 `restoreStateFromBundle` 回灌同一人物 / 同一字 / 同一纪年 / 同一地名；换书、字段损坏、多次旋转、关闭中旋转四类边界均有静默兜底。恢复路径不重采弹起前快照（以恢复态只读快照为新基线）、不重播入场动画、不触发重复查询；阅读位置 / 滚动位置 / 下划线状态全程只读不回写，§5.4 不被破坏。kotlin-syntax-lint 双文件 PASS；check-problem-finding PASS；check-ext-imports 齐全。

## 一、任务与范围

已实证缺口（验收报告 `docs/验收-复核-Q832-ink壳接Sheet.md` 项 4 / 新发现第 2 条登记，本单不重新论证）：

- Q-832 接线后 ink 壳点字能弹半屏 Sheet，但旋转 / 配置变更 Activity 重建时，新实例持全新 `ReaderSheetHost` / `ReaderSheetState`（`request=null`），旧实例 `release()` 摘层收口；`onSaveInstanceState` 只存内容编辑面板草稿，未存 Sheet 请求与基线。重建后 Sheet 直接消失，用户原来点的那张卡（人物 / 纪年 / 字词 / 地名）信息全丢。

覆盖口径：

1. 只做状态保存与恢复逻辑：Bundle 存取、重建回灌、四类边界兜底；不碰排版引擎、滚动位置、选中 / 下划线集合。
2. 硬约束：`InkReadActivity.kt` 与 `ReaderSheetHost.kt` 均 ≤600 行；不 import internal 符号；不内联 8 位十六进制；不改 `ContentTextView`；不动 `InkHalfSheet` 外观；禁本地编译；不 commit 不 push。
3. 判据：不序列化整个 `ReaderDetailRequest` 依赖未实现的 Parcelable；恢复后不自动播入场动画；恢复时不触发重复查询卡住首帧（取数仍走既有装配链路）。

## 二、自查反例与方案选型对比（改坏推演）

任务书给两条路线，选型如下。每条路线各写一条反例：先假设自己选的方案是错的，找推翻证据与边界情况，再重新评估取舍。

### 方案 A（采用）：宿主 Activity 用 `onSaveInstanceState` 存请求字段，重建后重新 `open`

- 做法：`ReaderSheetHost` 提供 `saveRestoreState(outState: Bundle)` / `restoreStateFromBundle(bundle: Bundle?)` 两个接线方法；Activity 在 `onSaveInstanceState` 落盘、`onCreate` 回灌。请求逐字段搬运（kind / token / personId / bookId / chapterId / year / excerpt / detail / source / placeOthers），不整体序列化 data class。重建后以恢复态只读快照作为新基线，不回采旧弹起前快照。
- **反例（若 A 不做校验闸会怎样）**：若 Bundle 逐字段直存直取而不做 `kind` 可解析性与 `token` 非空白校验，坏包 / 串槽会在枚举 `valueOf` 抛异常，或用空白 token 渲染出空标题 Sheet；本单由 `runCatching { ReaderDetailKind.valueOf(...) }` 兜底 + token 空白早退静默放弃，不崩、不出空白态。
- **第二条反例（若 A 不做换书闸会怎样）**：若恢复时不比对 `bookId` 与当前 `ReadBook.book?.bookUrl`，配置变更间用户先退书架再进别书、Activity 被回收重建时，旧人物 / 旧纪年 Sheet 会叠到新书正文上；本单换书闸两侧不一致即清态，不显示别书的 Sheet。

### 方案 B（不采用）：`ReaderSheetState` 侧提供「导出 / 导入轻量快照」小方法，Activity 只存取

- **反例（B 打破纯层边界会怎样）**：既有架构把 `ReaderSheetState` / `ReaderSheetGuard` 定为纯 JVM 平台无关层——`ReaderSheetGuard.kt:15-16` 明确「保存 / 恢复只搬运纯数据 `ReaderSnapshot`，不持 Android Bundle / Context；Bundle 桥接由宿主 Compose 层在后续接线批次完成」。B 方案把 `Bundle` 导出 / 导入方法塞进纯状态层，等于让纯层引入 Android 类型，普通 JVM 单测直接编不过，也背两份持久化口径。
- **第二条反例（B 取不到换书真值会怎样）**：换书闸需要读 `ReadBook.book?.bookUrl` 全局真值；纯状态层按不变式不读全局单例、不持宿主，B 方案把持久化收口在 State 侧时，跨书防护无处落地，只能再回宿主补一道闸，职责反而拆成两处。

**选型结论**：采用方案 A。Bundle 桥接收口在已经持有宿主 Activity 接线引用的 `ReaderSheetHost`，纯状态层 `ReaderSheetState` 保持不引入 Android 类型；既有 `saveSnapshotBaseline()` / `restoreAfterRecreation(baseline)` 纯数据基线槽位原样保留，本单不改动其签名与语义。

## 三、改动清单（文件:行 + before/after）

### 3.1 `InkReadActivity.kt`（+5/-0，552 行 ≤600）

- `onCreate` 挂载覆盖层后接恢复调用（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::onCreate 旧记第 246-248 行）：
  ```kotlin
  // 旋转 / 配置变更重建恢复（Q-838，方案 A）：从 savedInstanceState 回灌在场请求；
  // 换书 / 字段损坏 / 离场段残留三类静默不恢复，不叠层、不播入场动画。
  readerSheetHost.restoreStateFromBundle(savedInstanceState)
  ```
- `onSaveInstanceState` 追加落盘（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::onSaveInstanceState 旧记第 476-480 行）：
  ```kotlin
  override fun onSaveInstanceState(outState: Bundle) {
      super.onSaveInstanceState(outState)
      contentEditState.saveToBundle(outState, STATE_EDIT_PANEL)
      readerSheetHost.saveRestoreState(outState)
  }
  ```
- 未改动面：`openReaderSheet` 转发（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::openReaderSheet 旧记第 534-538 行）、`onDestroy` 摘层（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::onDestroy 旧记第 347-358 行）、控制器 / 朗读 / 目录 / 编辑面板接线零改动；无新增 import（`android.os.Bundle` 本文件 :8 已在）。

### 3.2 `ReaderSheetHost.kt`（+89/-2，216 行 ≤600）

- 新增两条 import：`android.os.Bundle`（:3）、`io.legado.app.ui.book.read.page.ReaderDetailKind`（:8），均为公开符号。
- `saveRestoreState`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::saveRestoreState）：只存 OPEN 在场段（`state.request ?: return`，app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::saveRestoreState 内旧记第 108 行）；`kind` 存枚举名，`token` / `personId` / `bookId` / `chapterId` / `excerpt` / `detail` / `source` 逐字段 `putString`；`year` 非空才 `putInt`；`placeOthers` 非空才 `putStringArrayList`。
- `restoreStateFromBundle`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::restoreStateFromBundle）：
  1. 损坏闸：`kind` 解析失败（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::restoreStateFromBundle 内旧记第 145 行）或 `token` 空白（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::restoreStateFromBundle 内旧记第 146 行）静默 `return`；
  2. 换书闸：当前书为空 / 落盘 `bookId` 为空 / 两侧不一致（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::restoreStateFromBundle 内旧记第 150 行）→ `state.releaseOnHostDestroy()` 清态后 `return`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::restoreStateFromBundle 内旧记第 151 行）；
  3. 重建请求（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::restoreStateFromBundle 内旧记第 154-169 行）：`year` 用 `containsKey` 判缺失，其余缺省值 `.orEmpty()` 兜底；
  4. 回灌：`state.open(request, captureReaderSnapshot())`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::restoreStateFromBundle 内旧记第 172 行），走既有 open 闸（代次 / exitGate / B20 守卫）；基线取恢复当下只读快照，不回采旧弹起前快照。
- 新增伴生键前缀 `STATE_PREFIX = "readerSheetRequest"`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::STATE_PREFIX），隔离宿主其它状态槽。
- `open()` KDoc 竞态三口径更新（:46-48）：旋转重建后在场请求经两条存取方法随 `savedInstanceState` 回灌；既有「基线跨重建槽位本单未桥接」注释作废替换。

### 3.3 未改动面

- `ReaderSheetState.kt`：`open` / `dismiss` / `switchPerson` / `finishExitAnimation` / `releaseOnHostDestroy` / `saveSnapshotBaseline` / `restoreAfterRecreation` 签名与语义零改动；代次闸、离场两段式、B20 连点闸零改动。
- `ReaderDetailRequest.kt`：契约字段零改动；`InkHalfSheet.kt` / `ContentTextView.kt` 域外零 diff。

## 四、grep 证据（三处必须命中，贴真实输出）

命令一：存取点（`onSaveInstanceState` / 等价存取方法）

```
$ grep -n "onSaveInstanceState\|saveRestoreState\|restoreStateFromBundle" \
    app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt \
    app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:248:        readerSheetHost.restoreStateFromBundle(savedInstanceState)
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:476:    override fun onSaveInstanceState(outState: Bundle) {
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:479:        readerSheetHost.saveRestoreState(outState)
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:47:     *    不残留弹层；在场请求经 [saveRestoreState] / [restoreStateFromBundle] 随
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:105:     *    （恢复侧以恢复当下只读快照作为新基线，理由见 [restoreStateFromBundle]）。
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:107:    fun saveRestoreState(outState: Bundle) {
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:142:    fun restoreStateFromBundle(bundle: Bundle?) {
```

命令二：幂等判据（挂载幂等 + open 入口闸）

```
$ grep -n "sheetHost != null\|state.isOpen || state.isExiting" \
    app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
51:        if (state.isOpen || state.isExiting) return
61:        if (sheetHost != null) return
```

命令三：无 Parcelable 整体序列化

```
$ grep -n "putParcelable\|Parcelable" \
    app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
（零命中）
```

## 五、四类边界处置表

| 边界 | 触发条件 | 处置落点 | 证据 |
|---|---|---|---|
| 换书 | 落盘 `bookId` 与当前 `ReadBook.book?.bookUrl` 不一致；或当前书为空 / 落盘锚点为空 | 放弃恢复，`releaseOnHostDestroy()` 清态；不 open、不显示别书的 Sheet | Host:150-153 |
| 字段损坏 | `kind` 枚举名不可解析；或 `token` 为空白串 | 静默 `return` 不恢复；全新实例本就未开，不清态、不抛异常、不崩 | Host:144-146 |
| 多次旋转 | 重建后再次旋转；恢复态请求被二次落盘 / 二次回灌 | 挂载幂等（`sheetHost` 判空）+ open 闸（`isOpen` / `isExiting`）+ 状态层代次 / exitGate / B20 守卫串联拒收；不叠第二层 ComposeView / 双 Dialog | Host:51、:61；State:129-142 |
| 关闭中旋转 | 离场动画（EXITING）进行中发生配置变更 | 离场段 `request=null`，`saveRestoreState` 早退不落盘；保留请求属动画瞬态不恢复；新宿主 REMOVED 安全态起手，不留残影、不回播离场动画 | Host:108；State:208-215 |

补充口径：

- **可见性**：回灌走 `state.open` 进 OPEN 在场态，覆盖层按恢复请求组合，Sheet 重新出现。
- **内容一致**：同一 `kind` + `token`（人物另带 `personId`、纪年另带 `year`、地名候选带 `placeOthers`）随 Bundle 逐字段回灌，缓存的 `excerpt` / `detail` / `source` 一并保留。
- **§5.4 不破坏**：恢复路径全程只读 `ReadBook`，不回写阅读位置 / 滚动 / 选中 / 高亮；基线以恢复当下只读快照为准，关闭后快照与基线逐字段比对口径不变。
- **不播入场动画**：`InkHalfSheet.kt:109-110` Animatable 初值随 `visible=true` 取 1f；首组合 `LaunchedEffect(visible)` 的 `animateTo(1f)` 从 1f 起步无位移，本单未改组件。
- **不重复查询**：装配仍走既有 `ReaderSheetOverlay` 四路 body 链路；恢复请求自带缓存正文，首帧不等后台重查。

## 六、二阶 / 三阶影响与认知成本

- **二阶影响**：① 恢复回灌复用既有 open 链路，未给状态层加第二份开合记录；快照基线换为恢复态快照后，本轮关闭比对的是「恢复态 → 关闭态」，不再与旋转前基线比对——旋转前若位置被持久化回写微调，不会被误判 §5.4 失败。② `placeOthers` / `year` 经 Bundle 往返，类型仍受 `ReaderDetailRequest` 契约约束；枚举名序列化保留前向兼容风险低（枚举增删属另单）。
- **三阶影响**：换书闸读 `ReadBook.book` 单例；进程冷启动 / 进程死亡重建时单例尚未加载，保守跳过恢复（见新发现第 1 条）。未来若补冷启动回位，需要另接请求持久化链路，不影响本单接口。
- **认知成本**：新增两个宿主接线方法 + 一个 Bundle 键前缀；概念沿用既有「Host 接线 / State 纯层 / Overlay 装配」三分，未加新抽象。命名 `saveRestoreState` / `restoreStateFromBundle` 与既有 `saveSnapshotBaseline` / `restoreAfterRecreation` 区分：前者管请求负载，后者管快照基线，KDoc 已注明分工。

## 守则回执

- 指纹（`python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 2：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:20）
- 逐字引用 3：「**未验证项声明**：没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」（docs/机制-子代理必读.md:22）
- 逐字引用 4：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 适用条款：子代理必读 §0 禁本地编译 / 禁 git 写操作 / 文件域独占；§1 证据链（改后 grep 回证、数字自己算、未验证项显式声明）；§2 二阶三阶影响 + 反例与边界；§7.1 Kotlin 语法预检必跑；§7.2 单文件 ≤600 行；§8 拆分自检（新 import 符号包名核对、可见性不越界）。本单照做：两文件行数实测 552 / 216；lint / 问题发现 / ext-imports 三件机检通过；域外 `ContentTextView.kt` / `InkHalfSheet.kt` 零 diff；未 add / commit / push。

## 新发现问题

1. **状态：待裁**。进程冷启动 / 进程死亡重建（非配置变更）时 `ReadBook.book` 单例尚未加载，换书闸取不到当前书锚点，保守跳过 Sheet 恢复；若要求冷启动也回位，需另接请求持久化（磁盘 / 数据库）链路，是否补留后续单裁定。
2. **状态：已入队**。非人物 query（纪年 / 字词 / 地名同名候选）跳正文定位通道在 ink 壳仍不存在，`ReaderSheetHost.handleLink`（app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt::handleLink 旧记第 185-187 行）沿用 Q-832 留空占位；待竖排壳补 query → 章 / 段 / 页解析通道后回填，建议派阅读壳定位链路后续单。
3. **状态：已闭环**。恢复不重播入场动画已核口径：`InkHalfSheet.kt:109-110` Animatable 初值随 `visible=true` 取 1f，首组合 `animateTo(1f)` 无位移；本单未改组件外观与动画时长，结论以真机 / CI 组合期复核为准。

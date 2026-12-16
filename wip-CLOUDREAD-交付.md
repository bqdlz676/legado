# Y-03 阅读进度云同步 · 交付报告（wip/CLOUDREAD）

- 基线 wip/WAVEBASE：`43ebc9abd`（chore(ci): 基线同步 compile-g 的 JDK21 回落下拉兜底）
- 分支：`wip/CLOUDREAD`
- 范围：规格第 1 节「阅读进度云同步」（`落文-原文-03-阅读进度云同步.md` 第 5–24 行，到第 26 行 `---` 止）
- 约束执行：未本地编译（未跑 gradlew/gradle/javac/kotlinc）；单测本地未执行；仅走云端 CI。

## 一、规格原文（逐字引用，第 5–24 行）

- 第 7 行：Legado 已有 WebDAV 同步功能——`WebDavService.kt`，直接保留。落文这边加一个同步入口就行。
- 第 9 行：**设置页入口**：「云同步」一行，点进去——WebDAV 地址 + 用户名 + 密码三个输入框。"测试连接"按钮 → 连上显示绿点。连不上显示"无法连接，检查地址和密码"。
- 第 11–15 行 **同步内容**：阅读进度（bookId + chapterId + 字符偏移）；生字本（vocab_log 表全量 JSON）；画板批注（InkPage 表全量 JSON）；书签/高亮。
- 第 17–20 行 **同步时机**：读完一章自动推一次；App 切后台推一次；手动下拉书架页触发。
- 第 22 行 **冲突**：最后修改时间戳，晚的覆盖早的。不搞 diff 合并，太复杂不值得。
- 第 24 行 **坚果云免费**：每月 1GB 流量，够用了。设置页里直接加一个「推荐：坚果云 WebDAV」链接，点进去是坚果云注册页。

## 二、基线摸排（按符号精确查，未全仓扫描）

- 既有 WebDAV 能力：基线无同名 `WebDavService.kt`，实际为 `help/AppWebDav.kt` + `lib/webdav/WebDav.kt / Authorization.kt / WebDavFile.kt`。`AppWebDav.authorization` 为授权句柄；`WebDav` 提供 `exists()/check()/download()/upload(ByteArray, contentType)/delete()/listFiles()`。**未改动 AppWebDav.kt 与 lib/webdav 全文件**（对应规格"直接保留"）。
- 既有进度同步：`AppWebDav.uploadBookProgress / getBookProgress / downloadAllBookProgress` 已存在，按"章节序号+偏移谁快"比较；本批次新增的统一云同步走独立裁决，不改既有链路。
- 实体检索结果（与规格术语的映射）：
  - 阅读进度：`Book`（durChapterIndex/durChapterPos/durChapterTime/durChapterTitle）+ 快照实体 `BookProgress`。
  - 书签：`Bookmark`（表 `bookmarks`，主键 time）；高亮：`BookHighlight`（表 `highlights`，主键 time）。
  - 生字本：基线无 `vocab_log` 表，实际落在 `help/bubble/NotebookStore.kt`（SharedPreferences，`Entry(token, bookName, chapterTitle, timestamp)`）。
  - 画板批注：基线无落库的 InkPage/批注表；`BookMemo`（表 `book_memos`）为每书文字备忘；`InkSlate*` 为画板自绘壳，未持久化批注结构。载荷预留 `inkAnnotations` 空槽。
- 设置页现状：B3 栈（`ui/config/b3/`）已含 WebDAV 地址/账号/密码三行、测试连接行、坚果云链接行（`https://www.jianguoyun.com/`）；失败文案 `b3WebDavTestSummary(false)` 已逐字为"无法连接，检查地址和密码"。本批次在该组补「立即同步」手动行。
- 存储口径：凭据复用既有 `PreferKey.webDavUrl / webDavAccount / webDavPassword`（与 AppWebDav 同键位，不新增分叉键）；SP 读写走 `ContextExtensions` 的 `getPrefString/putPrefString`。
- 后台判定：基线无前后台检测器；`LifecycleHelp` 实现 `ActivityLifecycleCallbacks`，按 started/stopped 计数补 1→0 判定。

## 三、新增文件清单（5 主 + 1 测试）

主代码 `app/src/main/java/io/legado/app/help/cloudread/`：

1. `CloudReadModels.kt` — 纯 JVM 数据契约：`SyncReason` 枚举；六类条目（Progress/Notebook/Memo/Bookmark/Highlight/InkAnnotation）；统一载荷 `CloudReadPayload`；`encode/decode`（空白/损坏/结构不符一律返回 null，不抛异常）。
2. `CloudReadConflict.kt` — LWW 裁决 `decideLww(localTs, remoteTs)`：远端空→推本地；本地新→PUSH_LOCAL；远端新→PULL_REMOTE；相等→KEEP_LOCAL（取本地，不合并）；`laterTimestamp` 取晚值。
3. `CloudReadEngine.kt` — 类别标识 `CloudReadCategory`；`SyncSnapshot`；`planSync(local, remote)` 纯函数编排，远端 null 全推本地，远端存在逐类别裁决。
4. `CloudReadConfig.kt` — `CloudReadCredentials` 快照 + `CloudReadConfigStore` 凭据读写（复用既有 PreferKey，明文口径与既有 WebDAV 配置一致，未新增加密依赖）。
5. `CloudReadSync.kt` — Android 编排层：本地采集 → 远端读取 → 计划裁决 → 按计划回写本地 → 上传合并载荷；IO 调度；`running` 串行闸；未授权/断网/损坏/写库失败全部 `AppLog.put` 收口，不崩。

测试 `app/src/test/java/io/legado/app/help/cloudread/CloudReadSyncGuardTest.kt`。

## 四、修改文件与落点（file:line）

- `app/src/main/java/io/legado/app/ui/config/b3/B3SettingAction.kt:57` — 新增 `object SyncNow : B3SettingAction`。
- `app/src/main/java/io/legado/app/ui/config/b3/B3SettingActions.kt:16-17`（import）、`:52`（`syncNow` 契约字段）、`:126-130`（装配：`CloudReadSync.trigger(SyncReason.MANUAL)` + 成功 toast）。
- `app/src/main/java/io/legado/app/ui/config/b3/B3SettingHost.kt:144` — dispatch 分支 `B3SettingAction.SyncNow -> actions.syncNow()`。
- `app/src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt:365-370` — 「立即同步」值行（标题/摘要/关键词/onClick），挂在「备份与云同步」组内。
- `app/src/main/java/io/legado/app/help/LifecycleHelp.kt:25-31`（`startedCount` + `onEnterBackground` 回调）、`:102`（onActivityStarted 计数）、`:126-129`（onActivityStopped 计数归 0 触发后台回调）。
- `app/src/main/java/io/legado/app/App.kt:38-39`（import）、`:101-102`（挂载 `LifecycleHelp.onEnterBackground = { CloudReadSync.trigger(SyncReason.BACKGROUND) }`）。
- `app/src/main/java/io/legado/app/model/ReadBook.kt:22-23`（import）、`:1924-1926`（`saveRead` 执行器内 `chapterChanged` 时触发 `SyncReason.CHAPTER_END`；章节未变不触发，避免翻页连带上传）。
- `app/src/main/java/io/legado/app/help/bubble/NotebookStore.kt:50-55` — 新增 `replaceAll(context, entries)` 全量替换（拉取侧专用，复用既有 encode/persist，不新增表）。

## 五、守卫单测清单（9 例，纯 JVM，本地未执行）

1. `local newer timestamp decides push local` — 本地新 → PUSH_LOCAL。
2. `remote newer timestamp decides pull remote` — 远端新 → PULL_REMOTE。
3. `equal timestamp keeps local without merge` — 相等 → KEEP_LOCAL。
4. `remote empty timestamp decides push local` — 远端时间戳 0 → PUSH_LOCAL。
5. `corrupt remote payload decodes to null and falls back to remote absent` — JSON 损坏/空串/null 解码为 null，编排按远端空全推本地。
6. `payload json round trip keeps all four categories` — 载荷 JSON 往返，六类字段齐全且值一致。
7. `plan pushes every category when remote absent` — 远端缺失，六类全部 PUSH_LOCAL。
8. `plan pulls remote newer category and keeps local elsewhere` — 单类远端胜出拉取，其余本地保留/相等保留。
9. `trigger symbols exist in whitelisted sources` — 源码断言：三处触发符号落在白名单文件（ReadBook.kt / LifecycleHelp.kt / App.kt / B3SettingActions.kt / B3SettingHost.kt），防未来重构删断。

测试方法名均不含 `. : ; / [ ] \ < >`。

## 六、偏差与未闭合项

- 生字本：规格称 `vocab_log` 表，基线实际为 `NotebookStore`（SP）；采集/回写已对接该既有存储，未新建 Room 表。
- 画板批注：基线无落库批注表；`inkAnnotations` 载荷槽位先行冻结，当前恒为空列表，未来批注表落地后由采集层填充，无需改载荷结构。
- 成功态绿点：失败文案已逐字落地；测试成功态基线仅显"已连接"文字，状态圆点未渲染——基线无现成 success 绿 token，按 R4 不内联 hex/dp，圆点视觉归设计/行视觉批次补。
- 手动触发：基线书架页无下拉刷新手势语义，未挂书架；按任务取舍挂在设置页「立即同步」按钮（手动触发未静默漏掉）。
- 高亮派生缓存 `layoutTitleLength` 已纳入往返；其余 Room 派生缓存字段不参与回写。
- 未本地编译、未本地跑单测（R1）；编译与单测结果以云端 CI 为准。

## 七、二阶 / 三阶影响

- 对既有 WebDAV 备份功能：复用同一 `authorization` 与根目录；新载荷固定为 `cloud-read.json`，与既有 `backup*.zip`、`bookProgress/*.json`、`books/`、`background/` 分文件共存，互不覆盖；未改 `AppWebDav.kt` 与 `lib/webdav`，既有 zip 备份/恢复链路行为不变。
- 对 SharedPreferences 写频率：凭据仅在设置保存时写；同步过程不写 SP；生字本拉取时 `replaceAll` 一次 `apply` 写 SP；无高频轮询写。
- 对后台唤醒耗电：仅在章节边界、切后台、手动三个时机各起一轮 IO 同步；`running` 串行闸丢弃并发重叠；无定时任务、无常驻 WakeLock、无后台轮询。
- 对多设备并发写风险：LWW 无 diff 合并（规格明示）；多设备离线期间各自修改，上线后以晚时间戳覆盖先写，离线中间修改可能被覆盖；同戳取本地。当前不提供人工冲突解决入口。
- 对书签/高亮表 schema：只读依赖既有 DAO（insert/delete/update），不加列、不动 Room 迁移；拉取回写为先删后插，主键沿用既有 `time` + `@Insert(REPLACE)`。
- 对阅读进度表：仅读写 `Book` 既有 `durChapter*` 列，不新增列；远端进度按书名+作者匹配本地书籍，本地不存在的书籍不新建行。
- 认知成本：新增逻辑收口在 `help/cloudread` 单包，纯 JVM 层（Models/Conflict/Engine/Config）与 Android 编排层（Sync）分层；B3 侧只加一个动作与一行，未改既有行模型与状态形态。

# wip/PROGSYNC 交付报告 · 阅读进度云同步（数据层 + 同步时机钩子）

- 基线：`43ebc9abd8c7e6710a385e81419e880786f89b12`
- 分支：`wip/PROGSYNC`
- 规格原文：`落文-原文-03-阅读进度云同步.md` 第 1 节「阅读进度云同步」（第 5–24 行，到「坚果云免费」段结束）
- 本单范围：数据层模型 / 序列化注册表 / LWW 裁决 / 离线队列与重试 / 三个触发钩子 / 后置数据源端口与单测。不做设置页 UI。
- 主包：`io.legado.app.core.data.progsync`；端口子包：`io.legado.app.core.data.progsync.port`。

## 一、规格条款 → 实现文件（文件:行）→ 单测

### 1. 同步内容：阅读进度（bookId + chapterId + 字符偏移）
- 条目模型：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncEntry.kt:37`（`ReadProgressEntry`：bookId / chapterId / chapterIndex / charOffset）。
- 类别与 schema 版本：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncKind.kt:21`（`READ_PROGRESS("read_progress", 1)`）。
- 单测：`core/src/test/java/io/legado/app/core/data/progsync/ProgSyncCodecTest.kt:61` `阅读进度条目往返字段无损`。

### 2. 同步内容：生字本（vocab_log 全量 JSON）
- 条目模型：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncEntry.kt:66`（`VocabLogEntry`）。
- 类别登记：`ProgSyncKind.kt`（`VOCAB_LOG("vocab_log", 1)`）。
- 数据源端口（仅接口，未建表）：`core/src/main/java/io/legado/app/core/data/progsync/port/VocabLogSource.kt:17`。
- 单测：`ProgSyncCodecTest.kt:77` `生字本条目往返字段无损`。

### 3. 同步内容：画板批注（InkPage 全量 JSON）
- 条目模型：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncEntry.kt:96`（`InkPageEntry`，笔迹 `strokesJson` 整段透传不解析）。
- 类别登记：`ProgSyncKind.kt`（`INK_PAGE("ink_page", 1)`）。
- 数据源端口（仅接口，未建表）：`core/src/main/java/io/legado/app/core/data/progsync/port/InkPageSource.kt:18`。
- 单测：`ProgSyncCodecTest.kt:90` `画板条目笔迹 JSON 整段透传往返无损`。

### 4. 同步内容：书签 / 高亮
- 条目模型：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncEntry.kt:131`（`BookmarkHighlightEntry`），细分标记枚举 `ProgMarker` 在 `:116`。
- 类别登记：`ProgSyncKind.kt`（`BOOKMARK_HIGHLIGHT("bookmark_highlight", 1)`）。
- 单测：`ProgSyncCodecTest.kt:103` `书签高亮条目往返字段无损`。

### 5. 载荷模型与序列化注册表（稳定 schema + 版本号 + 往返无损 + 向前兼容）
- 信封：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncDocument.kt:12`。
- 自写 JSON 编解码（core 主侧零外部依赖）：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncJson.kt:19`（stringify）、`:22`（parse）。
- 注册表：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncCodec.kt:25`（encode）、`:37`（decode）。
- 向前兼容策略写明于 `ProgSyncCodec.kt:12-17`：未知根级 / 条目级字段进 `extras` 往返保留；高 `schemaVersion` 不拒绝；未知 `kind` 返回 null 跳过；缺主键回落空串不补造身份。
- 单测：
  - `ProgSyncCodecTest.kt:116` `根级未知字段保留到 extras 不丢失`
  - `ProgSyncCodecTest.kt:131` `条目级未知字段保留到条目 extras 不丢失`
  - `ProgSyncCodecTest.kt:144` `未知类别文档解码返回 null 不猜测类别`
  - `ProgSyncCodecTest.kt:151` `高于本端的 schemaVersion 照常解码不拒绝`

### 6. 冲突裁决：最后修改时间戳，晚覆盖早；不搞 diff 合并
- 裁决器：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncLww.kt:59`（`choose`）、`:96`（`mergeEntries` 按 entryId 分组）。
- 口径：整条覆盖，不做字段级合并 / 内容 diff（见 `ProgSyncLww.kt:9-11` 注释）。
- 同刻确定性兜底：`ProgSyncLww.kt:75-87`，内容 SHA-256 摘要字典序较小者胜；兜底理由注释见 `:19-23`（避免「保留本地」随 Replica 位置摇摆造成两端结论相反的乒乓死循环）。
- 单测：
  - `core/src/test/java/io/legado/app/core/data/progsync/ProgSyncLwwTest.kt:31` `远端时间戳晚于本地时远端整条覆盖`
  - `ProgSyncLwwTest.kt:42` `本地时间戳晚于远端时本地整条覆盖`
  - `ProgSyncLwwTest.kt:53` `同刻冲突按内容哈希确定性兜底正反手结果一致`
  - `ProgSyncLwwTest.kt:66` `两端内容一致记 Identical 不产生新覆盖`
  - `ProgSyncLwwTest.kt:76` `仅一侧有记录时单边采纳`
  - `ProgSyncLwwTest.kt:90` `合并按条目身份分组各取胜者不同身份互不覆盖`

### 7. 同步时机：读完一章 / 切后台 / 下拉书架
- 触发点枚举：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncHooks.kt:15`（`CHAPTER_FINISHED` / `APP_BACKGROUND` / `SHELF_PULL_REFRESH`）。
- 钩子注册表：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncHooks.kt:50`，入口 `:66`（`requestSync`）。钩子只记录调用并把文档入队，不持有传输端口、不直接联网 IO。
- 单测：
  - `core/src/test/java/io/legado/app/core/data/progsync/ProgSyncHooksTest.kt:32` `三个触发点各调用一次并按顺序留痕`
  - `ProgSyncHooksTest.kt:59` `同一触发点可重复调用每次都留痕`
  - `ProgSyncHooksTest.kt:72` `无新数据时触发仍留一次空请求`

### 8. 离线队列与重试：断网入队、恢复按序补推、持久化重启不丢、指数退避
- 队列：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncQueue.kt:24`；入队 `:68`；排空重放 `:89`；持久化 `:142`；重启装载 `:157`；固定键 `:180`（`progsync.queue.v1`）。
- 退避常序列：`core/src/main/java/io/legado/app/core/data/progsync/ProgSyncBackoff.kt:18`（BASE 1000ms / 倍率 2.0 / 封顶 30000ms / 最大尝试 5）；间隔计算 `:37`；死信判定 `:44`。序列：1000 → 2000 → 4000 → 8000 → 16000，第 6 档起截到 30000。
- 传输端口（复用既有 WebDAV 的接缝，不在本层重写客户端）：`core/src/main/java/io/legado/app/core/data/progsync/port/ProgSyncTransportPort.kt:16`。
- 单测：
  - `core/src/test/java/io/legado/app/core/data/progsync/ProgSyncQueueTest.kt:36` `断网入队后首轮全部留队并按入队顺序尝试`
  - `ProgSyncQueueTest.kt:58` `恢复联网后按原 FIFO 顺序补推并出队`
  - `ProgSyncQueueTest.kt:83` `队列持久化到 KV 端口新实例重启不丢`
  - `ProgSyncQueueTest.kt:113` `失败条目未到退避时间本轮延后不重打`
  - `ProgSyncQueueTest.kt:138` `载荷解码失败的毒丸条目剔除不卡死队列`
  - `core/src/test/java/io/legado/app/core/data/progsync/ProgSyncBackoffTest.kt:17` `退避序列按翻倍递增前五档`
  - `ProgSyncBackoffTest.kt:27` `超过封顶值后截到最大间隔`
  - `ProgSyncBackoffTest.kt:34` `尝试次数小于 1 按首档处理不抛`
  - `ProgSyncBackoffTest.kt:41` `达最大尝试次数标死信但不删除条目`

### 9. 单测清单（共 26 条）
- Codec：8 条（四类往返 ×4、根级 extras、条目级 extras、未知 kind null、高版本不拒）。
- LWW：6 条（双向晚覆盖、同刻哈希正反手一致、Identical、单边、按身份分组）。
- Queue：5 条（断网留队顺序、恢复 FIFO 补推出队、重启持久化、未到期延后、毒丸剔除）。
- Backoff：4 条（前五档翻倍、封顶 30000、attempt<1 首档、死信阈值 5）。
- Hooks：3 条（三触发点各一次、重复调用留痕、空列表仍记触发）。
- 测试夹具：`ProgSyncTestSupport.kt`（可变时钟 `TestClock`、脚本取证 `FakeTransport`）。

## 二、复用既有件（未重写）
- WebDAV 服务本体沿用 Legado 既有 `AppWebDav`（`app/src/main/java/io/legado/app/help/AppWebDav.kt`）与 `lib/webdav` 封装；本单只在 core 侧留 `ProgSyncTransportPort` 接缝，app 侧适配器接线归后续单。
- 基线已存在的进度记录专用合并策略 `core/sync/ProgressMergePolicy.kt` 未改动；本单 `ProgSyncLww` 是覆盖四类条目的通用裁决器，二者不互相替换。
- 既有 `RemoteBookManager.kt` / `RemoteBook.kt` / `RemoteBookWebDav.kt` 干的是书源 / 书单备份，与阅读进度同步不是同一件事，本单未改动、未借用冒充完成。

## 三、尚未闭环（明确写出，不冒充已通）
- vocab_log 表未建：无 Room `@Entity`、无 DAO、未接 AppDatabase；`VocabLogSource` 仅为端口接口，取数实现与建表归后续单。
- InkPage 表未建：同上，`InkPageSource` 仅为端口接口，笔迹表落库归后续单。
- app 侧三处事件到钩子的翻译未接：阅读页章末回调、宿主生命周期退后台、书架下拉刷新这三处平台事件尚未调用 `ProgSyncHookRegistry.requestSync`；core 钩子入口与留痕已可单测断言。
- WebDAV 传输适配器未接：`ProgSyncTransportPort` 的生产实现（适配到 `AppWebDav` / `lib/webdav`）未在本单落地；队列排空目前只接测试假实现。
- 下载 / 冲突回写本地库未做：本单只覆盖上传方向的请求入队与裁决规则，拉取云端并写回进度 / 批注归后续单。
- 设置页「云同步」入口、WebDAV 地址 / 用户名 / 密码三框、测试连接绿点、坚果云推荐链接：按本单要求不做，归设置页单。

## 四、硬约束遵守自检
- 只在本工作树改动；新增文件均在 `core/src/main/java/io/legado/app/core/data/progsync/` 与 `core/src/test/java/io/legado/app/core/data/progsync/`，未改他人分支、未建 / 删 worktree、未碰主仓 index。
- 未跑 gradlew / gradle / javac / kotlinc；编译只认云端 CI。
- core 纯净度自检：新包 12 个主源码 .kt 无 `android.*` / `io.legado.app.ui.*` 反向依赖（与基线 `check-core-purity.py` 同一判据）。
- 裁决口径钉死为 LWW 晚覆盖早，未自创三方合并或字段级合并。
- 未造 vocab_log / InkPage 表，未假称同步已全通。

## 五、提交信息
- 基线父提交：`43ebc9abd8c7e6710a385e81419e880786f89b12`
- 本次提交 HEAD sha：__HEAD_SHA__

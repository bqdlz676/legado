# F03 书库与书源约束层 · 写码回执（20261206）

范围：`core/library/` model / validate / cache 三包 12 件 + 3 测试；只新增，未改既有文件，未 git 写，未本地编译，未联网。

## 12 件清单与行数
- model：BookMeta(67) 元数据快照 + sanitized 边界兜底；ChapterMeta(36) + ordered 序号升序、重复保先；BookSourceRef(36) + rank 三级确定排序；LibraryCounters(56) 计数单体 bump/snapshot/merge。
- validate：SourceValidator(62) sealed verdict + 协议/非空/权重规则；BookValidator(43) 标题来源非空 + 规模上限；DuplicateFinder(60) 标题作者归一化分组；BrokenLinkDetector(35) 断链三判。
- cache：LruCache(60) 自实现 LRU + 命中/未命中计数；CachePolicy(38) 三阈值准入；CacheStats(43) 命中率 + 单体 merge；VersionMigration(35) 版本判定 + 纯字符串计划。
- 主代码合计 571 行。

## 校验规则
- 书源：id/name 去空白非空；baseUrl 以 http:// 或 https:// 开头；priority 闭区间 0..99；违例逐条收集，全部通过才 Ok。
- 书籍：title/sourceUrl 非空；chapterCount ≤ 100000；wordCount ≤ 5000 万；理由中文可读，不抛异常、不静默降级。
- 归并：归一化先全角折半角（U+FF01..FF5E、U+3000），再去空白，再忽略大小写；组内 ≥2 才输出，id 升序、键升序落表。
- 断链：无章节 / 章节全空标题 / 来源为空，任一命中即入清单，id 升序确定性输出。

## 缓存策略
- LRU：容量 ≥1；满则淘汰队首最久未用；get 访问重排热度；hits/misses 用 Long 防溢出。
- 准入：条目数、字节数、存活 ttl 三条任一越界即 false；时钟倒挂负龄不判过期。
- 统计：hitRate 分母为 0 或 misses 为 0 返回 1f，不出 NaN；三分量 Long 加法可结合可交换。
- 迁移：仅主版本升级需迁移；计划为有序四步纯字符串，不做实际改写；同主版本 / 回退返回空计划。

## 测试条数（org.junit，禁 kotlin.test）
- LibraryModelTest 20 条；LibraryValidateTest 23 条；LibraryCacheTest 21 条；合计 64 条。

## 未验证项
- 云端 CI 编译与单测结果待验（本地禁跑 gradle/javac/kotlinc）；真实网络探活、磁盘缓存、时钟接线由后续层接入，本件只留纯数值契约与边界口径。

RECEIPT: F03 | 新建 12 | 测试 64 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-F03-批单-library-source-20261206.md

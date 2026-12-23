# F01 书架领域层（纯 JVM Kotlin）· 写码回执（20261206）

范围：`core/src/main/java/io/legado/app/core/shelf/{model,store,query}` 三包 12 件主代码 + 3 件 JUnit 测试；只新增，未改既有文件，未 git 写，未本地编译，未联网。

## 12 件清单与行数（主代码合计 412 行）
- model：ShelfBook(58) 条目数据 + normalized 归一；ShelfGroup(36) 四态枚举 + groupOf 纯函数；ShelfQuery(18) 查询条件 + ShelfSort；ShelfPage(13) 一页结果。
- store：ShelfStore(22) 持久化端口仅两方法；InMemoryShelfStore(25) 按 id 去重后写覆盖、loadAll 不可变副本；ShelfIndex(37) byId/byGroup/byKeyword + rebuild；ShelfDiff(34) added/removed/updated 三分类。
- query：ShelfQueryEngine(45) 过滤→排序→分页；ShelfSorter(23) 四键稳定序、同值 id 升序；ShelfStats(45) 分桶计数 + 体积合计；ShelfService(56) refresh/query/upsert/remove 门面，store 接口注入。

## 分组规则（groupOf 优先序，首条命中即返回）
1. progress ≥ 1f → Finished；2. 0<progress<1 且 unread>0 → Reading；3. 闲置 ≥30 天且未读完 → Stalled；4. 其余 → Unread。Reading 优先于 Stalled；负值闲置天数按 0 计；NaN 进度归 0f。

## 查询语义
- 过滤：group 非空按状态桶；关键词归一（去首尾空白 + 小写）后标题/作者包含即命中；空关键词不过滤。
- 排序：Recent 最近阅读降序、Title 书名 UTF-16 升序、Progress 进度降序、Size 体积降序；全部稳定排序，同值按 id 升序兜底。
- 分页：offset 为负按 0，limit ≤0 按 50；offset 越界返回空页且 hasMore=false；total 为过滤后全量命中数，非本页条数。
- 门面：upsert 先 normalized 归一再写盘；store 异常兜底返回未变数据；不抛异常、不持协程、不打日志、不碰 IO/时间/随机/数据库。

## 测试条数（org.junit，禁 kotlin.test）
- ShelfModelTest 18；ShelfStoreTest 15；ShelfQueryEngineTest 18；合计 51 条。

## 未验证项
- 编译与单测运行、与上层接入层 / UI 的接消费待云端 CI 与后续单（本地禁编译、禁联网）；InMemoryShelfStore 为测试替身，生产持久化由上层实现，本层不定义错误类型。

RECEIPT: F01 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-F01-批单-shelf-domain-20261206.md

# core / shelf/model 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 2 个。

- `ShelfBook` data class，`core/shelf/model/ShelfBook.kt:24`，文件 59 行 ⚠同名4处 —— 书架领域条目：书架领域层唯一对外的数据形态，纯 JVM Kotlin，不引用 android  androidx  协程  IO  日志  
- `ShelfGroup` enum class，`core/shelf/model/ShelfGroup.kt:9`，文件 37 行 ⚠同名4处 —— 阅读状态四态：在读  未读  已读完  搁置。 与既有 root 包 ShelfGroupPolicy 的分组口径互不引用：本枚举只服务书架
- `ShelfPage` data class，`core/shelf/model/ShelfPage.kt:9`，文件 14 行 —— 一页查询结果：当前页条目 + 全量命中数 + 是否还有下一页。 〔边界〕total 是过滤后的全量命中数，不是本页条数；hasMore 由引
- `ShelfQuery` data class，`core/shelf/model/ShelfQuery.kt:9`，文件 19 行 —— 书架查询条件：关键词  状态桶  排序键  分页偏移与条数；全部带默认值，纯数据。 〔边界〕本件不做过滤、排序、分页本身，只携带条件；执行口
- `ShelfSort` enum class，`core/shelf/model/ShelfQuery.kt:18`，文件 19 行 —— 排序键封闭集合；同值次序由 ShelfSorter 以 id 升序兜底，保证结果确定可测。 *

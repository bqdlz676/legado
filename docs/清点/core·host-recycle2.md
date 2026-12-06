# core / host/recycle2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BucketSlot` data class，`core/host/recycle2/Bucket.kt:9`，文件 38 行 —— 分桶回执：落桶序号、是否超出尺寸上限。 @param index 桶序号；非法配置或负尺寸时为 -1 @param overflow 尺寸 
- `Bucket2` class，`core/host/recycle2/Bucket.kt:19`，文件 38 行 —— 按尺寸等分入桶：[0, maxSize) 均分为 bucketCount 只桶；≥ maxSize 归末桶标 overflow。 口径与兜底
- `PoolEntry` data class，`core/host/recycle2/Pool.kt:9`，文件 60 行 —— 取用回执：复用件还是新建件。 @param item 取出的对象 @param created 空池新建标 true；复用既有游离件标 fa
- `Release2Result` data class，`core/host/recycle2/Pool.kt:16`，文件 60 行 —— 还回回执：是否为重复归还；重复件丢弃不入池。 @param doubleReturn 重复归还标 true：已在池内或未发出过的件二次还回
- `Pool` class，`core/host/recycle2/Pool.kt:26`，文件 60 行 —— 泛型对象池：空池取用走工厂新建；还回入池复用。 口径与兜底： - 同一对象重复还回：第二次起标 doubleReturn 并丢弃，不重复占槽
- `RecycleStats` data class，`core/host/recycle2/RecycleStats.kt:12`，文件 56 行 —— 对象池层只读快照：取用、还回、新建、重复归还、溢出支路计数。 @param acquireCount 取用总次数 @param releas
- `RecycleStatsRecorder` class，`core/host/recycle2/RecycleStats.kt:27`，文件 56 行 —— 可变累加器：取用与还回决策点就地递增，取 [snapshot] 冻结一帧上报；本层不做回收。 *

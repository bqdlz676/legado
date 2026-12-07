FORMAT: v1.1
RECEIPT: W695 | 新建 16 | 测试 56 | 判废 0 | 对照组 0
① core/src/main/java/io/legado/app/core/host/cacheevict/CacheevictHost.kt::onDecide
② core/src/main/java/io/legado/app/core/host/cachewarm/CachewarmHost.kt::onQuery
③ core/src/main/java/io/legado/app/core/host/cachequota/CachequotaHost.kt::onRegister
④ core/src/main/java/io/legado/app/core/host/cacheledger/CacheledgerHost.kt::rate
⑤ core/src/main/java/io/legado/app/core/host/cachequota/CachequotaHost.kt::alloc
⑥ core/src/main/java/io/legado/app/core/host/cacheevict/CacheevictModel.kt::EvictStage
未验证: 编译+单测，待云端 CI
交接：四包均纯 JVM，时间走 nowMs 入参、无系统钟/随机/日志；包间互不 import；淘汰优先序 未读>已读>最近在读，配额每书保底下限，账本命中率整数百分比四舍五入；未接既有文件系统与渲染层，待主控接线与云端 CI 验。

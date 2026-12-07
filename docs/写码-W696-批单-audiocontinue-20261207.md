FORMAT: v1.1
RECEIPT: W696 | 新建 16 | 测试 47 | 判废 0 | 对照组 0
① core/src/main/java/io/legado/app/core/host/audioresume/AudioresumeHost.kt::onResume
② core/src/main/java/io/legado/app/core/host/audiobookmark/AudiobookmarkHost.kt::ingest
③ core/src/main/java/io/legado/app/core/host/audiochapter/AudiochapterHost.kt::onSplit
④ core/src/main/java/io/legado/app/core/host/audiofade/AudiofadeHost.kt::onProbe
⑤ core/src/main/java/io/legado/app/core/host/audioresume/AudioresumeStats.kt::snapshot
⑥ core/src/main/java/io/legado/app/core/host/audioresume/AudioresumeModel.kt::ResumeStage
未验证: 编译+单测，待云端 CI
交接：四包纯算法纯 JVM，时间一律 nowMs 入参、无系统钟/随机/日志/平台类型，包间互不 import；续听越界钳制、读完跳下一章，书签双键去重与临近合并留早者，章节均分余数前置，包络线性增益 0–1000 越界夹紧；未接 MediaPlayer 与既有渲染层，待主控接线与云端 CI 验。

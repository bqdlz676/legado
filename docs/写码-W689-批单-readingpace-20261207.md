FORMAT: v1.1
RECEIPT: W689 | 新建 16 | 测试 44 | 判废 0 | 对照组 0

① core/src/main/java/io/legado/app/core/host/readingquires/ReadingquiresHost.kt::state.quires（帖序列起止偏移与断开标记）
② core/src/main/java/io/legado/app/core/host/readingleaflet/ReadingleafletHost.kt::state.pages[0].tailLines（页尾留白行数）
③ core/src/main/java/io/legado/app/core/host/readingsignature/ReadingsignatureHost.kt::state.direction（翻页方向 Forward/Backward/None/Unknown）
④ core/src/main/java/io/legado/app/core/host/readingsignature/ReadingsignatureHost.kt::state.crossChapter（是否跨章，布尔）
⑤ core/src/main/java/io/legado/app/core/host/readingcolophon/ReadingcolophonHost.kt::state.avgCharsPerPage（平均每页字数，整除）
⑥ core/src/main/java/io/legado/app/core/host/readingcolophon/ReadingcolophonHost.kt::stage（四态 Ready/Degraded/Empty/Failed）

未验证: 编译+单测，待云端 CI

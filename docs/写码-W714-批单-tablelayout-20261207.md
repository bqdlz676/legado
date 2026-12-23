FORMAT: v1.1
RECEIPT: W714 | 新建 16 | 测试 58 | 判废 0 | 对照组 0

① TableglossHost.kt::onCompile — 注文折算行数向上取整(字数/每行容字)，表下剩余行数够用落 Below、不足改 Side；注号序按输入顺序从 1 连续编号，不随落位跳动
② TablewrapHost.kt::breakLines — 半角(0x20–0x7E)记 1 单位、其余全角记 2 单位贪心折行，单字超宽仍独占一行硬拆；实际行数超 maxLines 记 truncated 落 Degraded
③ TablepinHost.kt::onScroll — 纵向偏移大于 0 表头吸附、固定位置取偏移量；右缘不超过横向偏移量的非冻结列记入 slippedColumns，前 frozenCount 列冻结始终可见、不参与滑出
④ TablespanHost.kt::onExpand — 跨行跨列单元按行列区间逐格展开占位网格；同一单元被不同标签声明记冲突并留双方标签坐标，同标签重复声明不视为冲突
⑤ TableglossStats.kt::snapshot — 累计计数只读快照，Empty 基线全零；四包 Stats 同构（就地递增、snapshot 复制对外，未手写 copy/equals/hashCode）
⑥ TablespanModel.kt::TablespanStage — Ready / Degraded / Empty / Failed 四态封闭，包间互不 import，无 android./androidx./java.io./java.time./kotlinx.coroutines. 依赖

未验证: 编译+单测，待云端 CI

交接：四包纯 JVM 纯算法、无生产调用方，接线另单回扫静态引用；Host 不取系统钟（nowMs 入参）、无 IO 协程日志随机；只新增未改既有，工作区留待主控提交。

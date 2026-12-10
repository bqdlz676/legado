FORMAT: v1.1
RECEIPT: W997 | 新建 16 | 测试 73 | 判废 0 | 对照组 0
① 文件::16 个 Kotlin（12 main + 4 test），四包 papermouldform / vatscoopstep / fiberwashweight / pressboardblank
② 测试::73 条 @Test，每包 ≥14（18 / 19 / 18 / 18），覆盖正常、边界 0/1/极大/NaN、非法入参、幂等、空态、等值归属
③ 有效行::main 1040 行（每包 250–400：275 / 263 / 251 / 251），16 文件合计有效 1868 行
④ 纯净::12 个 main 文件无 android. / androidx. / java.io. / java.time. / kotlinx.coroutines 依赖，包间互不 import
⑤ 查重::四包名在 core/host 目录零命中，前缀 papermould / vatscoop / fiberwash / pressboard 均未占用，未用数字后缀
⑥ 状态::Ready（静态自检通过：括号/尾逗号/超长/花括号/行预算全 OK；编译与单测待云端 CI）
未验证: 编译+单测，待云端 CI
LINT-UNIT: PASS（16 文件 · FAIL 0 · WARN 0）

交接：
- 边界归属写死：叩解度恰在 10 / 25 / 40 / 55 时归高阶（下界含），理由是叩解度随捣打累积上升、达标即入该档，见 vatscoopstep Host 注释。
- 两套权重方案：BALANCED 5/5，GRAMMAGE_FIRST 7/3；归一化基准为零时归一值取零，避开除零；同分按样号升序兜底保证幂等。
- 六种兜底均返回确定对象：NaN 最先判，安全值回落 120 / 24 / 24，原始参数留存 rawSnapshot，单项 NaN 也按脏值兜底，直通不吐脏整数。

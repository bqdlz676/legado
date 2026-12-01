# 反思 · GlobePick 比较器可测化（D-1-R1）2026-11-30

## 1. 做了什么

把 `GlobePickContract.kt` 的 NEAREST / TOPMOST 两个内联 `compareBy` 提为 `internal` 比较器函数（`nearestComparator` / `topmostComparator`），`choose` 改调这两个函数；测试件补 4 条比较器级用例（等距双向非 0、不等距主键优先；等 rank 双向非 0、不等 rank 主键优先）。基线 HEAD `9696ee7a3385699bc77b181433668db028164224`，未 commit/push。

## 2. 踩的坑 / 教训

- 黑盒行为用例锁不住「与遍历序等价」的第二键：stdlib `minWith` 相等保留先遍历者，而索引恒等于遍历序，NEAREST 删键后结果不变。绕法是把比较器提出来独立断言 `compare` 双向符号，与遍历序解耦——后续凡「并列次序键」都应优先考虑比较器级测试，而不是再堆黑盒用例。
- 返回类型别省：`compareBy` 的类型推断在显式签名下容易踩边界；按止损口径直接写死 `Comparator<Pair<Int, GlobePickCandidate>>`，不给推断留歧义。

## 3. 我可能判断错的地方

- `internal` 在 core 测试源集可见性成立，是按 Kotlin 同模块规则推断的；真值要云端 CI 单测确认，沙箱未编译、未跑测试。
- 比较器函数挂在 `object GlobePickContract` 内（成员 internal），而非顶层函数；若验收口径要求顶层声明，需按验收反馈调整。

## 4. 遗留未决项

- 三方并列次序未写断言，已在报告「新发现问题」登记待裁。
- O-1 契约层无生产调用点、O-2 候选坐标有限性未拦截，沿用既有登记，本单未动。

## 5. 给下任的一句话提醒

复核时先 `grep -n "internal fun nearestComparator\|internal fun topmostComparator"` 确认两函数仍在、第二键 `{ it.first }` 未被删；11 条用例是否全绿以云端 CI 为准，不要照抄本反思的「PASS」措辞当测试结论。

锚点卡：docs/锚点/Q-848-WebView池上限.md
规格锚点：docs/排期-功能先行清单-2026-11-30.md:18（D23：WebView 池 max3，只动池化）
选型锚点：docs/修复-Q-848-WebView池上限.md
验收锚点：docs/验收-复核-Q848-WebView池上限.md

# 验收复核 · Q-848 WebView 池上限收到 3

被验 s_000vqdbNGIn（一次性，已死亡禁唤醒）。仅复核 `WebViewPool.kt`；Q-849 两文件不碰。证据自取。

## 一、销项（判据 | 落点 文件:行 | 结论 | 证据）

1. 常量固定 3，旧公式 max(threadCount/10,5) 不存于活代码。
   `WebViewPool.kt:38`（`CACHED_WEB_VIEW_MAX_NUM`）｜PASS｜命中 `:38 private const val ... = 3`、`:109`；`app/src` grep `threadCount / 10|max(.*threadCount` 零命中；webView 目录 `, 5)` 零命中。

2. 判定行 `idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size` 逐字未改。
   `WebViewPool.kt:109`（`release`）｜PASS｜逐字命中；`WebViewPoolReleaseContractTest.kt:31` 源码串一致，锚点未漂移。

3. 失效 kotlin.math.max import 已移除，无 max( 残留。
   `WebViewPool.kt:24-25`｜PASS｜`kotlin.math.max`/`max(` 零命中；`AppConfig` import 保留（`:67`/`:68` 仍用）。

4. 公开签名零改动；diff 只许常量与 import，不改签名/时钟/超时。
   `WebViewPool.kt:51` `acquire`、`:78` `release`；时钟 `:134/:151/:180`；超时 `:39/:40`；周期 `:178`｜PASS｜`git diff --name-only 11200831 HEAD -- app/` 空；变更提交 `927c64ea` 仅两 hunk：删 `import kotlin.math.max`、常量块改 `const ... = 3`。签名/时钟/超时/周期均不在 diff。

5. 行数 ≤600；回执 214 行与实测一致。
   `WebViewPool.kt`｜PASS｜`wc -l` = 214，≤600。

6. 域外零改动：HEAD stat 无 app/ 其他文件。
   HEAD `33aed58e`｜PASS（附观察）｜`git show --stat HEAD` 6 文件全 docs/ 与 `.icon_freeze.sha256`。观察：代码在共享提交 `927c64ea`，另含 Q-849 两文件两测试，属并行单；本单文件域 diff 干净。

7. lint 可复核。
   `data_scripts/kotlin-syntax-lint.py`｜PASS｜末行 `KOTLIN-LINT: PASS（1 个文件）`，rc=0。

## 二、改坏推演（L1）

- 常量留 `val` 或旧公式残留会引用已删 `math.max` 编译红；实测 `const`、无 `max(`、无 `threadCount/10`。
- 判定行被改则测试 `WebViewPoolReleaseContractTest.kt:31` 串锚点漂移；实测逐字一致。
- 误删 `AppConfig` import 则 `:67/:68` 编译红；实测保留。
- 5→3 二阶：满 3 后多余归还即销毁；峰值在用由 `acquire` 按需新建（`:59-63`）不查 MAX，峰值与旧版一致；短波次多 2 槽需重建，属预期代价。

## 三、L1 结论

**L1 静态验收 PASS**。七项全过、无 FAIL；签名/时钟/超时/周期零改动；lint rc=0。编译面、单测运行期、真机内存待 CI。

## 四、新发现问题

1. 后台 JS 抓取无在用并发闸：`BackstageWebView.kt:154` acquire、`:185` release，无 `Semaphore|Mutex|permits`；突发大量 JS 源时在用实例不受池上限约束，内存峰值无上限保护——**已入队**（另单评估并发额度/信号量闸）。
2. 契约测试脆弱文本锁：`WebViewPoolReleaseContractTest.kt:31` 用源码串 `substringAfter` 锁 `release` 段落，排版重构即漂移——**判废**（留待测试加固另单）。
3. 提交粒度捆绑两单：`927c64ea` 将 Q-848/Q-849 同 commit，无法单独 revert/bisect——**待裁**（总控核定提交粒度）。
4. 历史文档残留旧口径：`docs/修复-Q-844-时钟收敛二批.md:92` 仍引 `max(threadCount/10, 5)`；`docs/路线-D23-现状缺陷修复设计走查.md:39` 等走查/锚点卡记旧现状——**待裁**（另单核对文档口径）。

## 五、未验证项

- 编译面：未跑 gradle/gradlew/javac/kotlinc（禁本地编译）——**待 CI**。
- 单测运行期：未本地执行 `WebViewPoolReleaseContractTest` 等用例——**待 CI**。
- 真机/Profiler：闲置内存差值未实测 MB 量级；命中率与峰值内存——**待真机/CI 复核**。

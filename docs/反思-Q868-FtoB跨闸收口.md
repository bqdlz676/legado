# 反思-Q868-FtoB跨闸收口

1. **做了什么**：收口 `BottomWebViewDialog` 持前台许可期间经 `AnalyzeUrl` → `BackstageWebView` 进后台闸的 F→B 嵌套；前台许可推迟到后台抓取返回、展示阶段起算；新增 `CrossGateNestingContractTest` 静态契约测试。基线 HEAD `78099c10`，工作区未提交；改 1 个生产文件、新增 1 个测试文件。

2. **踩的坑 / 教训**：
   - 先核对 `git diff` 与 HEAD 的差异会混入他人未提交的 Q-858 接线，before/after 必须按「本单动手前的工作态」记，不能拿 `git diff HEAD` 当自己的改动。
   - 弹窗内 release 有两处（取消路径自归还 + teardown 配对归还），测试里 release 计数断言不能写成 1，照抄 acquire 计数会红。
   - 任务书给的 `AnalyzeUrl.kt:497/:509` 路径要先自己 grep 复核行号漂移，本单复核后仍成立。

3. **我可能判断错的地方**：
   - 选 A2（推迟 acquire）而非 A1（抓取前释放、抓取后重获），理由是状态机更简；但 bootstrap 窗口前台软顶失效是我推断的可接受代价，未经并发真机压测证实。
   - 展示期 JS 桥是否会间接触发第二处 `BackstageWebView`，静态未穷尽；§十.1 挂账待裁，不能当成已闭环。
   - 静态源码测试在 CI 工作目录下的相对路径命中情况，待首跑确认。

4. **遗留未决项**：六处裸 acquire/release 的 finally 兜底、两闸 `fair` 显式化（沿用 Q-858 挂账）；JS 桥间接链路复核；错误展示页是否需要占前台额度。

5. **给下任的一句话提醒**：接手前必须回仓库复核 `BottomWebViewDialog` 当前 acquire/release 行号与测试断言是否仍对齐；本反思里的方案选型理由是推断，别照抄结论，先读 `docs/修复-Q-868-FtoB跨闸收口.md` §三的反例自检再定。

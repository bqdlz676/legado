# 写码-W640 阅读时长纯计算件交付报告 2026-12-06
范围：纯 JVM Kotlin，只新增 12 生产件 + 3 测试件；未改删既有件、未 git 写、未本地编译、未联网。
## 生产件清单（12）
- session/SessionPage.kt：曝光页三元组（pageId/bookId/seenAtMs），纯数据载体。
- session/SessionSlice.kt：成段会话切片，序号/起止/跨度/页序。
- session/SessionTrace.kt：噪声与钳制留痕载体。
- session/SessionSplitter.kt：切分内核；间隔超阈值或换书断会话，单页噪声剔除，阈值越界钳制，空输入空表。
- fold/FoldRecord.kt：待归集记录（来源/书/起止时刻）。
- fold/DayBucket.kt：书日归集桶（日键/累计时长/来源 id 去重）。
- fold/FoldTrace.kt：负时长与偏移钳制留痕载体。
- fold/DurationFolder.kt：归集内核；跨零点按本地日界切分，同日多会话累加，负时长钳 0 留痕。
- pace/PaceSample.kt：效率样本（字数/时长）。
- pace/PaceStatus.kt：Enough / Insufficient 封闭标记。
- pace/PaceResult.kt：速率 + 汇总量 + 样本数 + 状态。
- pace/PaceEstimator.kt：估算内核；缺字数/零分钟返 0 不除零，样本不足给标记不假值。
## 规则口径
- 会话：相邻页间隔 ≤ 阈值且同书并入一段；间隔 > 阈值或换书另起；阈值钳到 30s–6h；单页跨度 < 噪声阈值（钳到 0–60s）判点击噪声剔除；负时刻剔除留痕。
- 归集：按「书 + 本地自然日」双维分组；跨零点首末段 + 中间整日分别落桶；同日多段累加；负时长钳 0 不进桶并留痕；偏移秒数越界钳制留痕；日键纯算术公历换算，不引 java.time。
- 效率：字数为负或缺字数、时长非正的样本先排除；有效样本 < 2 判 Insufficient、速率 0；字数 0 或分钟 0 返 0.0，绝不除零。
- 时间口径：全部时刻由入参字段传入，本层不读系统钟、不引时钟库、无线程/随机/日志/IO。
## 测试条数（org.junit，禁 kotlin.test）
- SessionTest.kt 24 断言：空表、合并、断会话、换书、噪声留痕、双阈值钳制、负时刻、乱序归并、多页保留。
- FoldTest.kt 23 断言：空表、同日累加、跨零点两份、跨两日三段、负时长留痕、异书分桶、偏移钳制、日键换算、来源去重、零时长。
- PaceTest.kt 25 断言：空/单样本不足、双样本成速、零字数返 0、零时长/负字数/负时长排除、汇总口径、排除后成速。
## 未验证项
编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与断言期望值待 CI 轮验；本层尚无生产调用方。
## DUP
- 无同名符号撞 FQN：12 个生产符号在 core/src/main 检索零命中，未产生跨包同名隔离行。
RECEIPT: W640 | 新建 15 | 测试 72 断言 | 判废 0 | 对照组 0
RECEIPT: 适用条款 core 零平台依赖、时间入参化、只新增不改既有、禁本地编译禁联网
CI: 未跑云端 CI；本地未编译；纯度机检 readingtime 子目录 12 个 .kt 无 android/androidx/ui 反向依赖。
OUT: main 落 core/src/main/java/io/legado/app/core/readingtime/{session,fold,pace}/；test 落 core/src/test/java/io/legado/app/core/readingtime/。

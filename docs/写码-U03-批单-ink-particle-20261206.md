# U03 墨爆粒子引擎 交付报告（2026-12-06）

范围：仅新增 `ui2/fx/` 主代码与对应单测；未改既有文件、未 git 写、未本地编译、未联网。

## 一、12 件清单与行数（主代码合计 688 行）

包 A `particle`（纯 Kotlin，零 Compose）：Particle.kt 35；ParticlePool.kt 70（环形复用，满槽牺牲最老计 overflow）；ParticleEmitter.kt 115（seed 哈希定向，dt 积分）；ParticleStats.kt 49（emitted/recycled/overflow monoid）。

包 B `budget`（纯 Kotlin）：FrameBudget.kt 30（OK/Tight/Over 评级）；BudgetGuard.kt 86（连续 3 帧 Over 降档，2 秒回升，allowance≥1）；DegradeLadder.kt 56（四级阶梯，底层留残留）；FrameClock.kt 18（唯一读墙钟处，供假时钟注入）。

包 C `render`（Compose，仅 foundation/ui/graphics/runtime）：InkSplatCanvas.kt 83（逐粒子圆+拖尾，取色 particleInk/particleGold）；InkBloom.kt 43（两层径向渐变光晕）；SplatResidue.kt 50（静态墨点兜底不空）；FxPreview.kt 53（绢帛墨金/青瓷夜雨/宣纸素白三套 Preview）。

## 二、粒子生命周期一句话

爆发入环 → dt 积分（重力 0.6·dt、阻尼按 60fps 基准折算）→ 寿命耗尽回收槽位复用；满槽覆写最老粒子并计 overflow。

## 三、预算与四级降级逐条

- 预算：窗口平均帧耗时；连续 3 帧 Over 从 particleBudget 降到 particleBudgetLowEnd；保持 2000ms 后回升；allowance 恒 ≥1。
- ① 全粒子+辉光；② 减半粒子+辉光；③ 四分之一粒子+去辉光；④ 静态墨点残留（≥4 点）；每一级都有画面。

## 四、测试条数（org.junit，禁 kotlin.test）

ParticleEmitterTest 15 条（同 seed 同轨迹、异 seed 异布局、寿命衰减、回收后 alive=false、容量边界、dt=0 不动等）；BudgetGuardTest 13 条（3 帧 Over 降档、2 秒回升、allowance 非零、假时钟注入等）；DegradeLadderTest 13 条（四级单调、越界收敛、残留非空、Stats.merge 结合律/单位元/求和）。

## 五、未验证项

真机/高刷屏实际帧率与掉帧表现未验（禁本地编译、未出包，仅静态自检）；暗/亮底纸肉眼对比未走预览实机核验。

## RECEIPT
- HEAD commit：未提交（禁 git 写，新增文件留工作区）。
- CI：未触发（未 push，无云端构建与单测结果）。
- APK：无（未出包，不交付不完善包）。

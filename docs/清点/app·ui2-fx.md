# app / ui2/fx 类清单（机检）

类 9 个，跨文件 8 个，其中简单类名在他处另有同名 1 个。

- `BudgetGuard` class，`ui2/fx/budget/BudgetGuard.kt:15`，文件 87 行 ⚠同名2处 —— 帧预算守卫：滑动窗口统计帧耗时，按连续超支触发粒子预算降档，稳住后再回升。 降档规则： - 连续 [OVER_STREAK] 帧评级为 Ov
- `DegradeLadder` object，`ui2/fx/budget/DegradeLadder.kt:14`，文件 57 行 —— 画质降级阶梯：固定四级，逐级减粒子、退辉光，最底层仍保留静态墨点残留。 每一级都必须有画面，不允许出现空白态： - [LEVEL_FULL]
- `FrameBudget` data class，`ui2/fx/budget/FrameBudget.kt:9`，文件 31 行 —— 单帧耗时预算：目标帧时长与滑动窗口长度。纯数值，可单测。 @property targetMs 目标帧时长（ms），默认 60fps 一帧 
- `FrameClock` interface，`ui2/fx/budget/FrameClock.kt:9`，文件 19 行 —— 帧时钟抽象：唯一允许读取墙钟时间的入口。 生产用 [SystemFrameClock]；测试注入假时钟即可快进  回拨，不依赖真实休眠。 业
- `SystemFrameClock` object，`ui2/fx/budget/FrameClock.kt:16`，文件 19 行 —— 生产默认时钟：本模块内唯一读取系统墙钟的位置。 *
- `Particle` data class，`ui2/fx/particle/Particle.kt:15`，文件 36 行 —— 单粒墨爆粒子：纯数值快照，不含渲染、不含随机源，可在纯 JVM 单测中复算。 @property x 当前横坐标（px，相对爆发点坐标系）。
- `ParticleEmitter` class，`ui2/fx/particle/ParticleEmitter.kt:19`，文件 116 行 —— 墨爆粒子发射器：纯 Kotlin 物理积分，零 Compose 依赖，可在纯 JVM 单测复算。 物理约定（全部与帧率无关，以秒为 dt 积
- `ParticlePool` class，`ui2/fx/particle/ParticlePool.kt:11`，文件 71 行 —— 粒子环形缓冲复用池：固定容量，槽位循环覆写，不随爆发次数分配新对象。 容量满时牺牲最老粒子并累计 overflow，保证新爆发不丢帧—— 宁
- `ParticleStats` class，`ui2/fx/particle/ParticleStats.kt:13`，文件 50 行 —— 粒子计数的可合并单态（monoid）：emitted 爆发发放数  recycled 寿命回收数  overflow 满槽牺牲数。 代数性质

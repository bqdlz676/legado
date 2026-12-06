# core / host/inkparticle 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkParticleHost` class，`core/host/inkparticle/InkParticleHost.kt:27`，文件 274 行 —— 墨爆粒子状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 预算按帧率分档：fps ≥55 用 target、30–5
- `InkQuality` enum class，`core/host/inkparticle/InkParticleModel.kt:12`，文件 106 行 —— 三段画质（判据③）：LOW 系数 0.5  MID 0.75  HIGH 1.0。 *
- `InkFpsTier` enum class，`core/host/inkparticle/InkParticleModel.kt:24`，文件 106 行 —— 帧率分档（判据①）：≥55 满预算  30–55 七成  <30 四成。 *
- `ParticleBudget` data class，`core/host/inkparticle/InkParticleModel.kt:42`，文件 106 行 —— 粒子预算快照（不可变，外部只读）。 @property target 满帧目标粒子数，默认 600（保守口径，接线侧不应在外部另立数值）。 
- `InkState` data class，`core/host/inkparticle/InkParticleModel.kt:56`，文件 106 行 —— 墨爆粒子状态快照（不可变，外部只读）。 @property budget 当前帧预算与已用量。 @property emitted 跨帧累计
- `InkParticleEvent` sealed interface，`core/host/inkparticle/InkParticleModel.kt:64`，文件 106 行 —— 事件封闭集合：粒子侧发动作，预算与丢弃规则收口在 [InkParticleHost]。 *
- `InkMark` enum class，`core/host/inkparticle/InkParticleModel.kt:79`，文件 106 行 —— 本包内收口标记：常规接受  非法画质  超预算丢弃  自动降档  帧率档位切换  空态拒入。 *
- `InkStage` enum class，`core/host/inkparticle/InkParticleModel.kt:100`，文件 106 行 —— 宿主四态：Ready  Degraded（有降档或丢弃） Empty（未开始帧） Failed（携带 reason）。 *
- `InkParticleStats` data class，`core/host/inkparticle/InkParticleStats.kt:12`，文件 38 行 —— 墨爆粒子统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数

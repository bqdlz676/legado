# 修红 · ParticleEmitterTest 两条断言（2026-12-08）

## 锚点

- ① 任务首行：修复 `ParticleEmitterTest` 两条失败断言（重力下落、不同 seed 布局），判定算法缺陷还是测试写错，做最小修复。
- ② 绝对路径：`/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`；锚点基线 `6fe1ae0`，当前 HEAD `e468c041`（`6fe1ae0` 为其祖先合并提交）。
- ③ 第一步命令：`cd /home/user/Doubao/chats/38454122521460994/legado && git ls-files | grep -i ParticleEmitter`（实测仓库 `.git/index.lock` 被其他在跑进程持有，改用 Glob/Grep 定位，未抢锁、未删锁）。

## 失败原文（run 47780045387 / job 146501547543）

- `gravity pulls particles downward over steps FAILED` — `AssertionError at ParticleEmitterTest.kt:67`
- `different seed produces different particle layout FAILED` — `AssertionError at ParticleEmitterTest.kt:28`

只读核对结论先行采用（`docs/红账-阈值核对-20261208.md` #3/#4），未另起判定。

## 断言比较式与判定证据

### 1. 不同 seed 布局（现 :23-31，原失败 :28）

- 原断言：`fa.zip(sb).any { (a, b) -> a.x != b.x || a.y != b.y }`；无数值容差，行为谓词——seed=1 与 seed=2 快照至少一对粒子 x 或 y 不等。
- 实际比较：两团 `burst(100f, 100f, 10, seed=1/2)`，快照在 `step()` 之前取（:26-27）。
- 证据：爆发起点由调用方给定、两团同点 `(100,100)`（`ParticleEmitter.kt:44-46`）；未积分时 x/y 恒为起点，逐粒全同；seed 经 `hash01` 派生的是角度/速度/寿命/尺寸（`ParticleEmitter.kt:40-43`），与位置初值无关。实现契约只承诺同种子可复现（`ParticleEmitter.kt:30`），未违约。
- 判定：**断言对象写错**，不是 seed 未参与初始化。改为比较速度场 `vx/vy`。
- 静态回证：按 `hash01` 位运算镜像复算 seed 1 vs 2，10 对粒子 vx/vy 全部不同（Python 算术模拟，未本地编译）。

### 2. 重力下落（现 :64-86，原失败 :67）

- 原断言：`assertTrue(after > before)`；行为谓词——120 步 × dt=0.016s（≈1.92s）后 y 总和大于步前。
- 实际比较：`sumOf { y }` 前后两个标量；方向上假定净位移向下。
- 证据：坐标系 y 向下为正（`Particle.kt:7`），重力递推 `nextVy = (p.vy + 0.6·dt)·damp`、`y = p.y + p.vy·dt`（`ParticleEmitter.kt:76-80`，常量 `:100-101`），方向与注释一致，**不是重力符号反了，也不是坐标轴约定冲突**。寿命 0.5–1.2s（`ParticleEmitter.kt:42`）；120 步≈1.92s 越过寿命上限，样本在 31–75 步内陆续回收，步后快照为空、`sumOf`=0，`0 > 800` 必假。叠加第二重问题：初速 60–220px/s（`:41`）远大于重力终端量级，净位移方向随种子初速符号抛硬币，黑盒位置和断言本身不稳定。
- 判定：**步数超寿命 + 断言口径耦合**，实现无缺陷。改为最短寿命窗口内（20×0.016=0.32s < 0.5s，不触发回收）的白盒递推核对：`q.vy == (p.vy + 0.6·dt)·damp`、`q.y == p.y + p.vy·dt`，浮点容差 `1e-4f`；并逐步核对在册数量不变。
- 静态回证：seed=13 的 16 粒最短寿命 0.513s > 0.32s 窗口；递推式与实现逐行同序运算，同精度下误差在容差内。

## 改动清单

- `app/src/test/java/io/legado/app/ui2/fx/ParticleEmitterTest.kt`（唯一改动文件，1/2 上限内）：
  - 两条断言按上述口径重写（逻辑在上一轮提交 `e468c041` 已落地，本单复核其正确性并补注释回源行号）。
  - 注释补证据行：`:28-29` 引 `ParticleEmitter.kt:44-46 / 40-43`；`:65-69` 引 `ParticleEmitter.kt:41 / 42 / 76-80 / 100-101`、`Particle.kt:7`。
- 实现层 `ParticleEmitter.kt` / `Particle.kt` / `ParticlePool.kt` **未改**。
- 未 `@Ignore`、未删用例、未放宽到永真；未提交、未推送、未本地编译。

## 二阶与边界排查

- 同包其他测试（`BudgetGuardTest`、`DegradeLadderTest`）不引用粒子位置/重力口径。
- `SplashChoreographyTest.kt:54` 的 gravity 断言属欢迎页自有引擎，与 `ParticleEmitter` 无耦合，未动。
- 全测试目录 grep `sumOf|gravity|ParticleEmitter`，无残留旧口径断言。

## 未验证项

- 未跑云端 CI / 本地单测（环境约束禁本地编译）；两条断言的实测通过状态无回证，判定基于静态读码 + `hash01` 算术镜像复算。
- 真机（荣耀 WIN）墨爆粒子观感、坠落先慢后快档位未验。
- seed=1/2 速度场差异为当前 32 位哈希下的实测复算；哈希若日后改算法，本断言需同步复核。
- 仓库另有约 160 个他人未提交文件，本单未 `git add -A`、未触碰目标外文件。

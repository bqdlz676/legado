# 写码 · chronicle 消息卦条连续推进与高亮过渡（2026-12-02，A 段写码期）

- 规格：`docs/落文-规格切片/切片-27-国学宇宙观层.md`（冲突 13 :199、冲突 14 :205、§4.2 :286、§4.4 :337–344、§7.3.2 :565、C-09 :830、C-16 :872、§4.6 :374/:379）
- 参照只读：`core/src/main/java/io/legado/app/core/chronicle/GanzhiCosmo.kt`（卦名 / 爻位口径，未改）
- 段位：A 段写码期；纯 JVM 内核件，不编译、不跑单测、不挂 CI。

## 交付

### 文件清单

- `core/src/main/java/io/legado/app/core/chronicle/GuaStripPlanner.kt`（358 行）：十二消息卦条连续刻度契约 + 纯函数门面；输入直射点纬度 / 国学模式 / 条几何 / 过渡带宽，输出条位置、主次卦位与线性权重、过渡带标记、失效态结论。
- `core/src/test/java/io/legado/app/core/chronicle/GuaStripPlannerTest.kt`（296 行，24 个 `@Test`）：卦名 / 条位置（1e-6 容差）/ 主次权重 / 过渡带宽 / 失效态枚举 / 卦序稳定序逐例断言。
- 合计 654 行（预算：主件 280–450、单测 200–350、硬顶 900）。

### W19 撞车三查结论

- 符号名 `GuaStrip` / `Taiji` / `Hexagram` / `MessageGua`：`core`、`app` 主源码 0 命中。
- 近义名「卦条」：仅 `app/.../closure/DeityClosure.kt:11/:112` 把卦条作为五帝五神定位键引用，无刻度实现；「消息卦」：仅 `GanzhiCosmo.kt` 离散查表件。
- 目录列举：`core/chronicle/` 既有 10 件，无卦条规划件；`core/sky`、`core/layers` 无同名同义件。
- 裁决：不等价，可落码。W22 冲突矩阵——`GanzhiCosmo` 按公历月日离散查表（半开区间归属），本件按直射点纬度连续求刻度与权重；`DeityClosure` 是神仙映射入口。本件不改既有三件。

### 映射表（纬度 → 卦位 / 带宽 / 权重 / 位置 / 失效）

口径常量：回归线 ε = 23.44°（切片 :374 `declinationDeg` 公式 23.44°）；相位 p = (δ + ε)/(2ε)，夹取后落 [0,1]，冬至端 0、夏至端 1（切片 :379 `yinYangPhase` 0..1 同轴向）。

| 卦序位 | 卦名 | p 区间 | δ 区间（度） | 爻位（自下而上） | 阳爻数 |
|---|---|---|---|---|---|
| 0 | 复 | [0, 1/6) | [−23.44, −15.6267) | 阳隐隐隐隐隐 | 1 |
| 1 | 临 | [1/6, 2/6) | [−15.6267, −7.8133) | 阳阳隐隐隐隐 | 2 |
| 2 | 泰 | [2/6, 3/6) | [−7.8133, 0) | 阳阳阳隐隐隐 | 3 |
| 3 | 大壮 | [3/6, 4/6) | [0, 7.8133) | 阳阳阳阳隐隐 | 4 |
| 4 | 夬 | [4/6, 5/6) | [7.8133, 15.6267) | 阳阳阳阳阳阴 | 5 |
| 5 | 乾 | [5/6, 1] | [15.6267, 23.44] | 阳阳阳阳阳阳 | 6 |
| 6–11 | 姤 / 遁 / 否 / 观 / 剥 / 坤 | — | 纬度代理不可达 | 与 `GanzhiCosmo` 表同爻位 | 5/4/3/2/1/0 |

- 降段六卦兜底理由：单一赤纬值不能区分一年中的升段 / 降段（同一纬度对应冬夏两程）；年相方向归 `CosmoState` 派生另单注入，本件保留全表与循环次卦位，不臆配降段当令卦（C3 兜底，不降级不砍表）。
- 卦序出处：切片 C-09 :830；爻位 / 阳爻数口径对齐 `GanzhiCosmo.kt:242–255`（只读参照，未抄其公历区间）。

过渡带宽：默认 0.5 卦位宽（兜底——切片未给带宽数值，取半卦位使核心区主卦独占高亮）；入参 band 夹取 [0,1]，band=0 硬切无过渡，band>1 夹取到 1 并在 `note` 留痕。半带宽 h = band/2；卦位内局部坐标 local = p×6 − i。

权重公式（线性过渡，主次权重和恒为 1）：

- 核心区 local ∈ [h, 1−h)：wMain = 1，wSec = 0，次卦取后一卦备查。
- 左过渡带 local < h：wMain = local/h，wSec = 1 − local/h，次卦 = 前一卦（环序）。
- 右过渡带 local > 1−h：wMain = (1−local)/h，wSec = 1 − (1−local)/h，次卦 = 后一卦（环序）。
- 权重关闭（`weightsEnabled=false`）：主卦独占，不标过渡带。

条位置换算：`stripPosition = p`（归一化 0..1，与几何无关）；`trackOffset = padding + stripPosition × (stripLength − 2×padding)`（条长单位）。

零残留 / 失效条件（sealed 分支，禁 null、禁抛异常）：

- 非国学模式 → `NOT_GUOXUE`：不出任何卦位与权重（冲突 13 :199/:575，切回地图模式卦条全摘）。
- 纬度非有限值（NaN / 无穷）→ `INVALID_INPUT`，不就近取 0。
- 几何不可用（条长 ≤0、内边距 <0、内轨长 ≤0）→ `INVALID_GEOMETRY`。
- 纬度越界（|δ|>ε）：不失效，夹取到 ±ε 内，`clamped=true` 并在 `note` 留痕，不改判卦位。
- 过渡带宽非有限值 → `INVALID_INPUT`；带宽越界夹取留痕。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/chronicle/GuaStripPlanner.kt core/src/test/java/io/legado/app/core/chronicle/GuaStripPlannerTest.kt` 末行原文：`KOTLIN-LINT: PASS（2 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：539 个 .kt 无平台/androidx 与 ui 反向依赖`

## 未验证项与交接

- 单测未本地执行（禁本地编译 / 跑测），真值待云端 CI；24 例断言按生产件 KDoc 口径逐条可失败。
- 降段六卦（姤遁否观剥坤）当令归属：待上游年相方向（升 / 降程）注入后接线；本件环序次卦位已留好，不猜降段。
- 过渡带宽默认 0.5 卦位宽为兜底值，切片未给数值；观感节奏待 B 段真机 / bench 回填（P3 动效口径另单）。
- 本件不出色值、不出动效时长、不读时钟 / 网络 / 文件；色 token 名与绘制归表现层另单。
- 指纹留痕：`机制-子代理必读` / `验收代理必读` / `文档子代理必读` / `规范-工作模范样板` 四件工作区 sha256 前 12 位与派单一致；`机制-总控必读` HEAD 版哈希与派单一致（工作区存在 53 行本地段位补丁，git 未列入待提交）。

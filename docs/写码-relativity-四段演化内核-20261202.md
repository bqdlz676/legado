# 写码-相对论四段演化内核-20261202（W24 交互内核 · 纯 JVM）

> 本段为 A 段写码期：不跑本地编译、不做 git 写操作；质量靠单测 + 纯函数 + sealed 边界钉在代码结构里。
> 数据层 R1 已交付（提交 693b96c3），本件只做交互内核：四段状态机、双钟漂移、实验室曲线、端点锚校验。
> 不写 UI、不碰 Android / Compose / 传感器 / 网络 / 系统时钟；时间一律由调用方传 `utcMillis`。

## §交付

本单在 `core/src/main/java/io/legado/app/core/relativity/` 新增四个主件，对应 test 目录新增一个单测；既有数据文件只读未改，未碰 `app/src/main`、未碰 `ui/`。

1. `core/src/main/java/io/legado/app/core/relativity/RelativityStageDirector.kt`（227 行）
   - 意图：四段演化状态机 + 帧产物。`Stage ∈ {GROUND, ORBITAL_SPEED, POTENTIAL, NET}`，`advance()` / `retreat()` 纯函数推进回退，端点钳制；每段出一帧 `StageFrame{stageIndex, titleKey, valueUsPerDay, deltaFromPrevUsPerDay, explainKey, anchoredSatelliteId, missing}`。
   - 数值红线：帧内 μs/日 全部取自传入的 `SatelliteClock`（satellites.json 的 clock 四值），内核不内置物理公式、不重算第二套数；唯一纯计算是「本段值 − 上段值」的相邻差。
   - 符号：
     - `SatelliteClock`：`refSrUsPerDay` / `refGrUsPerDay` / `refNetUsPerDay` / `refEccTermUsPerDay`，逐字段对应 clock 块。
     - `Stage`：四段枚举，`titleKey` / `explainKey` 为 i18n 文案键，不带展示句。
     - `StageFrame`：单帧产物；`missing=true` 为缺数据兜底帧。
     - `DirectorState`：不可变状态载体（卫星 id + clock + 当前段下标）。
     - `initial` / `advance` / `retreat` / `frame` / `frames`：状态机入口；`verifySelfConsistency`：SR+GR+偏心项 ≈ net 自洽校验，阈值 0.1%（净差近零并走 0.01 μs/日 绝对残差兜底）。
   - 边界分支：段下标越界回落地面段；clock 为 null 出兜底帧（数值置零、`missing=true`），不抛空指针。

2. `core/src/main/java/io/legado/app/core/relativity/ClockPairDrift.kt`（134 行）
   - 意图：双钟累计漂移序列。给定 `utcMillis` 区间与 tick，产出地面手机钟 / 卫星钟两条累计漂移序列（μs）。
   - 两路严格隔离：卫星钟一路只按净日差随时间累计；手机晶振一路只按可选 `phonePpm` 随时间累计，单独成列，**不与相对论项相加**；地面参考钟本身相对论偏移为 0，故地面钟累计漂移等于晶振一路。
   - 符号：`ClockPairDriftRequest`（起点 / 终点 / 步长 / 净日差 / 可选 ppm）、`DriftSample`（elapsedMillis + 三路漂移）、`DriftSeries`（样本表 + 末点两路偏移 + 肉眼可辨判定）、`NAKED_EYE_THRESHOLD_US=1000`（1 ms，UI 判定常数，非物理常数）。
   - 边界分支：终点早于起点、步长非正 → 空序列零值兜底；非有限净日差 / ppm 按 0 收敛，不出 NaN 样本。

3. `core/src/main/java/io/legado/app/core/relativity/RelativityLabCurve.kt`（130 行）
   - 意图：消费 lab.json 96 点扫描。`netAt(altitudeKm)` 查表 + 线性插值；`speedRatioAt(altitudeKm)` 取 v/c 线性插值；`criticalAltitudeKm()` 二分复现 net=0 临界高度。
   - 数值红线：只对数据包已给扫描点做插值，不内置 GM / R⊕ / c 等物理常数、不重算第二套曲线。
   - 插值口径：端点外按端点值钳制不外推；临界高度先在净差符号翻转相邻点二分缩窄括号，再用括号附近三点局部二次拟合求精（440 km 采样间距下纯线性弦有约 3.3 km 弦误差，二次拟合压到 1 km 内；二次退化回退线性弦根）。
   - 边界分支：点数 <2 或表内无符号翻转 → 返回 `Double.NaN` 兜底，不抛异常。

4. `core/src/main/java/io/legado/app/core/relativity/LabAnchors.kt`（109 行）
   - 意图：ISS(400 km) / GPS(20200 km) / GEO(35786 km) 三档跨文件逐位一致性校验。satellites.json 装载记录的高度与 clock 四值，必须与 lab.json anchors 块对齐。
   - 符号：`AnchorSatelliteRecord`（实测值）、`LabAnchorExpectation`（期望值）、`AnchorCheck` sealed 三态 `Match` / `Mismatch`（写明分歧字段）/ `Missing`（记录缺失）；`TIER_IDS` 三档次序。
   - 边界分支：期望档缺失落 `Mismatch` 说明；记录缺失落 `Missing`；不一致不静默放过。

5. `core/src/test/java/io/legado/app/core/relativity/RelativityKernelTest.kt`（287 行，17 个 `@Test`）
   - 覆盖：四段推进 / 回退与端点钳制；帧值取自输入而非重算；自洽通过与不通过；缺卫星兜底帧；GPS 一日 ≈38.45 μs、ISS 一日 ≈−24.72 μs；序列单调；phonePpm 与相对论项分离（卫星序列不受 ppm 影响、晶振一路 20 ppm×86400 s=1.728e6 μs）；一日偏移低于肉眼阈值判不可见；非法区间 / 步长空序列；锚点高度插值逐位一致；端点外钳制；临界高度 <1 km；速度比随高度递减；锚点全 Match / 分歧 Mismatch / 缺失 Missing。

## §锚点（数据回源，不复制第二份数值）

- 四段讲法：`app/src/main/assets/topics/relativity/derivation.json`（stages[] 四段，示范星 GPS）。
- 钟差四值：`satellites.json` 六颗星 `clock.refSrUsPerDay / refGrUsPerDay / refNetUsPerDay / refEccTermUsPerDay`。
- 扫描曲线与端点锚：`lab.json`（96 点 `points[]`、`criticalPoint.altitudeKm=3189.069`、`anchors` 三档）。
- 晶振隔离与可辨性口径：`observer_runtime.json`（phoneClock.phoneDriftNote、measurable）。
- 实测量级回源：ISS / 天宫净 −24.7209 / −24.8462 μs/日；GPS +38.4521；伽利略 +40.660；GEO/IGSO +46.4462；临界高度解析解 h=R⊕/2≈3189.068 km。

## §兜底与交接

### 兜底口径（规格覆盖不到处的迂回方案，不留空白态 / 不崩溃）

- 卫星 id 在数据包查不到、clock 为 null：director 出 `missing=true` 兜底帧，数值置零；上层走「待补数据」分支，不伪装实测读数。
- 漂移区间非法（终点 ≤ 起点、步长 ≤0）：空序列 + 零值 + 不可见判定；非有限输入按 0 收敛。
- 曲线表内无符号翻转、点数不足：临界高度返回 `NaN`，由上层回退到端点锚展示，不抛异常。
- 锚点对不上：`Mismatch` 逐条列期望 / 实测分歧字段；记录缺失 `Missing`；绝不静默放过。

### UI 层接线契约（红线）

- UI 层只做：**点击命中卫星 → 调 director → 播帧**。四段帧由 `RelativityStageDirector` 产出，双钟序列由 `ClockPairDrift` 产出，曲线取值由 `RelativityLabCurve` 产出，锚校验由 `LabAnchors` 产出。
- **不许在 UI 里再算物理**：不在界面层重算 SR / GR / net、不另存一套钟差数、不把手机晶振 ppm 混进相对论数值；三处视角（3D 地球仪 / 2D 地图 / 第一人称天球）同一份内核与同一份数据。
- 文案只取帧上的 `titleKey` / `explainKey`，展示句归 i18n 层；内核不内置中文展示句。

### 依赖边界

- 本件不重造观测者：`core/observer/` 的 Observer + 四套投影在并行落，相对论天球落位（az/el）由该件消费；本件不引用其在飞类型，避免在飞期绑死。若观测者件尚未落好，本件接口已按「值类型传入 heading/pitch、产出 az/el」的约定预留，后续接线只做数据搬运。
- 接线层（app 侧，可碰 gson / json-path）负责把 assets JSON 解析成上述 DTO 再注入；core 不读盘、不解析 JSON。

## §自检

机检一：`python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/relativity/*.kt core/src/test/java/io/legado/app/core/relativity/*.kt`

```
KOTLIN-LINT: PASS（5 个文件）
```

机检二：`python3 data_scripts/check-core-purity.py`（全量 core）

```
✓ core 纯净：643 个 .kt 无平台/androidx 与 ui 反向依赖
```

机检三：`python3 data_scripts/check-zero-residue.py`

```
ZERO-RESIDUE: PASS（内核 331 / 候选 6 / 缺退出 0）
```

## §未验证项

- 未本地编译（铁律：禁跑 gradlew / gradle / javac / kotlinc）；单测执行留 B 段云端 CI，本件不声称单测已绿。
- 单测为 hermetic 内嵌夹具，未在测试期直接读取 assets 下 JSON；夹具数值回源 lab.json / satellites.json，临界高度与漂移量级已用 Python 等价模拟复核（根差 0.303 km、GPS 38.4521 μs、ISS −24.7209 μs、ppm 20 → 1.728e6 μs）。
- 观测者件（az/el 天球落位）与本件的运行期接线尚未打通；待该件落好后做跨件联调。
- 离线根数时效（7 天可用 / 30 天降置信）属数据侧策略，本件不重复实现。

# 写码 W-382 · 批单一单三包（书架支撑状态机）落单报告

## 1. 任务与范围

- 派单：`docs/派单-W382-批单-书架三机-20261205.md`；分支 `wip/q549-q553-20261129`。
- 范围：新建三包 12 文件，纯 JVM（仅 kotlin 标准库 / kotlin.math 口径内），三包互不 import，各自 Model 与 Mark 枚举包内声明，不抽公共基类。
- 白名单落点：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfgroup/`：`ShelfGroupModel.kt`、`ShelfGroupHost.kt`、`ShelfGroupStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/shelfgroup/ShelfGroupHostTest.kt`
  - 包 B `core/src/main/java/io/legado/app/core/host/shelfsort/`：`ShelfSortModel.kt`、`ShelfSortHost.kt`、`ShelfSortStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/shelfsort/ShelfSortHostTest.kt`
  - 包 C `core/src/main/java/io/legado/app/core/host/shelfdrop/`：`ShelfDropModel.kt`、`ShelfDropHost.kt`、`ShelfDropStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/shelfdrop/ShelfDropHostTest.kt`
- 交付口径：只产 HostState / HostAction 式状态与事件，视觉侧消费；自带 Ready / Degraded / Empty / Failed（浮层为 Ready / Empty / Failed）兜底，不写渲染。
- 未碰避让清单：`core/host/layertoggle/`、`dynastyslider/`、`volumetristate/`、`search*/`、`toc*/`、`bookmark*/`、`read*/`，以及工作区已改的 `.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、`docs/*` 既有改动。

## 2. 三包契约（判据编号 ↔ 落点 `文件:行`）

### 包 A · shelfgroup

| 判据 | 生产落点 | 测试落点 |
| --- | --- | --- |
| §2.1 四键位；SwitchKind 重算；派生组按标题字典序；CUSTOM 按输入序 | `ShelfGroupHost.kt:118` onSwitchKind；`:198` keyOf；`:233` buildSnapshot | `ShelfGroupHostTest.kt:48` 分类字典序；`:65` 作者分桶；`:79` 阅读状态单桶；`:90` 自定义输入序 |
| §2.2 category/author 为 null 落兜底组，不丢书、不抛异常 | `ShelfGroupHost.kt:198` keyOf；`:207` isMissing | `:108` null category 落未分类；`:123` null author 落佚名 |
| §2.3 空组隐藏；collapsed 只存显式折叠 id | `ShelfGroupHost.kt:233` buildSnapshot（仅非空组入快照）；`:125` onCollapse；`:137` onExpand | `:133` 空组不出现；`:143` 折叠集合与展开移除 |
| §2.4 MoveBook 越界 INVALID 不动；自定义成功双列表更新 | `ShelfGroupHost.kt:144` onMoveBook | `:156` 不存在组驳回；`:171` 原组移除、新组加入 |
| §2.5 Ready / Degraded / Empty / Failed 四态显式 | `ShelfGroupHost.kt:16` GroupHostState；`:177` rebuild | `:188` 零书 Empty；`:197` DataMissing Failed；`:206` Degraded / Ready 分流 |
| §2.6 Reset 回分类无折叠；重复事件幂等；统计对账 | `ShelfGroupHost.kt:161` onReset | `:215` Reset 复原；`:229` 重复折叠幂等；`:240` 事件 / 非法计数 |

### 包 B · shelfsort

| 判据 | 生产落点 | 测试落点 |
| --- | --- | --- |
| §3.1 四键位：书名 code point 逐字 / 最近阅读默认降序 / 进度 / 体积 | `ShelfSortHost.kt:195` comparatorFor；`:213` compareCodePoints | `:53` 书名码点序；`:61` 最近阅读降序；`:82` 进度升序；`:94` 体积升序 |
| §3.2 缺失字段排末尾、不论升降序、不参与比较；计入 missing | `ShelfSortHost.kt:178` hasValue；`:185` sortBooks（先分区再排序） | `:102` 降序下缺失仍末尾；`:110` 进度/体积缺失末尾并计 missing |
| §3.3 稳定排序：等值保持输入序（原下标次序键） | `ShelfSortHost.kt:185` sortBooks（`thenBy { it.index }`） | `:124` 同名等值保持输入序 |
| §3.4 progress 越界钳到 [0,1]，mark=CLAMPED，不滤掉 | `ShelfSortHost.kt:204` clampedProgress；`:162` rebuild | `:136` 越界钳制、保留记录、钳制条数 |
| §3.5 ToggleOrder 只翻方向不改键；Reset 回 NAME+ASC | `ShelfSortHost.kt:132` onToggleOrder；`:140` onReset | `:70` 翻方向保键位；`:152` Reset 复原 |
| §3.6 Ready / Degraded / Empty / Failed 四态 | `ShelfSortHost.kt:15` SortHostState；`:162` rebuild | `:164` 零书 Empty；`:172` Failed；`:181` Degraded / Ready；`:192` missing 对账；`:203` Failed 终端拦截 |

### 包 C · shelfdrop

| 判据 | 生产落点 | 测试落点 |
| --- | --- | --- |
| §4.1 Open 置展开并记 anchorY；Close 只清展开、保留 selected | `ShelfDropHost.kt:95` onOpen；`:111` onClose | `:33` Open 锚点与条目；`:44` Close 保勾选 |
| §4.2 多选上限 8：超限拒绝本次勾选，selected 不变，mark=REJECTED | `ShelfDropHost.kt:117` onToggleItem（`maxSelection=8`） | `:108` 第 9 次勾选被拒，集合保持 8 条 |
| §4.3 SelectAll 只收 enabled；Clear 清空 | `ShelfDropHost.kt:157` onSelectAll；`:164` onClear | `:67` 全选排除禁选；`:79` Clear 清空 |
| §4.4 命中禁用项不动作，mark=INVALID | `ShelfDropHost.kt:117` onToggleItem | `:56` 禁用项驳回、集合不变 |
| §4.5 零项 Open 进 Empty（expanded=false，原因码 NO_ITEMS）；DataMissing 进 Failed | `ShelfDropHost.kt:9` REASON_NO_ITEMS；`:95` onOpen；`:171` onDataMissing | `:124` 零条目 Empty；`:134` Failed 带原因 |
| §4.6 重复 Close 幂等；重开恢复 selected 与新 anchorY | `ShelfDropHost.kt:111` onClose；`:95` onOpen | `:143` 重复 Close 幂等；`:156` 重开恢复勾选与锚点；`:170` 旧勾选随条目集合失效；`:180` 统计对账 |

## 3. 查重记录（五层，命令原文 + 输出）

### L1 目录查重

命令：`find core app -type d | grep -iE 'shelfgroup|shelfsort|shelfdrop'`

输出（仅命中本单新建六个目录）：

```
core/src/main/java/io/legado/app/core/host/shelfdrop
core/src/main/java/io/legado/app/core/host/shelfgroup
core/src/main/java/io/legado/app/core/host/shelfsort
core/src/test/java/io/legado/app/core/host/shelfdrop
core/src/test/java/io/legado/app/core/host/shelfgroup
core/src/test/java/io/legado/app/core/host/shelfsort
```

### L2 Host 类名查重

命令：`grep -rn 'class ShelfGroupHost\|class ShelfSortHost\|class ShelfDropHost' core/src app/src`

输出（仅本单定义；Test 类名以 `HostTest` 结尾被同一子串顺带命中）：

```
core/src/main/java/io/legado/app/core/host/shelfdrop/ShelfDropHost.kt:64:class ShelfDropHost {
core/src/main/java/io/legado/app/core/host/shelfgroup/ShelfGroupHost.kt:75:class ShelfGroupHost {
core/src/main/java/io/legado/app/core/host/shelfsort/ShelfSortHost.kt:83:class ShelfSortHost {
core/src/test/java/io/legado/app/core/host/shelfdrop/ShelfDropHostTest.kt:22:class ShelfDropHostTest {
core/src/test/java/io/legado/app/core/host/shelfgroup/ShelfGroupHostTest.kt:25:class ShelfGroupHostTest {
core/src/test/java/io/legado/app/core/host/shelfsort/ShelfSortHostTest.kt:22:class ShelfSortHostTest {
```

### L3 逐公开符号查重

命令（逐符号 `grep -rn '<符号>' core/src app/src`，排除本单三包目录后统计外部命中）。外部同名命中 4 组，均在不同包，本单三包未 import 它们：

| 本单符号 | 外部同名声明 | 包 / 位置 |
| --- | --- | --- |
| `ShelfBook` | `data class ShelfBook` | `core.compute`，`core/src/main/java/io/legado/app/core/compute/BookshelfStack.kt:357`（测试 `BookshelfStackTest.kt`） |
| `ShelfGroup` | `data class ShelfGroup` | `core.shelf`，`core/src/main/java/io/legado/app/core/shelf/ShelfGroupPolicy.kt:68` |
| `GroupResult` | `data class GroupResult` | `core.a2.dedupe2` `Group.kt:39`；`core.a2.mansion2`、`core.a2.shelf2` 同名 |
| `SortResult` | `data class SortResult` | `core.a2.sortx2`，`core/src/main/java/io/legado/app/core/a2/sortx2/Keys.kt:69` |

其余符号（`GroupKind`、`GroupSnapshot`、`GroupEvent`、`GroupHostState`、`GroupMark`、`ShelfGroupStats(Recorder)`、`ShelfGroupHost`、`SortKey`、`SortOrder`、`SortableBook`、`SortState`、`SortEvent`、`SortHostState`、`SortMark`、`ShelfSortStats(Recorder)`、`ShelfSortHost`、`DropItem`、`DropState`、`DropEvent`、`REASON_NO_ITEMS`、`DropHostState`、`DropMark`、`DropResult`、`ShelfDropStats(Recorder)`、`ShelfDropHost`）外部 0 命中。

### L4 HEAD 树查重

命令：`git ls-tree -r --name-only HEAD | grep -iE 'shelfgroup|shelfsort|shelfdrop'`

宽松子串命中 5 条，均为 HEAD 既有异包文件（`ShelfGroupPolicy` / `ShelfSortPlanner` / 关联契约测试），非本单目录：

```
app/src/test/java/io/legado/app/ui/association/ImportBookshelfGroupContractTest.kt
core/src/main/java/io/legado/app/core/shelf/ShelfGroupPolicy.kt
core/src/main/java/io/legado/app/core/sort/ShelfSortPlanner.kt
core/src/test/java/io/legado/app/core/shelf/ShelfGroupPolicyTest.kt
core/src/test/java/io/legado/app/core/sort/ShelfSortPlannerTest.kt
```

精确口径命令：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfgroup|host/shelfsort|host/shelfdrop|ShelfGroupHost|ShelfSortHost|ShelfDropHost'` → 0 行（rc=1）。

### L5 origin/green 树查重

命令：`git ls-tree -r --name-only origin/green | grep -iE 'shelfgroup|shelfsort|shelfdrop'`

宽松子串命中与 L4 同样 5 条 HEAD 既有文件；精确口径（`host/shelfgroup|host/shelfsort|host/shelfdrop|ShelfGroupHost|ShelfSortHost|ShelfDropHost`）→ 0 行（rc=1）。

## 4. 四闸末行（原文）

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>` → `KOTLIN-LINT: PASS（12 个文件）`
2. `python3 data_scripts/check-core-purity.py` → `✓ core 纯净：3473 个 .kt 无平台/androidx 与 ui 反向依赖`
3. `python3 data_scripts/check-orphan-entries.py --list` → `扫描声明 19 个；无外部引用 0 个：`
4. `python3 data_scripts/check-line-budget.py <12 文件>` → `LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`

## 5. 三节自检

### 5.1 二阶 / 三阶影响推演

1. **三包隔离的代价**：三包互不 import 是本单硬约束，后续视觉层接线需分别订阅三个 Host；若将来抽公共统计基类或公共状态父类，会把三包串成一链、一红全红，需重评 siblingFree 口径，不得顺手合并。
2. **稳定排序的边界**：次序键是当前输入 List 的原始下标；数据源分页追加后，跨页等值元素的次序以追加后整表为准，视觉层不要假设跨页稳定；本单不做跨页合并。
3. **分组归属的内存态**：`MoveBook` 产生的归属覆盖只在内存态生效，下一次 `DataReady` 重载后清空；持久化自定义分组归属属后续接线范围，本单不落库、不碰存储层。
4. **多选上限常量**：上限 8 是 `ShelfDropHost` 私有值；调整上限必须改 Host 并补对应用例，视觉层不得另设阈值，避免两侧口径漂移。
5. **状态机不持时间**：未调 `System.currentTimeMillis()`，锚点纵坐标由 `Open` 事件传参；后续若要按时间排序，时间戳同样走事件入参，不在状态机内取系统时钟。

### 5.2 反例与边界（逐条写怎么兜）

1. **空数据 / 断网**：零书进 `Empty` 而非崩溃；数据链路缺失进 `Failed` 并带可读原因；浮层零条目进 `Empty`（原因码 `NO_ITEMS`）。三态分流由状态类显式承载，不用 null 或空 map 猜状态。
2. **字段缺失**：排序侧缺失字段排末尾、不参与比较，条数计入 `missing`；分组侧缺失分类 / 作者落「未分类 / 佚名」兜底组，一本不丢；空组从快照隐藏，但 `collapsed` 只存显式折叠的 id。
3. **越界进度**：`<0` 钳到 0、`>1` 钳到 1，记录保留不滤除，钳制条数与 `CLAMPED` 标记上报。
4. **非法 / 禁用引用**：目标组、书、条目不存在或禁用 → `INVALID`，状态原样不动；多选触达上限 → `REJECTED`，原集合保持不变，不回滚成空。
5. **Failed 终端语义**：除 `DataReady` / `DataMissing` 外的事件在 Failed 态一律驳回；新的 `DataReady` 可把状态从 Failed 拉回正常态。
6. **重复投递**：重复 `Close`、重复 `Collapse` 幂等；复位后折叠集合清空，书籍保留。

### 5.3 认知成本评估

- 每个包四件套同构：Model 契约（数据 + 事件封闭集合）/ Host 状态机（状态类 + Mark + 回执 + 迁移）/ Stats 只读累计 / Test 回源判据；接手者按同一模板读三包即可。
- 类型名带宿主前缀（`Shelf*` / `Sort*` / `Drop*`），与 `core.compute`、`core.shelf`、`core.a2.*` 的同名异包类型隔离开；本单文件头显式同包 import，避免拆分搬迁漏引用。
- 私有辅助类型（`Fallback`、`Indexed`）不外露；公开面只有 Host、状态类、回执、Model 与 Stats，后续接线入口收敛在 `accept(event)` 与 `stats()`。

## 6. 未验证项

- 编译与单测：**未验证，待云端 CI**。本地按禁令未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未做任何本地编译。
- 四条静态闸已在本仓脚本口径下跑过（见 §4）；运行时行为、JUnit 断言红 / 绿、类型解析全部以云端 CI 为准。
- 未做真机 / 视觉层联调；本单不产出渲染件。

## 7. 交接

1. **同名异包 4 组**（见 §3 L3）：`ShelfBook` / `ShelfGroup` / `GroupResult` / `SortResult` 在既有其他包已有声明；本单未改既有文件，后续若做命名统一需跨包评估引用面。
2. **READ_STATE 键位占位**：`ShelfBook` 模型当前未携带阅读进度字段，阅读状态分组暂并入「未标注」单桶；待进度字段接入后，在 `ShelfGroupHost.keyOf` 拆分在读 / 未读 / 读完，状态机迁移口径与兜底规则不变。
3. **避让目录未碰**：`layertoggle` / `dynastyslider` / `volumetristate` / `search*` / `toc*` / `bookmark*` / `read*` 及其测试目录保持原样；工作区既有未提交改动未读写。
4. **统计口径提示**：Stats 五项（事件总数 / 拒数 / 非法数 / 钳制数 / 降级数）为只读累计，不参与判定；分组包与浮层包的钳制计数预留恒 0，后续接同类规则时复用同一累加器。

域: core.host.shelfgroup / core.host.shelfsort / core.host.shelfdrop（纯 JVM 状态机，无渲染）
未验证: 编译与单测未验证，待云端 CI
state: 待验
RECEIPT: W382 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0

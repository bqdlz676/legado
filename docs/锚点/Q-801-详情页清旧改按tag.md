# 锚点卡 · Q-801 详情页清旧改按 tag（返工 Q-795 D-1）

> 前置：Q-798 独立验收 FAIL，挂出阻塞项 D-1——`clearDynamicViews()` 按 XML 基线子 View 计数倒删，动态行插在 `layout_appear` 之前，appearBox 右移后被误删、首行动态行残留成孤儿，`renderAppearances()` 有 NPE 风险。本单裁决口径：**彻底放弃按计数删，改为按统一 tag 删**；范围仅限 `PersonDetailActivity.kt`；不碰 `ink/`、`help/person/`、XML、Manifest；不 commit / push；禁本地编译。

## 一、逐字引文（文件:符号）

- `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt::clearDynamicViews`：旧实现 `baselineChildCount` 计数倒序 `removeViewAt` 所在；本单改为遍历根容器全部子 View，仅 tag 命中 `TAG_DYNAMIC` 才移除。
- `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt::renderFor`：onCreate / onNewIntent 共用渲染入口，重建首步调 `clearDynamicViews()` 清上一轮动态行；清旧口径改 tag 后，此处调用顺序不变。
- `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt::renderAppearances`：旧实现 `findViewById<LinearLayout>(R.id.layout_appear)` 后裸调 `removeAllViews()`，无空判；本单补 `?: return`。
- `app/src/main/res/layout/activity_person_detail.xml`：根 `LinearLayout` 固定子 View 共 8 个（索引 0–7，`layout_appear` 在索引 7）；动态行全部插在 appearBox 之前，固定控件 tag 恒为 null。

## 二、机械判据（6 条，全部可被 grep / lint / 模拟脚本命中）

1. **TAG_DYNAMIC 定义与使用点齐全**：`grep -n "TAG_DYNAMIC" app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt` 命中 companion 定义 L527（`private const val TAG_DYNAMIC = "person_detail_dynamic"`）+ 清旧判断 L178 + 12 处 `*.tag = TAG_DYNAMIC`（L189 年代行、L209 档案说明行、L242 摘要零记录兜底行、L264 摘要行、L318/L330 最近出场标题与行、L371/L382 同现标题与行、L424/L431/L441/L447 分组标题/兜底行/提示行/候选行）；六个动态块一处不漏。
2. **无 baseline 计数残留**：`grep -n "baselineChildCount" app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt` 零命中；旧字段声明、onCreate 捕获赋值、循环上界三处计数逻辑全部删除，不留死代码；`grep -rn "person_detail_recent_appearances\|person_detail_co_appearances" app/src` 零命中，两块旧专用 tag 常量已撤除。
3. **appearBox 不在删除集合**：`clearDynamicViews()`（L172–180）遍历根容器全部子 View，删除条件仅为 `child.tag == TAG_DYNAMIC`（L178）；appearBox 是 XML 固定节点、tag 为 null，永不命中移除；L173–174 容器或父布局取不到时 `?: return` 早退，不裸删。
4. **连续渲染两次不叠加**：视图树模拟脚本（静态推演）两轮 `renderFor` 后动态行数均为 14、sectionTitle 均为 3、appearBox 均在根容器、固定 8 子 View 完好；无重复行、无重复标题、无孤儿行（输出见修复回执第三节 B 段）。
5. **appearBox 空判已补**：`grep -n "R.id.layout_appear" PersonDetailActivity.kt` 在 `renderAppearances()` 内命中 L467 `val box = findViewById<LinearLayout>(R.id.layout_appear) ?: return`；上方 L466 注释说明防未来误删导致 NPE；空判未存在于旧实现，为本单补上。
6. **文件域与机检**：`git diff --numstat -- app/src/main` 生产改动仅 `PersonDetailActivity.kt`（+53/-45）；`python3 data_scripts/kotlin-syntax-lint.py` 该文件 PASS；diff 不含 `ink/`、`help/person/`、XML、Manifest、测试件。

## 三、口径与取舍

- tag 方案（二选一已定）：**方案 a——全用同一 `TAG_DYNAMIC`**。旧 `TAG_RECENT_APPEARANCES` / `TAG_CO_APPEARANCES` 两块专用 tag 常量与其块内自清清旧循环一并撤除；清旧收口到 `renderFor` 入口一处 `clearDynamicViews()`，避免两套清旧口径并存。
- 选择理由：动态行只在 `renderFor` 一条路径下插入（onCreate、onNewIntent 两个调用方），入口集中清旧足以覆盖重建叠加；保留块内自清循环会形成「入口清一遍 + 块内再清一遍」的重复机制，后续新增块容易漏挂其中一套。
- 标记边界：appearBox **容器内部**的出场段落列表行不打 `TAG_DYNAMIC`，由 `renderAppearances()` 的 `removeAllViews()` 自管；统一 tag 只标根容器直挂的动态行，避免把容器内行误纳入根层清旧集合。
- 不做：不改六块的数据口径、排序、跳转 extra、零结果省略条件；不改 XML 布局与固定控件可见性逻辑；不新增公开入口。

## 四、兜底边界表

| 边界情形 | 实现兜法 | 备注 |
| --- | --- | --- |
| onNewIntent 整页重建 | 入口 `clearDynamicViews()` 按 tag 清掉上一轮全部动态行，再重挂六块 | 模拟两轮渲染无叠加 |
| appearBox 被未来改动误删 | `clearDynamicViews()` L173 取不到容器即 return；`renderAppearances()` L467 空判 return，不裸调 removeAllViews | 双处空判防 NPE |
| 动态行打漏 tag | 该行走不到清旧集合会残留；本单 12 处赋值点逐一 grep 核对，六块覆盖 | 静态推演，未真机 |
| 固定控件被误打 tag | 固定节点全部来自 XML 构造，代码不向其写 tag；tag 为 null 不命中移除 | XML 未动 |
| 容器父布局非 LinearLayout | `appearBox.parent as? LinearLayout ?: return` 既有口径保留 | 与旧实现一致 |
| 出场表 / 分组 API 抛异常 | 各块既有 `runCatching { ... }.getOrElse { emptyList() }` 口径未动 | 不在本单域 |

## 五、取舍与不做

- 不引入第二套按 tag 集合精确移除的白名单机制；不保留旧计数字段作为兼容退路（新逻辑接好即删旧，不留兼容层）。
- 不改 `InkBubble.kt`（Q-799 / Q-800 域）、`RelationActivity.kt`（Q-796 域）、`help/person/**` 出场表层。
- 未补仪器化 / JVM 单测：清旧行为目前靠静态推演 + Python 视图树模拟脚本，真机与 CI 单测待后续验收。

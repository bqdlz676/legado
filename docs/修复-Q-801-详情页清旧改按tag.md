# 修复回执 · Q-801 详情页清旧改按 tag（返工 Q-795 D-1）

锚点卡：docs/锚点/Q-801-详情页清旧改按tag.md
反思：docs/反思-Q801-详情页清旧改按tag.md

> 基线：分支 `wip/q549-q553-20261129`，HEAD `74e45baa`。写码代理 `s_000voenR7uf`（一次性）。
> 范围：仅 `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`；修 Q-798 验收挂出的 D-1 阻塞项。不碰 `InkBubble.kt`（Q-799/Q-800 域）、`RelationActivity.kt`（Q-796 域）、`help/person/**`、XML、Manifest、测试件；未 commit / push；禁本地编译，未跑 gradle / kotlinc / javac / 单测。

## 守则回执

- 指纹（`python3 data_scripts/check-onboarding.py --emit` 现行输出，sha256 前 12 位）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43。
- 逐字引用 1：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:19）
- 逐字引用 2：「**未验证项声明**：没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」（docs/机制-子代理必读.md:22）
- 逐字引用 3：「不许跑 `gradle` / `gradlew` / `javac` / `kotlinc` / `assemble` / 单测。编译与单测真值只由云端 CI 给。」（docs/规范-工作模范样板.md:17）
- 适用条款：R57 一条缺陷一单（只修 D-1 清旧误删 / 孤儿行，他单在飞件不动）；禁 git 写操作（未 add/commit/push）；禁本地编译；文件域独占（生产改动仅 `PersonDetailActivity.kt`）；新常量为 companion 私有，不构成公开入口孤儿问题；每条新增逻辑一行注释说明为什么；报告三节（影响 / 边界 / 认知成本）与未验证项齐备。

## 一、任务与范围

1. D-1 缺陷事实（Q-798 验收确认）：旧 `clearDynamicViews()` 以 XML 基线子 View 计数倒序删第 `baselineChildCount` 个之后的子 View；动态行插在 `layout_appear`（固定容器，基线索引 7）**之前**，插入 k 行后 appearBox 右移到索引 7+k ≥ 8 被误删，首插行动态行残留成孤儿，随后 `renderAppearances()` 读被删的 appearBox 有 NPE 风险。
2. 修法：彻底放弃按计数删，改为按 tag 删——本页所有根容器直挂的动态插入 View 统一打 `TAG_DYNAMIC`；清旧时遍历父容器全部子 View，tag 命中才 remove，固定控件（含 layout_appear 与 XML 全部节点）一律不动。
3. 删除基线计数相关字段与逻辑（`baselineChildCount` 字段、onCreate 捕获赋值、循环上界），不留死代码；旧两块专用 tag 常量与块内自清循环一并撤除，清旧收口到入口一处。
4. `renderAppearances()` 内 appearBox 旧实现无空判，本单补 `?: return` 并注释（防未来误删导致 NPE）。
5. 两次渲染推演：`renderFor` 连续调用两次（模拟 onNewIntent），不产生重复行、不重复 sectionTitle、appearBox 仍在；静态推演 + Python 视图树模拟脚本，输出贴第三节 B 段。

### tag 方案选择（任务书二选一）

- **选定：方案 a——全用同一 `TAG_DYNAMIC`**（常量值 `"person_detail_dynamic"`，companion 私有）。
- 未选方案 b（保留 `person_detail_recent_appearances` / `person_detail_co_appearances` 专用 tag + 清旧时按 tag 集合移除）：本页动态插入只发生在 `renderFor` 一条路径下，入口集中清旧足以覆盖重建叠加；保留两套专用 tag 与块内自清循环会形成「入口清一遍 + 块内再清一遍」的重复机制，后续新增块容易漏挂其中一套，故统一收口。

## 二、改动清单（文件:行 + before/after）

### `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`（+53/-45，lint PASS）

**1. 删除基线计数字段与捕获（旧 L32–33、旧 L44–45）**

- before：类内 `private var baselineChildCount = 0`；onCreate 内 `baselineChildCount = (findViewById<LinearLayout>(R.id.layout_appear).parent as? LinearLayout)?.childCount ?: 0`。
- after：两处整体删除；onCreate 直接 `renderFor(intent)`，不再捕获任何 XML 计数。为什么：计数口径与「动态行插在 appearBox 之前」错配，是 D-1 误删的根因。

**2. 重写 `clearDynamicViews()`（旧 L173–184 → 新 L167–180）**

- before：`if (baselineChildCount <= 0) return`；取 appearBox 与 root 后 `for (i in root.childCount - 1 downTo baselineChildCount) root.removeViewAt(i)`，按下标区间删。
- after：遍历根容器全部子 View，`if (child.tag == TAG_DYNAMIC) root.removeViewAt(i)`；appearBox 取不到 `?: return`、父布局非 LinearLayout `?: return` 既有早退口径保留。注释写明：为什么不用基线计数（动态行前移导致计数倒删误删 appearBox 并残留孤儿行，Q-801 D-1）；固定控件 tag 为 null 不在删除集合内。

**3. 六个动态块补打统一 tag（12 处赋值点）**

- `insertAnchorEra`（L187–190）：年代行 `row.tag = TAG_DYNAMIC`。为什么：该行走不到块内自清循环，必须纳入入口清旧集合，否则重建残留孤儿行。
- `insertProfileNotes`（L207–210）：事迹 / 小传 / 谱系 / 出处逐行打 tag。为什么：同一年代块内多行，逐行标记才不会有漏网行。
- `insertAppearanceSummary`：零记录兜底行（L240–242）与正常摘要行（L263–264）各打 tag。为什么：兜底行也是动态插入，旧计数口径下同样会残留。
- `insertRecentAppearances`：小标题（L317–318）与每条明细行（L329–330）打 tag；删除旧块内按 `TAG_RECENT_APPEARANCES` 倒序自清循环（旧 L297–301）。为什么：旧专用 tag 常量撤除后，块内自清失去标识；入口集中清旧已覆盖重建叠加，避免两套清旧口径并存。
- `insertCoAppearances`：小标题（L370–371）与每条明细行（L381–382）打 tag；删除旧块内按 `TAG_CO_APPEARANCES` 倒序自清循环（旧 L361–365）。为什么：与最近出场块同一收口口径。
- `insertDupGroup`：块首小标题（L422–424）、空分组兜底行（L429–431）、提示行（L440–441）、每条候选行（L446–447）打 tag。为什么：分组块旧实现零 tag，是旧计数口径下最容易残留孤儿的一块。

**4. `renderAppearances()` 补 appearBox 空判（旧 L459–460 → 新 L466–468）**

- before：`val box = findViewById<LinearLayout>(R.id.layout_appear)`；下一行裸调 `box.removeAllViews()`，无空判。
- after：`val box = findViewById<LinearLayout>(R.id.layout_appear) ?: return`；注释写明：防未来清旧逻辑误删固定容器导致 findViewById 落空，取不到直接 return，不裸调 removeAllViews 触发 NPE（Q-801）。空判旧实现不存在，为本单补上。

**5. companion 常量替换（旧 L515–519 → 新 L523–527）**

- before：`TAG_RECENT_APPEARANCES = "person_detail_recent_appearances"`、`TAG_CO_APPEARANCES = "person_detail_co_appearances"` 两个专用常量。
- after：合并为 `private const val TAG_DYNAMIC = "person_detail_dynamic"`，注释列明覆盖的六类动态行与「固定控件永不入删除集合」口径。`RECENT_LIMIT` 常量未动。

**未改动**：六块的数据读取 / 排序 / 排序上限 / 跳转 extra（bookUrl · index · chapterPos=0 / personId+name）/ 零结果省略条件 / TalkBack 文案 / 样式常量；`infoLine` / `sectionTitle` / `itemText` 构造逻辑；onCreate / onNewIntent / renderFor 调用顺序；anchorLabel 仍读 `this@PersonDetailActivity.intent`；出场段落容器内部旧行仍由 `removeAllViews()` 自管。

## 三、grep 证据与模拟输出（真实输出）

### A. 旧符号清零（命令：`grep -n "baselineChildCount\|TAG_RECENT_APPEARANCES\|TAG_CO_APPEARANCES\|person_detail_recent_appearances\|person_detail_co_appearances" <file>`）

```
grep rc=1（1=零命中，旧字段 / 旧常量 / 旧 tag 字符串全部清零）
```

### B. TAG_DYNAMIC 定义与 12 处赋值（命令：`grep -n "TAG_DYNAMIC" <file>`）

```
168:     * 移除上一轮重建残留的动态行：只按统一 tag [TAG_DYNAMIC] 精确移除根容器内本页动态插入的 View。
178:            if (child.tag == TAG_DYNAMIC) root.removeViewAt(i)
189:        row.tag = TAG_DYNAMIC
209:            row.tag = TAG_DYNAMIC
242:            row.tag = TAG_DYNAMIC
264:        line.tag = TAG_DYNAMIC
304:        // 防叠加：旧块已由 renderFor 入口的 clearDynamicViews() 按统一 TAG_DYNAMIC 清掉，本方法不再重复清旧，避免两套清旧口径并存（Q-801）。
318:        title.tag = TAG_DYNAMIC
330:            line.tag = TAG_DYNAMIC
364:        // 防叠加：旧块已由 renderFor 入口的 clearDynamicViews() 按统一 TAG_DYNAMIC 清掉，本方法不再重复清旧（Q-801）。
371:        title.tag = TAG_DYNAMIC
382:            line.tag = TAG_DYNAMIC
424:        groupTitle.tag = TAG_DYNAMIC
431:            emptyLine.tag = TAG_DYNAMIC
441:            hintLine.tag = TAG_DYNAMIC
447:            line.tag = TAG_DYNAMIC
527:        private const val TAG_DYNAMIC = "person_detail_dynamic"
```

赋值点 12 处：L189 / L209 / L242 / L264 / L318 / L330 / L371 / L382 / L424 / L431 / L441 / L447，对应年代行、档案说明行、摘要兜底行、摘要行、最近标题、最近行、同现标题、同现行、分组标题、分组兜底行、分组提示行、分组候选行。

### C. appearBox 空判（命令：`grep -n "layout_appear) ?: return" <file>`）

```
173:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
221:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
290:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
357:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
407:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
467:        val box = findViewById<LinearLayout>(R.id.layout_appear) ?: return
```

L173 / 221 / 290 / 357 / 407 为各 helper 既有早退口径；L467 为本单在 `renderAppearances()` 内新补的空判。

### D. 两次渲染视图树模拟（Python 静态推演脚本，样例一轮 14 条动态行：年代 1 + 档案说明 2 + 摘要 1 + 最近标题 1+行 3 + 同现标题 1+行 2 + 分组标题 1+提示 1+候选 1）

```
===== 新实现：按 TAG_DYNAMIC 清旧 =====
第 1 次 renderFor 后：
  appearBox 仍在根容器: True
  动态行数: 14（期望 14，叠加则翻倍）
  sectionTitle 数: 3（期望 3，重复则翻倍）
  固定子 View 残留: ['header', 'tv_name', 'tv_life', 'tv_meta', 'tv_alias', 'divider', 'appear_title', 'appearBox']
  动态行 id 清单: ['era', 'note1', 'note2', 'summary', 'recent_title', 'recent_r1', 'recent_r2', 'recent_r3', 'co_title', 'co_r1', 'co_r2', 'dup_title', 'dup_hint', 'dup_r1']
第 2 次 renderFor 后：
  appearBox 仍在根容器: True
  动态行数: 14（期望 14，叠加则翻倍）
  sectionTitle 数: 3（期望 3，重复则翻倍）
  固定子 View 残留: ['header', 'tv_name', 'tv_life', 'tv_meta', 'tv_alias', 'divider', 'appear_title', 'appearBox']
  动态行 id 清单: ['era', 'note1', 'note2', 'summary', 'recent_title', 'recent_r1', 'recent_r2', 'recent_r3', 'co_title', 'co_r1', 'co_r2', 'dup_title', 'dup_hint', 'dup_r1']
  断言全部通过：两次渲染无重复行 / 无重复标题 / appearBox 在 / 固定控件完好

===== 旧实现：按基线计数倒删（D-1 复现） =====
第 1 次 renderFor 后：
  appearBox 仍在根容器: True
  动态行数: 14（期望 14，叠加则翻倍）
  sectionTitle 数: 3（期望 3，重复则翻倍）
  固定子 View 残留: ['header', 'tv_name', 'tv_life', 'tv_meta', 'tv_alias', 'divider', 'appear_title', 'appearBox']
  动态行 id 清单: ['era', 'note1', 'note2', 'summary', 'recent_title', 'recent_r1', 'recent_r2', 'recent_r3', 'co_title', 'co_r1', 'co_r2', 'dup_title', 'dup_hint', 'dup_r1']
第 2 次 renderFor 后：
  appearBox 仍在根容器: False
  动态行数: 1（期望 14，叠加则翻倍）
  sectionTitle 数: 0（期望 3，重复则翻倍）
  固定子 View 残留: ['header', 'tv_name', 'tv_life', 'tv_meta', 'tv_alias', 'divider', 'appear_title']
  动态行 id 清单: ['era']
```

推演结论：新实现两轮渲染动态行 14/14、标题 3/3、appearBox 两轮均在、固定 8 子 View 完好；旧实现第二轮 appearBox 被误删、固定清单缺 appearBox、仅残留索引 7 处 1 行孤儿（`era`），与 D-1 缺陷定性一致。

### E. 机检与改动面

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt
KOTLIN-LINT: PASS（1 个文件）

$ git diff --stat -- app/src/main
 .../io/legado/app/ui/main/PersonDetailActivity.kt  | 98 ++++++++++++----------
 1 file changed, 53 insertions(+), 45 deletions(-)

$ git diff --numstat -- app/src/main
53	45	app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt
```

`python3 data_scripts/check-orphan-entries.py --list` 结果中无 `PersonDetailActivity` / `TAG_DYNAMIC` 命中；本单未新增公开 `fun` / `class`，新常量为 companion 私有。测试件目录 `app/src/test`、`app/src/androidTest` grep 旧符号零命中。

## 四、二阶 / 三阶影响

- **直接效果**：重建（onNewIntent 栈顶复用）时根容器只移除打了 `TAG_DYNAMIC` 的上一轮动态行；appearBox 与 XML 固定控件全部保留，不再有右移误删与孤儿行。
- **二阶（受影响接口 / 调用方）**：
  - `insertRecentAppearances` / `insertCoAppearances` 块内自清循环撤除后，防叠加责任上收到 `renderFor` 入口的 `clearDynamicViews()`；grep 确认这两个私有方法的调用方仅 `renderFor`（onCreate、onNewIntent 两条路径共用），不存在绕过入口直接调用的路径，撤除不产生叠加缺口。
  - 旧专用 tag 字符串 `"person_detail_recent_appearances"` / `"person_detail_co_appearances"` 全仓（main / test / androidTest / 资源）零引用，常量撤除不破坏任何测试断言或资源映射。
  - `renderAppearances()` 空判只收窄 NPE 面，不改写出场段落列表的渲染口径；`removeAllViews()` 仍在容器非空时执行。
- **三阶（用户行为 / 复杂度 / 维护成本）**：
  - 用户从气泡 / 关系图 / 分组候选多次自指跳转同一 Activity（singleTop 栈顶复用），重建后各块内容随新 Intent 刷新，页面不再缺出场段落容器、不再留上一人物的残留行。
  - 清旧机制从「基线计数 + 两块专用 tag 自清」三套口径收口为「入口一处按统一 tag 清旧」一套；后续新增动态块只需在插入时打 `TAG_DYNAMIC`，不必再选计数区间或新增专用 tag 常量。
  - 新增一个私有常量 `TAG_DYNAMIC`，删除两个旧私有常量；未新增公开入口、未新增抽象层、未改数据层契约。

## 五、反例与边界（先假设本方案错误，找反例）

- **空数据（该人物无出场 / 无同现 / 无同名分组 / 档案字段无载）**：各块既有零结果省略或兜底行口径未动；兜底行也打了 tag，重建时一并清走，不留空态孤儿。
- **出场表 / 分组 API 抛异常**：既有 `runCatching { ... }.getOrElse { emptyList() }` 容错口径未动；异常退空列表后走零结果分支，不崩、不猜身份。
- **appearBox 未来被误删 / 找不到**：`clearDynamicViews()` L173 与 `renderAppearances()` L467 双处 `?: return`；取不到容器不裸调 `removeAllViews()`、不向 null 父布局 addView。
- **父布局非 LinearLayout**：`appearBox.parent as? LinearLayout ?: return` 既有口径保留，类型不符早退不崩。
- **某条新动态行漏打 tag**：该行不在清旧集合，重建后会残留。本单 12 处赋值点已逐一 grep 核对覆盖六块；漏打风险登记在锚点卡判据 1，后续新增块须照同口径标记。
- **固定控件被误打 tag**：固定节点全部由 XML 构造，代码路径不向其写 tag，tag 恒为 null，不命中移除；XML 布局本单零改动。
- **tag 相等性**：清旧判断用 `==`（Kotlin 结构相等）匹配常量字符串，未用引用相等 `===`，避免字符串 intern 差异导致漏清。
- **反例自查（可能被推翻的点）**：模拟脚本的一轮 14 行样例为合成数据，未覆盖「档案说明 4 行全有 / 最近出场满 3 条 / 同现满 8 条 / 分组多名候选」等真实基数；tag 命中在 Android View.tag 赋值与读取上的真实行为未上机验证。

## 六、认知成本

- 新增概念仅一个：「根容器动态行统一 tag `TAG_DYNAMIC`」；接手者读 `clearDynamicViews()` L167–180 与 companion L523–527 即可理解清旧全貌，不必再回溯基线计数捕获时机。
- 命名沿用既有 `infoLine` / `sectionTitle` / `RECENT_LIMIT` 口径，未引入新术语；旧两块专用 tag 常量删除后，代码内不再出现「块级去重标识」概念。
- 接手者需注意的唯一约定：**appearBox 容器内部的段落列表行不打此 tag**（由 `removeAllViews()` 自管），统一 tag 只标根容器直挂行；边界写在锚点卡第三节。

## 七、未验证项

- 未编译、未跑单测、未真机：语法级 lint PASS，clean 编译、`testAppDebugUnitTest` 全绿与否待云端 CI；类型推断、View.tag 在运行时的相等行为只有真机 / 仪器化测试能判。
- 两轮重建的叠加 / 残留结论来自静态推演 + Python 视图树模拟，未在 Activity 实例上复现；NPE 路径为静态风险推演，未运行触发。
- 未补 JVM / 仪器化单测（两轮 renderFor 后动态行数、标题数、appearBox 存活、固定控件完好断言）；现有边界只靠模拟脚本与 grep。
- 模拟样例基数（14 行）为合成，真实档案字段 / 出场记录下的行数分布未实测。

## 八、新发现问题（交接，未动手改）

1. **状态：已处置**（观察项，无行为差，不单独立单）。`insertAnchorEra` / `insertProfileNotes` 等 helper 内 appearBox 或 root 取不到时直接 `return`（既有口径），与新清旧逻辑不冲突；极端情况（布局结构被后续改动调整）下半挂的是插入块本身，不影响固定控件。本单未改这些早退分支。
2. **状态：已入队**（无自动化守护，待后续测试单）。两轮重建防叠加目前无自动化测试守护；建议后续单补 Activity 仪器化测试或纯函数化的清旧模型测试，锁定「动态行可清、固定控件不动」断言。
3. **状态：待裁**。若后续出现非 `renderFor` 路径直接调用 `insertRecentAppearances` / `insertCoAppearances` 等块内方法，入口集中清旧不覆盖该路径；当前 grep 确认仅 `renderFor` 调用，若未来新增调用方需在该路径前补清旧或保留块内自清。
4. **状态：已处置**（观察项，既有防御分支，不改）。`insertAppearanceSummary` 在 `scoped` 非空但 `maxWithOrNull` 返回 null 时 `?: return`（既有防御分支），该分支不产生摘要行；与本单清旧无冲突，仅记录其为空渲染出口。

## 九、红线核对

- 未碰 `InkBubble.kt`、`RelationActivity.kt`、`AndroidManifest.xml`、`help/person/**`、XML 布局、测试件；`git diff --numstat -- app/src/main` 生产代码仅 `PersonDetailActivity.kt`（+53/-45）。
- 未 `git add` / `commit` / `push`；未跑 gradle / gradlew / javac / kotlinc / 单测。

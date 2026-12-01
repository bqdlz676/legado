# 验收复核 · Q-801 详情页清旧改按 tag（返工 Q-795 D-1）

锚点卡：docs/锚点/Q-801-详情页清旧改按tag.md
返工来源：docs/验收-复核-Q795-自指栈与撞名兜底.md 返工项 D-1
被验 commit：`7dce80b532ffce13f79c9d38f3d1da0356b9073c`（父 `74e45baa9698dc624021bdd47c57dac138051a87`），分支 `wip/q549-q553-20261129`
总结论：**有条件通过（编译面待 CI）**
判据：6/6 静态成立；编译面未证，结论不得写成 PASS
新缺陷数：0 条阻塞；观察 4 条（N-1、N-2、N-4 待裁；N-3 已闭环）

## 守则回执

- 指纹（`python3 data_scripts/check-onboarding.py --emit` 现行输出，sha256 前 12 位）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43。
- 逐字引用 1：「**不采信写码方的自评**：它说"已验证"不算证据；它给的计数要你自己重算。」（docs/机制-验收代理必读.md:10）
- 逐字引用 2：「数量类结论必须给"命令 + 真实输出"，不许只给结论数字。」（docs/机制-验收代理必读.md:28）
- 逐字引用 3：「判 PASS 等于替 CI 背书，属于越权。」（docs/机制-验收代理必读.md:89）
- 逐字引用 4：「为什么：不贴输出的改动无法区分「真写入」和「我以为写入了」。」（docs/规范-工作模范样板.md:59）
- 适用条款：只读验收，不改被验文件、禁 git 写、禁本地编译；每条销项自带 `文件:行` 或 grep 真实命中；计数现场实测不沿用历史合计；编译面不替 CI 背书；判据 1/2/3/4 任一不成立即 FAIL + 可执行返工项；本单为既有文件内私有方法体重写，按 §9 编译面口径最高「有条件通过（编译面待 CI）」。

## 验收对象与范围

- 改动文件（`git diff --name-status 74e45baa 7dce80b5` 实测，仅一文件）：`app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`（`git diff --numstat`：53 / 45）。
- 范围外：`ink/`、`help/person/`、XML、AndroidManifest、测试件本单 diff 未触及（diff --name-only 实测仅上述 kt 文件）。
- 工作区存在大量与本单无关的存量改动（InkBubble.kt、data_scripts、docs 多份），本报告只判 `74e45baa..7dce80b5` 这一笔提交的改动面；工作区未提交改动不计入本单结论。
- 被验对象身份核对：`git rev-parse 7dce80b5` = `7dce80b532ffce13f79c9d38f3d1da0356b9073c`；`git rev-parse 74e45baa` = `74e45baa9698dc624021bdd47c57dac138051a87`，与任务书一致。

## 销项逐条（六件）

### 1. 计数清旧是否彻底移除 —— PASS

- 判据：`baselineChildCount` 字段 / onCreate 捕获 / 循环上界三处计数逻辑全部清零（grep 计数为 0）；清旧函数不再按 childCount 删除；旧两块专用 tag 常量撤除。
- 证据（grep 实测，命令：`grep -rn "baselineChildCount" app/src`；`grep -rn "person_detail_recent_appearances\|person_detail_co_appearances\|TAG_RECENT_APPEARANCES\|TAG_CO_APPEARANCES" app/src`；测试件 `app/src/test`、`app/src/androidTest` 同查）：
  - `baselineChildCount`：app/src 与测试件 **零命中**。
  - 旧专用 tag 字符串与常量名：app/src 全仓 **零命中**；测试件 **零命中**。
- 落点核对（现文件）：
  - 旧字段声明（父版 L32-33）已随 diff 删除；onCreate 内旧捕获赋值（父版 L44-45）已删除，onCreate 直接 `renderFor(intent)`（L42）。
  - `clearDynamicViews()`（L172-180）：旧 `if (baselineChildCount <= 0) return` 与 `for (i in root.childCount - 1 downTo baselineChildCount)` 按下标区间删的循环已删除；新循环上界虽仍遍历 `root.childCount - 1 downTo 0`，但删除条件只认 tag，不再有任何计数白名单参与判断。
  - companion 内旧 `TAG_RECENT_APPEARANCES` / `TAG_CO_APPEARANCES` 两常量已替换为唯一 `TAG_DYNAMIC`（L527）；最近出场块、同现块内旧的按专用 tag 倒序自清循环均已撤除（diff 实测两段 for 循环删除，L304、L364 仅留注释说明收口到入口清旧）。
- 结论：计数口径死代码清零，无兼容退路残留；本项 PASS。

### 2. tag 覆盖完整 —— PASS

- 判据：六类动态插入点每一处根层 addView 都打 `TAG_DYNAMIC`；漏一处即判 FAIL（漏的那类行会残留孤儿）。
- 根层 `root.addView` 全量枚举（grep `addView` 实测，12 处根层 + 2 处 appearBox 容器内）与 tag 赋值逐处配对：
  1. 年代行：addView L190 ↔ tag L189（`insertAnchorEra`）✓
  2. 档案说明行：addView L210 ↔ tag L209（`insertProfileNotes`，循环内逐行打标）✓
  3. 摘要零记录兜底行：addView L243 ↔ tag L242（`insertAppearanceSummary` 空记录分支）✓
  4. 摘要正常行：addView L281 ↔ tag L264（`insertAppearanceSummary` 非空分支）✓
  5. 最近出场标题：addView L319 ↔ tag L318（`insertRecentAppearances`）✓
  6. 最近出场明细行：addView L347 ↔ tag L330（循环内逐行打标）✓
  7. 同章同现标题：addView L372 ↔ tag L371（`insertCoAppearances`）✓
  8. 同章同现明细行：addView L396 ↔ tag L382（循环内逐行打标）✓
  9. 同名分组标题：addView L425 ↔ tag L424（`insertDupGroup`）✓
  10. 同名分组兜底行：addView L432 ↔ tag L431（rows.isEmpty 分支）✓
  11. 同名分组提示行：addView L442 ↔ tag L441（hint 非空分支）✓
  12. 同名分组候选行：addView L459 ↔ tag L447（候选循环内逐行打标）✓
- 容器内例外（设计内，非漏挂）：L472、L479 两处 `box.addView(itemText(...))` 挂在 appearBox 内部，按锚点卡 §三「标记边界」不打 `TAG_DYNAMIC`，由 `renderAppearances()` 的 `removeAllViews()` 自管；统一 tag 只标根容器直挂动态行，避免容器内行误入根层清旧集合。
- tag 赋值全量核对（grep `.tag =` 实测 12 处赋值，无一处给固定控件写 tag；除 L178 判断句外全部赋值 `TAG_DYNAMIC`，无第二套 tag 口径）：L189、L209、L242、L264、L318、L330、L371、L382、L424、L431、L441、L447。
- 六类归类：同名分组小标题（L424）/ 提示行（L441）/ 候选行（L447，另含兜底行 L431）✓；出场摘要行（L242、L264）✓；最近出场标题 / 行（L318、L330）✓；同现标题 / 行（L371、L382）✓；年代行 / 档案说明行（L189、L209）✓；出场段落行按设计归容器内自管。
- 结论：根层 12 处 addView 与 12 处 tag 一一配对，无漏挂；本项 PASS。

### 3. 固定控件安全 —— PASS

- 判据：`clearDynamicViews` 删除条件只认 tag（`child.tag == TAG_DYNAMIC`），永不可能命中 `layout_appear` 或其它 XML 固定节点。
- 落点：`PersonDetailActivity.kt:172-180`
  - L173 `val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return`
  - L174 `val root = appearBox.parent as? LinearLayout ?: return`
  - L176-178 倒序遍历，`if (child.tag == TAG_DYNAMIC) root.removeViewAt(i)`
- XML 核对（`activity_person_detail.xml` 逐节点读）：内层垂直 LinearLayout 固定直接子 View 共 8 个（索引 0 头部横向 LinearLayout、1 `tv_name`、2 `tv_life`、3 `tv_meta`、4 `tv_alias`、5 分隔线 View、6「出场段落」TextView、7 `layout_appear`）；XML 内无任何 `android:tag` 属性，固定节点 tag 恒为 null。
- 代码侧核对：本文件全部 `.tag =` 赋值仅落在新建动态 TextView 上，无一处向 XML 固定节点写 tag；appearBox 自身不打 tag。
- 推演：`null == TAG_DYNAMIC` 为 false，8 个固定节点与 appearBox 均不在删除集合；L173-174 容器或父布局取不到时早退，不裸删。
- 结论：固定控件不可能被 tag 清旧误命中；本项 PASS。

### 4. 两次渲染不叠加 —— PASS（静态推演 + Python 视图树模拟）

- 判据：模拟 `renderFor` → `renderFor`（onNewIntent 重建路径）：第二轮 0 重复行、0 重复小标题、appearBox 仍在根容器、固定 8 子 View 完好；旧缺陷（appearBox 被误删 + 首行动态行残留孤儿）必须复现不出来。
- 模拟模型：固定 8 子 View（F0..F7，F7=appearBox）；动态行插在 appearBox 之前；`clearDynamicViews` 按 `tag == DYN` 倒序移除；两轮各走一遍「清旧 → 插入」。富数据场景构造：年代 1、档案说明 2、摘要 1、最近出场标题 + 行 3、同现标题 + 行 2、分组标题 + 提示 + 候选 2，共 15 条动态行。
- 真实输出（Python 视图树模拟，未编译）：

```
第1轮清旧移除=0 插入动态行=15 现存动态行=15
第2轮清旧移除=15 插入动态行=15 现存动态行=15
第2轮小标题=['recentTitle', 'coTitle', 'groupTitle'] 重复标题=[]
第2轮重复动态行=[]
appearBox(F7) 仍在根容器: True
固定 8 子 View 完好且 tag 全为 null: True
根容器总子 View 数=23（固定8 + 动态15）
```

- 对照旧缺陷：旧计数口径下第二轮 appearBox 右移后落入 `[baselineChildCount, childCount-1]` 被 `removeViewAt` 误删、首插行残留；新口径下第二轮清旧只移除 15 条旧动态行，F7 与 F0..F6 全部幸存，旧误删 / 残留路径在静态推演中复现不出来。
- 备注：模拟行数 15 为本构造富数据场景值，真实数据下行数随出场 / 同现 / 分组数量变化；本模拟只验证「不叠加、不残留、容器在、固定控件完好」四项属性，不对行数做断言。
- 结论：两轮渲染不叠加成立；本项 PASS（静态面，真机行为列入未验证项）。

### 5. appearBox 空判 —— PASS

- 判据：`renderAppearances` 已补 `?: return`（或既有等价守卫）；`clearDynamicViews` 后调用 `renderAppearances` 不再有 NPE 裸调路径。
- 落点：`PersonDetailActivity.kt:467` `val box = findViewById<LinearLayout>(R.id.layout_appear) ?: return`；L468 `box.removeAllViews()` 在空判之后；L466 注释说明防未来误删导致 NPE。
- 对照：旧实现（父版）`findViewById` 后直接裸调 `box.removeAllViews()`，无空判；本单补上守卫。
- 双处空判：`clearDynamicViews()` L173 取不到 appearBox 即 return；`renderAppearances()` L467 取不到即 return。两条清旧 / 重绘路径均无裸 `removeAllViews()` / 裸 `.parent` NPE 入口（其余 helper 的空判写法不一致问题见 N-1，属观察项，不在本判据阻断面内）。
- 结论：本项 PASS。

### 6. 回归面 —— PASS（静态面）

- Q-791 同现块：`insertCoAppearances` L356-399 完好；零结果整块省略 L367；跳转 extra `name` / `personId` L387-388；anchorLabel 显式读入口 Intent L390-392；`runCatching` 容错 L362 未动。块内旧自清循环撤除属本单设计收口（锚点卡 §三），数据源 / 排序 / 零结果条件未改。
- Q-787 最近出场块：`insertRecentAppearances` L289-350 完好；`RECENT_LIMIT = 3` L521；排序 order 降序 → eventTime 降序 L310-313；跳转 extra `bookUrl` / `index` / `chapterPos=0` L340-342；口径与摘要行同源 L297-302 未动。
- Q-784 摘要行：`insertAppearanceSummary` L220-282 完好；本书 / 全库前缀 `scopeLabel` L257；箭头 L260；TalkBack 双分支 L266；跳转 extra L274-276；零记录兜底文案分支 L238-239 未动。
- Q-766 分组块插入位置：L416-419 向前回溯定位「出场段落」标题 TextView、找不到退回 appearBox 紧前插入点的逻辑完好。
- Q-762 anchorLabel 口径：L79（renderFor 内 `this@PersonDetailActivity.intent`）、L390（同现块监听）、L454（分组块监听）三处均显式读 Activity 入口 Intent，无局部形参遮蔽。
- Q-795 renderFor / onNewIntent / singleTop：`renderFor` L63；`onNewIntent` L49-55 顺序 L50 `super.onNewIntent` → L53 `setIntent(intent)` → L54 `renderFor(intent)`，setIntent 在渲染之前；Manifest `PersonDetailActivity` L144 声明、L147 `launchMode="singleTop"` 完好（本单 diff 未改 Manifest，singleTop 自父提交 f73cba6c 沿袭）。
- 文件域：`git diff --numstat 74e45baa 7dce80b5` 生产改动仅 `PersonDetailActivity.kt`（53 / 45）；diff 不含 `ink/`、`help/person/`、XML、Manifest、测试件。
- 结论：回归面静态完好；本项 PASS（编译 / 真机面列入未验证项）。

## 返工要求表

- 阻塞返工项：无。判据 1-6 静态全部成立，无 FAIL 级缺陷。
- 观察项处置：见「新发现问题」节，N-1 / N-2 / N-4 登记待裁小单，不阻断本单编译面验收。

## 未验证项

- 编译 / 单测真值：未本地编译（禁本地编译红线，未跑 gradle / kotlinc / javac / 单测）；clean 编译、`testAppDebugUnitTest` 全绿与否待云端 CI；类型推断、重载解析、泛型约束、协程契约只有编译器能判。
- 编译面风险清单：本单无新增 import（diff 实测 import 段零增减）；无新增 public 入口；`TAG_DYNAMIC` 为 companion 私有 const；改动集中在私有方法体重写、私有常量替换、既有 `?: return` 守卫补写。快照证据包标记的「onCreate：private → public」为脚本启发式误报，`onCreate` 实际仍是 override 入口，签名未变。若 CI 报错，嫌疑面仅为 `child.tag == TAG_DYNAMIC` 的 `Any?` 与 `String` 相等比较（kotlin `==` 空安全，静态判断可编译）与 `getChildAt(i)` 可空性，需以云端编译结果为准。
- 真机栈行为：singleTop 仅复用栈顶实例，非栈顶走标准新建；跨入口栈层数与栈叠加是否消除，未上机验证。
- 清旧行为：不叠加 / 不残留 / 容器完好的结论来自静态推演 + Python 视图树模拟，未在真机或仪器化测试复现；模拟为构造富数据场景，真实数据分布未上机走查。
- 两轮渲染的真实数据分支（零记录兜底、空分组、空同现、空最近出场）在模拟中未逐分支构造；各分支行是否正确打 tag 已由判据 2 的逐处 grep 覆盖，但运行期叠加行为未上机。
- 工作区存量改动（InkBubble.kt、data_scripts、docs 多份）不属本单提交，未在本报告范围内核验。

## 脚本与真实输出（可复跑）

### A. `git diff --stat 74e45baa 7dce80b5` 与 `git diff --name-only`

```
 .../io/legado/app/ui/main/PersonDetailActivity.kt  | 98 ++++++++++++----------
 1 file changed, 53 insertions(+), 45 deletions(-)

app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt
```

`git diff --numstat 74e45baa 7dce80b5`：

```
53	45	app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt
```

### B. 任务书指定组合 grep（该文件实测）

命令：`grep -n "TAG_DYNAMIC\|baselineChildCount\|clearDynamicViews\|person_detail_recent_appearances\|person_detail_co_appearances\|layout_appear\|childCount\|removeViewAt" app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`

```
65:        // XML 固定控件（含 layout_appear 容器）一律不动；容器内旧行由 renderAppearances() 自行 removeAllViews。
66:        clearDynamicViews()
168:     * 移除上一轮重建残留的动态行：只按统一 tag [TAG_DYNAMIC] 精确移除根容器内本页动态插入的 View。
169:     * 为什么不用基线子 View 计数：动态行插在 layout_appear 之前，计数倒删会把右移后的 appearBox 误删并残留孤儿行（Q-801 D-1）；
172:    private fun clearDynamicViews() {
173:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
175:        // 倒序遍历：removeViewAt 不改变尚未遍历的低下标相对位置；只认 tag，固定控件 tag 为 null 不受影响。
176:        for (i in root.childCount - 1 downTo 0) {
178:            if (child.tag == TAG_DYNAMIC) root.removeViewAt(i)
184:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear)
189:        row.tag = TAG_DYNAMIC
195:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear)
209:            row.tag = TAG_DYNAMIC
221:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
242:            row.tag = TAG_DYNAMIC
264:        line.tag = TAG_DYNAMIC
290:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
304:        // 防叠加：旧块已由 renderFor 入口的 clearDynamicViews() 按统一 TAG_DYNAMIC 清掉，本方法不再重复清旧，避免两套清旧口径并存（Q-801）。
318:        title.tag = TAG_DYNAMIC
330:            line.tag = TAG_DYNAMIC
354:     * 数据源 [PersonDirectory.coAppearedPersonIds]；零结果整块省略；旧块由 renderFor 入口 clearDynamicViews() 按统一 tag 清旧防叠加（Q-801）。
357:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
364:        // 防叠加：旧块已由 renderFor 入口的 clearDynamicViews() 按统一 TAG_DYNAMIC 清掉，本方法不再重复清旧（Q-801）。
371:        title.tag = TAG_DYNAMIC
382:            line.tag = TAG_DYNAMIC
407:        val appearBox = findViewById<LinearLayout>(R.id.layout_appear) ?: return
424:        groupTitle.tag = TAG_DYNAMIC
431:            emptyLine.tag = TAG_DYNAMIC
441:            hintLine.tag = TAG_DYNAMIC
447:            line.tag = TAG_DYNAMIC
467:        val box = findViewById<LinearLayout>(R.id.layout_appear) ?: return
525:         * rebuild 时 clearDynamicViews() 只按 tag 精确移除，XML 固定控件（含 layout_appear）永不入删除集合（Q-801）。
527:        private const val TAG_DYNAMIC = "person_detail_dynamic"
```

- `baselineChildCount`：文件内与 app/src 全仓零命中；`person_detail_recent_appearances` / `person_detail_co_appearances`：全仓零命中。

### C. `python3 data_scripts/acceptance-evidence.py --paths <该文件>`（原样贴出）

```
## 验收证据包（acceptance-evidence.py）

### 1. 改动面
- `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`（状态 ??，529 行）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`
- **check-onboarding.py**：FAIL（rc=1）`(本轮改动报告)`
  - FAIL docs/修复-Q-796-关系图共现数据源.md：缺「守则回执」块
  - FAIL docs/修复-Q-799-气泡出场摘要.md：缺「守则回执」块
  - FAIL docs/验收-D20测试返工-2026-11-30.md：逐字引用不足 3 条（实际 0）
  - FAIL docs/验收-GlobePick补验-2026-11-30.md：指纹行缺少正确格式（docs/机制-xxx.md=<sha256 前 12 位>）
  - FAIL docs/验收-GlobePick补验-2026-11-30.md：逐字引用不足 3 条（实际 0）
  - FAIL docs/验收-U1接线app委托core-2026-11-30.md：引用回源失败（守则里找不到这句）：每条销项须给证据：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据
  - FAIL docs/验收-U1组件交互契约-2026-11-30.md：逐字引用不足 3 条（实际 0）
  - FAIL docs/验收-core端口补测-2026-11-30.md：指纹行缺少正确格式（docs/机制-xxx.md=<sha256 前 12 位>）
  - FAIL docs/验收-core端口补测-2026-11-30.md：逐字引用不足 3 条（实际 0）
  - FAIL docs/验收-复核-Q799-气泡出场摘要.md：引用回源失败（守则里找不到这句）：不采信写码方的自评：它说
  - FAIL docs/验收-复核-Q799-气泡出场摘要.md：引用回源失败（守则里找不到这句）：每条销项须给证据：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据
  - 输出：ONBOARD: FAIL（必读样板未接通 0 处 + 报告问题 11 处）

### 3. 编译面风险清单
- [跨包引用] `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:-`：跨包 import 19 条：android.content.Intent；android.os.Bundle；android.view.View；android.widget.ImageButton；android.widget.LinearLayout；android.widget.TextView；androidx.appcompat.app.AppCompatActivity；io.legado.app.R；io.legado.app.help.ChineseDict；io.legado.app.help.HanConv；io.legado.app.help.bubble.PersonProfileWiring；io.legado.app.help.chrono.Chronology……

### 4. 三值建议
- **结论：FAIL**
- 依据：存在机检 FAIL，按门禁直接判 FAIL，不得写有条件通过或 PASS
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
```

- 说明：上述 check-onboarding FAIL 全部落在工作区存量 docs 报告（Q-796 / Q-799 / D20 / GlobePick / U1 / core 端口等），不在本单 kt 生产改动面内；`--paths` 工作区模式扫到存量文档噪音，与 Q-795 验收单同一现象。

### D. `python3 data_scripts/acceptance-evidence.py --rev 7dce80b5`（提交快照模式，原样贴出）

```
## 验收证据包（acceptance-evidence.py --rev 7dce80b5）

### 1. 改动面
- `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`（状态 M，529 行）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`
- **check-anchor-card.py / check-onboarding.py**：SKIP（rc=0）`(rev 快照模式，报告门禁跳过)`

### 3. 编译面风险清单
- [跨包引用] `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:-`：跨包 import 19 条：android.content.Intent；android.os.Bundle；android.view.View；android.widget.ImageButton；android.widget.LinearLayout；android.widget.TextView；androidx.appcompat.app.AppCompatActivity；io.legado.app.R；io.legado.app.help.ChineseDict；io.legado.app.help.HanConv；io.legado.app.help.bubble.PersonProfileWiring；io.legado.app.help.chrono.Chronology……
- [签名/可见性改动] `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:-`：与 7dce80b5^ 相比可见性漂移：onCreate：private → public

### 4. 三值建议
- **结论：有条件通过（编译面待 CI）**
- 依据：存在编译面敏感改动：签名/可见性改动
- 依据：验收结论不得写成 PASS；编译面以云端 clean 编译 + 单测全绿为准
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
```

- 说明：快照模式三值「有条件通过（编译面待 CI）」仅反映编译面敏感改动启发式标记；「onCreate：private → public」为脚本启发式误报，`onCreate` 仍是 override 入口。快照模式不覆盖本报告判据 1-6 的静态结论。

### E. `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`

```
KOTLIN-LINT: PASS（1 个文件）
```

### F. 两轮渲染静态推演（Python 视图树模拟，输出见判据 4 段）

- 模拟语义：Android `addView(child, index)` 插入 / 倒序 `removeViewAt`；固定 8 子 View tag=null；动态行 tag=DYN；两轮 `renderFor` 各走清旧 + 重挂。

## 新发现问题

1. N-1（待裁）：`insertAnchorEra` L184、`insertProfileNotes` L195 的 appearBox `findViewById` 未接 `?: return` 短路，下一行 `appearBox.parent as? LinearLayout ?: return` 只守卫了转型结果；appearBox 为 null 时 `.parent` 在守卫之前触发 NPE，与其余四个 helper（L221、L290、L357、L407）的 `findViewById(...) ?: return` 写法不统一。本单未恶化该路径（旧实现既有）；tag 方案下 appearBox 由 XML 固定、结构上不被清旧删除，触发条件封闭。建议后续小单把这两处空判写法与其余 helper 对齐。状态：待裁。
2. N-2（待裁）：`renderAppearances()` L465 仍读 `this.intent` 的 `appearances` extra，而非 `renderFor` 形参；沿袭 Q-795 验收 O-2。onNewIntent 已先 `setIntent`，两条路径当前等价，属隐性双口径；建议后续统一为形参读取或在注释钉死。状态：待裁。
3. N-3（已闭环）：证据包 `--paths` 工作区模式 check-onboarding FAIL 11 处全部落在存量 docs 报告，不在本单生产改动面；快照模式对应门禁 SKIP，不构成本单缺陷，仅作噪音记录。状态：已闭环。
4. N-4（待裁）：最近出场 / 同现两块的块内自清循环已随本单撤除，清旧收口到 `renderFor` 入口一处；未来若出现绕过 `renderFor` 入口直接向 root `addView` 的新路径，将失去块内兜底清旧。当前动态插入只在 `renderFor` 一条路径下发生（onCreate、onNewIntent 两个调用方），风险封闭在本 Activity 内；建议后续新增动态块时复用入口清旧口径，不再另起块内自清。状态：待裁。

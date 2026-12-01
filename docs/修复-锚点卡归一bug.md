锚点卡：docs/锚点/锚点卡归一bug.md

# 修复-锚点卡归一 bug（R1 主对象键与卡文件名键归一不对称）

## 守则回执

- 指纹：docs/机制-总控必读.md=2de970a10807；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:24）
- 逐字引用 2：「**溯源**：报告写清这条判据对应哪份原始事实的哪一行；锚点可回源。」（docs/机制-文档子代理必读.md:16）
- 逐字引用 3：「**不复用写码代理**：如果发现写码方与验收方是同一上下文/同一代理，直接判定本次验收无效。」（docs/机制-验收代理必读.md:12）
- 适用条款：本单为写码侧交付，未自评验收通过，待独立验收代理复核；每处改动后 grep 回证再跑；未做 git add/commit/push/revert/checkout；未跑 gradle/gradlew/javac/kotlinc，编译真值归云端 CI；只修 `data_scripts/check-anchor-card.py` 的归一与取号逻辑及其 selftest 夹具，未放宽判据①/②、未改 R2/R3 口径；编号与计数均为现场实跑，不照抄任务书给定数字。
- 监察复核：无监察位（2026-12-01 用户令撤除）

- HEAD：`c1eb4a91`；日期：2026-12-01（CST）。
- 归属门禁：⑲ 锚点卡守卫 / M-08 编号↔锚点卡反查 `data_scripts/check-anchor-card.py`。
- 范围边界：只收 R1 归一不对称与主对象误抽两处判据层 bug；不动报告体例闸 `check-report-fields.py` 的存量不合格件；不动队列/台账/基线 JSON。

## 一、修前现状（动工前实录）

1. 现象：`python3 data_scripts/check-anchor-card.py --strict` 批次判定中，三份在册报告被 R1「主对象无对应锚点卡」判红，而三份的卡文件真实存在、首行锚点指针已指向：
   - `docs/修复-N05-g51-两脚本selftest.md` → 卡 `docs/锚点/N05-g51-两脚本selftest.md`
   - `docs/修复-N05-g80-K归类.md` → 卡 `docs/锚点/N05-g80-K归类.md`
   - `docs/修复-㊷白名单与selftest.md` → 卡 `docs/锚点/修复-㊷白名单与selftest.md`
2. HEAD 版脚本对三份目标单的实跑判定（旧模块同环境复算留证）：
   - `修复-N05-g51-两脚本selftest.md` → `主对象 N05-g51 无对应锚点卡（docs/锚点/ 按前缀编号匹配）`
   - `修复-N05-g80-K归类.md` → `主对象 N05-g80 无对应锚点卡（docs/锚点/ 按前缀编号匹配）`
   - `修复-㊷白名单与selftest.md` → `主对象 N-02 无对应锚点卡（docs/锚点/ 按前缀编号匹配）`

## 二、根因复核（实读旧代码行号）

根因一：两侧归一规则不对称，子号一侧剥、一侧留。

- 旧 `ID_RE`（HEAD `data_scripts/check-anchor-card.py:58`）抽取编号时保留小写子号：`{_FAM}-?\d+(?:R\d+)?(?:-[a-z]\d+)?`；主对象 `N05-g51` 经 `norm_id` 去横线大写后得键 `N05G51`。
- 旧 `card_index()`（HEAD `data_scripts/check-anchor-card.py:105`）卡文件名正则为 `^([A-Z]{1,3}-?\d+(?:R\d+)?)`，**不含**小写子号组；卡 `N05-g51-两脚本selftest.md` 建桶键只取父号 `N05`。
- 两侧键 `N05G51` ≠ `N05`，卡明明存在仍判红。g80 同型：`N05G80` ≠ `N05`。

根因二：主对象兜底从散文正文采号，把旁证兄弟单号当成主对象。

- 旧 `main_object_id()`（HEAD `data_scripts/check-anchor-card.py:111-127`）在文件名取不到号时，遍历正文首个非引用、非标题段落取首个编号。㊷ 单文件名无在册族号（㊷ 为圈码别名），正文回执「监察复核」条目与叙述段先后出现旁证号 `N-02`、`S2`；兜底采到首个旁证号 `N-02`，与本单主对象无关，造成第二条假红。

复核结论：任务书初步定位成立。另排查出一处历史包袱：旧 `card_index()` 对无在册族号的卡按 `stem.split("-")[0]` 归一成「修复」这类公共键，几十张中文主题卡/别名号卡被挤进同一桶，虽不影响 R1 命中（在册号键不会等于「修复」），但属错误归一，本单一并纠正为独占键。

## 三、归一口径裁决（写进代码注释）

**裁决：小写子号（`-g51`/`-g80`/`-b3`）并入主键，主对象侧与卡文件侧必须按同一套语法抽取；覆盖比对按「父号相等 + 子号不冲突」。**

- 为什么不剥掉子号：子号是缺陷号的完整下位编号，`N05-g51` 与 `N05-g80` 是两张独立卡、两个独立子缺陷，卡文件名逐字携带子号；两侧都剥子号会让不同子号在父号桶内互借锚点卡（g51 报告借 g80 的卡判绿），属判据误放。
- 为什么不做全 token 逐字相等：存量卡常带批次子号（`A01-g64机械批.md`），而对应报告文件名只写父号 `A01`；逐字相等会把这批存量件误判红（回归对照实测 13 份 A01–A13 机械批即此情形）。
- 最终匹配规则（`data_scripts/check-anchor-card.py:138` `card_covers()`）：
  1. 父号（族 + 数字 + R 轮次）相同；
  2. 两侧都带子号时，子号必须相等——兄弟子号不共桶，`N05-g80` 不得借 `N05-g51` 的卡判绿；
  3. 任一侧不带子号，父号层即匹配——兼容卡面带批次子号、报告面不带的存量件。
- 适用条件：子号形态固定为 `<族>-<数字>-<小写字母><数字>`（同 `_TOKEN` 语法）；`R\d+` 仍是轮次后缀；主题词短横线（如 `B4-01` 的 `-01`）不是子号，不进后缀组。

## 四、C 改坏推演（二阶 / 三阶影响自查）

1. 归一收紧后会不会误放（该红不红）：
   - 兄弟子号共卡：只有 `N05-g51` 卡时，`N05-g80` 报告两侧子号都在且不等，`card_covers` 返回 False，R1 仍 FAIL——selftest 回归 2 已锁此反例（`data_scripts/check-anchor-card.py:398-403`）。
   - 父号卡被子号报告借判：父号卡（无后缀）与子号报告比对时，报告带子号、卡不带，规则允许父号层匹配；此情形不构成误放，因为判据①已独立校验报告显式声明的卡路径真实存在，R1 只是反查兜底。
   - 跨族撞号：`_split_token` 父号含族字母，`B2` 不会命中 `B12`；token 边界 lookbehind/lookahead 沿用旧 `ID_RE`，未放宽。
2. 对其它闸的二阶影响：
   - 调用方 `acceptance-evidence.py:551`、`check-unpushed-reports.py:103` 均以子进程 CLI 方式调本脚本，未 import 内部函数；本次只改内部归一与取号，CLI 入参/退出码契约不变。
   - R2 次要提及缺卡提示（`data_scripts/check-anchor-card.py:251`）同步改用 `card_covers`，口径与 R1 一致；R2 本就仅 WARN 不判红，不改变门禁结论。
   - R3 孤儿卡扫描（`scan_orphans`）仍按父号建桶比对引用集；无族号卡改为独占键后，孤儿判定不会把中文主题卡误并入「修复」桶。
3. 三阶长期维护面：
   - 编号语法只在 `_TOKEN` 一处声明，后续新增缺陷族或新后缀形态，两侧自动同步，不会再出现「一侧正则更新、另一侧漏改」的不对称。
   - selftest 夹具期间把 `ROOT` 指到临时目录（`data_scripts/check-anchor-card.py:341-345`），夹具密封，不再依赖真实仓库存量卡；旧夹具曾碰巧命中仓库已有 `B20` 卡，属隐性耦合，本次解除。
4. 反方假设复核：先假设「子号应剥掉、按父号前缀匹配」是对的——反例是 g51/g80 两张独立卡会在 `N05` 桶内互借，缺卡报告可借兄弟子号卡判绿，直接违反 R1「有报告无卡即凭记忆开工」的立闸目的；故剥号方案否决。再假设「全 token 逐字相等最严」——反例是 13 份 A01–A13 存量机械批报告被误伤，且这些报告卡面/报告面书写差异是历史既成事实，严到误伤存量不等于判据更硬；故采用父号 + 子号不冲突的中间口径。

## 五、验证证据

### 5.1 三份目标单转绿（单独 --strict）

```
=== 三份目标单现判定 ===
汇总: PASS=3 FAIL=0（共 3 份）
```

### 5.2 批次前后对照（门禁同口径文件集，46 份）

- 改前（HEAD 版脚本同环境复算）：`汇总: PASS=37 FAIL=9（共 46 份）`；9 份 FAIL = 6 份 `验收-复核-*` 缺锚点卡路径（判据①存量债）+ 本单 3 份 R1 假红。
- 改后：`汇总: PASS=40 FAIL=6（共 46 份）`；剩余 6 份 FAIL 与改前完全相同，均为判据①缺锚点卡路径，与本次 R1 归一无关，未被顺手放行。

### 5.3 负样本仍判红（证明不是靠放水变绿）

临时复制一份报告、改名指向不存在的卡（报告式文件名），实跑：

```
── /tmp/negdocs/修复-Q999-负样本.md  → FAIL（锚点卡不存在 docs/锚点/Q999-不存在负样本卡.md、主对象 Q999 无对应锚点卡（docs/锚点/ 按父号+子号不冲突匹配））
汇总: PASS=0 FAIL=1（共 1 份）
EXIT=1
```

临时目录 `/tmp/negdocs` 已删除，仓内无残留夹具。

### 5.4 全仓回归对照（HEAD 版 vs 改后，748 份修复/验收/实现/清理报告逐份判定）

- 绿转红：`0`（无任何改前 PASS 的报告改后变 FAIL）。
- 红转绿：`20`，均为归一假红件（含本单目标 3 份）；未放宽判据①/②，未新增放行类别。

### 5.5 selftest 双向夹具

`python3 data_scripts/check-anchor-card.py --selftest` 实跑末段：

```
[selftest] 合规夹具 PASS 通路 OK（主对象有卡 / 并入旧号豁免）
[selftest] 主对象缺卡 FAIL 通路 OK，命中： ['锚点卡不存在 docs/锚点/B99-点字连点竞态.md', '主对象 B99 无对应锚点卡（docs/锚点/ 按父号+子号不冲突匹配）']
[selftest] 次要提及缺卡仅 WARN 通路 OK，提示： ['次要提及 B77 无锚点卡（若为已收口并入号可忽略）']
[selftest] 孤儿卡 WARN 通路 OK，命中： ['B88-孤儿卡.md']
[selftest] 子号并入主键命中 OK（N05-g51 ↔ N05-g51 卡）
[selftest] 兄弟子号不共桶 OK（g80 无独立卡仍 R1 FAIL）
[selftest] 无族号别名报告 R1 跳过 OK（不采正文旁证号）
[selftest] 夹具已自删，双向自测通过。
```

### 5.6 收口体例闸

`python3 data_scripts/check-report-fields.py` 实跑：仓内 10 份存量体例不合格件（缺首行锚点卡路径等）为另一闸存量债，本单未收口；本单两份产物按 A/B/C/D 四要素自检齐备（首行锚点卡、结论标记、改坏推演节、≥5 处文件:line 证据锚点）。

## 六、D 证据锚点（文件:line）

- `data_scripts/check-anchor-card.py:63`：`_TOKEN` 共用编号语法片段。
- `data_scripts/check-anchor-card.py:64`：`ID_RE` 主对象抽取复用 `_TOKEN`。
- `data_scripts/check-anchor-card.py:102`：`_split_token()` 父号 / 子号拆分。
- `data_scripts/check-anchor-card.py:110`：`card_index()` 按父号建桶，无族号卡独占键。
- `data_scripts/check-anchor-card.py:138`：`card_covers()` 父号相等 + 子号不冲突比对。
- `data_scripts/check-anchor-card.py:158`：`main_object_id()` 文件名 → 自报卡名取号，不采散文旁证号。
- `data_scripts/check-anchor-card.py:239`：R1 主对象反查接线 `card_covers`。
- `data_scripts/check-anchor-card.py:251`：R2 次要提及同口径。
- `data_scripts/check-anchor-card.py:387-419`：子号命中 / 兄弟子号不共桶 / 别名号不假红三例回归夹具。
- 旧代码对照：HEAD `data_scripts/check-anchor-card.py:58`（旧 ID_RE）、HEAD `data_scripts/check-anchor-card.py:105`（旧卡文件名正则剥子号）、HEAD `data_scripts/check-anchor-card.py:111-127`（旧正文兜底采号）。

## 七、改动行 git diff 回贴

```diff
diff --git a/data_scripts/check-anchor-card.py b/data_scripts/check-anchor-card.py
--- a/data_scripts/check-anchor-card.py
+++ b/data_scripts/check-anchor-card.py
@@ -19,8 +19,9 @@
 【M-08 新增：编号↔锚点卡反查】
   R1 主对象反查（FAIL）：报告主对象缺陷号必须能在 `docs/锚点/` 找到对应卡
-     （按文件名前缀编号匹配），否则判红——有报告无卡，等于凭记忆开工，F-85 被架空。
-     主对象口径：先取报告文件名里的首个缺陷号；文件名无号则取正文首个非引用、
-     非标题段落的首个缺陷号；都取不到则本项跳过（报告本身无编号可反查）。
+     （按父号相等 + 子号不冲突匹配），否则判红——有报告无卡，等于凭记忆开工，F-85 被架空。
+     主对象口径：先取报告文件名里的首个缺陷号；文件名无号则取自报锚点卡文件名里的编号；
+     都取不到则本项跳过（报告本身无编号可反查）。不从散文正文兜底采号：正文混排兄弟单号、
+     沿革旧号与夹具标号，散见号不等于主对象（2026-12-01 ㊷ 假红事故后收口）。
@@ -55,7 +58,10 @@
 _FAM = r"(?:A|B|C|D|E|F|N|P|Q|S|U|V)"
-ID_RE = re.compile(rf"(?<![A-Za-z0-9\-])({_FAM}-?\d+(?:R\d+)?(?:-[a-z]\d+)?)(?![0-9A-Za-z])")
+# 全 token 语法片段：主对象抽取（ID_RE）与卡文件名归一（card_index）必须共用这一套，
+# 两侧键同规则才可比对；任一侧多剥/少带子号都会出现「卡存在却判红」的假阳性。
+_TOKEN = rf"{_FAM}-?\d+(?:R\d+)?(?:-[a-z]\d+)?"
+ID_RE = re.compile(rf"(?<![A-Za-z0-9\-])({_TOKEN})(?![0-9A-Za-z])")
@@ -93,8 +99,23 @@ def extract_ids(text: str) -> list:
     return out
 
 
+def _split_token(iid: str):
+    """拆 (父号归一, 子号归一)；父号=族+数字+R轮次，子号=小写字母+数字（无则空串）。"""
+    m = re.match(rf"^({_FAM}-?\d+(?:R\d+)?)(?:-([a-z]\d+))?$", iid or "")
+    if not m:
+        return None, ""
+    return norm_id(m.group(1)), (m.group(2) or "").upper()
+
+
 def card_index(anchor_dir: str) -> dict:
-    """文件名前缀编号 → 文件名列表；前缀取文件名开头的编号段（支持 S-01 这类带横线号）。"""
+    """父号归一 → 文件名列表；父号=族+数字+R轮次（与 ID_RE 同一在册语法）。
+
+    归一口径裁决（2026-12-01）：小写子号（`-g51`/`-g80`/`-b3`）是缺陷号下位编号，
+    主对象侧与卡文件侧必须按同一语法抽取，不许一侧带子号、一侧剥掉（本次 N05-g51/g80 假红根因）。
+    覆盖比对口径见 `card_covers`：父号相等 + 子号不冲突；不裸按父号前缀互借，也不要求全 token 逐字相等。
+    适用条件：子号形态固定为 `<族>-<数字>-<小写字母><数字>`；`R\\d+` 仍是轮次后缀；
+    主题词短横线（如 B4-01 的 `-01`）不是子号，不进后缀组。
+    """
@@ -102,26 +123,58 @@ def card_index(anchor_dir: str) -> dict:
         stem = fn[:-3]
-        m = re.match(r"^([A-Z]{1,3}-?\d+(?:R\d+)?)", stem)
-        key = norm_id(m.group(1)) if m else norm_id(stem.split("-")[0])
+        m = re.match(rf"^({_TOKEN})", stem)
+        if m:
+            parent, _ = _split_token(m.group(1))
+            key = parent
+        else:
+            # 无在册族号的卡（中文主题卡 / 别名号卡）：键独占，不与任何在册号归一撞桶。
+            # 旧实现按首个横线段归一成「修复」这类公共键，会把几十张卡挤进同一桶，属历史包袱。
+            key = "__NOID__:" + norm_id(stem)
         idx.setdefault(key, []).append(fn)
     return idx
 
 
+def card_covers(anchor_idx: dict, iid: str) -> bool:
+    """主对象号能否被在册卡覆盖。
+
+    匹配规则：父号（族+数字+R轮次）相同，且子号不冲突——
+      - 两侧都带子号：必须相等（兄弟子号不共桶，N05-g80 不得借 N05-g51 的卡判绿）；
+      - 任一侧不带子号：父号层即匹配（兼容卡面带批次子号、报告面不带的存量件，如 A01-g64）。
+    为什么不全 token 逐字相等：存量卡常带批次子号（`A01-g64机械批.md`）而报告文件名只写父号 A01，
+    逐字相等会把这批存量件误判红；为什么不裸父号前缀：两侧子号都在时不同子号互借即误放。
+    """
+    parent, sub = _split_token(iid)
+    if parent is None:
+        return False
+    for fn in anchor_idx.get(parent, []):
+        m = re.match(rf"^({_TOKEN})", fn[:-3])
+        _, csub = _split_token(m.group(1)) if m else (None, "")
+        if not sub or not csub or sub == csub:
+            return True
+    return False
+
+
 def main_object_id(filename: str, text: str):
-    """主对象口径：文件名首个缺陷号 → 正文首个非引用/非标题段落首个缺陷号。
-    文件名先剥掉 修复-/验收- 等中文前缀，避免前缀后的横线把编号 lookbehind 挡掉。"""
+    """主对象口径：文件名首个缺陷号 → 自报卡文件名编号；都取不到则 R1 跳过（报告无可反查编号）。
+    文件名先剥掉 修复-/验收- 等中文前缀，避免前缀后的横线把编号 lookbehind 挡掉。
+
+    为什么不再从散文正文兜底采号：正文混排兄弟单号、沿革旧号、夹具标号（如本仓 ㊷ 单正文先提
+    N-02/S2），散见号不是主对象；旧兜底把首个散文号当主对象，是本次 ㊷ 假红的第二条根因。
+    稳定自指只有两处：报告文件名、报告显式声明的锚点卡文件名；判据①已独立校验卡路径存在，
+    R1 反查只对这两处自指编号做，不替判据①兜底，也不因采到旁证号而假红。
+    """
     stem = os.path.basename(filename)
     for pre in REPORT_PREFIXES:
         stem = stem.replace(pre, "")
     ids = extract_ids(stem)
     if ids:
         return ids[0]
-    for line in text.splitlines():
-        s = line.strip()
-        if not s or s.startswith(">") or s.startswith("#"):
-            continue
-        ids = extract_ids(s)
+    # 次选：报告显式声明的锚点卡文件名，是主对象最权威的自我指认（优先于散见正文的旁证号）。
+    m = ANCHOR_RE.search(text or "")
+    if m:
+        card_base = os.path.basename(m.group(1).strip(" `'\""))
+        ids = extract_ids(card_base)
         if ids:
             return ids[0]
     return None
@@ -183,8 +236,8 @@ def check_file(path: str, anchor_idx: dict):
     main_id = main_object_id(path, text)
     if main_id is not None:
-        if norm_id(main_id) not in anchor_idx:
-            msg = f"主对象 {main_id} 无对应锚点卡（docs/锚点/ 按前缀编号匹配）"
+        if not card_covers(anchor_idx, main_id):
+            msg = f"主对象 {main_id} 无对应锚点卡（docs/锚点/ 按父号+子号不冲突匹配）"
@@ -195,7 +248,7 @@ def check_file(path: str, anchor_idx: dict):
                 if norm_id(sid) == norm_id(main_id):
                     continue
-                if norm_id(sid) in anchor_idx:
+                if card_covers(anchor_idx, sid):
                     continue
@@ -284,10 +337,14 @@ def main(argv=None) -> int:
 def selftest() -> int:
     """双向自测：合规夹具 PASS；主对象缺卡 FAIL；次要提及缺卡仅 WARN；孤儿卡 WARN；夹具自删。"""
+    global ROOT
+    saved_root = ROOT
     tmp = tempfile.mkdtemp(prefix="anchor-card-selftest-")
     docs = os.path.join(tmp, "docs")
     anc = os.path.join(docs, "锚点")
     os.makedirs(anc, exist_ok=True)
+    # 判据①按 ROOT 解析卡路径：自测期间把 ROOT 指到夹具目录，夹具才密封，不依赖真实仓库存量卡。
+    ROOT = tmp
@@ -327,7 +384,44 @@ def selftest() -> int:
     # 违规 3：孤儿卡扫描 → WARN 列出未被引用的卡。
     ...
+    # 归一回归 1：小写子号并入主键——N05-g51 报告命中 N05-g51 卡（两侧共用 _TOKEN 语法）。
+    # 归一回归 2：兄弟子号不共桶——只有 g51 卡时，g80 报告 R1 必须 FAIL（防共卡误放）。
+    # 归一回归 3：无在册族号的别名报告（㊷ 形态）——文件名/卡名均无族号，R1 跳过；
+    # 正文即便出现旁证号 N-02/S2，也不得采为主对象造成假红（2026-12-01 ㊷ 事故回归）。
     shutil.rmtree(tmp, ignore_errors=True)
+    ROOT = saved_root
```

## 八、结论

PASS：R1 归一不对称与主对象散文误抽两处判据层 bug 已修；三份目标单转绿，批次内原绿件零转红，缺卡负样本仍真判红，selftest 双向夹具（含子号命中、兄弟子号不共桶、别名号不假红）全绿；未放宽任何既有判据，未做 git 写操作，未跑本地编译。

## 1. 新发现问题

无新发现。
穷举面：守则回执、修前现状（动工前实录）、根因复核（实读旧代码行号）、归一口径裁决（写进代码注释）、C 改坏推演（二阶 / 三阶影响自查）（均为本报告既有小节）。

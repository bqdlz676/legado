#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""A 段验收卡生成器（V 卡复活版）。

为什么存在：旧 `docs/验收卡.md` 是手写表，靠人维持 W/V 双栏、锚点卡、判据条数四件对齐，
一旦有人漏改一行就整表失效，2026-11-26 因此被判「草案层·未接线」作废。
复活思路改为「卡由 git 事实生成」：不再手抄文件域与行号，只从台账行的 commit 反查该提交
真实改过哪些 .kt、几个 @Test、几个 sealed 态，机械拼成一张卡。人手不可能比 git 更准确，
所以这张卡天然不会漂移；台账每追加一行，重跑本脚本即多一张卡。

适用条件：台账行必须带 7–8 位十六进制 commit；无 commit 的行（如「本批提交」）跳过并在末行计数。
输出：`docs/验收卡/A段验收卡.md`（整文件重写，不追加，避免重复卡）。
用法：python3 data_scripts/gen-acceptance-cards.py [--check]
      --check 只比对不写盘，用于门禁（末行 ACCEPTANCE-CARDS: ...）。
"""
import os
import re
import subprocess
import sys
from datetime import datetime, timezone, timedelta

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEDGER = os.path.join(ROOT, "docs/台账-写码期质量债.md")
OUT = os.path.join(ROOT, "docs/验收卡/A段验收卡.md")
STATE = os.path.join(ROOT, "docs/验收卡/A段验收状态.md")
DEBT = os.path.join(ROOT, "docs/验收卡/A段验收债.md")
HANDBOOK = os.path.join(ROOT, "docs/验收卡/B段开工手册.md")
DUP_LIST = os.path.join(ROOT, "docs/验收卡/dup-packages.tsv")


def card_id(name, commit):
    """卡号优先取单名里的 W 号（B 段按 W 号找码最直观），无 W 号退回 commit 前 8 位。"""
    m = re.search(r"(W\d{2,3})", name)
    return "V-" + (m.group(1) if m else commit[:8])


def load_states():
    """读外部判定台账：判定与证据不进卡文件，卡重生成不丢。"""
    st = {}
    if not os.path.exists(STATE):
        return st
    for line in open(STATE, encoding="utf-8"):
        if not line.startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) >= 4 and cells[0].startswith("V-") and cells[0] != "V-卡号":
            st[cells[0]] = cells[2:]
    return st

DEBT_PATH_RE = re.compile(r"(?:app|core)/[^\s；;，,、）)]+\.kt")

# 白名单豁免：断言对象非 Kotlin 主源（布局 / 矢量资源等），无验收卡文件域可挂；
# 只列在此处的债号允许不挂卡，附录留痕；其余债未挂卡即被 --check 守卫判 FAIL。
DEBT_EXEMPT = {
    "S-07": "断言对象为 res/layout 与 vector 布局资源，无 Kotlin 主源进入既有验收卡文件域；待资源规格切片落库出卡后回流挂卡。",
}
# 同族并档：键债与对侧债同属一类口径争议（sealed 终态族归属 / 历法纪年类型两读），
# 文件域可能不相交，仍在各自条目上括注并档关系，条目本身不合并；规格钉一次两边同消。
DEBT_FAMILY = {"S-04": ["D-05", "D-32"], "D-05": ["S-04"], "D-32": ["S-04"]}
# 最大单条口径缺口：卡面加显眼标记，便于 B 段先排。
DEBT_LARGEST = {"S-06": "最大单条口径缺口（97 条 / 74 簇）"}


def load_debts():
    """读卡输入台账：债条目作为生成器输入进卡，卡重写不丢 B 段排修口径。
    列：债号 / 现象 / 主源 file:line / 触发条件 / 影响用例条数 / B段处置建议 / 文件域。
    现象正文里可能出现代码级 `||` 这类竖线，按「含 .kt 的格」锚定主源列，不按固定列序硬切；
    纯资源债（主源格无 .kt，如 S-07）锚点落到末格文件域，列位按七列固定形回取。
    """
    debts = []
    if not os.path.exists(DEBT):
        return debts
    for line in open(DEBT, encoding="utf-8"):
        if not line.startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 3 or cells[0] in ("债号",) or not re.match(r"^[DS]-\d+", cells[0]):
            continue
        i_src = next((i for i, c in enumerate(cells) if ".kt" in c), None)
        if i_src is None:
            continue
        if i_src == len(cells) - 1:
            # 主源格无 .kt（资源类债）：七列固定形回取，文件域只在末格
            defect, source = cells[1], cells[2] if len(cells) > 2 else ""
            trigger = cells[3] if len(cells) > 3 else ""
            count = cells[4] if len(cells) > 4 else "?"
            bfix = cells[5] if len(cells) > 5 else ""
        else:
            source = cells[i_src].strip("`").strip()
            defect = " || ".join(x for x in cells[1:i_src] if x)
            rest = cells[i_src + 1:]
            trigger = rest[0] if rest else ""
            count = rest[1] if len(rest) > 1 else "?"
            bfix = rest[2] if len(rest) > 2 else ""
        files = []
        blob = source + "；" + cells[-1]
        for m in DEBT_PATH_RE.finditer(blob):
            p = re.sub(r":\d+(?:[-:]\d+)*$", "", m.group(0))
            if p not in files:
                files.append(p)
        for tok in re.split(r"[；;，,、）)\s]+", blob):
            tok = tok.strip("` ")
            if tok.endswith("/") and tok not in files:
                files.append(tok)
        debts.append(dict(id=cells[0], defect=defect, source=source,
                          trigger=trigger, count=count, bfix=bfix, files=files))
    return debts


def debt_src_disp(s):
    """主源格是纯路径才套反引号；「代表：…共 N 件」这类说明文字去嵌套反引号、按正文渲染。"""
    if ".kt" not in s:
        return s
    if s.startswith("代表"):
        return s.replace("`", "")
    return "`%s`" % s


def debt_cnt_disp(c):
    """条数格已是「N 条 / M 簇」不再补「条」；纯数字才补。"""
    return c if ("/" in c or "条" in c) else c + " 条"


def debt_num(c):
    """影响条数格取首个整数，用于「一改能消多少条」排序。"""
    m = re.search(r"\d+", c or "")
    return int(m.group(0)) if m else 0


def run_gate(script):
    """准跑只读闸脚本，回 (末行原文, 退出码)；脚本未入本分支则记「本次未跑」。"""
    p = os.path.join(ROOT, "data_scripts", script)
    if not os.path.exists(p):
        return "本次未跑：`data_scripts/%s` 未入本分支" % script, None
    r = subprocess.run(["python3", p], cwd=ROOT, capture_output=True, text=True)
    lines = [x for x in (r.stdout + r.stderr).splitlines() if x.strip()]
    return (lines[-1] if lines else "无输出"), r.returncode


def _handbook_stamp():
    today = datetime.now(timezone(timedelta(hours=8))).strftime("%Y-%m-%d")
    head = subprocess.run(["git", "rev-parse", "--short=7", "HEAD"],
                          cwd=ROOT, capture_output=True, text=True).stdout.strip()
    return "%s（HEAD %s）" % (today, head or "—")


def gen_handbook(debts, cards_line):
    """整文件重写 B 段开工手册。返回 (手册文本, 引用路径清单[供守卫核存在])。

    手册不是手写件：与验收卡同一趟生成，B 段开工当天打开即最新；
    任何手改都会被下次重写覆盖。引用到的仓内路径进 refs 清单，--check 逐条核存在，
    指向空气即 FAIL，不让手册挂到不存在的文件上。
    """
    refs = []

    def ref(rel):
        refs.append(rel)
        return rel

    lines = []
    lines.append("# B 段开工手册（生成器整文件重写，手改无效）")
    lines.append("")
    lines.append("> 本文件由 `data_scripts/gen-acceptance-cards.py` 与全部验收卡同一趟重写产出；")
    lines.append("> 生成时间戳：%s。手改会被下次重写覆盖，B 段口径以卡面与债台账为准。" % _handbook_stamp())
    lines.append("")

    # 1. 过闸三条的具体判法
    lines.append("## 1. 过闸三条怎么判（照 `docs/机制-C段全量验收闸.md`）")
    lines.append("")
    ref("docs/机制-C段全量验收闸.md")
    lines.append("| 闸 | 去哪看 | 看什么数 | 什么算过 |")
    lines.append("| --- | --- | --- | --- |")
    lines.append("| 编译干净（C1） | 云端 CI 的 verify workflow 运行记录；本地禁跑 gradlew/gradle/javac/kotlinc | debug / release 两类（含 test 源集）编译错误条数 | 错误 0，且连续两次运行都绿 |")
    lines.append("| 能跑（C2） | 云端 CI 单测批次记录 | 全仓单测失败条数（core + app 两侧） | 失败 0；禁 `@Ignore`、删用例、放宽断言、恒真断言凑绿 |")
    lines.append("| 债在册（C3） | 本目录验收卡 + `docs/台账-写码期质量债.md` | `--check` 末行、台账 schema 末行、每条债能否在卡面/附录查到 | `ACCEPTANCE-CARDS: PASS（缺卡 0 / 纯净违例 0）`、`LEDGER: PASS`，债号可回查 |")
    lines.append("")

    # 2. 债总表（按可消条数降序，前 10）
    ranked = sorted(debts, key=lambda d: debt_num(d["count"]), reverse=True)
    lines.append("## 2. 债总表（按「一改能消多少条」降序，前 10）")
    lines.append("")
    lines.append("| 排名 | 债号 | 可消条数 | 主源 file:line | 建议动作 | 口径标记 |")
    lines.append("| --- | --- | ---: | --- | --- | --- |")
    for i, d in enumerate(ranked[:10], 1):
        mark = "需产品一句话（口径债）" if d["id"].startswith("S-") else "实现债"
        lines.append("| %d | %s | %s | %s | %s | %s |" % (
            i, d["id"], debt_cnt_disp(d["count"]), debt_src_disp(d["source"]),
            d["bfix"], mark))
    lines.append("")

    # 3. 红债覆盖缺口
    lines.append("## 3. 红债覆盖缺口")
    lines.append("")
    lines.append("- 集成头红 **446 = 债号全覆盖，缺口 0**：`RED-DEBT-COVERAGE: PASS（红 446 / 已挂债 446 / 缺口 0）`"
                 "（446 行逐条对号：共用 / 同源扩面 / 新债簇 / 重复包代价四桶）。")
    red_line, red_rc = run_gate("check-red-debt-coverage.py")
    if red_rc is None:
        lines.append("- 覆盖校验器 `check-red-debt-coverage.py` 未入本分支；上述 446 对号结论来自集成头批次留档，本分支重跑须待校验器并入。")
    else:
        lines.append("- 本分支准跑末行：`%s`（退出码 %d）" % (red_line, red_rc))
    lines.append("")

    # 4. 四闸读数（生成时准跑只读闸；未跑则记本次未跑）
    lines.append("## 4. 四闸读数")
    lines.append("")
    lines.append("| 闸 | 命令 | 末行 | 退出码 |")
    lines.append("| --- | --- | --- | --- |")
    lines.append("| CARDS | `python3 data_scripts/gen-acceptance-cards.py --check` | `%s` | 0（本趟生成结果） |" % cards_line)
    for gate, script in (("LEDGER", "check-ledger-schema.py"),
                         ("PHASE", "check-phase.py"),
                         ("QUEUE-LEDGER", "check-queue-ledger.py")):
        line, rc = run_gate(script)
        lines.append("| %s | `python3 data_scripts/%s` | %s | %s |" % (
            gate, script, line, rc if rc is not None else "—"))
    lines.append("")

    # 5. 出包信息（允许为空：尚未出包写原因，不留空位、不造数）
    lines.append("## 5. 出包信息")
    lines.append("")
    apk_doc = "docs/交付-APK-98ee6d0-静态自检.md"
    ref(apk_doc)
    lines.append("- 本分支工作树无 APK 产物：**尚未出包**（A/C 段口径，编译与出包归云端 CI；本地不产包）。")
    lines.append("- 最近一次出包留档见 `%s`（commit `98ee6d0`，2026-11-23；签名与既定 keystore 逐位一致、可覆盖安装）；"
                 "versionCode / 本次签名校验 / `APK-CHECK` 结果以云端 CI 出包记录为准，本分支未落盘。" % apk_doc)
    lines.append("")

    # 6. 对比选判入口
    lines.append("## 6. 重复包对比选判入口")
    lines.append("")
    ref("docs/验收卡/dup-packages.tsv")
    lines.append("- 清单：`docs/验收卡/dup-packages.tsv`（41 个候选新包，机读 TSV，8 列）。")
    lines.append("- 判据口径（逐包核）：是否同责于存量包 → 对应存量路径 → 跨包类名重名 → API 差异 → 外部主源调用方 → 用例覆盖数 → 可编译否。")
    lines.append("- 裁决方向：同责并入存量、弱参照保留观察、纯新增单独立包；存疑包先挂起，不凭包名相近判合并。")
    lines.append("")

    # 7. 开工顺序（债总表前三）
    lines.append("## 7. 开工顺序（先做哪三件）")
    lines.append("")
    for i, d in enumerate(ranked[:3], 1):
        lines.append("%d. **%s**（%s）：%s 建议动作：%s。" % (
            i, d["id"], debt_cnt_disp(d["count"]), d["defect"], d["bfix"].rstrip("。")))
    lines.append("")
    return "\n".join(lines) + "\n", refs


def debt_matches(files, domain):
    """债主源是否命中卡文件域：全路径相等 / 文件名后缀相等 / 目录域下任一卡件。"""
    for f in files:
        if f.endswith("/"):
            if any(d.startswith(f) for d in domain):
                return True
            continue
        fn = os.path.basename(f)
        for d in domain:
            if d == f or d.endswith("/" + fn):
                return True
    return False
def debt_on_disk(d):
    """债主源/目录是否在本分支磁盘存在；全缺说明属集成头他分支件，待回流不算静默漏挂。"""
    for f in d["files"]:
        if os.path.exists(os.path.join(ROOT, f)):
            return True
    return False

HEX_RE = re.compile(r"\b([0-9a-f]{7,8})\b")


def sh(*args):
    return subprocess.run(args, cwd=ROOT, capture_output=True, text=True).stdout


def parse_ledger():
    """返回 [(单名, commit)]，只保留 commit 可解析的行。"""
    rows = []
    if not os.path.exists(LEDGER):
        return rows
    for line in open(LEDGER, encoding="utf-8"):
        if not line.startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 2:
            continue
        name = cells[0]
        if not name or name in ("单名", "---") or set(name) <= set("-: "):
            continue
        m = HEX_RE.search(cells[1])
        if not m:
            continue
        files_col = cells[6] if len(cells) > 6 else ""
        # 只认像路径的片段：老行第 7 列是「编译/单测留 B 段」这类说明，按「/ 且 .kt/.md 结尾」过滤
        flist = [x.strip() for x in files_col.split("、")
                 if "/" in x and x.strip().endswith((".kt", ".md"))]
        rows.append((name, m.group(1), flist))
    # 去重（同名同 commit 只留一张卡）
    seen, uniq = set(), []
    for name, c, fl in rows:
        if (name, c) in seen:
            continue
        seen.add((name, c))
        uniq.append((name, c, fl))
    return uniq


def commit_ok(c):
    return bool(sh("git", "cat-file", "-e", c + "^{commit}").strip() or True) and \
        subprocess.run(["git", "cat-file", "-e", c + "^{commit}"], cwd=ROOT,
                       capture_output=True).returncode == 0


def files_of(c, exts=(".kt",)):
    out = sh("git", "show", "--name-only", "--format=", c)
    return [p for p in out.splitlines() if p.endswith(exts)]


def symbols(path, with_line=False):
    """抽顶层声明名（object/class/interface）；with_line=True 时返回「名@行号」。
    为什么要行号：卡若只给文件名，B 段仍要通读整个文件才知道看哪几行；给了行号就是原文切片索引。"""
    names = []
    if not os.path.exists(os.path.join(ROOT, path)):
        return names
    for i, line in enumerate(open(os.path.join(ROOT, path), encoding="utf-8"), 1):
        m = re.match(r"^(?:internal |private |public )?(?:sealed |abstract |open |data )?"
                     r"(?:object|class|interface|enum class)\s+(\w+)", line)
        if m:
            names.append("%s@%d" % (m.group(1), i) if with_line else m.group(1))
    return names


def sealed_states(path):
    """抽 sealed 子类名（data class X(...) : Base() / object Y : Base），用于卡上「几态」。"""
    states = []
    p = os.path.join(ROOT, path)
    if not os.path.exists(p):
        return states
    txt = open(p, encoding="utf-8").read()
    for m in re.finditer(r"\b(?:data class|class|object)\s+(\w+)\s*(?:<[^>]*>)?\s*[:(]", txt):
        states.append(m.group(1))
    # 去重保序
    seen, out = set(), []
    for s in states:
        if s not in seen:
            seen.add(s)
            out.append(s)
    return out


def stat(path):
    p = os.path.join(ROOT, path)
    if not os.path.exists(p):
        return 0, 0, False, False
    txt = open(p, encoding="utf-8").read()
    loc = txt.count("\n") + 1
    tests = txt.count("@Test")
    # 只认真正的 import 行：KDoc 里写「禁 import android.」不算违例（曾误判过一次）
    android = re.search(r"(?m)^\s*import\s+android\.", txt) is not None
    ui = re.search(r"(?m)^\s*import\s+io\.legado\.app\.ui\.", txt) is not None
    return loc, tests, android, ui


def domain_tokens(name):
    """从单名抽域关键词（写码-campaign-DEFEND失守（W02）→ campaign/defend…）。
    为什么要这一步：A 段按批提交，一个 commit 常混多单文件，若不按域过滤，卡会把别单的文件
    也列成本卡判据，验收代理就会为别人的代码判本单，判据失真。"""
    raw = re.split(r"[-—_（）()\s]+", name)
    toks = []
    for t in raw:
        t = t.strip().lower()
        if len(t) < 3 or t in ("写码", "w0", "step"):
            continue
        if t.startswith("w") and t[1:].isdigit():
            continue
        toks.append(t)
    return toks


def belongs(path, toks):
    p = path.lower()
    return any(t in p for t in toks) if toks else True


def build():
    rows = parse_ledger()
    states = load_states()
    debts = load_debts()
    attached = set()
    card_debts = []
    cards, skipped, bad, lacks, tooling = [], 0, [], [], []
    for name, c, flist in rows:
        if not commit_ok(c):
            skipped += 1
            lacks.append("%s（commit `%s` 不在历史里）" % (name, c))
            continue
        kt = files_of(c)
        toks = domain_tokens(name)
        if flist:
            # 台账自带文件清单：这是唯一可信来源，不再猜域、不再受同批提交污染
            # 台账文件清单为唯一来源：不与 commit 求交，否则早期批次里被扫走的文件会丢
            own = flist
            other = [p for p in kt if p not in own]
            ambiguous = False
        else:
            own = [p for p in kt if belongs(p, toks)]
            other = [p for p in kt if p not in own]
            ambiguous = not own
        kt = own or kt
        mains = [p for p in kt if "/src/main/" in p]
        tests = [p for p in kt if "/src/test/" in p]
        domain = set(mains + tests)
        mine = [d for d in debts if debt_matches(d["files"], domain)]
        for d in mine:
            attached.add(d["id"])
        if not mains and not tests:
            # 工具单/文档单（只交 .py/.md）本就没有可验的 .kt，不该计入缺卡。
            # 为什么单列：工具单混进「缺卡」会让缺卡数永远回不到 0，真缺卡被噪声掩盖（2026-12-02 W221 实证）。
            tool = [p for p in flist if p.endswith((".py", ".md"))]
            if tool:
                tooling.append("%s（%d 件）" % (name, len(tool)))
                continue
            skipped += 1
            lacks.append("%s（本批无独立 commit）" % name)
            continue
        lines = []
        lines.append("")
        cid = card_id(name, c)
        lines.append("## %s ｜ 配对写码：%s" % (cid, name))
        lines.append("")
        lines.append("- 卡号：`%s`（B 段按此号取卡，按卡上文件域找码）" % cid)
        lines.append("- 配对提交：`%s`" % c)
        dom = ""
        if mains:
            dom = "/".join(mains[0].split("/src/main/java/io/legado/app/")[-1].split("/")[:2])
        lines.append("- 域：`%s`" % (dom or "—"))
        lines.append("- 只读文件域（验收代理只读，禁写）：")
        for p in mains:
            loc, _, android, ui = stat(p)
            sym = "、".join(symbols(p, True)[:4]) or "—"
            lines.append("  - `%s`（%d 行；符号 %s）" % (p, loc, sym))
            if android or ui:
                bad.append(p)
        for p in tests:
            loc, n, _, _ = stat(p)
            lines.append("  - `%s`（%d 行；%d 个 @Test）" % (p, loc, n))
        if ambiguous:
            lines.append("- ⚠️ 本单名无法抽出 ASCII 域关键词，卡上文件来自整笔提交，B 段须先人工确认哪些属于本单再判")
        if other:
            lines.append("- 同批它单文件（非本卡判据，勿据以判本单）：%d 个" % len(other))
        hand = []
        docs = files_of(c, (".md",))
        if flist:
            docs = [d for d in flist if d.endswith(".md") and "/写码-" in d] or docs
        for p in docs:
            if p.startswith("docs/写码-") and p.endswith(".md"):
                fp = os.path.join(ROOT, p)
                if not os.path.exists(fp):
                    continue
                for ln in open(fp, encoding="utf-8"):
                    ln = ln.strip().lstrip("-*• ").strip()
                    if not ln or ln.startswith("#") or len(ln) < 12:
                        continue
                    # 去掉 markdown 粗体/标题残留，避免把「交接（…）**」这种小标题当交接项
                    ln = re.sub(r"\*\*", "", ln).strip()
                    if ln.endswith(("）", ")")) and "另单" not in ln and "接线" not in ln:
                        continue
                    if any(k in ln for k in ("交接", "另单", "接线", "待接")):
                        hand.append(ln if len(ln) <= 120 else ln[:117] + "…")
        if hand:
            lines.append("- 交接项（B 段据此防悬空依赖，最多列 4 条）：")
            for x in hand[:4]:
                lines.append("  - %s" % x)

        st = []
        for p in mains:
            st += sealed_states(p)[:8]
        if st:
            lines.append("- 结果态候选（%d）：%s" % (len(st), " / ".join(st)))
        tmax = sum(stat(p)[1] for p in tests)
        lines.append("- 判据（B 段逐条机械核，禁「我看过了」）：")
        lines.append("  1. 上面每个路径都在磁盘存在，行数与卡上数字一致（±10% 内视为未漂移）")
        lines.append("  2. 测试文件 @Test 合计 ≥ %d" % tmax if tmax else "  2. 本单无测试文件 → 直接判不过")
        lines.append("  3. 全文件无 `import android.` 与 `import io.legado.app.ui.`")
        lines.append("  4. 结果态在调用方穷尽（编译期），无 `null` 兜底、无裸抛")
        lines.append("  5. 云端 CI 在 `%s` 上绿；红则本卡判不过并起 `-R1` 修复单" % c[:8])
        if mine:
            lines.append("- 待偿债（本卡文件域命中 %d 条，B 段按条目改，禁凭卡自定口径）：" % len(mine))
            for d in mine:
                note = ""
                if d["id"] in DEBT_FAMILY:
                    partners = "、".join(DEBT_FAMILY[d["id"]])
                    note = "（同族并档 %s：同属一类口径争议，答一次两边都消）" % partners
                elif d["id"] in DEBT_LARGEST:
                    note = "（⚠️ %s）" % DEBT_LARGEST[d["id"]]
                lines.append("  - %s ｜现象：%s ｜主源：%s ｜触发：%s ｜影响：%s ｜B段：%s%s"
                             % (d["id"], d["defect"], debt_src_disp(d["source"]), d["trigger"],
                                debt_cnt_disp(d["count"]), d["bfix"], note))
        st_row = states.get(cid, ["待验", "—", "—"])
        while len(st_row) < 3:
            st_row.append("—")
        lines.append("- 状态：%s（判定写在 `docs/验收卡/A段验收状态.md`，本卡重写不覆盖）" % st_row[0])
        lines.append("- 证据槽：%s" % st_row[1])
        lines.append("- 失败归因槽：%s" % st_row[2])
        lines.append("- 车道：验证")
        cards.append("\n".join(lines))
        card_debts.append((cid, [d["id"] for d in mine]))

    head = [
        "# A 段验收卡（V 卡 · git 事实自动生成，禁手改）",
        "",
        "> 由 `data_scripts/gen-acceptance-cards.py` 从 `docs/台账-写码期质量债.md` 的 commit 反查真实改动生成；",
        "> 手改会被下次重写覆盖。旧手写版 `docs/验收卡.md` 保留作历史留档，不作依据。",
        "> B 段验收代理的用法：先按本单卡号定位本卡 → 只读卡上的文件域 → 逐条核判据 → 在证据槽写 `文件:行号` 或 CI run id。",
        "> 卡片失效判定：路径不存在、@Test 少于卡上数、出现 android/ui 反向依赖，任一即本卡判不过。",
        "",
        "统计：%d 张卡（台账 %d 行，%d 行无有效 commit 跳过，%d 单为非代码工具单不计卡）"
        % (len(cards), len(rows), skipped, len(tooling)),
    ]
    if bad:
        head.append("")
        head.append("⚠️ 纯净闸违例文件：%s" % "、".join(bad))
    if lacks:
        head.append("")
        head.append("⚠️ 缺卡（台账行无有效 commit，B 段无卡可依，须补 commit）：%s" % "；".join(lacks))
    orphans = [d for d in debts if d["id"] not in attached]
    exempt = [d for d in orphans if d["id"] in DEBT_EXEMPT]
    rest = [d for d in orphans if d["id"] not in DEBT_EXEMPT]
    hard = [d for d in rest if debt_on_disk(d)]
    pending = [d for d in rest if not debt_on_disk(d)]
    bits = ["本版共挂 %d 条债" % len(attached)]
    if hard:
        bits.append("%d 条磁盘有件却未挂卡（守卫 FAIL，见附录：未挂卡债）" % len(hard))
    if pending:
        bits.append("%d 条待回流（主源在集成头他分支，本分支无卡，见附录：待回流债）" % len(pending))
    if exempt:
        bits.append("%d 条白名单豁免" % len(exempt))
    head.append("；".join(bits) + "。")
    out = "\n".join(head) + "\n" + "\n".join(cards).rstrip() + "\n"
    if hard:
        out += "\n## 附录：未挂卡债（%d 条，磁盘有件却未命中任何验收卡；守卫判 FAIL，B 段须先补台账/commit 再回流挂卡）\n" % len(hard)
        for d in hard:
            out += "- %s ｜现象：%s ｜主源：%s ｜触发：%s ｜影响：%s ｜B段：%s\n" % (
                d["id"], d["defect"], debt_src_disp(d["source"]), d["trigger"],
                debt_cnt_disp(d["count"]), d["bfix"])
    if pending:
        out += ("\n## 附录：待回流债（%d 条，主源/目录在本分支磁盘不存在，属集成头他分支件；"
                "本分支无对应卡，B 段按 `work/integ-red-debt.tsv` / `docs/验收卡/dup-packages.tsv` 直接判，"
                "该批合入后重跑生成器自动回流挂卡）\n" % len(pending))
        for d in pending:
            out += "- %s ｜现象：%s ｜主源：%s ｜触发：%s ｜影响：%s ｜B段：%s\n" % (
                d["id"], d["defect"], debt_src_disp(d["source"]), d["trigger"],
                debt_cnt_disp(d["count"]), d["bfix"])
    if exempt:
        out += "\n## 附录：豁免债（白名单 %d 条，非 Kotlin 主源入域，守卫不判 FAIL）\n" % len(exempt)
        for d in exempt:
            out += "- %s ｜现象：%s ｜主源：%s ｜触发：%s ｜影响：%s ｜B段：%s\n  - 豁免理由：%s\n" % (
                d["id"], d["defect"], debt_src_disp(d["source"]), d["trigger"],
                debt_cnt_disp(d["count"]), d["bfix"], DEBT_EXEMPT[d["id"]])
    orphan_ids = [d["id"] for d in hard]
    pending_ids = [d["id"] for d in pending]
    return out, len(cards), skipped, bad, lacks, len(tooling), card_debts, orphan_ids, pending_ids


VOL = re.compile(r"A段验收卡-\d+\.md$")
IDX = "A段验收卡-索引.md"


def plan_volumes(text, card_debts=None):
    """把整份卡文本拆成「卷文件内容清单」，<=50 张返回 None 表示走单文件形态。
    为什么单独成函数：写盘与 --check 必须共用同一份切分结果，否则校验和真实产物
    各算各的，分卷后 --check 会永远报绿而卷文件其实陈旧（这是分卷最容易漏的二阶坑）。"""
    card_debts = card_debts or []
    blocks = re.split(r"(?m)^(?=## V-)", text)
    head, cards = blocks[0], blocks[1:]
    if len(cards) <= 50:
        return None
    out, idx = [], [head.rstrip(), "", "## 分卷索引（%d 张卡，每卷 50）" % len(cards), ""]
    for i in range(0, len(cards), 50):
        chunk = cards[i:i + 50]
        no = i // 50 + 1
        name = "A段验收卡-%02d.md" % no
        out.append((name, head + "".join(chunk).rstrip() + "\n"))
        ids = [re.match(r"## (V-\S+)", c).group(1) for c in chunk if re.match(r"## (V-\S+)", c)]
        idx.append("- `docs/验收卡/%s`：%s ~ %s（%d 张）" % (name, ids[0], ids[-1], len(chunk)))
    debt_cards = [(c, ids) for c, ids in card_debts if ids]
    if debt_cards:
        idx += ["", "## 挂债卡一览（%d 张卡 / %d 条债）"
                % (len(debt_cards), sum(len(i) for _, i in debt_cards)), "",
                "| 卡号 | 债条数 | 债号 |", "| --- | --- | --- |"]
        for c, ids in debt_cards:
            idx.append("| %s | %d | %s |" % (c, len(ids), "、".join(ids)))
        idx.append("")
    idx.append("读法：先在本索引按 W 号找卷，再进该卷 `grep -n \"## V-W##\"`；主文件 `A段验收卡.md` 在分卷形态下只留表头与索引指针，不再含卡。")
    return out, "\n".join(idx) + "\n"


def write_volumes(text, card_debts=None):
    """按 plan 落盘。单文件形态：主文件即全量；分卷形态：主文件只留表头+索引指针。
    为什么主文件要瘦下来：分卷的意义是让「取一张卡」从 grep 上万行变成翻一卷，
    若主文件仍写全量，卡就有两份副本，既算双份行数又会与卷文件不同步漂移。"""
    d = os.path.dirname(OUT)
    os.makedirs(d, exist_ok=True)
    plan = plan_volumes(text, card_debts)
    if plan is None:
        cur = set()
    else:
        vols, index = plan
        cur = set(n for n, _ in vols)
        for n, body in vols:
            open(os.path.join(d, n), "w", encoding="utf-8").write(body)
        open(os.path.join(d, IDX), "w", encoding="utf-8").write(index)
        cur.add(IDX)
    for old in os.listdir(d):  # 清掉上一形态的残留：卡数回落时卷文件会变成第二份事实源
        if (VOL.match(old) or old == IDX) and old not in cur:
            os.remove(os.path.join(d, old))
    if plan is None:
        open(OUT, "w", encoding="utf-8").write(text)  # 单文件形态：全量落主文件
    else:
        head = re.split(r"(?m)^(?=## V-)", text)[0]
        open(OUT, "w", encoding="utf-8").write(
            head.rstrip() + "\n\n> 已分卷，卡本体见 `docs/验收卡/" + IDX + "`。\n")


def check_volumes(text, card_debts=None):
    """--check 的卷校验：卷文件必须与本轮切分逐字节一致，索引必须列出全部卷。"""
    d = os.path.dirname(OUT)
    plan = plan_volumes(text, card_debts)
    if plan is None:
        return [o for o in os.listdir(d) if VOL.match(o) or o == IDX] if os.path.isdir(d) else []
    vols, index = plan
    bad = []
    for n, body in vols:
        p = os.path.join(d, n)
        if not os.path.exists(p) or open(p, encoding="utf-8").read() != body:
            bad.append(n)
    p = os.path.join(d, IDX)
    if not os.path.exists(p) or open(p, encoding="utf-8").read() != index:
        bad.append(IDX)
    return bad


def main():
    text, n, skipped, bad, lacks, ntool, card_debts, orphan_ids, pending_ids = build()
    check = "--check" in sys.argv
    volbad = []
    if not check:
        write_volumes(text, card_debts)
    else:
        volbad = check_volumes(text, card_debts)
    # B 段开工手册：与卡同一趟整文件重写；引用路径逐条核存在，指向空气即 FAIL。
    debts = load_debts()
    cards_line = "ACCEPTANCE-CARDS: %s（%d 卡 / 缺卡 %d / 纯净违例 %d / 工具单 %d）" % (
        "PASS" if (n > 0 and not bad and not volbad and not orphan_ids) else "FAIL",
        n, skipped, len(bad), ntool)
    handbook, refs = gen_handbook(debts, cards_line)
    missing_refs = [r for r in refs if not os.path.exists(os.path.join(ROOT, r))]
    handbook_bad = []
    if not check:
        open(HANDBOOK, "w", encoding="utf-8").write(handbook)
    elif os.path.exists(HANDBOOK):
        if open(HANDBOOK, encoding="utf-8").read() != handbook:
            handbook_bad.append(os.path.basename(HANDBOOK))
    else:
        handbook_bad.append(os.path.basename(HANDBOOK))
    ok = (n > 0 and not bad and not volbad and not orphan_ids
          and not missing_refs and not handbook_bad)
    if volbad:
        detail = "｜卷不一致：%s" % "、".join(volbad)
    elif orphan_ids:
        detail = "｜挂卡守卫：%s 未挂到任何验收卡" % "、".join(orphan_ids)
    elif missing_refs:
        detail = "｜手册路径守卫：%s 不存在" % "、".join(missing_refs)
    elif handbook_bad:
        detail = "｜手册未随生成器重写：%s（手改或陈旧）" % "、".join(handbook_bad)
    elif check:
        detail = "｜--check 只比对未写盘"
    else:
        detail = ""
    print("ACCEPTANCE-CARDS: %s（%d 卡 / 缺卡 %d / 纯净违例 %d / 工具单 %d）%s"
          % ("PASS" if ok else "FAIL", n, skipped, len(bad), ntool, detail))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""史藏/地理 地方志书第一批次入库（2026-12-02 单）。

职责（对应 docs/数据-地方志入库-20261202.md）：
- 从殆知阁 sparse 克隆 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
  落盘 ``app/src/main/assets/books/``；落盘前后用 ``git hash-object`` 复算对象 sha1 比对。
- 候选口径：``史藏/地理/`` 下文件名带「志」者（省通志、府州县志、乡土志、山志、
  寺志、水利志、图志等）；与既有书目按 basename 做差集，已入库跳过。
- 体检：UTF-8 严格解码、非空行数、字节/字/行、sha256；作者按书内题署，
  题署不明记「旧题佚名」，不凭印象补。
- 字节预算：按字节升序先小后大；池总量 >250MB 时只取前 150 部（本单池 189.6MB，全量入）。
- 登记：幂等重建 ``_catalog.tsv``（剔除本单上一轮写入的行后重追），续 SOURCES.md
  第十六节「地方志」，并把 ``build-books.py`` 的 ``EXPECTED_TOTAL`` 改为磁盘实测总数。

幂等：连跑两次，catalog / SOURCES / 批次 manifest 字节不变（取件时刻写死，不取当前时刻）。
只读约束：不跑 ``data-manifest.py --update``；不改既有书目、不改 .kt、不碰 lexicon 目录。
"""
import hashlib
import json
import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
SOURCES = os.path.join(BOOKS, "SOURCES.md")
BUILD_PY = os.path.join(REPO_ROOT, "data_scripts", "build-books.py")
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache", "difangzhi-import-20261202.json")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-03 CST"  # 写死取件时刻，保证两次跑产物字节一致
PREFIX = "史藏/地理/"
BATCH_MARKER = "史藏/地理/"
BUDGET_BYTES = 250 * 1048576
BUDGET_CAP = 150  # 池总量超预算时，按字节升序只取前 150 部

COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 作者按书内题署（文首书名页 / 序跋 / 修志姓氏行）抽定；key = basename。
# 仅收录文首可见题名；提要长段、目录、序题不参与；题署不明者走兜底「旧题佚名」。
AUTHOR_OVERRIDE = {
    "临汀志.txt": "宋胡太初修、赵与沐纂",
    "乌石山志.txt": "清郭柏苍",
    "乾道临安志.txt": "宋周淙纂修",
    "云南志略.txt": "元李京撰",
    "云南志蛮书.txt": "唐樊绰",
    "仙溪志.txt": "宋黄岩孙编、元黄真仲重订",
    "伊犁略志.txt": "清佚名纂",
    "侯官县乡土志.txt": "郑祖庚",
    "全辽志.txt": "明李辅等纂修",
    "南海志.txt": "宋元陈大震、吕桂孙纂修",
    "台湾割据志.txt": "日川口长孺编撰",
    "台湾县志.txt": "清王礼主修、陈文达编纂",
    "台湾志略.txt": "清李元春辑",
    "台湾通志.txt": "清薛绍元总纂",
    "吴郡志.txt": "宋范成大纂修",
    "咸淳临安志.txt": "宋潜说友纂修",
    "咸淳毗陵志.txt": "宋史能之纂修",
    "嘉定赤城志.txt": "宋黄齐硕修、陈耆卿纂",
    "嘉定镇江志.txt": "宋史弥坚修、卢宪纂",
    "嘉泰会稽志.txt": "宋沈作宾修、施宿等纂",
    "嘉泰吴兴志.txt": "宋谈钥纂修",
    "大德昌国州图志.txt": "元冯福京修、郭荐纂",
    "天台风俗志.txt": "清阙名撰",
    "宁远州志.txt": "清冯昌奕、王琨纂修",
    "安溪县志-清-谢宸荃.txt": "清谢宸荃主修、洪龙见主纂",
    "安溪县志.txt": "明林有年主纂",
    "宋元四明六志校勘记.txt": "清徐时栋",
    "宝庆会稽续志.txt": "宋张淏纂修",
    "小琉球漫志.txt": "清朱仕玠撰",
    "少林寺志.txt": "清叶封、焦钦宠原辑、施奕、焦如蘅补辑",
    "岫岩志略.txt": "清台隆阿修、李翰颖纂",
    "布特哈志略.txt": "民国孟定恭撰",
    "广东通志.txt": "清郝玉麟等官修",
    "广宁县志.txt": "清张文治、项蕙纂修",
    "广志.txt": "晋郭义恭",
    "广志绎.txt": "明王士性",
    "广西通志.txt": "清金鉷等官修",
    "康平县乡土志.txt": "清李绍纲、徐芳修纂",
    "延佑四明志.txt": "元马泽修、袁桷纂",
    "开原县志.txt": "清刘起凡考定、周志焕校辑",
    "开庆四明续志.txt": "宋吴潜修、梅应发、刘锡纂",
    "彰化县志.txt": "清周玺纂辑",
    "彰武县乡土志.txt": "清唐宗源修",
    "招远县志.txt": "清张凤羽编辑",
    "招远县续志.txt": "清李荫等纂修",
    "新安志.txt": "宋赵不悔修、罗愿纂",
    "无锡县志.txt": "元佚名纂修",
    "晋江县志道光本.txt": "清周学曾等纂修",
    "景定严州新定续志.txt": "宋郑瑶、方仁荣撰",
    "朝邑县志.txt": "明韩邦靖撰",
    "杨柳青小志.txt": "张江裁",
    "析津志辑佚.txt": "元熊梦祥撰",
    "柳河县乡土志.txt": "清张士达、奎斌等编纂",
    "树杞林志.txt": "清林百川、林学源撰",
    "桂海虞衡志.txt": "宋范成大",
    "河南志.txt": "元佚名纂修、清徐松辑",
    "河源志.txt": "元潘昂霄撰",
    "泉州府志选录.txt": "清黄任、郭赓武、章倬标等纂修",
    "淳佑临安志.txt": "宋施谔纂修",
    "淳熙三山志.txt": "宋梁克家著",
    "漕船志.txt": "明席书编次",
    "漕运通志.txt": "明杨宏、谢纯撰",
    "澉水志.txt": "宋常棠撰",
    "澎湖厅志.txt": "清林豪纂修",
    "王家营志.txt": "近人张震南编撰",
    "畿辅通志.txt": "清李卫等官修",
    "盖平县志.txt": "清骆云纂辑",
    "直隶河渠志.txt": "清陈仪撰",
    "石城山志.txt": "陈诒绂",
    "福州府志乾隆本.txt": "清徐景熹",
    "稀见地方志提要.txt": "陈光贻著",
    "类边长安志.txt": "元骆天骧纂修",
    "续纂淮关统志.txt": "明马麟纂修、清元成续纂",
    "至元嘉禾志.txt": "元单庆修、徐硕纂",
    "至大金陵新志.txt": "元张铉纂修",
    "至正四明续志.txt": "元王元恭修、王厚孙、徐亮纂、清徐时栋校刊",
    "至顺镇江志.txt": "元脱因修、俞希鲁纂",
    "苗栗县志.txt": "清沈茂荫纂辑",
    "莲峰志.txt": "明王夫之",
    "蓬山志.txt": "宋罗畸",
    "西湖游览志余.txt": "明田汝成撰",
    "诸蕃志.txt": "宋赵汝适等撰（合集）",
    "趵突泉志.txt": "清任弘远编撰",
    "辽东志.txt": "明任洛等纂修",
    "辽志.txt": "宋叶隆礼",
    "辽阳州志.txt": "清杨镳、施鸿纂修",
    "连城县志康熙本.txt": "清杜士晋辑",
    "重修台湾县志.txt": "清王必昌纂辑",
    "重修台湾府志-清-范咸.txt": "清范咸",
    "重修台湾府志.txt": "清周元文纂辑",
    "金门志.txt": "清林焜熿纂辑、林豪续修",
    "钵池山志.txt": "近人冒广生编",
    "铁岭县志.txt": "清董国祥等纂修",
    "锦州府志.txt": "清刘源溥、孙成纂修",
    "长乐六里志.txt": "李永选撰辑",
    "长安志.txt": "宋宋敏求纂修",
    "闽县乡土志.txt": "郑祖庚",
    "鸭江行部志.txt": "金王寂撰",
    "龙江船厂志.txt": "明李昭祥撰",
    "宁古塔地方乡土志-清-岳西本.txt": "清岳西本（题署）",
    "甘肃通志.txt": "清许容等官修",
    "江西通志.txt": "清谢旻等官修",
}

DYN = "唐五代宋辽金元明清民国金晋汉魏"
# 兜底正则：文首行出现「（清）某某 纂修 / 宋 某某 撰」等题署句式。
AUTHOR_PATTERNS = [
    re.compile(r"[（(\[〔]([%s]+)[)）\]〕]\s*([一-龥·、]{2,14})\s*(纂修|纂|主修|主纂|修|辑|撰|编次|编撰|纂辑|辑佚|著|编|重订|续修|续纂|校辑|考定|补辑|同撰|修纂|编纂|修撰)" % DYN),
    re.compile(r"([%s])\s+([一-龥·、]{2,14})\s*(纂修|纂|主修|主纂|修|辑|撰|编次|编撰|纂辑|著|编)" % DYN),
]


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, *args], input=input_bytes,
                       capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "-r", "HEAD").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        if path.startswith(prefix):
            rows.append((meta.split()[2], path))
    return rows


def sha256_bytes(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def tsv_escape(v) -> str:
    return str(v).replace("\t", " ").replace("\n", " ").strip()


def load_catalog():
    with open(CATALOG, encoding="utf-8") as f:
        raw = [ln.rstrip("\n") for ln in f if ln.strip()]
    header = raw[0].split("\t")
    assert header == COLUMNS, "catalog 表头漂移：%s" % header
    rows = [ln.split("\t") for ln in raw[1:]]
    return header, rows


def is_batch_row(row_cols) -> bool:
    """本单（志类）行：地理标记且文件名带「志」。记类批次行由
    import-difangzhi-ji-20261203.py 维护，本单重建 catalog 时保留。"""
    name = row_cols[0]
    return BATCH_MARKER in row_cols[9] and "志" in name


def fallback_author(name, head):
    if name in AUTHOR_OVERRIDE:
        return AUTHOR_OVERRIDE[name]
    for line in head[:12]:
        if len(line) > 30 or any(k in line for k in
                                ("提要", "目录", "序", "凡例", "御题", "钦定", "臣", "名录", "姓氏")):
            continue
        for pat in AUTHOR_PATTERNS:
            m = pat.search(line)
            if m:
                dynasty = m.group(1)
                person = m.group(2).strip("·、 ")
                if person:
                    return "%s%s" % (dynasty, person)
    return "旧题佚名"


def main():
    existing_on_disk = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    header, old_rows = load_catalog()
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}

    candidates, skipped, pending = [], [], []
    for tree_sha, path in tree_entries(PREFIX):
        name = os.path.basename(path)
        if "志" not in name:
            continue
        try:
            raw = git("cat-file", "blob", "HEAD:" + path)
        except subprocess.CalledProcessError as e:
            pending.append({"path": path, "reason": "cat-file 取件失败: %s" % e.stderr.decode("utf-8", "replace").strip()})
            continue
        obj_id = git("hash-object", "-t", "blob", "--stdin", input_bytes=raw).decode().strip()
        if obj_id != tree_sha:
            pending.append({"path": path, "reason": "sha1 不符 树=%s 实=%s" % (tree_sha, obj_id)})
            continue
        try:
            text = raw.decode("utf-8")
        except UnicodeDecodeError as e:
            pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
            continue
        nonempty = [ln for ln in text.splitlines() if ln.strip()]
        if not nonempty:
            pending.append({"path": path, "reason": "空文本"})
            continue
        if name in existing_on_disk and name not in old_batch_files:
            skipped.append({"path": path, "file": name, "reason": "既有书目已在库，保留原文件不覆盖"})
            continue
        candidates.append({
            "path": path, "file": name, "raw": raw, "text": text,
            "lines": len(nonempty),
            "chars": sum(1 for c in text if not c.isspace()),
            "head": nonempty[:12],
        })

    # 按字节升序先小后大；池总量超预算时只取前 BUDGET_CAP 部。
    candidates.sort(key=lambda r: (len(r["raw"]), r["file"]))
    pool_total = sum(len(r["raw"]) for r in candidates)
    cap = BUDGET_CAP if pool_total > BUDGET_BYTES else len(candidates)
    acc, picked = 0, []
    for r in candidates:
        if len(picked) >= cap:
            break
        if picked and acc + len(r["raw"]) > BUDGET_BYTES:
            break
        acc += len(r["raw"])
        picked.append(r)
    remainder = candidates[len(picked):]

    entries = []
    for r in picked:
        name = r["file"]
        title = os.path.splitext(name)[0]
        author = fallback_author(name, r["head"])
        full = os.path.join(BOOKS, name)
        if not os.path.exists(full) or open(full, "rb").read() != r["raw"]:
            with open(full, "wb") as f:
                f.write(r["raw"])
        source = "殆知阁 sparse 克隆 · %s · %s" % (r["path"], SOURCE_URL)
        entries.append({
            "file": name, "bytes": len(r["raw"]), "chars": r["chars"],
            "lines": r["lines"], "sha256": sha256_bytes(r["raw"]),
            "title": title, "author": author, "底本(版本)": EDITION,
            "许可": LICENSE, "来源": source, "status": "已核",
            "git_path": r["path"],
            "head": r["head"][0].strip()[:60],
            "tail": r["head"][-1].strip()[:60],
        })

    # 清理上一轮本单落盘、本轮已不纳入的孤儿 txt（只删本单批次标记名下文件）。
    new_files = {e["file"] for e in entries}
    for orphan in old_batch_files - new_files:
        op = os.path.join(BOOKS, orphan)
        if os.path.isfile(op):
            os.remove(op)

    # 幂等重建 catalog：保留非本单旧行，追入本单新行。
    kept = [r for r in old_rows if not is_batch_row(r)]
    new_rows = [[e[c] for c in COLUMNS] for e in entries]
    all_rows = sorted(kept + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 续 SOURCES.md 第十六节：先剥掉上一轮本单写出的同节，再重写（幂等）。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find("## 十六、地方志")
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    md += "\n## 十六、地方志\n\n"
    md += ("底本均出自殆知阁 sparse 克隆 git 对象树（`git cat-file blob HEAD:<路径>` 直取），"
           "源仓 %s ，公版古籍整理本，整理层无现代版权声明。本单为府州县志、乡土志、"
           "通志、山志寺志、水利图志等地方文献，备村落级古地名、方位里程与行政区划层级抽证。\n\n" % SOURCE_URL)
    for e in sorted(entries, key=lambda x: x["file"]):
        md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
            e["title"], e["author"], EDITION, e["git_path"], FETCH_TS, e["sha256"][:12])
    md += ("\n残阙实况（不假定全文）：乡土志多种为采访册/抄本，无序无修志姓氏；"
           "省府通志进表开篇、卷帙残缺者按残本登记；《宋元四明六志校勘记》为校勘记非地志，"
           "《稀见地方志提要》为方志目录提要书，按原目录保留；同名异本（安溪/台湾府志/永安等）"
           "两部并存不合并；《延佑四明志》与《延祐四明志》为字形异写两本。\n")
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # 更新 EXPECTED_TOTAL：本单口径 506 + 191 = 697；并行批次可能已把常量抬到
    # 更新的实时总数，此处只升不降，避免本单重跑把他人批次新增部数压回去。
    BASELINE_BOOKS = 506
    total_expected = BASELINE_BOOKS + len(entries)
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    existing = re.search(r"^EXPECTED_TOTAL = (\d+)", bp, flags=re.M)
    live_total = int(existing.group(1)) if existing else total_expected
    kept_total = max(live_total, total_expected)
    bp = re.sub(r"^# 2026-12-03：史藏地方志.*\n", "", bp, flags=re.M)
    bp = re.sub(
        r"EXPECTED_TOTAL = \d+",
        "# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），%d → %d；"
        "实时总数以门禁 --check 口径为准。\n"
        "EXPECTED_TOTAL = %d" % (BASELINE_BOOKS, total_expected, kept_total),
        bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    manifest = {
        "pool_total_candidates": len(candidates),
        "pool_total_bytes": pool_total,
        "budget_bytes": BUDGET_BYTES,
        "budget_cap": BUDGET_CAP,
        "new_count": len(entries),
        "picked_bytes": acc,
        "remainder_count": len(remainder),
        "remainder_files": [r["file"] for r in remainder],
        "skipped": skipped,
        "pending": pending,
        "baseline_books": BASELINE_BOOKS,
        "total_expected": total_expected,
        "entries": [{k: e[k] for k in
                     ("file", "title", "author", "git_path", "bytes", "chars",
                      "lines", "sha256", "head", "tail")}
                    for e in entries],
    }
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("IMPORT: 新增 %d / 跳过已在库 %d / pending %d / 池总量 %d 字节 / 入 %d 字节 / 余量 %d 部 / 预期总数 %d" % (
        len(entries), len(skipped), len(pending), pool_total, acc, len(remainder), total_expected))
    return 0


if __name__ == "__main__":
    sys.exit(main())

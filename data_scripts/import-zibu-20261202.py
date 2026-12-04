#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""子藏·农家 / 法家 / 诸子 三部落库（2026-12-02 单）。

职责（对应 docs/数据-诸子农家法家入库-20261202.md）：
- 从殆知阁 sparse 克隆的 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
  落盘 ``app/src/main/assets/books/``，落盘前后用 ``git hash-object`` 复算对象 sha1 比对。
- 体检：UTF-8 严格解码、非空行数、字节/字/行、sha256；作者按书内题署（见 AUTHOR_MAP），
  题署不明记「旧题/佚名」。
- 登记：幂等重建 ``_catalog.tsv``（剔除本单上一轮写入的行后重追），续 SOURCES.md 第十二节，
  并把 ``build-books.py`` 的 ``EXPECTED_TOTAL`` 改为磁盘实测总数。

幂等：连跑两次，catalog / SOURCES / 批次 manifest 字节不变（时间戳写死，不取当前时刻）。
只读约束：不跑 ``data-manifest.py --update``；不改既有 140 部、不改 .kt、不碰 lexicon 目录。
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
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache", "zibu-import-20261202.json")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-03 CST"  # 写死取件时刻，保证两次跑产物字节一致
COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 三类目录；label 用于批次标记与重名消歧后缀。
DIRS = [
    ("子藏/农家", "农家"),
    ("子藏/法家", "法家"),
    ("子藏/诸子", "诸子"),
]

# 作者按书内题署（文首书名页 / 序跋 / 四库提要“某撰”句）抽定；
# 题署不明者前缀「旧题」，辑佚/汇编/帛书整理本在名字后括注整理层。
# key = git 仓内路径，避免同书名跨类混淆（法家/诸子各有一部韩非子）。
AUTHOR_MAP = {
    # 农家
    "子藏/农家/养羊法.txt": "卜式",
    "子藏/农家/养鱼经.txt": "旧题范蠡",
    "子藏/农家/农书.txt": "陈敷",
    "子藏/农家/农政全书.txt": "徐光启",
    "子藏/农家/农桑衣食撮要.txt": "鲁明善",
    "子藏/农家/农桑辑要.txt": "元官修（大司农司）",
    "子藏/农家/农歌集钞.txt": "戴昺",
    "子藏/农家/农说.txt": "马一龙",
    "子藏/农家/四时纂要.txt": "韩鄂",
    "子藏/农家/救荒本草.txt": "朱橚",
    "子藏/农家/氾胜之书.txt": "旧题氾胜之",
    "子藏/农家/泰西水法.txt": "熊三拔",
    "子藏/农家/牛羊日历.txt": "刘轲",
    "子藏/农家/王氏农书.txt": "王祯",
    "子藏/农家/田家五行.txt": "旧题佚名",
    "子藏/农家/田家历.txt": "俞宗本",
    "子藏/农家/神农书.txt": "旧题神农（清马国翰辑）",
    "子藏/农家/种芋法.txt": "黄省曾",
    "子藏/农家/老圃良言.txt": "巢鸣盛",
    "子藏/农家/耒耜经.txt": "陆龟蒙",
    "子藏/农家/蚕书.txt": "秦观",
    "子藏/农家/蚕经.txt": "黄省曾",
    "子藏/农家/补农书.txt": "张履祥",
    "子藏/农家/补农书引.txt": "张履祥",
    "子藏/农家/野老书.txt": "旧题佚名（清马国翰辑）",
    "子藏/农家/野菜博录.txt": "鲍山",
    "子藏/农家/钦定授时通考.txt": "清敕撰（官修）",
    "子藏/农家/马首农言.txt": "祁隽藻",
    # 法家
    "子藏/法家/商子.txt": "商鞅",
    "子藏/法家/折狱龟鉴.txt": "郑克",
    "子藏/法家/政论.txt": "崔寔",
    "子藏/法家/棠阴比事.txt": "桂万荣",
    "子藏/法家/疑狱集.txt": "和凝（和㠓）",
    "子藏/法家/管子.txt": "旧题管仲",
    "子藏/法家/管子补注.txt": "刘绩（补注）",
    "子藏/法家/邓子.txt": "邓析",
    "子藏/法家/邓析子.txt": "邓析",
    "子藏/法家/韩非子.txt": "韩非",
    # 诸子
    "子藏/诸子/一贯问答.txt": "方以智",
    "子藏/诸子/东西均.txt": "方以智",
    "子藏/诸子/两同书.txt": "罗隐",
    "子藏/诸子/乐庵语录.txt": "龚昱（编）",
    "子藏/诸子/习学记言.txt": "叶适",
    "子藏/诸子/亢仓子.txt": "旧题庚桑楚",
    "子藏/诸子/人物志.txt": "刘卲",
    "子藏/诸子/仁学.txt": "谭嗣同",
    "子藏/诸子/伸蒙子.txt": "林慎思",
    "子藏/诸子/傅子.txt": "傅玄",
    "子藏/诸子/公孙龙子.txt": "公孙龙",
    "子藏/诸子/公孙龙子注.txt": "陈澧（注）",
    "子藏/诸子/公是先生弟子记.txt": "刘敞",
    "子藏/诸子/刍言.txt": "崔敦礼",
    "子藏/诸子/刘子.txt": "旧题刘昼",
    "子藏/诸子/化书.txt": "谭峭",
    "子藏/诸子/吕氏春秋.txt": "旧题吕不韦",
    "子藏/诸子/周生烈子.txt": "周生烈（清张澍辑）",
    "子藏/诸子/器经.txt": "孤子（题署）",
    "子藏/诸子/墨子.txt": "旧题墨翟",
    "子藏/诸子/墨子城守各篇简注.txt": "岑仲勉",
    "子藏/诸子/墨子闲诂.txt": "孙诒让",
    "子藏/诸子/天方性理.txt": "刘智",
    "子藏/诸子/子华子.txt": "旧题程本",
    "子藏/诸子/尸子.txt": "尸佼（清汪继培校正）",
    "子藏/诸子/尹文子.txt": "尹文",
    "子藏/诸子/慎子.txt": "慎到",
    "子藏/诸子/文中子中说.txt": "王通（宋阮逸注）",
    "子藏/诸子/无能子.txt": "无能子",
    "子藏/诸子/明末清初耶稣会文献.txt": "佚名（汇编）",
    "子藏/诸子/昭德新编.txt": "晁逈",
    "子藏/诸子/本语.txt": "高拱",
    "子藏/诸子/杨子折衷.txt": "湛若水",
    "子藏/诸子/杨子法言.txt": "旧题扬雄",
    "子藏/诸子/止学.txt": "旧题佚名",
    "子藏/诸子/浮邱子.txt": "汤鹏",
    "子藏/诸子/淮南鸿烈解.txt": "刘安（汉高诱注）",
    "子藏/诸子/渔樵问对.txt": "旧题佚名",
    "子藏/诸子/潜书.txt": "旧题唐甄",
    "子藏/诸子/物不迁论.txt": "僧肇",
    "子藏/诸子/物理小识.txt": "方以智",
    "子藏/诸子/物理论.txt": "杨泉",
    "子藏/诸子/申子.txt": "旧题申不害",
    "子藏/诸子/素履子.txt": "张弧",
    "子藏/诸子/胡子衡齐.txt": "胡直",
    "子藏/诸子/范子计然.txt": "旧题范蠡",
    "子藏/诸子/荀子.txt": "旧题荀况",
    "子藏/诸子/论衡.txt": "王充",
    "子藏/诸子/论衡校释.txt": "刘盼遂（集解）",
    "子藏/诸子/诸子辩.txt": "宋濂",
    "子藏/诸子/郁离子.txt": "刘基",
    "子藏/诸子/郭子.txt": "郭璞（题署存疑）",
    "子藏/诸子/金楼子.txt": "萧绎（梁孝元帝）",
    "子藏/诸子/长短经.txt": "赵蕤",
    "子藏/诸子/韩非子.txt": "韩非",
    "子藏/诸子/颜氏家训.txt": "旧题颜之推",
    "子藏/诸子/马王堆帛书战国纵横家书.txt": "佚名（帛书整理本）",
    "子藏/诸子/鬻子.txt": "旧题鬻熊（唐逢行珪注）",
    "子藏/诸子/鬻子古文龙虎经.txt": "旧题鬻熊",
    "子藏/诸子/鬼谷子.txt": "旧题鬼谷子",
    "子藏/诸子/鬼谷子注.txt": "陶弘景（注）",
    "子藏/诸子/鹖冠子.txt": "旧题鹖冠子",
    "子藏/诸子/鹿门子.txt": "皮日休",
}

BATCH_MARKERS = tuple(m for m, _ in DIRS)


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, *args], input=input_bytes,
                       capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "HEAD", prefix.rstrip("/") + "/").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        _, _, sha = meta.split()
        rows.append((sha, path))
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
    # 来源列（下标 9）命中本单三类路径即上一轮本单写入，重建时剔除后重追。
    return any(m in row_cols[9] for m in BATCH_MARKERS)


def main():
    existing_on_disk = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    header, old_rows = load_catalog()
    # 上一轮本单落盘的文件（批次标记命中）属于本单工件，重跑时认作自有、可覆盖/改名，
    # 不按“既有 140 部”跳过；只有不在本单旧行里的磁盘文件才是须保留不动的既有书目。
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}

    entries, skipped, pending = [], [], []
    # 先盘点批次内重名 basename（法家/诸子各一部韩非子）：冲突双方都加类别后缀，
    # 文件名对称消歧，catalog 全名区分；不覆盖既有 140 部。
    batch_names = {}
    for dir_path, label in DIRS:
        for _, path in tree_entries(dir_path):
            batch_names.setdefault(os.path.basename(path), []).append(label)
    dup_names = {n for n, labs in batch_names.items() if len(labs) > 1}
    used_names = set()

    for dir_path, label in DIRS:
        for tree_sha, path in tree_entries(dir_path):
            name = os.path.basename(path)
            try:
                raw = git("cat-file", "blob", "HEAD:" + path)
            except subprocess.CalledProcessError as e:
                pending.append({"path": path, "reason": "cat-file 取件失败: %s" % e.stderr.decode("utf-8", "replace").strip()})
                continue
            # git 对象 id = sha1("blob <size>\0<content>")，用 hash-object 复算比对树记录。
            obj_id = git("hash-object", "-t", "blob", "--stdin", input_bytes=raw).decode().strip()
            if obj_id != tree_sha:
                pending.append({"path": path, "reason": "sha1 不符 树=%s 实=%s" % (tree_sha, obj_id)})
                continue
            try:
                text = raw.decode("utf-8")
            except UnicodeDecodeError as e:
                pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
                continue

            stem = os.path.splitext(name)[0]
            if name in existing_on_disk and name not in old_batch_files:
                # 既有 140 部已在库：不覆盖、不改写，记为跳过（已在库）。
                skipped.append({"path": path, "file": name, "reason": "既有书目已在库，保留原文件不覆盖"})
                continue

            target_name = name
            if name in dup_names:
                target_name = "%s（%s）.txt" % (stem, label)
            used_names.add(target_name)
            title = os.path.splitext(target_name)[0]

            lines = text.splitlines()
            nonempty = [ln for ln in lines if ln.strip()]
            if not nonempty:
                pending.append({"path": path, "reason": "空文本"})
                continue
            chars = sum(1 for c in text if not c.isspace())
            author = AUTHOR_MAP.get(path, "旧题佚名")

            # 落盘：内容一致则不重写（幂等）；不一致才写。
            full = os.path.join(BOOKS, target_name)
            if not os.path.exists(full) or open(full, "rb").read() != raw:
                with open(full, "wb") as f:
                    f.write(raw)

            source = "殆知阁 sparse 克隆 · %s · %s" % (path, SOURCE_URL)
            entries.append({
                "file": target_name, "bytes": len(raw), "chars": chars,
                "lines": len(nonempty), "sha256": sha256_bytes(raw),
                "title": title, "author": author, "底本(版本)": EDITION,
                "许可": LICENSE, "来源": source, "status": "已核",
                "category": label, "git_path": path,
                "head": nonempty[0].strip()[:60], "tail": nonempty[-1].strip()[:60],
            })

    entries.sort(key=lambda e: e["file"])

    # 清理上一轮本单落盘、本轮已改名/不再纳入的孤儿 txt（只删本单批次标记名下的文件，
    # 既有 140 部不在 old_rows 批次标记内，不受影响）。
    new_files = {e["file"] for e in entries}
    for orphan in old_batch_files - new_files:
        op = os.path.join(BOOKS, orphan)
        if os.path.isfile(op):
            os.remove(op)

    # 幂等重建 catalog：保留非本单旧行，追入本单新行。
    kept = [r for r in old_rows if not is_batch_row(r)]
    new_rows = []
    for e in entries:
        new_rows.append([e[c] for c in COLUMNS])
    all_rows = sorted(kept + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 续 SOURCES.md 第十二节：先剥掉上一轮本单写出的同节，再重写（幂等）。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find("## 十二、农家·法家·诸子")
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    by_cat = {"农家": [], "法家": [], "诸子": []}
    for e in entries:
        by_cat[e["category"]].append(e)
    md += "\n## 十二、农家·法家·诸子\n\n"
    md += ("底本均出自殆知阁 sparse 克隆 git 对象树（`git cat-file blob HEAD:<路径>` 直取），"
           "源仓 %s ，公版古籍整理本，整理层无现代版权声明。农家备耕织树艺，法家备刑名治狱，"
           "诸子备学派源流与概念语料。\n\n" % SOURCE_URL)
    for label in ("农家", "法家", "诸子"):
        md += "### %s（%d 部）\n\n" % (label, len(by_cat[label]))
        for e in by_cat[label]:
            md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
                e["title"], e["author"], EDITION, e["git_path"], FETCH_TS, e["sha256"][:12])
        md += "\n"
    md += ("残阙实况（不假定全文）：《养鱼经》《田家五行》《止学》《渔樵问对》卷端无撰人题名，"
           "旧题/佚名；《神农书》《野老书》为玉函山房辑佚性质；《明末清初耶稣会文献》为多人汇编，"
           "《马王堆帛书战国纵横家书》为出土帛书整理本，阙字以 □ 存形；《郭子》卷端题晋郭璞，"
           "卷末校记已疑御览误题；《器经》卷端题“战国孤子著”，归属存疑，按题署登记待核；"
           "《牛羊日历》内容为牛李党争笔记，底本编入农家类，按原目录保留；《鬻子古文龙虎经》"
           "底本题周鬻熊，实为丹经一类，按题署登记；《管子》与《管子补注》、《墨子》/《墨子闲诂》/"
           "《墨子城守各篇简注》、《论衡》/《论衡校释》、《鬼谷子》/《鬼谷子注》、《淮南子》/《淮南鸿烈解》"
           "为同书异本或注疏本，两部并存不合并；法家、诸子各收一部《韩非子》，文本不同，"
           "文件名以类名消歧。\n")
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # 更新 EXPECTED_TOTAL 为磁盘实测总数（只改常量与其注释，不动其余逻辑）。
    # 注释行先按标记剥掉上一轮残留，再插一行新注释，保证重跑不叠加重复注释。
    total_on_disk = len([n for n in os.listdir(BOOKS) if n.endswith(".txt")])
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    bp = re.sub(r"^# 2026-12-03：子藏农家/法家/诸子.*\n", "", bp, flags=re.M)
    bp = re.sub(
        r"EXPECTED_TOTAL = \d+",
        "# 2026-12-03：子藏农家/法家/诸子三部落库（剔除与既有 140 部重名四部），140 → %d。\n"
        "EXPECTED_TOTAL = %d" % (total_on_disk, total_on_disk),
        bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    manifest = {
        "total_on_disk": total_on_disk,
        "new_count": len(entries),
        "skipped": skipped,
        "pending": pending,
        "entries": [{k: e[k] for k in
                     ("file", "title", "author", "category", "git_path",
                      "bytes", "chars", "lines", "sha256", "head", "tail")}
                    for e in entries],
    }
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("IMPORT: 新增 %d / 跳过已在库 %d / pending %d / 磁盘总数 %d" % (
        len(entries), len(skipped), len(pending), total_on_disk))
    return 0


if __name__ == "__main__":
    sys.exit(main())

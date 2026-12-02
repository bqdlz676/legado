#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""名物专书扩量抽取器（2026-12-02 单，器用/建筑/天文/饮食四表）。

口径（与 verify_entity_common.py 一致，复用固化规则器 entity_kind_rules.py）：
  - 专源：器用《天工开物》《考工记解》；建筑《营造法式》《考工记解》；
    天文《晋书》《唐开元占经》；饮食《齐民要术》。不许跨源乱塞。
  - 每条 name 必须是锚点行原文子串；gloss 必须是锚点行原文子串（整行去首尾空白）；
  - kind 一律由 classify(table, gloss) 判定，脚本不手填 kind；规则未命中域内语义的
    进对应 unresolved，写原因分类；单字互训条目不入主表。
  - 幂等：连跑两次四表字节不变。已在主表/未解表的 name 直接跳过；新增条目按
    (book, line, name) 确定性排序后追加到既有行尾，既有行逐字节保留。
  - 纯标准库、只读底本、不联网、不跑编译。

用法：
  python3 data_scripts/build-entity-zhuanshu.py --dry   # 只打印统计，不写表
  python3 data_scripts/build-entity-zhuanshu.py         # 写表（幂等）
"""
from __future__ import annotations

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from entity_kind_rules import classify, is_interlinear, DOMAIN  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY = os.path.join(REPO, "app", "src", "main", "assets", "entity")

CJK = r"一-鿿"
PLACEHOLDER = {"□", "{", "}", "〈", "〉", "", "防", "", "", "", "", ""}

# 各表专源（抽取只在这些底本内找锚点；顺序即检索优先级）
SOURCE_BOOKS = {
    "implement": ["天工开物.txt", "考工记解.txt"],
    "food": ["齐民要术.txt"],
    "architecture": ["营造法式.txt", "考工记解.txt"],
    "astro_object": ["晋书.txt", "唐开元占经.txt"],
}

MAIN_HEADER = "# name\talias\tkind\tgloss\tbook\tline\tconfidence"
UNRES_HEADER = "# name\tkind\treason\tbooks_seen"

# 常见非名物双字/三字 token（行文偶合， harvested 时剔除）
STOP_TOKENS = {
    "制度", "之制", "其名", "广厚", "分寸", "上下", "左右", "东西", "南北",
    "可以", "所为", "凡此", "诸物", "工人", "匠人", "学者", "天子", "诸侯",
    "大夫", "将军", "百姓", "天下", "国家", "中国", "古者", "后世", "古人",
    "如此", "如是", "所以", "然后", "凡用", "凡造", "凡铁", "凡铜", "凡金",
    "凡木", "凡石", "凡土", "凡水", "凡火", "凡器", "凡物", "凡方", "凡法",
    "凡种", "凡收", "凡耕", "诸般", "一切", "若干", "多少", "尺寸", "斤两",
    "日月", "风云", "山川", "草木", "鸟兽", "虫鱼", "身体", "面目", "手足",
    "皮毛", "筋骨", "血气", "精神", "心意", "言语", "文章", "衣裳", "饮食",
    "器皿", "宫室", "舟车", "兵器", "礼乐", "刑法", "政事", "教化", "风俗",
    "年岁", "时月", "朝夕", "昼夜", "寒暑", "阴阳", "五行", "八卦", "九州",
    "四海", "五星", "七星", "五星", "众星", "其星", "此星", "是星", "一曰",
    "名曰", "所谓", "其一", "其一", "其次", "其后", "其先", "其中", "其内",
    "其外", "其上", "其下", "其间", "其侧", "其南", "其北", "其东", "其西",
    "第一", "第二", "第三", "第四", "第五", "第六", "第七", "第八", "第九",
    "凡铸", "凡锻", "凡治", "凡作", "凡为", "凡取", "凡用", "凡收", "凡种",
    "汤中", "水中", "火中", "土中", "木中", "器中", "瓮中", "釜中", "炉中",
}


def valid_name(name: str) -> bool:
    name = name.strip()
    if not name or len(name) > 6:
        return False
    if any(p in name for p in PLACEHOLDER):
        return False
    if not re.fullmatch(f"[{CJK}·]+", name):
        return False
    return True


# ---------------------------------------------------------------------------
# 种子名物表：逐条来自专书阅读；锚点由检索器在专源底本内回找，找不到即入 unresolved。
# ---------------------------------------------------------------------------
ASTRO_SEEDS = [
    # 二十八宿（东方/北方/西方/南方）
    "角", "亢", "氐", "房", "心", "尾", "箕", "南斗", "牵牛", "须女", "虚",
    "危", "营室", "东壁", "奎", "娄", "胃", "昴", "毕", "觜觿", "参", "东井",
    "舆鬼", "柳", "七星", "张", "翼", "轸",
    # 晋书·天文经星 中宫/太微/天市等星官
    "北极", "钩陈", "四辅", "华盖", "五帝内坐", "六甲", "柱下史", "女史",
    "传舍", "造父", "钩星", "天一", "太一", "紫微", "长垣", "天营", "旗星",
    "天柱", "尚书", "阴德", "阳德", "天床", "内厨", "天厨", "北斗", "天枢",
    "开阳", "摇光", "天理", "辅星", "三公", "文昌", "内阶", "太阳守", "势",
    "天牢", "太微", "端门", "左执法", "右执法", "左掖门", "右掖门", "上相",
    "次相", "次将", "上将", "明堂", "灵台", "谒者", "三公内坐", "九卿内坐",
    "内五诸侯", "黄帝坐", "苍帝", "赤帝", "白帝", "黑帝", "太子", "从官",
    "幸臣", "郎位", "郎将", "武贲", "常陈", "三台", "内平", "太尊", "摄提",
    "周鼎", "大角", "帝席", "梗河", "招摇", "玄戈", "天枪", "女床", "天棓",
    "扶筐", "七公", "贯索", "天纪", "织女", "渐台", "辇道", "平道", "进贤",
    "东咸", "西咸", "键闭", "天市垣", "帝坐", "候", "宦者", "宗正", "宗人",
    "宗星", "天江", "天籥", "建星", "狗国", "天鸡", "天弁", "河鼓", "天桴",
    "离珠", "天津", "腾蛇", "王良", "天驷", "天马", "策星", "阁道", "傅路",
    "天厩", "天将军", "军南门", "太陵", "积尸", "天船", "积水", "天街",
    "卷舌", "天谗", "五车", "三柱", "天潢", "咸池", "八谷", "天关",
    "司怪", "坐旗", "天高", "天河", "南河", "北河", "阙丘", "五诸侯", "天樽",
    "积薪", "水位", "轩辕", "酒旗", "天相", "爟", "少微", "库楼", "阳门",
    "南门", "平星", "天门", "钩钤", "附耳", "离宫", "羽林", "天库",
    "天梁", "天田", "天根", "天庭", "天府", "天庙", "天旗", "天廐", "天燕",
    "天仓", "天龙", "神宫", "天矢", "天司空", "天厠", "天狗", "天阵", "狐星",
    "傅说", "九坎", "瑞星", "妖星", "客星", "流星",
    "彗星", "长星", "枉矢", "旬始", "天槍", "天棓", "天弧", "天纪",
]

FOOD_SEEDS = [
    # 饼/粥/饭/羹臛类（齐民要术·饼法/羹臛/炙法）
    "蒸饼", "汤饼", "蝎饼", "髓饼", "金饼", "索饼", "饼饦", "胡饼", "烧饼",
    "水引饼", "酒引饼", "粥", "飧", "羹", "臛", "粉英", "米粉", "麨", "麦饭",
    "麦麨", "粥清", "糁", "粢", "糗", "糒", "糜", "粥糜", "胡羹", "鸡羹",
    "酸羹", "胡麻羹", "瓠叶羹", "鳖臛", "兔臛", "鸭臛", "芋子酸臛", "跳丸炙",
    "饼炙", "粟飧", "寒食浆", "面饭", "粳米糗糒", "白饼", "饼酵",
    # 酿造/藏储/调和类
    "菹", "酢", "豉", "豉汁", "脯", "腊", "饴", "饧", "醴", "酪", "醢",
    "齑", "麯", "曲", "酱", "清酱", "蜜渍", "羹臛", "鱼酱", "麦酱", "榆子酱",
    "虾酱", "芥子酱", "芥酱", "蒲鮓", "鱼鮓", "五味脯", "鳢鱼脯", "奥肉",
    "糟肉", "葵菹", "酢菹", "汤菹", "卒菹", "麦豉", "大酢", "糟糠酢", "糟酢",
    "黄衣", "黄蒸", "醴酪",
    # 谷物/米粮
    "青稞麦", "瞿麦", "粱米", "黍米", "粟米", "秫米", "穄米", "菰米", "稗子",
    "胡麻", "荏子", "麻子", "大豆", "小豆", "菽豆", "稻米", "白米", "粳米",
    "糯米", "穄子", "秫稻", "麦子", "麦面", "粉饵",
    # 酒/浆
    "春酒", "冬酒", "清酒", "苦酒", "浆水", "梅浆", "杏酪", "桃酢", "白醪酒",
    "桑落酒", "夏鸡鸣酒", "酴酒", "颐酒",
    # 加工果脯
    "乾枣", "白李", "白梅", "乌梅", "柰麨", "林檎麨", "杏李麨", "酸枣麨",
    "乾蒲萄",
]

IMPLEMENT_SEEDS = [
    # 天工开物·冶铸/锤锻/舟车/佳兵/陶埏
    "鼎", "钟", "釜", "炮", "镜", "钱", "舟", "帆", "舵", "楫", "锚",
    "砧", "钳", "锤", "刀", "剑", "斧斤", "钲", "锣", "镯", "铙", "钹", "炉",
    "鞲", "模", "范", "罐", "磬", "云板", "弓", "矢", "弩", "箭", "甲", "胄",
    "盾", "戈", "戟", "矛", "钺", "干", "车", "舆", "轮", "辕", "辐", "辖",
    "毂", "轴", "轭", "勒", "羁", "樯", "棹", "橹", "篷", "锯", "斤", "杵",
    "臼", "钳锤", "响器", "铜鼓", "倭铅", "炉甘石", "风箱", "甗", "甑", "簋",
    "簠", "笾", "豆", "俎", "盘", "盂", "盏", "勺", "箸", "琴", "瑟", "笙",
    "箫", "埙", "篪", "竽", "筑", "筝", "笛", "籥", "管", "簧",
    # 考工记解·车舆/兵器/礼器
    "镈", "函", "庐", "镞", "辀", "绥", "辇", "船", "陶旊", "圭", "璧",
    "璋", "琮", "琥", "璜", "环", "玦", "瑗", "笴", "殳", "戚", "锡", "鍜链",
]

ARCHITECTURE_SEEDS = [
    # 宫室/殿堂/门阙
    "殿", "堂", "室", "宫", "阙", "观", "阁", "亭", "台", "榭", "庑", "序",
    "门", "闾", "阈", "殿宇", "殿堂", "厅堂", "宫室", "门户", "门扉", "门阈",
    "庭", "廊", "厢", "塾", "闱", "閍", "闺", "阁道", "复道", "夹室",
    "明堂", "重屋", "井干楼", "门楼", "角楼", "茶楼", "鼓楼", "行廊", "副阶",
    "重檐", "腰檐", "露台", "井亭", "八角亭", "四角亭", "楼阁", "殿阁",
    "亭台", "亭榭", "堂榭", "皇城", "城壁", "露墙", "照壁", "寺观", "都邑",
    # 城郭/防戍/桥梁
    "城", "郭", "垒", "障", "桥", "梁", "津", "城垣", "城墙", "城池", "城郭",
    "女墙", "堞", "陴", "堡", "栅", "藩", "篱", "桥梁", "津梁", "河梁",
    "墉", "垣", "瓮城", "垒墙", "甃井",
    # 坊市/里巷
    "市", "坊", "里", "街", "巷", "衢", "街衢", "坊市", "都市", "邑居",
    # 营造法式·大木作构件（锚点行须含域内关键词方入主表）
    "角柱", "角石", "阶基", "柱础", "叠涩", "檐", "楹", "栋", "檩", "椽",
    "栱", "枓", "槛", "窗", "版", "障", "屏", "屋宇", "屋架",
    "台阶", "基址", "墙垣", "壁版", "格子门", "钩防", "望柱", "蜀柱",
    "平柱", "梭柱", "檐柱", "殿身柱", "朴柱", "栌枓", "华栱", "令栱",
    "慢栱", "角栱", "丁头栱", "扶壁栱", "影栱", "昂", "大梁", "月梁",
    "直梁", "平梁", "角梁", "大角梁", "子角梁", "续角梁", "乳栿", "飞椽",
    "撩檐", "连檐", "大连檐", "小连檐", "楣", "槫", "藻井", "方井", "八角井",
    "平闇", "钩阑", "重台", "踏道", "圜桥", "马台", "葱台", "华表柱",
    "版门", "软门", "乌头门", "櫺星门", "壶门", "欢门", "折叠门", "卧柣",
    "立柣", "地柣", "桯", "腰华版", "障水版", "障日版", "照壁版", "背版",
    "底版", "槽版", "华版", "轩槛", "櫺槛", "折槛", "阑槛", "瓦", "瓪瓦",
    "仰瓦", "合瓦", "线道瓦", "琉璃瓦", "当沟瓦", "脊瓦", "正脊", "垂脊",
    "鹅颔版", "狼牙版", "压厦版", "雁翅版", "仰阳版", "风版", "引檐",
    "棚阁", "算桯", "灶门",
]


def load_lines(book: str) -> list[str] | None:
    path = os.path.join(BOOKS, book)
    if not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def load_existing(table: str) -> tuple[set[str], set[str], list[str], list[str]]:
    main_names: set[str] = set()
    unres_names: set[str] = set()
    main_lines: list[str] = []
    unres_lines: list[str] = []
    main_path = os.path.join(ENTITY, table + ".tsv")
    unres_path = os.path.join(ENTITY, table + "_unresolved.tsv")
    if os.path.isfile(main_path):
        with open(main_path, encoding="utf-8") as f:
            main_lines = [ln.rstrip("\n") for ln in f]
        for raw in main_lines[1:]:
            if raw.strip():
                parts = raw.split("\t")
                if parts and parts[0].strip():
                    main_names.add(parts[0].strip())
    if os.path.isfile(unres_path):
        with open(unres_path, encoding="utf-8") as f:
            unres_lines = [ln.rstrip("\n") for ln in f]
        for raw in unres_lines[1:]:
            if raw.strip():
                parts = raw.split("\t")
                if parts and parts[0].strip():
                    unres_names.add(parts[0].strip())
    return main_names, unres_names, main_lines, unres_lines


def find_anchors(name: str, books: list[str]) -> list[tuple[str, int, str]]:
    """在专源底本内收集 name 出现的全部锚点行，按底本顺序、行号顺序。"""
    anchors: list[tuple[str, int, str]] = []
    for book in books:
        lines = load_lines(book)
        if lines is None:
            continue
        for idx, raw in enumerate(lines, start=1):
            if name in raw:
                anchors.append((book, idx, raw))
    return anchors


def best_anchor(table: str, name: str, books: list[str]):
    """优先选规则器命中域内语义的锚点；都未命中时退回首个锚点（入未解表）。"""
    anchors = find_anchors(name, books)
    if not anchors:
        return None
    for book, idx, raw in anchors:
        kind, _ = classify(table, raw.strip())
        if kind != "other":
            return book, idx, raw
    return anchors[0]


def confidence_for(line: str) -> str:
    if any(m in line for m in ("谓之", "名曰", "一曰", "名之", "号曰", "所以名")):
        return "high"
    return "medium"


def evaluate(table: str, name: str, existing_main: set[str],
             existing_unres: set[str]):
    """返回 dict：main 行字段或 unresolved 字段；kind 由规则器判定，不手填。"""
    if not valid_name(name):
        return {"status": "bad", "reason": "名目含缺字符或字数越界"}
    if name in existing_main:
        return {"status": "skip"}
    anchor = best_anchor(table, name, SOURCE_BOOKS[table])
    if anchor is None:
        return {"status": "unres", "reason": "专源底本未回锚"}
    book, line_no, raw = anchor
    gloss = raw.strip()
    kind, kw = classify(table, gloss)
    if kind == "other":
        return {"status": "unres", "reason": "规则未命中域内语义（行内无域内关键词）",
                "book": book, "line": line_no, "rule_kind": "other"}
    if is_interlinear(name, gloss):
        return {"status": "unres", "reason": "单字互训",
                "book": book, "line": line_no, "rule_kind": kind}
    return {"status": "main", "kind": kind, "gloss": gloss,
            "book": book, "line": line_no, "rule_kind": kind}


# ---------------------------------------------------------------------------
# 正则补充候选（种子之外，从专书行文里机械捞取；仍走同一套规则器判定）
# ---------------------------------------------------------------------------

def harvest_astro(seed: set[str]) -> list[str]:
    # 「一曰/名曰」替代名机械捞取会混入行文碎片；不启用，以种子表为准。
    return []


def harvest_food(seed: set[str]) -> list[str]:
    # 菜名机械捞取噪声大；不启用，以种子表为准。
    return []


def harvest_implement(seed: set[str]) -> list[str]:
    # ○ 小节名多为类目名而非器名，机械捞取噪声大；不启用，以种子表为准。
    return []


def harvest_architecture(seed: set[str]) -> list[str]:
    # 建筑构件受规则器域内关键词限制，后缀拼词多为行文偶合；不启用机械捞取，
    # 仅以种子表（营造法式构件 + 考工记宫室名）为准。
    return []


HARVEST = {
    "implement": harvest_implement,
    "food": harvest_food,
    "architecture": harvest_architecture,
    "astro_object": harvest_astro,
}

SEEDS = {
    "implement": IMPLEMENT_SEEDS,
    "food": FOOD_SEEDS,
    "architecture": ARCHITECTURE_SEEDS,
    "astro_object": ASTRO_SEEDS,
}


def run(dry: bool) -> dict:
    stats: dict[str, dict] = {}
    for table in ("implement", "food", "architecture", "astro_object"):
        existing_main, existing_unres, main_lines, unres_lines = load_existing(table)
        seeds = list(SEEDS[table])
        extra = HARVEST[table](set(seeds) | existing_main)
        candidates: list[str] = []
        seen: set[str] = set()
        for cand in seeds + extra:
            if cand not in seen and cand not in existing_main and cand not in existing_unres:
                seen.add(cand)
                candidates.append(cand)

        new_main: list[tuple[str, str, str, str, str, str]] = []
        new_unres: list[tuple[str, str, str, str]] = []
        reasons: dict[str, int] = {}
        main_seen: set[str] = set()
        unres_seen: set[str] = set()
        for name in candidates:
            res = evaluate(table, name, existing_main, existing_unres)
            if res["status"] == "skip":
                continue
            if res["status"] == "bad":
                reasons[res["reason"]] = reasons.get(res["reason"], 0) + 1
                continue
            if res["status"] == "unres":
                reasons[res["reason"]] = reasons.get(res["reason"], 0) + 1
                if res.get("book") is not None and name not in unres_seen:
                    unres_seen.add(name)
                    new_unres.append((name, res.get("rule_kind", "other"),
                                      res["reason"], f"{res['book']}:{res['line']}"))
                continue
            if name in main_seen:
                continue
            main_seen.add(name)
            new_main.append((name, "", res["kind"], res["gloss"], res["book"],
                             str(res["line"]), confidence_for(res["gloss"])))

        # 确定性排序：book, line, name
        new_main.sort(key=lambda r: (r[4], int(r[5]), r[0]))
        new_unres.sort(key=lambda r: (r[3], r[0]))

        stats[table] = {
            "candidates": len(candidates),
            "new_main": len(new_main),
            "new_unres": len(new_unres),
            "reasons": reasons,
        }

        if not dry:
            main_path = os.path.join(ENTITY, table + ".tsv")
            unres_path = os.path.join(ENTITY, table + "_unresolved.tsv")
            if new_main:
                with open(main_path, "a", encoding="utf-8") as f:
                    for name, alias, kind, gloss, book, line_no, conf in new_main:
                        f.write("\t".join([name, alias, kind, gloss, book, line_no, conf]) + "\n")
            if new_unres:
                with open(unres_path, "a", encoding="utf-8") as f:
                    for name, kind, reason, src in new_unres:
                        f.write("\t".join([name, kind, reason, src]) + "\n")
    return stats


def main(argv) -> int:
    dry = "--dry" in argv
    stats = run(dry)
    for table, st in stats.items():
        print("[%s] 候选 %d | 新入主表 %d | 新入未解表 %d" % (
            table, st["candidates"], st["new_main"], st["new_unres"]))
        for reason, n in sorted(st["reasons"].items(), key=lambda x: -x[1]):
            print("    - %s: %d" % (reason, n))
    if dry:
        print("DRY：未写表")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))

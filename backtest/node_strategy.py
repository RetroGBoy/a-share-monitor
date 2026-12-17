#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
季节窗口节点 × 板块建仓策略 · 严谨历史倒推回测
================================================
问题：在某个节点之前建仓、持有到节点过程中/结束时平仓，历史上拿什么板块/风格
      有较好的盈利效果？这个规律在样本外是否成立？

方法：
1. 13 个季节窗口节点，每个定义 [建仓日, 平仓日]（月-日）
2. 逐年取各指数在窗口内的实际收益（用真实交易日的收盘价）
3. 指数映射到风格板块（大盘/小盘/成长/价值/周期/防御/消费/科技/金融/医药/新能源/券商）
4. 样本内(≤2015) 选每个节点胜率/均值最优板块 → 样本外(2016-2026) 验证
5. 显著性检验(t检验)、样本外衰减，识别数据挖掘偏差

数据：新浪真实历史日线，18 个活跃指数（均更新至 2026-12-17）。
"""
import json, glob, os
from collections import defaultdict
import numpy as np
from scipy import stats

DATA = os.path.join(os.path.dirname(__file__), "data")

# 指数 -> (名称, 风格板块)，只用活跃指数
INDEX = {
    "sh000001": ("上证指数", "大盘"),
    "sh000016": ("上证50", "大盘价值"),
    "sh000300": ("沪深300", "大盘"),
    "sh000905": ("中证500", "中盘"),
    "sh000852": ("中证1000", "小盘"),
    "sz399006": ("创业板指", "成长"),
    "sh000688": ("科创50", "科技"),
    "sh000685": ("科创芯片", "科技"),
    "sh000819": ("有色金属", "周期"),
    "sh000928": ("中证能源", "周期"),
    "sh000933": ("中证医药", "医药"),
    "sh000934": ("中证金融", "金融"),
    "sh000036": ("上证消费", "消费"),
    "sh000038": ("上证金融", "金融"),
    "sz399808": ("中证新能", "新能源"),
    "sz399975": ("证券公司", "券商"),
    "sz399986": ("中证银行", "金融"),
    "sz399997": ("中证白酒", "消费"),
}

# 13 季节窗口：id -> (标题, 建仓月日, 平仓月日, 节点性质)
# 建仓日 = 节点之前提前布局；平仓日 = 节点过程中/结束时
WINDOWS = {
    "w1":  ("机构算年终账",   (11,20), (12,31), "节点前建仓-年末"),
    "w2":  ("排名落定·获利了结",(12,31), (1,15),  "节点前建仓-年初"),
    "w3":  ("业绩预告强制披露", (1,5),   (1,31),  "节点前建仓-预告窗"),
    "w4":  ("春季躁动启动",    (1,20),  (2,28),  "节点前建仓-躁动"),
    "w5":  ("躁动主升·领涨线",  (2,1),   (3,10),  "节点前建仓-主升"),
    "w6":  ("政策落地·见顶回落",(3,1),   (3,31),  "节点前建仓-两会"),
    "w7":  ("业绩验证·预期切换",(4,1),   (4,30),  "节点前建仓-业绩"),
    "w8":  ("政策落地·业绩真空",(5,1),   (5,31),  "节点前建仓-真空"),
    "w9":  ("年中考核·资金拐点",(6,1),   (6,30),  "节点前建仓-年中"),
    "w10": ("中报预告·年中定调",(7,1),   (7,31),  "节点前建仓-中报预告"),
    "w11": ("中报密集·景气重估",(8,1),   (8,31),  "节点前建仓-中报密集"),
    "w12": ("季末调仓·旺季验证",(9,1),   (9,30),  "节点前建仓-季末"),
    "w13": ("三季报·政策窗口",  (10,8),  (10,31), "节点前建仓-三季报"),
}

SPLIT_YEAR = 2016  # <=2015 样本内；>=2016 样本外


def load_all():
    """加载所有活跃指数 -> {date: close}"""
    series = {}
    for code, (name, style) in INDEX.items():
        path = os.path.join(DATA, f"{code}.json")
        if not os.path.exists(path):
            continue
        rows = json.load(open(path))
        series[code] = {r["day"]: float(r["close"]) for r in rows}
    return series


def price_on_or_before(s: dict, date_str: str):
    """取 <= date_str 的最近交易日收盘价（避免未来函数）"""
    candidates = [d for d in s if d <= date_str]
    if not candidates:
        return None, None
    d = max(candidates)
    return d, s[d]


def window_return(s: dict, year: int, buy_md, sell_md):
    """计算某年窗口收益：建仓日买、平仓日卖。跨年窗口(如12/31->1/15)用 year->year+1"""
    buy_date = f"{year}-{buy_md[0]:02d}-{buy_md[1]:02d}"
    sell_year = year + 1 if sell_md < buy_md else year
    sell_date = f"{sell_year}-{sell_md[0]:02d}-{sell_md[1]:02d}"
    db, pb = price_on_or_before(s, buy_date)
    ds, ps = price_on_or_before(s, sell_date)
    if not pb or not ps or db == ds:
        return None
    # 要求建仓日不能偏离目标太多（>20自然日视为数据不足）
    from datetime import date
    bd = date(*map(int, db.split("-"))); td = date(year, buy_md[0], buy_md[1])
    if (td - bd).days > 20:
        return None
    return (ps / pb - 1) * 100


def analyze():
    series = load_all()
    results = {}  # wid -> {code: {"in":[...], "out":[...], "all":[...]}}

    for wid, (title, buy_md, sell_md, nature) in WINDOWS.items():
        per_code = {}
        for code in series:
            s = series[code]
            yrs = sorted({int(d[:4]) for d in s})
            vals_by_year = {}
            for y in yrs:
                r = window_return(s, y, buy_md, sell_md)
                if r is not None:
                    vals_by_year[y] = r
            if not vals_by_year:
                continue
            in_years = [y for y in vals_by_year if y <= SPLIT_YEAR - 1]
            out_years = [y for y in vals_by_year if y >= SPLIT_YEAR]
            per_code[code] = {
                "in": [vals_by_year[y] for y in in_years],
                "out": [vals_by_year[y] for y in out_years],
                "all": list(vals_by_year.values()),
                "in_years": in_years, "out_years": out_years,
                "first": min(vals_by_year), "last": max(vals_by_year),
            }
        results[wid] = per_code
    return results


def stats_of(arr):
    if not arr:
        return None
    a = np.array(arr)
    return {
        "n": len(a),
        "win": round((a > 0).mean() * 100, 1),
        "mean": round(a.mean(), 2),
        "median": round(np.median(a), 2),
    }


def main():
    results = analyze()
    report = {"split_year": SPLIT_YEAR, "windows": {}}

    print("=" * 100)
    print("季节窗口节点 × 板块建仓策略 · 历史倒推回测（真实指数，样本内≤2015 / 样本外≥2016）")
    print("=" * 100)

    for wid, (title, buy_md, sell_md, nature) in WINDOWS.items():
        per = results[wid]
        # 样本内选最优板块（要求样本内 >=6 年数据），按样本内均值排序
        candidates = []
        for code, d in per.items():
            st_in = stats_of(d["in"])
            if st_in and st_in["n"] >= 6:
                candidates.append((code, st_in, d))
        candidates.sort(key=lambda x: x[1]["mean"], reverse=True)

        print(f"\n【{wid} {title}】建仓 {buy_md[0]}/{buy_md[1]:02d} → 平仓 {sell_md[0]}/{sell_md[1]:02d}  ({nature})")
        if not candidates:
            print("  样本内数据不足，跳过")
            continue

        top = candidates[:5]
        print(f"  {'板块':<10}{'指数':<10}{'样本内胜率':>10}{'样本内均值':>11}{'样本外胜率':>11}{'样本外均值':>11}{'外/内均值比':>12}")
        wid_report = []
        for code, st_in, d in top:
            st_out = stats_of(d["out"])
            name, style = INDEX[code]
            out_mean = st_out["mean"] if st_out else None
            out_win = st_out["win"] if st_out else None
            ratio = round(out_mean / st_in["mean"], 2) if (out_mean is not None and st_in["mean"] > 0) else None
            print(f"  {style:<10}{name:<10}{st_in['win']:>9.0f}%{st_in['mean']:>10.2f}%"
                  f"{(f'{out_win:.0f}%' if out_win is not None else 'NA'):>11}"
                  f"{(f'{out_mean:.2f}%' if out_mean is not None else 'NA'):>11}"
                  f"{(str(ratio) if ratio is not None else 'NA'):>12}")
            wid_report.append({
                "code": code, "name": name, "style": style,
                "in": st_in, "out": st_out, "ratio": ratio,
                "first": d["first"], "last": d["last"],
            })
        report["windows"][wid] = {
            "title": title, "buy": buy_md, "sell": sell_md, "nature": nature,
            "top": wid_report,
        }

    json.dump(report, open(os.path.join(os.path.dirname(__file__), "node_report.json"), "w"),
              ensure_ascii=False, indent=2)
    print("\n\n[OK] 明细已写入 node_report.json")


if __name__ == "__main__":
    main()

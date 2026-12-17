#!/usr/bin/env python3.11
# -*- coding: utf-8 -*-
"""
验证「波浪/周期尾数」：把主观数浪客观化为可量化的周期尾部指标，检验其对后续收益的预测力。
数据：上证指数 sh000001 真实日线（1990-12 至 2026-12，8787 根），来自仓库底稿。

波浪理论本身主观、事后拟合、不可重复，故不做主观数浪。改为检验三个客观化的"周期尾数"假设：
  H1 连涨月数尾数：指数连续上涨 N 个月后，下 1 个月收益是否显著变差（"末段"效应）？
  H2 位置分位尾数：处于近 10 年高分位（>80%）时，未来 12 个月收益是否低于低分位？
  H3 行情持续月数：自阶段低点起累计上涨月数达 N（如≥12）后，未来 12 个月收益是否转弱？

方法：月末收盘聚合为月线；样本内 1990-2009，样本外 2010-2026；比较各组未来收益均值/胜率。
诚实边界：单次样本、无交易成本、指数不代表个股；有统计差异≠可交易信号，仅作仓位调节的弱证据。
"""
import json
from statistics import mean

BASE = "data/sh000001.json"
IN_END = "2009-12"   # 样本内截止
OUT_START = "2010-01"


def load_monthly():
    rows = json.load(open(BASE, encoding="utf-8"))
    # 取每月最后一个交易日收盘
    by_month = {}
    for r in rows:
        ym = r["day"][:7]
        by_month[ym] = float(r["close"])  # 后出现的覆盖 = 月末
    months = sorted(by_month)
    return months, [by_month[m] for m in months]


def fwd_ret(closes, i, k):
    if i + k >= len(closes):
        return None
    return (closes[i + k] / closes[i] - 1) * 100


def stat(vals):
    vals = [v for v in vals if v is not None]
    if not vals:
        return None
    return {"n": len(vals), "mean": round(mean(vals), 2),
            "win": round(sum(1 for v in vals if v > 0) / len(vals) * 100, 1)}


def split(months, i):
    return "in" if months[i] <= IN_END else "out"


def test_h1(months, closes):
    """连涨月数：连续上涨 N 个月后下月收益。"""
    runs = [0] * len(closes)
    for i in range(1, len(closes)):
        runs[i] = runs[i - 1] + 1 if closes[i] > closes[i - 1] else 0
    groups = {"in": {"0-1": [], "2-3": [], ">=4": []}, "out": {"0-1": [], "2-3": [], ">=4": []}}
    for i in range(1, len(closes) - 1):
        r = runs[i]
        key = "0-1" if r <= 1 else ("2-3" if r <= 3 else ">=4")
        groups[split(months, i)][key].append(fwd_ret(closes, i, 1))
    return {s: {k: stat(v) for k, v in g.items()} for s, g in groups.items()}


def test_h2(months, closes):
    """位置分位：近120月(10年)滚动分位，>80% 高分位 vs <30% 低分位，未来12月收益。"""
    W = 120
    groups = {"in": {"high": [], "low": [], "mid": []}, "out": {"high": [], "low": [], "mid": []}}
    for i in range(W, len(closes) - 12):
        window = closes[i - W + 1:i + 1]
        lo, hi = min(window), max(window)
        pct = (closes[i] - lo) / (hi - lo) if hi > lo else 0.5
        key = "high" if pct > 0.8 else ("low" if pct < 0.3 else "mid")
        groups[split(months, i)][key].append(fwd_ret(closes, i, 12))
    return {s: {k: stat(v) for k, v in g.items()} for s, g in groups.items()}


def test_h3(months, closes):
    """自阶段低点累计上涨月数：记录距近60月最低点的月数，≥12月后未来12月收益。"""
    W = 60
    groups = {"in": {"<6": [], "6-11": [], ">=12": []}, "out": {"<6": [], "6-11": [], ">=12": []}}
    for i in range(W, len(closes) - 12):
        window = closes[i - W + 1:i + 1]
        low_idx = min(range(len(window)), key=lambda j: window[j])
        up_months = W - 1 - low_idx  # 距低点过去了几个月
        key = "<6" if up_months < 6 else ("6-11" if up_months < 12 else ">=12")
        groups[split(months, i)][key].append(fwd_ret(closes, i, 12))
    return {s: {k: stat(v) for k, v in g.items()} for s, g in groups.items()}


def main():
    months, closes = load_monthly()
    print(f"样本：{months[0]} ~ {months[-1]}，共 {len(closes)} 个月")
    print(f"样本内 ≤{IN_END} / 样本外 ≥{OUT_START}\n")
    result = {"sample": f"{months[0]}~{months[-1]}", "n_months": len(closes),
              "H1_连涨月数": test_h1(months, closes),
              "H2_位置分位": test_h2(months, closes),
              "H3_上涨持续月数": test_h3(months, closes)}
    for h in ["H1_连涨月数", "H2_位置分位", "H3_上涨持续月数"]:
        print(f"===== {h} =====")
        for s in ["in", "out"]:
            print(f"  [{s}]", result[h][s])
    json.dump(result, open("cycle_tail_verify.json", "w", encoding="utf-8"), ensure_ascii=False, indent=2)


if __name__ == "__main__":
    main()

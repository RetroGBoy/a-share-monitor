#!/usr/bin/env python3.11
# -*- coding: utf-8 -*-
"""
验证 DeepSeek「观察仓」分享的核心纪律：不追连板高、等回踩。
数据：新浪财经真实日线（不复权，短周期验证除权影响可忽略）。
标的：分享中点名的 7 只（德业股份/永臻股份/浙文影业/四川黄金/光伏ETF/传媒ETF/黄金ETF）。
方法：
  基准A「追高」= 2026-11-06（分享发布日）收盘价买入。
  策略B「等回踩」= 11-06 之后首次收盘较 11-06 回落 >= 10% 且当日收阳（收盘>开盘）时买入。
  统一持有到第 20 个交易日，比较收益与期间最大回撤。
结论以真实数据为准，不杜撰。
"""
import json
import requests

URL = "http://money.finance.sina.com.cn/quotes_service/api/json_v2.php/CN_MarketData.getKLineData"
TARGETS = {
    "sh605117": "德业股份(业绩高增)",
    "sh603381": "永臻股份(4连板)",
    "sh601599": "浙文影业(5连板)",
    "sz001337": "四川黄金",
    "sh515790": "光伏ETF华泰柏瑞",
    "sh512980": "传媒ETF广发",
    "sh518880": "黄金ETF华安",
}
BASE_DAY = "2026-11-06"
PULLBACK = 0.10   # 回踩阈值：较基准收盘回落10%
HOLD = 20         # 持有交易日


def fetch(symbol):
    p = {"symbol": symbol, "scale": 240, "ma": "no", "datalen": 120}
    r = requests.get(URL, params=p, timeout=20)
    r.raise_for_status()
    rows = r.json()
    for x in rows:
        for k in ("open", "high", "low", "close", "volume"):
            x[k] = float(x[k])
    return rows


def analyze(rows):
    idx = next((i for i, x in enumerate(rows) if x["day"] == BASE_DAY), None)
    if idx is None or idx + 1 >= len(rows):
        return None
    base = rows[idx]["close"]
    after = rows[idx + 1:]
    # 追高：基准收盘买入，持有 HOLD 日
    end_idx = min(idx + HOLD, len(rows) - 1)
    chase_end = rows[end_idx]["close"]
    chase_ret = chase_end / base - 1
    # 期间最大回撤（从基准收盘算起的最低点）
    window = rows[idx:end_idx + 1]
    min_low = min(x["low"] for x in window)
    max_dd = min_low / base - 1
    # 等回踩：基准后首次 收盘较基准回落>=10% 且 当日收阳
    pull = None
    for x in after:
        if x["close"] <= base * (1 - PULLBACK) and x["close"] > x["open"]:
            pull = x
            break
    result = {
        "base_close": round(base, 3),
        "chase_end": round(chase_end, 3),
        "chase_ret_20d": round(chase_ret * 100, 2),
        "max_drawdown_20d": round(max_dd * 100, 2),
        "pullback_day": pull["day"] if pull else None,
        "pullback_price": round(pull["close"], 3) if pull else None,
    }
    if pull:
        pi = next(i for i, x in enumerate(rows) if x["day"] == pull["day"])
        pend = rows[min(pi + HOLD, len(rows) - 1)]["close"]
        result["pullback_ret_20d"] = round((pend / pull["close"] - 1) * 100, 2)
    else:
        result["pullback_ret_20d"] = None
    return result


def main():
    out = {}
    for sym, name in TARGETS.items():
        try:
            rows = fetch(sym)
            a = analyze(rows)
            out[name] = a
            print(f"{name:20s} {json.dumps(a, ensure_ascii=False)}")
        except Exception as e:
            out[name] = {"error": str(e)}
            print(f"{name:20s} ERROR {e}")
    with open("observation_position_verify.json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=2)


if __name__ == "__main__":
    main()

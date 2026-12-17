import json, urllib.request, os
DATA=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','data')
headers={'Referer':'https://finance.sina.com.cn','User-Agent':'Mozilla/5.0'}
def fetch(code,datalen):
    url=f'https://money.finance.sina.com.cn/quotes_service/api/json_v2.php/CN_MarketData.getKLineData?symbol={code}&scale=240&ma=no&datalen={datalen}'
    req=urllib.request.Request(url,headers=headers)
    return json.loads(urllib.request.urlopen(req,timeout=30).read().decode())
# 抽查几个关键指数，拉最大历史，核对 2016-2022 段
for code in ['sh000001','sh000905','sz399006','sh000016','sh000036']:
    local={r['day']:r['close'] for r in json.load(open(f'{DATA}/{code}.json'))}
    for dl in [3000,5000]:
        try:
            remote=fetch(code,dl); break
        except Exception as e:
            remote=[]
    rdict={r['day']:r['close'] for r in remote}
    # 2016-2022 段
    seg={d:v for d,v in rdict.items() if '2016-01-01'<=d<='2022-12-31'}
    mism=[(d,float(local[d]),float(v)) for d,v in seg.items() if d in local and abs(float(local[d])-float(v))>0.01]
    print(f'{code}: 接口最早={min(rdict) if rdict else "NA"} 2016-22段天数={len(seg)} 本地可比对={sum(1 for d in seg if d in local)} 不一致={len(mism)} {mism[:2]}')

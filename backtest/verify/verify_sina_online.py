import json, urllib.request, time, os
DATA=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','data')
codes=['sh000001','sh000016','sh000300','sh000905','sh000852','sz399006','sh000688','sh000819','sh000933','sh000934','sh000036','sh000038','sz399808','sz399975','sz399986','sz399997']
headers={'Referer':'https://finance.sina.com.cn','User-Agent':'Mozilla/5.0'}
def fetch(code,datalen=1023):
    url=f'https://money.finance.sina.com.cn/quotes_service/api/json_v2.php/CN_MarketData.getKLineData?symbol={code}&scale=240&ma=no&datalen={datalen}'
    req=urllib.request.Request(url,headers=headers)
    return json.loads(urllib.request.urlopen(req,timeout=25).read().decode())

print(f'{"代码":<10}{"本地末尾日":<13}{"接口末尾日":<13}{"重合天数":<8}{"完全一致":<8}{"不一致样本"}')
for code in codes:
    local=json.load(open(f'{DATA}/{code}.json'))
    ldict={r['day']:r for r in local}
    try:
        remote=fetch(code)
    except Exception as e:
        print(f'{code:<10} 拉取失败 {e}'); continue
    rdict={r['day']:r for r in remote}
    common=sorted(set(ldict)&set(rdict))
    mism=[]
    for d in common:
        l,lc=ldict[d]['close'],rdict[d]['close']
        if abs(float(l)-float(lc))>0.01:
            mism.append((d,l,lc))
    last_l=max(ldict); last_r=max(rdict)
    print(f'{code:<10}{last_l:<13}{last_r:<13}{len(common):<8}{"✅" if not mism else "❌"+str(len(mism)):<8}{mism[:2]}')
    time.sleep(0.3)

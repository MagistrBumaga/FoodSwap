"""Python 3.10+. Read throughput and write contention. Uses new demo listings on each run."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from math import ceil
from time import perf_counter
from collections import Counter
import datetime as dt
import uuid
from integration import call

def measure(label, count, workers, operation):
    def timed(i):
        start = perf_counter()
        try:
            status = operation(i)
        except Exception as ex:
            status = type(ex).__name__
        return status, 1000*(perf_counter()-start)
    start = perf_counter()
    with ThreadPoolExecutor(workers) as pool:
        rows = list(pool.map(timed, range(count)))
    seconds = perf_counter()-start
    times = sorted(t for _,t in rows)
    counts = Counter(code for code,_ in rows)
    print(label, 'responses', dict(counts), 'rps', round(count/seconds,1),
          'latency_ms', {f'p{p}':round(times[ceil(p/100*count)-1],1) for p in (50,95,99)})
    return counts

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--reads',type=int,default=2000)
    parser.add_argument('--offers',type=int,default=50)
    parser.add_argument('--workers',type=int,default=24)
    args = parser.parse_args()
    if min(args.reads,args.workers,args.offers)<1 or args.offers>150:
        parser.error('Positive parameters required, at most 150 offers')
    owner, sender = [call('/login',body=dict(email=u+'@demo.kz',password='foodswap123'))[1]['token']
                     for u in ('aida','timur')]
    reads = measure('GET feed',args.reads,args.workers,lambda _:call('/listings')[0])
    assert reads[200]==args.reads,reads
    marker = uuid.uuid4().hex[:8]
    def create(user,i):
        payload = dict(title=f'load-{marker}-{i}',amount='1 кг',desired='Рис',district='Алмалинский',
                       expiresOn=str(dt.date.today()+dt.timedelta(days=2)),icon='apple')
        return call('/listings',user,payload)[1]['id']
    target = create(owner,0)
    def offer(i):
        gift = create(sender,i)
        swap = call('/swaps',sender,dict(wanted=target,offered=gift))[1]['id']
        return gift,swap
    with ThreadPoolExecutor(args.workers) as pool:
        pairs = list(pool.map(offer,range(1,args.offers+1)))
    def accept(i):
        return call(f'/swaps/{pairs[i][1]}/accept',owner,{},(200,409))[0]
    writes = measure('POST competing accepts',args.offers,args.workers,accept)
    assert writes[200]==1 and writes[409]==args.offers-1,writes
    ids = {swap for _,swap in pairs}
    winners = [s for s in call('/me',owner)[1]['swaps'] if s['id'] in ids and s['state']=='ACCEPTED']
    assert len(winners)==1,winners
    call('/swaps/'+str(winners[0]['id'])+'/cancel',owner,{})
    call('/listings/'+str(target),owner,method='DELETE')
    for gift,_ in pairs:
        call('/listings/'+str(gift),sender,method='DELETE')
    print('PASS exactly one reservation. Temporary listings withdrawn. History retained.')

if __name__ == '__main__':
    main()

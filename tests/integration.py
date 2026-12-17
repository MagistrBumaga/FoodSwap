"""Run with Python 3.10+ against a running, seeded local FoodSwap instance."""
import concurrent.futures as futures
import datetime as dt
import json
import os
import threading
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen
import uuid

BASE = os.getenv('FOODSWAP_URL', 'http://127.0.0.1:8080') + '/api'


def call(path, token=None, body=None, expected=(200,), method=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = Request(BASE + path, json.dumps(body).encode() if body is not None else None, headers, method=method)
    try:
        with urlopen(req, timeout=20) as res:
            status, raw = res.status, res.read()
    except HTTPError as exc:
        status, raw = exc.code, exc.read()
    if status not in expected:
        raise AssertionError((path, status, raw))
    return status, json.loads(raw or 'null')


def run():
    def login(user):
        return call('/login', body={'email': user+'@demo.kz', 'password': 'foodswap123'})[1]['token']
    a, b, c = [login(u) for u in ['aida', 'timur', 'dana']]
    call('/me', expected=(401,))
    marker = uuid.uuid4().hex[:8]
    register = dict(email=marker+'@test.invalid', name='Тест', password='test-pass-123', district='Медеуский')
    new = call('/register', body=register)[1]['token']
    call('/register', body=register, expected=(409,))
    call('/logout', new, {})
    call('/me', new, expected=(401,))
    print('PASS authentication, duplicate email and session revocation')
    expiry = str(dt.date.today() + dt.timedelta(days=5))
    listing = dict(icon='apple', amount='2 кг', desired='Фрукты', district='Медеуский', expiresOn=expiry)
    call('/listings', a, dict(listing, title='Expired', expiresOn='2000-01-01'), (400,))
    def create(user, title):
        return call('/listings', user, dict(listing, title=marker+' '+title))[1]['id']
    target, first, second = create(a,'Яблоки'), create(b,'Груши'), create(c,'Сливы')
    assert len(call('/listings?q='+marker)[1]) == 3
    def propose(token, gift, expected=(200,)):
        return call('/swaps', token, {'wanted': target, 'offered': gift, 'note': 'Тест'}, expected)[1]
    propose(a, first, (403,))
    x, y = propose(b,first)['id'], propose(c,second)['id']
    propose(b,first,(409,))
    call('/swaps/'+str(x)+'/accept', c, {}, (403,))
    print('PASS expiry, search, ownership and duplicate pair')
    barrier = threading.Barrier(2)
    def accept(swap):
        barrier.wait(timeout=10)
        return call(f'/swaps/{swap}/accept', a, {}, (200,409))[0]
    with futures.ThreadPoolExecutor(2) as pool:
        results = list(pool.map(accept,[x,y]))
    assert sorted(results) == [200,409], results
    winner, loser, who, spare = (x,y,b,second) if results[0]==200 else (y,x,c,first)
    states = {s['id']:s['state'] for s in call('/me',a)[1]['swaps']}
    assert states[winner]=='ACCEPTED' and states[loser]=='DECLINED'
    print('PASS concurrent reservation', results, 'winner', winner, 'declined', loser)
    confirm = f'/swaps/{winner}/confirm'
    call(confirm, a, {})
    call(confirm, a, {})
    call(confirm, who, {})
    call('/listings/'+str(spare), c if who==b else b, expected=(200,), method='DELETE')
    assert not call('/listings?q='+marker)[1]
    state = next(s for s in call('/me',a)[1]['swaps'] if s['id']==winner)
    assert state['state']=='COMPLETED' and state['version']==4
    print('PASS two confirmations, repeated first confirmation and removal')
    for _ in range(60):
        stats = call('/stats', a)[1]
        notices = call('/me',a)[1]['notifications']
        seen = [n for n in notices if n['swap_id']==winner]
        if stats.get('report',{}).get('replica') and stats['backlog']==0 and stats['consumed']==stats['events']==stats['report']['total'] and len(seen)==4:
            assert sorted(n['version'] for n in seen)==[1,2,3,4]
            print('PASS Kafka, four distinct notifications and replica',stats)
            return
        time.sleep(1)
    raise AssertionError(('worker/replica timeout',stats,seen))


if __name__ == '__main__':
    run()

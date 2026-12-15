from pathlib import Path
from datetime import datetime, timezone
import json
import urllib.error
import urllib.request

ROOT = Path(__file__).parent
BASE = 'http://127.0.0.1:8090'

def request(label, method, path, actor='alice', body=None, raw=None, expected=None):
    data = raw if raw is not None else (json.dumps(body, ensure_ascii=False).encode() if body is not None else None)
    headers = {'Content-Type': 'application/json'}
    if actor is not None:
        headers['Authorization'] = 'Bearer student-' + actor
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=5) as response:
            status, text = response.status, response.read().decode()
    except urllib.error.HTTPError as error:
        status, text = error.code, error.read().decode()
    try:
        value = json.loads(text)
    except json.JSONDecodeError:
        value = text
    record = {'time_utc': datetime.now(timezone.utc).isoformat(), 'label': label, 'method': method, 'path': path, 'actor': actor, 'input': data.decode() if data is not None else None, 'status': status, 'body': value, 'expected_status': expected}
    with (ROOT / 'http.jsonl').open('a') as log:
        log.write(json.dumps(record, ensure_ascii=False) + '\n')
    if expected is not None:
        assert status == expected, (label, status, value)
    return status, value

def note(text):
    record={'time_utc':datetime.now(timezone.utc).isoformat(),'note':text}
    with (ROOT / 'observations.jsonl').open('a') as log:
        log.write(json.dumps(record,ensure_ascii=False)+'\n')

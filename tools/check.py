"""Verify every offline and downloadable SQLite volume, optionally also a packaged APK."""
import gzip
import hashlib
import json
from pathlib import Path
import sqlite3
import sys
import tempfile
import zipfile

root = Path(__file__).resolve().parents[1]
assets = root/'app/src/main/assets'
catalog = json.loads((assets/'catalog.json').read_text(encoding='utf8'))
apk = zipfile.ZipFile(sys.argv[1]) if len(sys.argv) > 1 else None
if apk:
    assert apk.testzip() is None
    assert apk.read('assets/catalog.json') == (assets/'catalog.json').read_bytes()
with tempfile.TemporaryDirectory() as folder:
    for p in catalog:
        bundled = p['bundled']
        name = p['key'] + ('.db.pp' if bundled else '.db.gz')
        archive = ((assets if bundled else root/'packs') / name).read_bytes()
        assert hashlib.sha256(archive).hexdigest() == p['sha']
        assert len(archive) == p['bytes']
        if bundled and apk:
            assert archive == apk.read('assets/'+name)
        db = Path(folder)/'test.db'
        db.write_bytes(gzip.decompress(archive))
        assert db.stat().st_size == p['size']
        con = sqlite3.connect(db)
        assert con.execute('PRAGMA integrity_check').fetchone()[0] == 'ok'
        count, first, last, longest = con.execute('SELECT COUNT(*),MIN(seq),MAX(seq),MAX(length(CAST(body||search AS BLOB))) FROM poems').fetchone()
        assert first == 1 and last == count == p['count']
        assert longest < 1900000, (name, longest)
        assert not con.execute("SELECT id FROM poems WHERE trim(body)='' OR title IS NULL OR first IS NULL OR url NOT LIKE ?",('/'+p['key']+'/%',)).fetchone()
        if p['key']=='hafez':
            assert con.execute("SELECT count(*) FROM poems WHERE url LIKE '/hafez/ghazal/sh%' AND length(summary)>0").fetchone()[0] == 495
            readings = json.loads((assets/'hafez-faal.json').read_text(encoding='utf8'))
            urls = {row[0] for row in con.execute("SELECT url FROM poems WHERE url LIKE '/hafez/ghazal/sh%'")}
            assert set(readings) == urls - {'/hafez/ghazal/sh452', '/hafez/ghazal/sh460'}
            assert all(text.strip() and 'تعبیری ثبت نشده' not in text for text in readings.values())
            if apk:
                assert json.loads(apk.read('assets/hafez-faal.json')) == readings
        con.close()
        print(name,count,longest)
print('All volumes OK')

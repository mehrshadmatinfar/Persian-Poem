"""Generate read-only Persian Poem volumes from a ganjoor-data checkout."""
import gzip, hashlib, html, json, re, sqlite3, sys, tempfile, unicodedata
from pathlib import Path

base = Path(__file__).resolve().parents[1]
assets = base / 'app/src/main/assets'
src = Path(sys.argv[1])
catalog = []
translate = str.maketrans('يكآأإؤئۀةى٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹','یکاااویه هی01234567890123456789'.replace(' ', ''))

def normal(s):
    return ''.join(ch for ch in s.translate(translate).lower() if ch.isalnum() )

def clean(s):
    return ' '.join(html.unescape(re.sub('<[^>]+>', ' ', s or '')).split())

def get(url):
    return json.loads((src / 'poets' / url.lstrip('/')).read_text(encoding='utf8'))

def pack(slug, books, bundled):
    meta = get(slug+'/poet.json')
    with tempfile.TemporaryDirectory() as directory:
        path = Path(directory)/'poetry.db'
        db = sqlite3.connect(path)
        db.executescript("""
            CREATE TABLE poems(seq INTEGER PRIMARY KEY, id INTEGER UNIQUE NOT NULL, book TEXT NOT NULL,
                title TEXT, first TEXT, body TEXT, search TEXT, meter TEXT, summary TEXT, url TEXT UNIQUE);
            CREATE INDEX books ON poems(book);
        """)
        def walk(url, title):
            cat = get(url+'/_cat.json')
            title = ' · '.join(filter(None, [title,clean(cat['Title']) if url.strip('/') != slug else '']))
            for item in cat.get('Poems') or []:
                p = get(item['FullUrl']+'.json')
                verses = []
                prev = None
                for v in p.get('Verses') or []:
                    line = clean(v.get('Text'))
                    if not line: continue
                    num = v.get('CoupletIndex')
                    if num is not None and num == prev and verses:
                        verses[-1] += '\n' + line
                    else: verses.append(line)
                    prev = num
                if not verses: continue
                body = '\n\n'.join(verses)
                name = clean(p['Title'])
                summary = clean(p.get('PoemSummary')) if slug=='hafez' else ''
                db.execute('INSERT INTO poems VALUES(NULL,?,?,?,?,?,?,?,?,?)',(
                    p['Id'],title or meta['Nickname'],name,body.split('\n')[0][:100],body,
                    normal(name)+' '+normal(body), (p.get('Metre') or {}).get('Rhythm',''), summary,p['FullUrl']))
            for ch in cat.get('ChildCats') or []:
                walk(ch['FullUrl'],title)
        for book in books: walk('/'+slug+('/'+book if book else ''),'')
        count = db.execute('SELECT count(*) FROM poems').fetchone()[0]
        assert count and db.execute('pragma integrity_check').fetchone()[0]=='ok'
        if slug == 'hafez':
            assert db.execute("SELECT count(*) FROM poems WHERE url LIKE '/hafez/ghazal/sh%' AND summary<>''").fetchone()[0]==495
        db.commit()
        db.close()
        content = gzip.compress(path.read_bytes(),compresslevel=6,mtime=0)
        file = slug+('.db.pp' if bundled else '.db.gz')
        ((assets if bundled else base/'packs')/file).write_bytes(content)
        catalog.append(dict(key=slug,name=meta['Nickname'],full=meta['Name'],bio=clean(meta.get('Description')),
            count=count,bytes=len(content),size=path.stat().st_size,sha=hashlib.sha256(content).hexdigest(),bundled=bundled))
        print(slug,count,len(content),flush=True)

volumes = json.loads((base/'tools/volumes.json').read_text())
for i,(slug,books) in enumerate(volumes.items()):
    pack(slug,books,i<5)
(assets/'catalog.json').write_text(json.dumps(catalog,ensure_ascii=False,indent=1)+'\n',encoding='utf8')

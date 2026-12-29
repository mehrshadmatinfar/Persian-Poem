"""Build the offline directory from ganjoor-data and Ganjoor's Android archives."""
from pathlib import Path
import subprocess, sys, json, zipfile, hashlib, sqlite3, re, tempfile, html
src, archives = map(Path,sys.argv[1:3])
dest=Path(__file__).resolve().parents[1]/'app/src/main/assets'
def text(s):
    return ' '.join(html.unescape(re.sub('<[^>]+>', ' ', s or '')).split())
result=[]
with zipfile.ZipFile(dest/'portraits.zip','w') as images, tempfile.TemporaryDirectory() as tmp:
    for p in json.loads((src/'manifest.json').read_text())['Poets']:
        k=p['FullUrl'][1:]
        base=src/'poets'/k
        bio=json.loads((base/'poet.json').read_text())
        year=bio.get('DeathYearInLHijri') or bio.get('BirthYearInLHijri') or 0
        f=archives/(k+'.zip')
        row=dict(key=k,number=p['Id'],name=p['Nickname'],full=bio['Name'],bio=text(bio.get('Description')),century=(year+99)//100,archive=0)
        if f.exists():
            with zipfile.ZipFile(f) as z:
                image=str(p['Id'])+'.png'
                if image in z.namelist():
                    thumb=subprocess.run(['convert','png:-','-thumbnail','140x168>','-quality','84','webp:-'],input=z.read(image),capture_output=True,check=True).stdout
                    images.writestr(zipfile.ZipInfo(k+'.webp'),thumb)
                db=Path(tmp)/'sample.db'
                db.write_bytes(z.read(next(v for v in z.namelist() if v.lower().endswith('.gdb'))))
                with sqlite3.connect(db) as con:
                    assert con.execute('SELECT id FROM poet').fetchall()==[(p['Id'],)],k
                    row['works']=con.execute('SELECT count(*) FROM poem').fetchone()[0]
                    assert con.execute('pragma quick_check').fetchone()[0]=='ok'
                con.close()
                row['archive']=f.stat().st_size
                row['digest']=hashlib.sha256(f.read_bytes()).hexdigest()
        else:
            print('Unlisted',k)
            row['works']=sum(len(json.loads(c.read_text()).get('Poems') or []) for c in base.rglob('_cat.json'))
        result.append(row)

# The desktop catalog also contains books missing from ganjoor-data. Only metadata
# goes into the application. The reader fetches the selected book from Ganjoor.
for key, number, name, bio in [
    ('shrab-sphri',503,'سهراب سپهری','شاعر و نقاش اهل کاشان، سرایندهٔ «صدای پای آب» و «مسافر».'),
    ('mhdi-akhvan-sals',506,'مهدی اخوان ثالث','شاعر مشهدی با تخلص «م. امید»، سرایندهٔ «زمستان» و «آخر شاهنامه».'),
    ('ahmd-shamlv',502,'احمد شاملو','شاعر و مترجم ایرانی با تخلص «الف. بامداد» و از پیشگامان شعر سپید.'),
]:
    if any(row['number']==number or row['key']==key for row in result):
        continue
    f=archives/(key+'.zip')
    with zipfile.ZipFile(f) as z, tempfile.TemporaryDirectory() as tmp:
        db=Path(tmp)/'book.db'
        db.write_bytes(z.read(key+'.gdb'))
        with sqlite3.connect(db) as con:
            assert con.execute('SELECT id FROM poet').fetchall()==[(number,)]
            count=con.execute('SELECT count(*) FROM poem').fetchone()[0]
        con.close()
        result.append(dict(key=key,number=number,name=name,full=name,bio=bio,century=14,
                           archive=f.stat().st_size,works=count,digest=hashlib.sha256(f.read_bytes()).hexdigest()))
(dest/'directory.json').write_text(json.dumps(result,ensure_ascii=False,indent=1)+'\n')
print(len(result),'poets')

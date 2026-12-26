"""Append uncompressed, validated ONNX files before zipalign and APK signing."""
import sys,hashlib,zipfile,copy
from pathlib import Path
base,model_path,out=map(Path,sys.argv[1:])
assert out.resolve()!=base.resolve()
with zipfile.ZipFile(base) as src, zipfile.ZipFile(model_path) as models, zipfile.ZipFile(out,'w',allowZip64=False) as apk:
 for item in src.infolist():
  if item.filename.startswith('META-INF/') and item.filename.upper().endswith(('.RSA','.DSA','.EC','.SF','.MF')):continue
  apk.writestr(copy.copy(item),src.read(item))
 manifest=src.read('assets/vton/models.txt').decode('utf-8-sig').splitlines()
 assert len(manifest)==6
 for row in manifest:
  name,size,sha=row.split()
  assert models.getinfo(name).file_size==int(size)
  digest=hashlib.sha256()
  with models.open(name) as inp,apk.open('assets/studio_weights/'+name,'w') as dest:
   for buf in iter(lambda:inp.read(1024*1024),b''):
    dest.write(buf)
    digest.update(buf)
  assert digest.hexdigest()==sha
print('Embedded all six authenticated models.',out.stat().st_size)

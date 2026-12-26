"""Package 5.13 after running accelerate.py. Python 3.11+, no network."""
from pathlib import Path
import sys,hashlib,zipfile
base,fast,dest=map(Path,sys.argv[1:])
dest.parent.mkdir(parents=True,exist_ok=True)
manifest=[]
with zipfile.ZipFile(dest.with_suffix('.tmp'),'w',allowZip64=False) as z:
    for name in ['vision','proj','vae','garment16','tryon16','decoder']:
        f=(fast if name in ('garment16','tryon16') else base)/(name+'.onnx')
        with f.open('rb') as b: digest=hashlib.file_digest(b,'sha256').hexdigest()
        manifest.append(f'{f.name} {f.stat().st_size} {digest}')
        z.write(f,f.name)
with zipfile.ZipFile(dest.with_suffix('.tmp')) as z:assert z.testzip() is None
dest.with_suffix('.tmp').replace(dest)
Path('app/src/main/assets/vton/models.txt').write_text('\n'.join(manifest)+'\n',encoding='ascii')
print(dest,dest.stat().st_size)

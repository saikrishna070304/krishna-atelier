"""Build static non-personal conditioning assets from the local desktop engine."""
import sys,numpy as np,json,hashlib,shutil
from pathlib import Path
root=Path(sys.argv[1])
dest=Path('app/src/main/assets/vton')
dest.mkdir(exist_ok=True,parents=True)
for name in ['vision','proj','vae','garment16','tryon16','decoder']:
 f=root/(name+'.onnx')
 with f.open('rb') as fp: digest=hashlib.file_digest(fp,'sha256').hexdigest()
 with (dest/'models.txt').open('w' if name=='vision' else 'a') as out:print(f.name,f.stat().st_size,digest,file=out)
for bank in ['fitbank','detailbank','presets']:
 for f in (root/bank).glob('*.bin'):
  assert f.stat().st_size==77*2048*2
  shutil.copyfile(f,dest/(bank+f.name))
for i,seed in enumerate([935,935,1634]):
 z=np.load(root/'noise935.npy') if i==1 else np.random.default_rng(seed).standard_normal((1,16,128,96),dtype=np.float32)
 z.astype('<f4').tofile(dest/f'z{i}.bin')
 if i!=1:
  rng=np.random.default_rng([seed,1])
  rng.standard_normal((2,16,128,96),dtype=np.float32).astype('<f4').tofile(dest/f'vae{i}.bin')
np.array(json.loads((root/'presets/index.json').read_text())['steps']['28'],dtype='<f4').tofile(dest/'schedule.bin')
route=json.loads((root/'feature-routing.json').read_text())
(dest/'route.txt').write_text('\n'.join(route['feat'+str(i)] for i in range(24)))
shutil.copyfile(root/'NOTICE.txt',dest/'NOTICE.txt')

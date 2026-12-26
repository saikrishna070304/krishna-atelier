"""Run from desktop model folder with earlier fixtures. No network or user images bundled."""
import sys,os,json,time
from pathlib import Path
sys.path.insert(0,os.getcwd())
sys.argv=['detail_runner.py','--data','fitted7','--out','shared29/results','--steps','28','--seed','1634']+sys.argv[1:]
import detail_runner as r,routing
from PIL import Image
import numpy as np
original=r.session
def session(name):
    return original('shared29/'+name if name in ('garment16','tryon16') else name)
r.session=session
def route(o,i):
    assert len(o)==24
    return {'feat'+str(k):v.name for k,v in enumerate(o)}
routing.routes=route
r.generate()
for f in Path('shared29/results').glob('*.png'):
    a=np.asarray(Image.open(f),dtype=np.float32)
    b=np.asarray(Image.open('fitted7raw/'+f.name),dtype=np.float32)
    print(f.name,'mean absolute error',abs(a-b).mean(),'max',abs(a-b).max(),'correlation',np.corrcoef(a.flatten(),b.flatten())[0,1],flush=True)




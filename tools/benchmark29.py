"""Compare one CPU garment pass plus one conditional fit using private desktop probe.npz."""
import sys,time,numpy as np,onnxruntime as ort,gc
from pathlib import Path
root=Path(sys.argv[1])
a=np.load(root/'probe.npz')
t=np.array([1000],np.float32)
z=np.random.default_rng(935).standard_normal((1,16,128,96),dtype=np.float32)
x=np.concatenate([np.concatenate([z,z],2),np.concatenate([a['person'],a['cloth']],2)],1)
def run(folder,name,**args):
    opt=ort.SessionOptions()
    opt.intra_op_num_threads=4
    opt.inter_op_num_threads=1
    opt.enable_cpu_mem_arena=False
    opt.enable_mem_pattern=False
    opt.log_severity_level=3
    opt.graph_optimization_level=ort.GraphOptimizationLevel.ORT_ENABLE_BASIC
    opt.add_session_config_entry('session.disable_prepacking','1')
    opt.add_session_config_entry('session.intra_op.allow_spinning','0')
    m=ort.InferenceSession(str(root/folder/(name+'.onnx')),sess_options=opt,providers=['CPUExecutionProvider'])
    feed={k:np.ascontiguousarray(v,np.float32 if k=='time' else np.float16) for k,v in args.items()}
    start=time.perf_counter()
    y=m.run(None,feed)
    print(folder,name,round(time.perf_counter()-start,3),'seconds',flush=True)
    assert all(np.isfinite(arr).all() for arr in y)
    return y
def check(folder):
    cloth=run(folder,'garment16',cloth=a['cloth'],time=t,caption=a['text'][2])
    assert len(cloth)==24
    output=run(folder,'tryon16',sample=x,time=t,caption=a['text'][1],image=a['emb'][1],
        **{'feat'+str(i):np.concatenate([v,v],1) for i,v in enumerate(cloth)})
    return cloth+output
baseline=check('fast28')
gc.collect()
candidate=check('shared29')
print('maximum absolute error',max(float(abs(x.astype('f')-y.astype('f')).max()) for x,y in zip(baseline,candidate)),flush=True)
assert all(np.array_equal(x,y) for x,y in zip(baseline,candidate))


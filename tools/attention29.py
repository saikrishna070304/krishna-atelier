"""Specialize the fixed Mobile-VTON graphs for shared self-attention heads."""
from pathlib import Path
import sys,gc,onnx,numpy as np
from onnx import numpy_helper as nh
root,dest=map(Path,sys.argv[1:3])
assert root.resolve()!=dest.resolve()
dest.mkdir(exist_ok=True,parents=True)
def specialize(name):
    net=onnx.load(root/(name+'.onnx'))
    g=net.graph
    byname={n.name:n for n in g.node}
    producers={v:n for n in g.node for v in n.output}
    mapping={}
    def const(key,value):
        g.initializer.append(nh.from_array(np.asarray(value),key))
        return key
    work=[]
    blocks=0
    fit=name=='tryon16'
    for n in g.node:
        if not n.name.endswith('/attn1/norm_k/LayerNormalization'):continue
        p=n.name[:-len('norm_k/LayerNormalization')]
        assert next(a.i for a in n.attribute if a.name=='axis')==-1
        for j in (1,2):
            src=byname[p+'Reshape_'+str(j)]
            assert list(nh.to_array(producers[src.input[1]].attribute[0].t).flat)==[1,-1,1,64]
            mapping[byname[p+'Reshape_'+str(j+2)].output[0]]=byname[p+'Transpose_'+str(j)].output[0]
        # Rotary coordinates are identical across heads. Keep every query and all key positions.
        for j in ((9,11) if fit else (7,)):
            view=byname[p+'Reshape_'+str(j)]
            dims=nh.to_array(producers[view.input[1]].attribute[0].t).copy()
            assert list(dims)==[1,14,1536 if fit else 768,-1,2]
            dims[1]=1
            view.input[1]=const(view.name+'_single_head',dims)
        blocks+=1
    assert blocks==(24 if fit else 19)
    for n in g.node:
        for k,v in enumerate(n.input):
            if v in mapping:n.input[k]=mapping[v]
        work.append(n)
    needed={v.name for v in g.output}
    kept=[]
    for n in reversed(work):
        if any(v in needed for v in n.output):
            kept.append(n)
            needed.update(n.input)
    del g.node[:]
    g.node.extend(reversed(kept))
    for i in range(len(g.initializer)-1,-1,-1):
        if g.initializer[i].name not in needed:del g.initializer[i]
    out=dest/(name+'.onnx')
    onnx.save(net,out)
    onnx.checker.check_model(str(out))
    print(name,blocks,len(g.node),out.stat().st_size,flush=True)
for name in ('garment16','tryon16'):
    specialize(name)
    gc.collect()

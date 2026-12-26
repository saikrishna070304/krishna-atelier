"""Shape-preserving ONNX specialization for Atelier 5.13. Run with original compact folder and an empty output folder."""
from pathlib import Path
import hashlib,sys,gc,onnx,numpy as np
from onnx import numpy_helper
root,dest=map(Path,sys.argv[1:3])
assert root.resolve()!=dest.resolve()
dest.mkdir(exist_ok=True,parents=True)
def process(name):
    src=root/(name+'.onnx')
    model=onnx.load(src)
    g=model.graph
    byname={n.name:n for n in g.node}
    producers={o:n for n in g.node for o in n.output}
    swap={}
    if name=='tryon16':
        blocks=[n.name[:-len('to_q/MatMul')] for n in g.node if n.name.endswith('/attn1/to_q/MatMul')]
        assert len(blocks)==24
        for prefix in blocks:
            # Only the person queries survive the downstream Slice. Keep *all* keys and values.
            q=byname[prefix+'to_q/MatMul']
            cat=producers[q.input[0]]
            assert cat.op_type=='Concat' and cat.input[1].startswith('feat')
            post=byname[prefix[:-len('attn1/')]+'Slice']
            assert post.input[0]==byname[prefix+'Div_1'].output[0]
            assert [numpy_helper.to_array(producers[i].attribute[0].t).item() for i in post.input[1:]]==[0,1536,1,1]
            q.input[0]=cat.input[0]
            rotary=byname[prefix+'Concat_6']
            assert rotary.input[0]==byname[prefix+'Cast_2'].output[0]
            swap[rotary.output[0]]=rotary.input[0]
    else:
        # Only 24 outputs are routed. The final four never feed the fitting graph.
        assert len(g.output)==28
        del g.output[24:]
    # Cross attention shares the same key and value on each head. MatMul broadcasts
    # the singleton head directly. Layer normalization operates on the final axis.
    count=0
    for n in g.node:
        if not n.name.endswith('/attn2/norm_k/LayerNormalization'):continue
        prefix=n.name[:-len('norm_k/LayerNormalization')]
        assert next(a.i for a in n.attribute if a.name=='axis')==-1
        for idx in [1,2]:
            key=byname[prefix+'Reshape_'+str(idx+2)]
            sel=byname[prefix+'Reshape_'+str(idx)]
            assert list(numpy_helper.to_array(producers[sel.input[1]].attribute[0].t).flat)==[1,-1,1,64]
            swap[key.output[0]]=byname[prefix+'Transpose_'+str(idx)].output[0]
        count+=1
    assert count in (29,36)
    for n in g.node:
        for i,t in enumerate(n.input):
            if t in swap:n.input[i]=swap[t]
    needed={v.name for v in g.output}
    kept=[]
    for n in reversed(g.node):
        if any(v in needed for v in n.output):
            kept.append(n)
            needed.update(n.input)
    del g.node[:]
    g.node.extend(reversed(kept))
    for i in range(len(g.initializer)-1,-1,-1):
        if g.initializer[i].name not in needed:del g.initializer[i]
    p=dest/src.name
    onnx.save(model,p)
    onnx.checker.check_model(str(p))
    print(name,len(g.node),p.stat().st_size,flush=True)
for name in ('garment16','tryon16'):
    process(name)
    gc.collect()


"""Export the fine-tuned DINOv3 ConvNeXt-Small to ONNX for Waymark.
See README for the pinned source. Requires numpy, safetensors and onnx.
"""
from hashlib import sha256
from pathlib import Path
from safetensors.numpy import load_file
import numpy as np
import onnx
from onnx import helper as h,numpy_helper as nh,TensorProto as T
source=Path("model.safetensors")
if sha256(source.read_bytes()).hexdigest()!="902f106a593d128a2ea70ef6499a51d5af212296d0d3e5623cbd08de8c0a8540":
    raise ValueError("Unexpected country weights")
weights=load_file(source)
nodes=[]
constants=[]
def val(a):
    name='c'+str(len(constants))
    constants.append(nh.from_array(np.asarray(a),name))
    return name
def op(kind,*args,**kw):
    name='y'+str(len(nodes))
    nodes.append(h.make_node(kind,list(args),[name],**kw))
    return name
def w(key):
    return weights.pop(key)
def quant(a,axis=0):
    # Per output channel symmetric int8 weight storage. Activations are float32.
    scale=np.maximum(abs(a).max(axis=tuple(i for i in range(a.ndim) if i!=axis), keepdims=True)/127,1e-10)
    q=np.rint(a/scale).astype('int8')
    s=scale.ravel()
    return op('DequantizeLinear',val(q),val(s),val(np.zeros(len(s),dtype='int8')),axis=axis)
def conv(x,key,step=1,pad=0,groups=1):
    a=w(key+'.weight')
    return op('Conv',x,quant(a) if groups==1 else val(a),val(w(key+'.bias')),strides=[step]*2,pads=[pad]*4,group=groups)
def linear(x,key):
    return op('Add',op('MatMul',x,quant(w(key+'.weight').T,1)),val(w(key+'.bias')))
def norm(x,key):
    return op('LayerNormalization',x,val(w(key+'.weight')),val(w(key+'.bias')),epsilon=1e-6)
def hwc(x):
    return op('Transpose',x,perm=[0,2,3,1])
def chw(x):
    return op('Transpose',x,perm=[0,3,1,2])
x='image'
for i,n in enumerate([3,3,27,3]):
    stage='backbone.stages.'+str(i)+'.'
    down=stage+'downsample_layers.'
    if i==0:
        x=chw(norm(hwc(conv(x,down+'0',4)),down+'1'))
    else:
        x=conv(chw(norm(hwc(x),down+'0')),down+'1',2)
    for j in range(n):
        k=stage+'layers.'+str(j)+'.'
        y=hwc(conv(x,k+'depthwise_conv',pad=3,groups=96<<i))
        y=op('Gelu',linear(norm(y,k+'layer_norm'),k+'pointwise_conv1'))
        y=linear(y,k+'pointwise_conv2')
        x=op('Add',x,chw(op('Mul',y,val(w(k+'gamma')))))
x=op('Flatten',op('GlobalAveragePool',x),axis=1)
x=norm(x,'backbone.layer_norm')
x=op('LayerNormalization',x,val(w('classifier.1.weight')),val(w('classifier.1.bias')),epsilon=1e-5)
x=op('Softmax',linear(x,'classifier.2'),axis=1)
assert not weights,weights.keys()
graph=h.make_graph(nodes,'WaymarkCountry',[h.make_tensor_value_info('image',T.FLOAT,[1,3,'height','width'])],
                   [h.make_tensor_value_info(x,T.FLOAT,[1,55])],constants)
model=h.make_model(graph,opset_imports=[h.make_opsetid('',20)],ir_version=9)
onnx.checker.check_model(model)
onnx.save(model,'country.onnx')

"""Convert Mario Sanjuan Cantó's GeoGuessr ConvNeXt V2 Tiny checkpoint to ONNX.
Run beside model.safetensors (renamed tiny.safetensors) with numpy, safetensors and onnx.
"""
from safetensors.numpy import load_file
import numpy as np
import onnx
from onnx import helper as h,numpy_helper as nh,TensorProto as T
weights=load_file('tiny.safetensors')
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
spatial=val(np.array([1,2],np.int64))
channels=val(np.array([3],np.int64))
epsilon=val(np.array(1e-6,np.float32))
x=chw(norm(hwc(conv('image','stem.0',4)),'stem.1'))
for i,n in enumerate([3,3,9,3]):
    stage='stages.'+str(i)+'.'
    if i:
        x=conv(chw(norm(hwc(x),stage+'downsample.0')),stage+'downsample.1',2)
    for j in range(n):
        k=stage+'blocks.'+str(j)+'.'
        y=hwc(conv(x,k+'conv_dw',pad=3,groups=96<<i))
        y=op('Gelu',linear(norm(y,k+'norm'),k+'mlp.fc1'))
        g=op('ReduceL2',y,spatial,keepdims=1)
        g=op('Div',g,op('Add',op('ReduceMean',g,channels,keepdims=1),epsilon))
        t=op('Mul',op('Mul',y,g),val(w(k+'mlp.grn.weight')))
        y=op('Add',y,op('Add',t,val(w(k+'mlp.grn.bias'))))
        x=op('Add',x,chw(linear(y,k+'mlp.fc2')))
x=op('Flatten',op('GlobalAveragePool',x),axis=1)
x=op('Softmax',linear(norm(x,'head.norm'),'head.fc'),axis=1)
assert not weights,weights.keys()
graph=h.make_graph(nodes,'WaymarkCountry',[h.make_tensor_value_info('image',T.FLOAT,[1,3,224,384])],
                   [h.make_tensor_value_info(x,T.FLOAT,[1,55])],constants)
model=h.make_model(graph,opset_imports=[h.make_opsetid('',20)],ir_version=9)
onnx.checker.check_model(model)
onnx.save(model,'country.onnx')

"""Store Cyrillic PP-OCRv5 weights in half precision. ONNX Runtime computes in float32."""
from pathlib import Path
import sys, hashlib
import numpy as np
import onnx
from onnx import helper, numpy_helper, TensorProto

source, assets = map(Path, sys.argv[1:])
digest = '90f761b4bfcce0c8c561c0cb5c887b0971d3ec01c32164bdf7374a35b0982711'
if hashlib.sha256(source.read_bytes()).hexdigest() != digest:
    raise ValueError('Unexpected input model')
model = onnx.load(source)
casts = []
for tensor in model.graph.initializer:
    if tensor.data_type != TensorProto.FLOAT or len(tensor.raw_data)<1024:
        continue
    key = tensor.name
    value = numpy_helper.to_array(tensor).astype(np.float16)
    assert np.isfinite(value).all()
    tensor.CopyFrom(numpy_helper.from_array(value, key+'_half'))
    casts.append(helper.make_node('Cast', [tensor.name], [key], to=TensorProto.FLOAT))
nodes = list(model.graph.node)
del model.graph.node[:]
model.graph.node.extend(casts+nodes)
chars = next(v.value for v in model.metadata_props if v.key=='character')
(assets/'cyrillic.txt').write_text(chars.rstrip('\n')+'\n \n',encoding='utf8')
onnx.checker.check_model(model)
onnx.save(model,assets/'cyrillic.onnx')

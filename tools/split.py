import onnx, onnxruntime as ort,sys
m=onnx.load('all.onnx')
print([x.name for x in m.graph.input],[y.name for y in m.graph.output])
for name,inputs in [('visual',['pixel_values']),('text',['input_ids','attention_mask'])]:
    target='image_embeds' if name=='visual' else 'text_embeds'
    inputs=[j for j in inputs if j in [v.name for v in m.graph.input]]
    onnx.utils.extract_model('all.onnx',name+'.onnx',inputs,[target],infer_shapes=False)
    so=ort.SessionOptions()
    so.intra_op_num_threads=2
    model=ort.InferenceSession(name+'.onnx',so)
    print([(x.name,x.shape,x.type) for x in model.get_inputs()],[(o.name,o.shape) for o in model.get_outputs()])

"""Run in the directory with TinyCLIP text.onnx, tokenizer.json and GeoNames countryInfo.txt."""
from pathlib import Path
from tokenizers import Tokenizer
import numpy as np,onnxruntime as ort,sys
assets=Path(sys.argv[1])
country={}
for row in open('countryInfo.txt',encoding='utf8'):
 if row.startswith('#') or not row.strip():continue
 f=row.strip('\n').split('\t')
 code=f[0]
 if code in 'CS AN BV HM UM TF AQ GS SJ IO PN CC CX TK NF'.split():continue
 country[code]=[{'NL':'Netherlands','VA':'Vatican City'}.get(code,f[4]),f[5],f[9],f[12]]
with (assets/'world.tsv').open('w',encoding='utf8') as out:
 for code,fields in country.items():print(code,*fields,sep='\t',file=out)
labels=(assets/'labels.txt').read_text().splitlines()
assert set(labels)<=set(v[0] for v in country.values())
so=ort.SessionOptions()
so.intra_op_num_threads=2
m=ort.InferenceSession('text.onnx',so)
t=Tokenizer.from_file('tokenizer.json')
t.enable_padding(pad_id=49407)
def normalize(x):return x/np.linalg.norm(x,axis=-1,keepdims=True)
def encode(prompts):
    x=t.encode_batch(prompts)
    tokens=np.array([i.ids for i in x],dtype='int64')
    mask=np.array([i.attention_mask for i in x],dtype='int64')
    vectors=m.run(None,{'input_ids':tokens,'attention_mask':mask})[0]
    return normalize(normalize(vectors).mean(axis=0))
vectors=[]
for code,(c,*_) in country.items():
    vectors.append(encode([f'a street view in {c}', f'a photo of a road in {c}', f'a photo of the landscape of {c}', f'a typical town in {c}']))
for line in (assets/'visual-clues.tsv').read_text().splitlines():
    fields=line.split('|')
    if len(fields)>3:assert set(fields[3].split())<=country.keys()
    x=fields[2]
    vectors.append(encode([x,'a photo of '+x,'a street view with '+x]))
v=np.asarray(vectors,dtype='>f4')
assert np.isfinite(v).all()
v.tofile(assets/'vectors.bin')
print(len(country),v.shape)

# Two complementary descriptions per region. The phone reuses the scene embeddings.
regions=[]
for line in (assets/'regions.tsv').read_text(encoding='utf8').splitlines():
    fields=line.split('|')
    assert len(fields)==7 and fields[0] in labels
    for x in fields[4:6]:
        regions.append(encode([x,'a photo of '+x,'a street view with '+x]))
np.asarray(regions,dtype='>f4').tofile(assets/'regions.bin')

# Match the two existing scene embeddings against each country's sectors.
# Each prototype uses a country-specific description and two generic variants.
directions=[]
covered=set()
for row in (assets/'directions.tsv').read_text(encoding='utf8').splitlines():
    name,*sectors=row.split('|')
    assert name not in covered and name in {v[0] for v in country.values()}
    covered.add(name)
    for sector in sectors:
        code,text=sector.split(':',1)
        assert code in 'N S E W NE NW SE SW C'.split()
        directions.append(encode([text,'a photo of '+text,'a street view of '+text+' in '+name]))
assert set(labels)<=covered
direction_vectors=np.asarray(directions,dtype='>f4')
assert np.isfinite(direction_vectors).all()
direction_vectors.tofile(assets/'directions.bin')
print(len(covered),direction_vectors.shape)

"""Build offline area profiles. Run in the TinyCLIP build directory.
python subdivisions.py ASSETS cities15000.zip admin1CodesASCII.txt
"""
import csv
import re
import sys
import zipfile
from collections import defaultdict
from pathlib import Path

import numpy as np
import onnxruntime as ort
from tokenizers import Tokenizer

# Coarse geographic areas and typical scenery, not exclusive identifiers.
GROUPS = """
US NW WA OR|misty Pacific conifer forest, mountain roads and timber houses
US NW AK|snowy peaks, spruce, tundra and wide gravel shoulders
US W CA|dry rolling hills, palms, stucco suburbs and broad highways
US W NV UT|bare rock desert, sagebrush and steep mountain basins
US SW AZ NM|red desert, cacti, dry mesas and adobe buildings
US SW HI|lush volcanic islands, palms and coastal cliffs
US W CO WY MT ID|pine covered Rocky Mountains and open ranch land
US N ND SD MN|northern prairie fields and lakes
US C NE IA KS MO|flat corn fields and grain elevators
US S TX OK|dry ranches, wide concrete highways and pickup trucks
US N WI MI|pine and deciduous woodland beside lakes
US C IL IN OH|flat farmland, red barns and midwestern suburbs
US S AR LA MS AL|humid lowlands, swamps, pines and wooden houses
US SE FL|flat tropical coastal streets with palms and canals
US SE GA SC NC|humid pine forests, red clay and southern brick houses
US SE TN KY|green rolling hills, pastures and wooden fences
US E WV VA|wooded Appalachian hills and winding roads
US E MD DE DC|mid Atlantic brick rowhouses and leafy streets
US NE NJ NY PA|northeastern brick towns, broad rivers and leafy hills
US NE CT RI MA|New England coastal towns, old brick and white clapboard
US NE NH ME VT|forested New England hills, white churches and farms
CA W 02|Pacific mountains and tall evergreen forest
CA W 01|Rocky Mountain foothills, ranches and open fields
CA C 03 11|open prairie, wheat farms, silos and straight highways
CA SE 08|maple trees, brick suburbs and Great Lakes highways
CA E 10|French signs, snowy villages and church spires
CA E 04 05 07 09|Atlantic coast, fishing villages and colorful timber homes
CA NW 12|remote mountain valleys and sparse boreal forest
CA N 13 14|arctic tundra, gravel roads and raised buildings
IN NW 24 23 05|dry plains, irrigated wheat fields and Punjabi or Hindi signs
IN W 09|dusty flat scrub, Gujarati signs and dry farms
IN W 16 33 52|western coastal hills, palms, red soil and Marathi signs
IN N 07 10 36|north Indian plains, dusty brick towns and Hindi signs
IN N 11 12 39 41|Himalayan valleys, steep hills and mountain highways
IN C 35 37|central dry deciduous forest and red earth
IN E 28 34 38 21|humid rice fields and dense eastern Indian towns
IN NE 03 17 18 20 26 29 30 31|lush steep green hills, tea gardens and tin roofs
IN S 13 14|coconut palms, dense tropical vegetation and tiled roofs
IN S 19 40|rocky Deccan plateau, granite boulders and cities
IN SE 02 25 22|southern temples, flat coastal farms and Tamil or Telugu signs
IN SE 01|tropical island beaches and palm trees
RU NW 06 28 42 49 66|granite, northern pine forests, lakes and timber houses
RU W 23|Baltic coast and brick buildings
RU W 09 10 21 25 33 37 41 43 45 46 47 48 51 52 56 57 60 62 69 72 76 77 83 85 86 88|birch woods, fields, Orthodox churches and brick towns
RU W 08 16 65 73 81|Volga river plains, mosques and broad roads
RU SW 01 07 12 17 19 22 24 27 38 61 68 70 84|Caucasus mountains, warm coastal hills and southern steppe
RU W 13 40 55 67 71 80 90|industrial foothills, pine forest and wide highways
RU N 34 50 87|northern tundra, spruce and exposed utility pipes
RU C 29 32 53 54 75 78|west Siberian flat marshes, birches and wooden villages
RU S 03 04 31 79|Altai foothills, grassy steppe and snowy ridges
RU C 91|central Siberian taiga and broad rivers
RU SE 11 20 93|dry hills, larch forest, Baikal and Buddhist temples
RU NE 15 44 63|permafrost, elevated pipes and sparse northern settlements
RU E 05 30 59 64 89 92|Pacific hills, green mountains and imported Japanese cars
"""
NAMES = {'RU.73':'Tatarstan','RU.59':'Primorsky Krai','RU.66':'Saint Petersburg',
         'RU.93':'Zabaykalsky Krai','RU.42':'Leningrad Oblast','RU.06':'Arkhangelsk Oblast',
         'RU.63':'Sakha Republic','RU.11':'Buryatia','RU.61':'Rostov Oblast',
         'RU.30':'Khabarovsk Krai','RU.92':'Kamchatka Krai','RU.70':'Stavropol Krai',
         'IN.01':'Andaman and Nicobar Islands'}
ALIASES = {'RU.73':'Татарстан','RU.48':'Москва','RU.66':'Санкт-Петербург',
           'RU.63':'Якутия','RU.28':'Карелия','RU.59':'Приморский край',
           'RU.38':'Краснодарский край','RU.20':'Иркутская область',
           'RU.71':'Свердловская область','RU.47':'Московская область',
           'RU.53':'Новосибирская область','RU.11':'Бурятия',
           'IN.21':'Orissa','IN.22':'Pondicherry','CA.05':'Newfoundland',
           'CA.02':'Colombie Britannique','US.DC':'Washington DC'}


def build(assets, archive, admin):
    groups = {}
    for line in GROUPS.strip().splitlines():
        keys, scenery = line.split('|')
        country, area, *codes = keys.split()
        for code in codes:
            key = country+'.'+code
            assert key not in groups
            groups[key] = area, scenery
    countries = {row[0]:row[1] for row in csv.reader((assets/'world.tsv').open(),delimiter='\t')}
    names = {row[0]:NAMES.get(row[0],row[2]) for row in
             csv.reader(admin.open(encoding='utf8'),delimiter='\t') if row[0][:2] in {'US','RU','CA','IN'}}
    assert names.keys()==groups.keys(),names.keys()^groups.keys()
    by_country = defaultdict(list)
    towns = defaultdict(list)
    with zipfile.ZipFile(archive) as data:
        for line in data.read('cities15000.txt').decode('utf8').splitlines():
            v = line.split('\t')
            key = v[8]+'.'+v[10]
            if v[7]=='PPLX' or key not in groups:
                continue
            pop = int(v[14])
            native = ''
            if v[8]=='RU':
                native='|'.join(a for a in v[3].split(',') if re.fullmatch('[А-Яа-яЁё -]{4,}',a))
            towns[key].append((pop,v[2],native))
    with (assets/'state-cities.tsv').open('w',encoding='utf8') as out:
        for key in sorted(towns):
            for pop,city,native in sorted(towns[key],reverse=True):
                if len(city)>=4:
                    print('\t'.join((key,city,str(pop),native)).rstrip(),file=out)

    opts = ort.SessionOptions()
    opts.intra_op_num_threads=2
    model=ort.InferenceSession('text.onnx',opts)
    tokenizer=Tokenizer.from_file('tokenizer.json')
    tokenizer.enable_padding(pad_id=49407)
    def vector(prompts):
        tokens=tokenizer.encode_batch(prompts)
        vecs=model.run(None,dict(input_ids=np.array([x.ids for x in tokens],dtype='int64'),
                                  attention_mask=np.array([x.attention_mask for x in tokens],dtype='int64')))[0]
        mean=(vecs/np.linalg.norm(vecs,axis=1,keepdims=True)).mean(axis=0)
        return mean/np.linalg.norm(mean)

    def embed(prompts):
        return np.rint(500*vector(prompts)).clip(-127,127).astype('int8').tobytes()

    templates=['a street view in {}','a rural road in {}','a photo of an intersection in {}',
               'a highway in {}','a residential street in {}']
    labels=(assets/'labels.txt').read_text().splitlines()
    compare=['the USA','the United States','Canada']+[c for c in labels if c!='Canada']
    with (assets/'roads.bin').open('wb') as roads:
        for country in compare:
            roads.write(vector([s.format(country) for s in templates]).astype('>f4').tobytes())

    covered={s.split('|')[0] for s in (assets/'directions.tsv').read_text().splitlines()}
    for line in (assets/'cities.tsv').read_text().splitlines():
        city,country,pop,area=line.split('\t')
        if area!='-':
            by_country[country].append((area,city))
    with (assets/'areas.tsv').open('w',encoding='utf8') as table, (assets/'areas.bin').open('wb') as vectors:
        for key,state in sorted(names.items()):
            area,scene=groups[key]
            country=countries[key[:2]]
            town=max(towns[key])[1] if towns[key] else state
            print(key,country,state,area,ALIASES.get(key,''),scene,sep='\t',file=table)
            vectors.write(embed([f'a street in {state}, {country}',f'a road near {town}, {state}',
                                 f'landscape of {state} with {scene}']))
        for code,country in sorted(countries.items()):
            if country in covered:
                continue
            for area,word in zip('NSEW',['northern','southern','eastern','western']):
                cities=[city for sector,city in by_country[country] if area in sector][:2]
                local=' near '+' and '.join(cities) if cities else ''
                print(code,country,'',area,'',local.strip() or word,sep='\t',file=table)
                vectors.write(embed([f'a street in {word} {country}{local}',
                                     f'a landscape in the {word} part of {country}']))
    print(len(groups),'subdivisions,',len(countries)-len(covered),'additional compass profiles')


if __name__=='__main__':
    build(*map(Path,sys.argv[1:]))

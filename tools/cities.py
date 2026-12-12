"""Build cities.tsv using GeoNames cities15000.zip and countryInfo.txt (CC BY 4.0)."""
import sys,zipfile
names={row.split('\t')[0]:row.split('\t')[4] for row in open(sys.argv[2],encoding='utf8') if not row.startswith('#') and '\t' in row}
names['NL']='Netherlands'
rows={}
with zipfile.ZipFile(sys.argv[1]) as archive:
    for line in archive.read('cities15000.txt').decode('utf8').splitlines():
        v=line.split('\t')
        if v[8] not in names or v[7]=='PPLX' or len(v[2])<4:continue
        key=(v[2],names[v[8]])
        rows[key]=max(rows.get(key,0),int(v[14]))
for (city,country),pop in sorted(rows.items(),key=lambda pair:-pair[1]):
    print(city,country,pop,sep='\t')

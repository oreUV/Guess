"""Build cities.tsv from GeoNames cities15000.zip and countryInfo.txt (CC BY 4.0).

Only a coarse compass label is stored. A rectangular frame approximates the
mainland or island chain, not political boundaries. Keep the most populated
entry for duplicate names, as in the original place index.
"""
import collections
import sys
import zipfile

# South, north, west, east. Use the main land mass to avoid distant islands
# stretching the map. Longitudes for Russia and New Zealand can exceed 180.
FRAMES = {
    'AR':(-55,-22,-73,-53), 'AU':(-44,-11,113,154), 'AT':(46,49,9,17),
    'BD':(20,27,88,93), 'BE':(49.5,51.5,2.5,6.4), 'BO':(-23,-10,-70,-57),
    'BW':(-27,-18,20,29), 'BR':(-34,5,-74,-35), 'BG':(41,44,22,29),
    'KH':(10,14.7,102,108), 'CA':(42,70,-141,-53), 'CL':(-56,-17,-76,-67),
    'CO':(-4,13,-79,-67), 'HR':(42,46.5,13.5,19.5), 'CZ':(48.5,51,12,19),
    'DK':(54.5,58,8,13), 'FI':(60,70,20,31), 'FR':(42.3,51,-5,8),
    'DE':(47,55,6,15), 'GH':(4.7,11,-3.3,1.2), 'GR':(35,42,20,27),
    'HU':(45.7,48.6,16,23), 'IN':(8,36,68,97), 'ID':(-11,6,95,141),
    'IE':(51.5,55.4,-10.5,-6), 'IL':(29.5,33.3,34.3,35.9), 'IT':(37,47,7,18),
    'JP':(31,45.5,129,146), 'KE':(-4.7,5,34,42), 'LV':(55.7,58,21,28),
    'LT':(54,56.5,21,27), 'MY':(1,7,100,119), 'MX':(15,33,-117,-87),
    'NL':(50.8,53.6,3.4,7.2), 'NZ':(-47,-34,166,179), 'NG':(4,14,3,15),
    'NO':(58,71,5,31), 'PE':(-18,0,-81,-69), 'PH':(5,19,117,126),
    'PL':(49,55,14,24), 'PT':(37,42,-9.5,-6.2), 'RO':(43.6,48.3,20,30),
    'RU':(42,75,28,190), 'SG':(1.22,1.47,103.63,104.02), 'SK':(47.7,49.6,17,22.5),
    'ZA':(-35,-22,16,33), 'KR':(34,38.6,126,129.6), 'ES':(36,43.8,-9.3,3.3),
    'SE':(55.4,69,11,24), 'CH':(45.8,47.8,6,10.5), 'TW':(21.9,25.3,120,122),
    'TH':(5.6,20.5,97,106), 'TR':(36,42,26,45), 'UA':(44.4,52.4,22,40),
    'GB':(50,58.7,-6,2), 'US':(25,49,-125,-67), 'VN':(8.5,23.5,102,109.5)
}

# Common regional usage in elongated countries and border cities.
OVERRIDES = {
    'FR': {'Marseille':'S','Nice':'SE','Paris':'N','Lyon':'E','Bordeaux':'SW'},
    'GB': {'London':'SE','Edinburgh':'N','Glasgow':'N','Manchester':'NW','Liverpool':'NW'},
    'AU': {'Sydney':'E','Perth':'W','Melbourne':'SE','Adelaide':'S','Brisbane':'E'},
    'CA': {'Vancouver':'W','Calgary':'W','Toronto':'SE','Ottawa':'E','Montreal':'E'},
    'RU': {'Moscow':'W','Saint Petersburg':'NW','Vladivostok':'E','Irkutsk':'SE','Kazan':'W'},
    'JP': {'Tokyo':'E','Osaka':'W','Kyoto':'W','Sapporo':'N','Nagoya':'C'},
    'IT': {'Rome':'C','Milan':'N','Naples':'S'}, 'ES': {'Madrid':'C','Barcelona':'NE'},
    'AR': {'Mendoza':'W','Buenos Aires':'E','Ushuaia':'S'},
    'US': {'New York City':'NE','Seattle':'NW','Los Angeles':'SW','Chicago':'N'},
    'MX': {'Mexico City':'C','Cancun':'E','Monterrey':'NE'},
    'IN': {'Mumbai':'W','New Delhi':'N','Delhi':'N','Kolkata':'E','Bengaluru':'S'},
    'NZ': {'Wellington':'C','Auckland':'N','Christchurch':'SE'},
    'CL': {'Santiago':'C','Valparaiso':'C'}, 'ID': {'Jakarta':'W','Surabaya':'S'},
    'PH': {'Manila':'N','Cebu City':'C'}, 'TH': {'Bangkok':'C','Chiang Mai':'N'},
    'BR': {'Brasilia':'C','Rio de Janeiro':'SE','Sao Paulo':'SE'},
    'SE': {'Stockholm':'E','Gothenburg':'W'}, 'NO': {'Oslo':'SE','Bergen':'W'}
}


def direction(code, city, lat, lon, points):
    override = OVERRIDES.get(code, {}).get(city)
    if override:
        return override
    if code in FRAMES:
        south, north, west, east = FRAMES[code]
    else:
        # Avoid estimating the shape of a country from just a few cities.
        if len(points)<10:
            return '-'
        ys, xs = zip(*points)
        south, north, west, east = min(ys), max(ys), min(xs), max(xs)
        if east-west>180 or min(north-south, east-west)<.1:
            return '-'
    if code in ('RU','NZ') and lon<0:
        lon+=360
    if code=='US' and lon<-130:
        return 'NW' if lat>50 else 'SW'
    y=(2*lat-south-north)/(north-south)
    x=(2*lon-west-east)/(east-west)
    # Narrow countries and long island chains have a dominant geographic axis.
    if code in ('CL','NO','SE','VN','NZ') and abs(y)>.35:
        return 'N' if y>0 else 'S'
    if code=='ID' and abs(x)>.4:
        return 'E' if x>0 else 'W'
    limit=max(.34,.64*max(abs(x),abs(y)))
    vertical=('N' if y>0 else 'S') if abs(y)>=limit else ''
    horizontal=('E' if x>0 else 'W') if abs(x)>=limit else ''
    return vertical+horizontal or 'C'


def main(archive_path, info_path):
    with open(info_path, encoding='utf8') as f:
        names={row.split('\t')[0]:row.split('\t')[4] for row in f
               if not row.startswith('#') and '\t' in row}
    names['NL']='Netherlands'
    rows={}
    points=collections.defaultdict(list)
    with zipfile.ZipFile(archive_path) as archive:
        for line in archive.read('cities15000.txt').decode('utf8').splitlines():
            v=line.split('\t')
            city,code=v[2],v[8]
            if code not in names or v[7]=='PPLX' or len(city)<4:
                continue
            key=city,names[code]
            lat,lon,pop=float(v[4]),float(v[5]),int(v[14])
            points[code].append((lat,lon))
            if key not in rows or pop>rows[key][0]:
                rows[key]=(pop,code,lat,lon)
    for (city,country),(pop,code,lat,lon) in sorted(rows.items(),key=lambda pair:-pair[1][0]):
        print(city,country,pop,direction(code,city,lat,lon,points[code]),sep='\t')


if __name__=='__main__':
    main(*sys.argv[1:])

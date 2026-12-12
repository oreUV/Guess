package app.waymark;

import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Regional estimates are conditional on a country or on an unambiguous sign.
 * A landscape match never supplies a city name. */
final class Regions {
    private static final int DIM=512;
    private static final Pattern GAPS=Pattern.compile("[^a-z0-9а-яіїєґ]+");
    private static final Pattern MARK=Pattern.compile("\\p{M}+");
    private static final Set<String> AMBIGUOUS = new HashSet<>(Arrays.asList(
            "la paz","cordoba","san juan","merida","valladolid","flores","victoria",
            "rosario","san salvador","saint petersburg","padang","posadas","san carlos"));

    private static String normal(String raw) {
        String plain=Normalizer.normalize(raw.toLowerCase(Locale.ROOT),Normalizer.Form.NFD);
        return GAPS.matcher(MARK.matcher(plain).replaceAll("")).replaceAll(" ").trim();
    }

    static final class Zone {
        final String country,name,hint;
        final Map<String,String> places=new LinkedHashMap<>();
        final float[][] vectors=new float[2][DIM];

        Zone(String line,DataInputStream in) throws IOException {
            String[] f=line.split("\\|");
            country=f[0];
            name=f[1];
            hint=f[3];
            for (String city:f[2].split(";")) {
                String[] aliases=city.split("=");
                for (String alias:aliases) places.put(normal(alias),aliases[0]);
            }
            for (float[] v:vectors) for (int i=0;i<DIM;i++) v[i]=in.readFloat();
        }

        float match(float[] view) {
            float a=0,b=0;
            for (int i=0;i<DIM;i++) {
                a+=vectors[0][i]*view[i];
                b+=vectors[1][i]*view[i];
            }
            return (a+b)*.5f;
        }
    }

    private final List<Zone> zones=new ArrayList<>();

    Regions(Vision.Assets files) throws IOException {
        try (DataInputStream in=new DataInputStream(new BufferedInputStream(files.open("regions.bin")))) {
            for (String line:Vision.lines(files,"regions.tsv")) zones.add(new Zone(line,in));
            if (in.read()!=-1) throw new IOException("Region table and vectors differ");
        }
    }

    static final class Match {
        final Zone zone;
        final String place;
        Match(Zone zone,String place) { this.zone=zone; this.place=place; }
    }

    Match sign(String country,List<String> signs) {
        Match best=null;
        int highest=0;
        boolean tied=false;
        for (String raw:signs) {
            String text=normal(raw);
            if (text.isEmpty()) continue;
            String words=" "+text+" ";
            for (Zone z:zones) {
                boolean same=z.country.equals(country);
                for (Map.Entry<String,String> e:z.places.entrySet()) {
                    String key=e.getKey();
                    if (!words.contains(" "+key+" ")) continue;
                    boolean exact=key.equals(text);
                    if (!same && (AMBIGUOUS.contains(key) || key.length()<5 || (!exact && key.length()<7)))
                        continue;
                    if (!exact && key.length()<5) continue;
                    int rank=(same?4:0)+(exact?2:0)+(AMBIGUOUS.contains(key)?0:1);
                    if (rank>highest) {
                        best=new Match(z,e.getValue());
                        highest=rank;
                        tied=false;
                    } else if (rank==highest && best!=null && best.zone!=z) tied=true;
                }
            }
        }
        return tied?null:best;
    }

    // Require agreement across the full street and the center crop, plus a lead
    // over competing regions. Most ordinary views should remain country only.
    Zone landscape(String country,float[] wide,float[] center) {
        Zone a=null,b=null;
        float bestA=-2,bestB=-2,first=-2,second=-2;
        for (Zone z:zones) {
            if (!z.country.equals(country)) continue;
            float va=z.match(wide), vb=z.match(center), mean=(va+vb)/2;
            if (va>bestA) { bestA=va; a=z; }
            if (vb>bestB) { bestB=vb; b=z; }
            if (mean>first) { second=first; first=mean; }
            else second=Math.max(second,mean);
        }
        return a==b && first>=.26f && first-second>=.018f ? a : null;
    }

    Estimate resolve(Gazetteer places,World.Guess guess,List<String> signs,float[] wide,float[] center) {
        String country=guess.country;
        Estimate prior=places.estimate(country,guess.support,signs);
        if (prior.title.equals("Waiting for a street view") || prior.detail.startsWith("Sign mentions "))
            return prior;
        Match hit=sign(country,signs);
        if (hit!=null) {
            Zone z=hit.zone;
            String city=hit.place;
            Estimate reference=places.estimate(z.country,1f,Collections.singletonList(city));
            String detail="Region · "+z.name;
            String speech="Possibly "+city+", "+z.name+", "+z.country+".";
            if (reference.detail.startsWith("City landmark") && reference.title.equals(city+", "+z.country)) {
                detail+="  ·  "+reference.detail;
                speech+=" A city landmark is "+reference.detail.substring("City landmark · ".length())+".";
            }
            return new Estimate(city+", "+z.country,detail,speech);
        }
        if (prior.speech.isEmpty() || !prior.title.endsWith(country)) return prior;
        if (prior.title.equals(country) && guess.support>=.6f) {
            Zone z=landscape(country,wide,center);
            if (z!=null) return new Estimate(z.name+", "+country,"Terrain guess · "+z.hint,
                    "Possibly "+z.name+", "+country+".");
        }
        if (guess.reason==null) return prior;
        String body=prior.title.equals(country)?"Clue · "+guess.reason:prior.detail+"  ·  "+guess.reason;
        return new Estimate(prior.title,body,prior.speech);
    }
}

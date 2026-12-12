package app.waymark;

import java.io.IOException;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Resolves exact names in readable text. A city reference never proves proximity. */
final class Gazetteer {
    private static final class City {
        String name,country,reference,direction;
        int population;
        City(String name,String country,int population,String direction) {
            this.direction=direction;
            this.name=name;
            this.country=country;
            this.population=population;
        }
    }
    private static final class Site {
        final City city;
        final String name;
        Site(City city,String name) { this.city=city; this.name=name; }
    }
    private final Map<String,List<City>> cities=new HashMap<>();
    private final Map<String,Site> sites=new HashMap<>();
    private static final Pattern MARKS=Pattern.compile("\\p{M}+");
    private static final Pattern GAPS=Pattern.compile("[^a-z0-9]+");
    private static final Set<String> COMMON = new HashSet<>(Arrays.asList(
            "road","street","game","play","guess","sign","round","google","start","south","north",
            "east","west","center","central","home","back","menu","map","park","stop","score",
            "country","city","continue","exit","school","station","hotel","restaurant","shop",
            "open","close","hospital","airport","police","market","store","loading","speed","split"));

    Gazetteer(Vision.Assets files) throws IOException {
        for (String line:Vision.lines(files,"cities.tsv")) {
            String[] f=line.split("\t");
            add(f[0],new City(f[0],f[1],Integer.parseInt(f[2]),f[3]));
        }
        for (String line:Vision.lines(files,"landmarks.txt")) {
            String[] f=line.split("\\|");
            City city=null;
            for (City candidate:cities.getOrDefault(normal(f[0]),Collections.emptyList()))
                if (candidate.country.equals(f[1])) city=candidate;
            if (city==null) {
                city=new City(f[0],f[1],0,landmarkDirection(f[0],f[1]));
                add(f[0],city);
            }
            if (city.reference==null) city.reference=f[2];
            Site site=new Site(city,f[2]);
            for (int i=2;i<f.length;i++) {
                if (f[i].startsWith("@")) add(f[i].substring(1),city);
                else sites.put(normal(f[i]),site);
            }
        }
    }

    // English landmark labels that differ from the GeoNames city key.
    private static String landmarkDirection(String name,String country) {
        switch(name+", "+country) {
            case "Cologne, Germany": return "W";
            case "Frankfurt, Germany": return "SW";
            case "Seville, Spain": return "SW";
            case "Bruges, Belgium": return "NW";
            case "Zurich, Switzerland": return "N";
            case "Quebec City, Canada": return "E";
            case "New York, United States": return "NE";
            case "Washington DC, United States": return "E";
            default: return "-";
        }
    }

    private void add(String label,City c) {
        cities.computeIfAbsent(normal(label),k->new ArrayList<>()).add(c);
    }

    static String normal(String text) {
        String plain=Normalizer.normalize(text,Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        return GAPS.matcher(MARKS.matcher(plain).replaceAll("")).replaceAll(" ").trim();
    }

    String landmark(String name,String country) {
        for (City c:cities.getOrDefault(normal(name),Collections.emptyList()))
            if (c.country.equals(country) && c.reference!=null) return c.reference;
        return null;
    }

    Estimate estimate(String visual,float probability,List<String> signs) {
        City chosen=null;
        Site named=null;
        int score=0;
        for (String sign:signs) {
            String line=normal(sign);
            if (line.equals("game summary") || line.equals("view results") ||
                    line.equals("next round") || line.equals("play again"))
                return new Estimate("Waiting for a street view","Show the next panorama.","");
            String[] words=line.split(" ");
            for (int i=0;i<words.length;i++) {
                String phrase="";
                for (int j=i;j<Math.min(words.length,i+6);j++) {
                    phrase+=(j>i?" ":"")+words[j];
                    if (phrase.length()<4 || COMMON.contains(phrase)) continue;
                    Site site=sites.get(phrase);
                    if (site!=null && (phrase.length()>=7 || site.city.country.equals(visual))
                            && (named==null || site.name.length()>named.name.length())) named=site;
                    List<City> candidates=cities.get(phrase);
                    if (candidates==null) continue;
                    for (City c:candidates) {
                        boolean agrees=c.country.equals(visual);
                        boolean recognized=c.reference!=null;
                        boolean exact=phrase.equals(line);
                        if (!agrees && !(recognized && phrase.length()>=5 && (exact || phrase.contains(" ")))
                                && !(exact && phrase.length()>=7 && c.population>=250000)) continue;
                        if (!agrees && candidates.size()>1 && !recognized) continue;
                        if (!recognized && (phrase.length()<5 || (!exact && c.population<50000))) continue;
                        int rank=(agrees?40:0)+(recognized?8:0)+(exact?6:0)
                                +Math.min(phrase.length(),24)+(c.population>100000?4:0);
                        if (rank>score) { chosen=c; score=rank; }
                    }
                }
            }
        }
        if (named!=null) chosen=named.city;
        if (chosen==null) return Estimate.country(visual,probability);
        String site=named==null ? chosen.reference : named.name;
        String hint=named!=null ? "Sign mentions "+site :
                site!=null ? "City landmark · "+site : "Possible city from sign";
        String extra=named!=null ? " The sign mentions "+site+"." :
                site!=null ? " A city landmark is "+site+"." : "";
        return Estimate.place(chosen.name,chosen.country,chosen.direction,"",hint,extra);
    }
}

package app.waymark;

import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Place signs, postal addresses, and a low-confidence visual fallback.
 * A region never contributes to the classifier's confidence. */
final class Areas {
    private static final String US="United States";
    private static final Pattern ADDRESS=Pattern.compile(
            "(?i)\\b([a-z]{2})[ ,]+(?:([0-9]{5})(?:-\\d{4})?|([a-z]\\d[a-z] ?\\d[a-z]\\d))\\b");
    private static final Pattern GAPS=Pattern.compile("[^a-z0-9а-я]+");
    private static final Pattern MARKS=Pattern.compile("\\p{M}+");
    private static final Set<String> AMBIGUOUS=new HashSet<>(Arrays.asList(
            "georgia","washington","punjab","goa","altai","ontario","victoria","columbia"));
    private static String key(String text) {
        String plain=Normalizer.normalize(text.toLowerCase(Locale.ROOT),Normalizer.Form.NFD);
        return GAPS.matcher(MARKS.matcher(plain).replaceAll("")).replaceAll(" ").trim();
    }

    static final class Area {
        final String id,country,name,code;
        final byte[] weights=new byte[512];
        final float length;

        Area(String[] f,DataInputStream data) throws IOException {
            id=f[0]; country=f[1]; name=f[2]; code=f[3];
            Directions.adjective(code);
            data.readFully(weights);
            int sum=0;
            for (byte b:weights) sum+=b*b;
            if (sum==0) throw new IOException("Empty area vector");
            length=(float)Math.sqrt(sum);
        }

        float score(float[] a,float[] b) {
            float sum=0;
            for(int i=0;i<weights.length;i++) sum+=(a[i]+b[i])*weights[i];
            return sum/(2*length);
        }
    }

    private static final class Town {
        final Area area;
        final String name;
        final int population;
        Town(Area area,String name,int population) {
            this.area=area; this.name=name; this.population=population;
        }
    }

    private final float[][] roads;
    private final int countryCount,indiaRoad,indiaCountry;
    private final Map<String,List<Area>> profiles=new HashMap<>();
    private final Map<String,Area> names=new HashMap<>(),ids=new HashMap<>();
    private final Map<String,List<Town>> towns=new HashMap<>();

    Areas(Vision.Assets files) throws IOException {
        List<String> world=Vision.lines(files,"world.tsv");
        countryCount=world.size();
        int index=0;
        while(index<countryCount && !world.get(index).startsWith("IN\t")) index++;
        List<String> labels=new ArrayList<>(Vision.lines(files,"labels.txt"));
        if(!labels.remove("Canada") || !labels.contains("India") || index==countryCount)
            throw new IOException("Missing road profile");
        indiaCountry=index;
        indiaRoad=3+labels.indexOf("India");
        roads=new float[labels.size()+3][512];
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(files.open("roads.bin")))) {
            for(float[] row:roads) for(int j=0;j<row.length;j++) row[j]=in.readFloat();
            if(in.read()!=-1) throw new IOException("Unexpected road profile count");
        }
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(files.open("areas.bin")))) {
            for(String line:Vision.lines(files,"areas.tsv")) {
                String[] f=line.split("\t",-1);
                Area area=new Area(f,in);
                profiles.computeIfAbsent(area.country,k->new ArrayList<>()).add(area);
                if(area.name.isEmpty()) continue;
                ids.put(area.id,area);
                names.put(key(area.name),area);
                if(!f[4].isEmpty()) names.put(key(f[4]),area);
            }
            if(in.read()!=-1) throw new IOException("Unexpected area data");
        }
        String[] canada="AB BC MB NB NL NS ON PE QC SK YT NT NU".split(" ");
        for(int i=0;i<canada.length;i++) ids.put("CA."+canada[i],ids.get(
                String.format(Locale.ROOT,"CA.%02d",i+1+(i>=5?1:0))));
        for(String line:Vision.lines(files,"state-cities.tsv")) {
            String[] f=line.split("\t",-1);
            Town town=new Town(ids.get(f[0]),f[1],Integer.parseInt(f[2]));
            if(town.area==null) throw new IOException("Unknown subdivision "+f[0]);
            put(town.name,town);
            if(f.length>3 && !f[3].isEmpty()) for(String alias:f[3].split("[|]")) put(alias,town);
            if(town.name.equals("Quebec")) put("Quebec City",town);
            if(town.name.equals("Bengaluru")) put("Bangalore",town);
            if(town.name.equals("New York City")) put("New York",town);
            if(town.area.id.equals("US.DC") && town.name.equals("Washington")) put("Washington DC",town);
        }
    }

    private void put(String alias,Town town) {
        towns.computeIfAbsent(key(alias),k->new ArrayList<>()).add(town);
    }

    private float mean(String country,Vision.View view) {
        List<Area> areas=profiles.get(country);
        float sum=0;
        for(Area a:areas) sum+=a.score(view.wide,view.center);
        return sum/areas.size();
    }

    // US is absent from the specialist. Compare two US road descriptions
    // to equivalent prompts for all specialist countries, then check that
    // US state scenery beats the world baseline and distinguishes Canada.
    String roadCountry(Vision.View view,float[] similarity) {
        float baseline=0;
        for(int i=0;i<countryCount;i++) baseline+=similarity[i]/countryCount;
        float states=mean(US,view);
        boolean india=similarity[indiaCountry]-baseline>.035f && mean("India",view)-baseline>.045f;
        if(states-baseline<=.045f && !india) return null;
        float us=0,canada=0,indian=0,best=-Float.MAX_VALUE;
        for(int i=0;i<roads.length;i++) {
            float score=0;
            for(int k=0;k<512;k++) score+=roads[i][k]*(view.wide[k]+view.center[k])*.5f;
            if(i<2) us+=score*.5f;
            else {
                if(i==2) canada=score;
                if(i==indiaRoad) indian=score;
                best=Math.max(best,score);
            }
        }
        // Indian state scenery, the country caption and road imagery must agree.
        if(india && indian>best-.035f) return "India";
        if(states-baseline<=.045f) return null;
        // With an already decisive specialist result, require a clear lead.
        if(!Vision.needsRecheck(view.scores))
            return us>best+.004f || (states-baseline>.07f && us>canada+.01f) ? US : null;
        return us>best-.025f && (states-mean("Canada",view)>.007f || us>canada+.006f) ? US : null;
    }

    boolean recognizesRussian(String word) {
        String k=key(word);
        return towns.containsKey(k) || names.containsKey(k);
    }

    private Area stateSign(String country,List<String> signs) {
        Area result=null;
        int best=0;
        boolean tied=false;
        for(String raw:signs) {
            Matcher address=ADDRESS.matcher(raw);
            if(address.find()) {
                Area postal=ids.get((address.group(2)!=null?"US.":"CA.")+address.group(1).toUpperCase(Locale.ROOT));
                if(postal!=null) return postal;
            }
            String line=key(raw);
            String words=" "+line+" ";
            for(Map.Entry<String,Area> candidate:names.entrySet()) {
                String name=candidate.getKey();
                Area area=candidate.getValue();
                if(!words.contains(" "+name+" ")) continue;
                boolean same=country.equals(area.country);
                if(AMBIGUOUS.contains(name) && !same && !words.contains(" welcome to "+name+" ")
                        && !words.contains(" state of "+name+" ") && !words.contains(" "+name+" state ")) continue;
                if(name.length()<5 && !same && !line.equals(name)) continue;
                int rank=name.length()+(same?3:0)+(line.equals(name)?6:0);
                if(rank>best) { result=area; best=rank; tied=false; }
                else if(rank==best && result!=area) tied=true;
            }
        }
        return tied?null:result;
    }

    private Town city(String text,String country,Area state,boolean resolved) {
        List<Town> list=towns.get(key(text));
        if(list==null) return null;
        Town best=null;
        for(Town t:list) {
            if(state!=null && t.area!=state) continue;
            if(resolved && !country.equals(t.area.country)) continue;
            if(!resolved && state==null && (t.population<250000 || text.length()<5)) continue;
            if(best==null || best.population<t.population) best=t;
        }
        if(best!=null && state==null) for(Town t:list) {
            if(t.area!=best.area && (!resolved || t.area.country.equals(country)) && t.population*4L>=best.population) return null;
        }
        return best;
    }

    private static String countryOf(String title) {
        return title.substring(title.lastIndexOf(", ")+2);
    }

    Estimate refine(Estimate prior,Vision.View view) {
        String country=prior.title.contains(", ")?countryOf(prior.title):prior.title;
        Area state=stateSign(country,view.signs);
        boolean named=prior.title.contains(", ") && !prior.detail.startsWith("Terrain guess");
        String place=named?prior.title.substring(0,prior.title.lastIndexOf(", ")):"";
        Town town=named?city(place,country,state,true):null;
        if(named && town==null && (state==null || !state.country.equals(country))) {
            // Retain a known city sector. An unindexed town can still use a
            // rough subdivision within that sector if the country has them.
            if(state!=null || !profiles.containsKey(country)) return prior;
            if(profiles.get(country).get(0).name.isEmpty())
                for(String code:"N NE NW S SE SW W E C".split(" "))
                    if(prior.speech.contains(Directions.area(country,code))) return prior;
        }
        if(!named) {
            for(String raw:view.signs) {
                Town t=city(raw,country,state,false);
                if(t!=null && (town==null || t.population>town.population)) town=t;
            }
        }
        if(town!=null || state!=null) {
            Area a=state!=null?state:town.area;
            if(town!=null) place=town.name;
            boolean sameCity=named && country.equals(a.country);
            String label=place.isEmpty() || place.equalsIgnoreCase(a.name)?a.name:place+", "+a.name;
            String title=place.isEmpty()?a.name+", "+a.country:place+", "+a.country;
            String hint=(sameCity?prior.detail+"  ·  ":"")+"Sign · "+a.name;
            String extra="";
            int suffix=prior.speech.indexOf(". ");
            if(sameCity && suffix>0 && (prior.speech.contains(" A city landmark") || prior.speech.contains(" The sign mentions")))
                extra=prior.speech.substring(suffix+1);
            String area=Directions.area(a.country,a.code);
            return new Estimate(title,hint+(hint.contains(area)?"":"  ·  "+area),
                    "Possibly "+label+", in "+area+"."+extra);
        }

        List<Area> candidates=profiles.get(country);
        if(candidates==null) return prior;
        String corridor=country.equals(US)?World.corridor(view.signs):null;
        boolean route=corridor!=null;
        if(named && !route) {
            for(String code:"N NE NW S SE SW W E C".split(" "))
                if(prior.speech.contains(Directions.area(country,code))) corridor=code;
        }
        float best=-Float.MAX_VALUE;
        Area winner=null;
        for(Area a:candidates) {
            if(corridor!=null && !a.code.contains(corridor)) continue;
            float score=a.score(view.wide,view.center);
            if(score>best) { best=score; winner=a; }
        }
        if(winner==null || best<=0) return prior;
        String code=corridor!=null?corridor:winner.code;
        String area=Directions.area(country,code);
        String label=winner.name.isEmpty()?area:winner.name+", in "+area;
        String detail="Terrain guess · "+label;
        if(route) detail+="  ·  Interstate route";
        if(prior.detail.startsWith("Clue")) detail+="  ·  "+prior.detail;
        if(named) {
            label=place+", "+label;
            detail+="  ·  "+prior.detail;
        }
        return new Estimate(named?prior.title:country,detail,"Rough guess, "+label+".");
    }
}

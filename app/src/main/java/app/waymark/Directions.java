package app.waymark;

import java.io.*;
import java.util.*;

/** In-country areas, independent of camera heading. Country scoring is already finished. */
final class Directions {
    private static final int DIM=512;
    private final Map<String,List<Sector>> countries=new HashMap<>();

    static String adjective(String code) {
        switch(code) {
            case "N": return "northern";
            case "NE": return "northeastern";
            case "E": return "eastern";
            case "SE": return "southeastern";
            case "S": return "southern";
            case "SW": return "southwestern";
            case "W": return "western";
            case "NW": return "northwestern";
            case "C": return "central";
            case "-": return "";
            default: throw new IllegalArgumentException("Unknown area "+code);
        }
    }

    static String area(String country,String code) {
        if (code.equals("-")) return country;
        boolean article=country.equals("United States") || country.equals("United Kingdom")
                || country.equals("Netherlands") || country.equals("Philippines")
                || country.equals("United Arab Emirates");
        return (article?"the ":"")+adjective(code)+" "+country;
    }

    private static final class Sector {
        final String code;
        final float[] reference=new float[DIM];

        Sector(String code,DataInputStream in) throws IOException {
            this.code=code;
            adjective(code);
            for(int i=0;i<DIM;i++) reference[i]=in.readFloat();
        }

        float match(float[] view) {
            float score=0;
            for(int i=0;i<DIM;i++) score+=reference[i]*view[i];
            return score;
        }
    }

    Directions(Vision.Assets assets,List<String> labels) throws IOException {
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(assets.open("directions.bin")))) {
            for(String row:Vision.lines(assets,"directions.tsv")) {
                String[] parts=row.split("\\|");
                List<Sector> sectors=new ArrayList<>();
                for(int i=1;i<parts.length;i++)
                    sectors.add(new Sector(parts[i].substring(0,parts[i].indexOf(':')),in));
                countries.put(parts[0],sectors);
            }
            if(in.read()!=-1 || !countries.keySet().containsAll(labels))
                throw new IOException("Incomplete direction profiles");
        }
    }

    // Each crop must favor the same area for an unqualified sector match.
    Estimate scene(Estimate prior,String country,float[] wide,float[] center) {
        return rank(prior,country,wide,center,true);
    }

    Estimate best(Estimate prior,String country,float[] wide,float[] center) {
        return rank(prior,country,wide,center,false);
    }

    private Estimate rank(Estimate prior,String country,float[] wide,float[] center,boolean strict) {
        List<Sector> sectors=countries.get(country);
        if(sectors==null || !prior.title.equals(country) || prior.speech.isEmpty()) return prior;
        float a=-Float.MAX_VALUE,b=a,top=a,second=a;
        String firstCode="",secondCode="",code="";
        for(Sector s:sectors) {
            float x=s.match(wide),y=s.match(center),mean=(x+y)*.5f;
            if(x>a) { a=x; firstCode=s.code; }
            if(y>b) { b=y; secondCode=s.code; }
            if(mean>top) {
                if(!code.equals(s.code)) second=top;
                top=mean;
                code=s.code;
            } else if(!code.equals(s.code)) second=Math.max(second,mean);
        }
        boolean weak=!firstCode.equals(secondCode) || top<.24f || top-second<.012f;
        if(top<=0 || (strict && weak)) return prior;
        String area=area(country,code);
        String speech=(weak?"Rough guess, ":"Possibly ")+area+".";
        String detail="Terrain guess · "+area;
        if(prior.detail.startsWith("Clue")) detail+="  ·  "+prior.detail;
        return new Estimate(prior.title,detail,speech);
    }
}

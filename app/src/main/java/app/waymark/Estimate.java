package app.waymark;

final class Estimate {
    final String title, detail, speech;

    final boolean strong;
    private final String filteredSpeech;

    Estimate(String title,String detail,String speech) {
        this(title,detail,speech,false);
    }

    Estimate(String title,String detail,String speech,boolean strong) {
        this(title,detail,speech,strong,strong ? speech : "");
    }

    private Estimate(String title,String detail,String speech,boolean strong,String filteredSpeech) {
        this.filteredSpeech=filteredSpeech;
        this.strong=strong;
        this.title=title;
        this.detail=detail;
        this.speech=speech;
    }

    String announcement(boolean strongOnly) {
        return strongOnly ? filteredSpeech : speech;
    }

    Estimate withConfidence(String body,boolean locked,String country) {
        // A high country score cannot establish a terrain-based direction.
        String filtered=detail.startsWith("Terrain guess") ? "My guess is "+country+"." : speech;
        return new Estimate(title,body,speech,locked,locked ? filtered : "");
    }

    static Estimate place(String name,String country,String code,String region,
                          String detail,String extra) {
        String title=name.equals(country) ? country : name+", "+country;
        String location=region.isEmpty() ? name : name+", "+region;
        if (!code.equals("-")) {
            String area=Directions.area(country,code);
            if (name.equalsIgnoreCase(area) || name.equals(country)) location=area;
            else if (region.equalsIgnoreCase(area)) location=name+", in "+area;
            else location+=", in "+area;
            detail+="  ·  "+area;
        } else if (!name.equals(country)) location+=", "+country;
        return new Estimate(title,detail,"Possibly "+location+"."+extra);
    }

    static Estimate cancelled() { return new Estimate("","",""); }

    static Estimate country(String name,float score) {
        if (score<.25f) return new Estimate(name,"Tentative guess  ·  Try another angle","Possibly "+name+".");
        boolean weak=score<.7f;
        return new Estimate(name, (weak ? "Tentative guess" : "Country guess")
                + "  ·  No clear city sign", (weak ? "Possibly " : "My guess is ") + name + ".");
    }
}

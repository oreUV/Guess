package app.waymark;

final class Estimate {
    final String title, detail, speech;

    final boolean strong;

    Estimate(String title,String detail,String speech) {
        this(title,detail,speech,false);
    }

    Estimate(String title,String detail,String speech,boolean strong) {
        this.strong=strong;
        this.title=title;
        this.detail=detail;
        this.speech=speech;
    }

    String announcement(boolean strongOnly) {
        return strongOnly && !strong ? "" : speech;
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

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

    static Estimate cancelled() { return new Estimate("","",""); }

    static Estimate country(String name,float score) {
        if (score<.25f) return new Estimate(name,"Tentative guess  ·  Try another angle","Possibly "+name+".");
        boolean weak=score<.7f;
        return new Estimate(name, (weak ? "Tentative guess" : "Country guess")
                + "  ·  No clear city sign", (weak ? "Possibly " : "My guess is ") + name + ".");
    }
}

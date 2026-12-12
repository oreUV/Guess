package app.waymark;

final class Estimate {
    final String title, detail, speech;

    Estimate(String title,String detail,String speech) {
        this.title=title;
        this.detail=detail;
        this.speech=speech;
    }

    static Estimate cancelled() { return new Estimate("","",""); }

    static Estimate country(String name,float score) {
        if (score<.25f) return new Estimate("No clear location",
                "Face a sign or try another view.", "");
        boolean weak=score<.7f;
        return new Estimate(name, (weak ? "Tentative guess" : "Country guess")
                + "  ·  No clear city sign", (weak ? "Possibly " : "My guess is ") + name + ".");
    }
}

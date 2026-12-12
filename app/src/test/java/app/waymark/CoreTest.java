package app.waymark;

import java.util.Collections;
import java.io.FileInputStream;
import java.io.File;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.*;

public class CoreTest {
    private final int[] a = {0xff334455,0xff8899aa};
    private final int[] b = {0xffcceeff,0xff102030};

    @Test public void rejectsBlankEvenOnDemand() {
        SceneGate gate = new SceneGate();
        gate.observe(new int[]{0,0},100);
        assertFalse(gate.ready(6000,true));
        assertFalse(gate.ready(6000,false));
    }

    @Test public void waitsForStillness() {
        SceneGate gate = new SceneGate();
        gate.observe(a,0);
        gate.observe(b,1000);
        assertFalse(gate.ready(2000,false));
        assertTrue(gate.ready(2500,false));
        gate.resetView();
        assertFalse(gate.ready(3000,true));
    }

    @Test public void handlesSmallChangesAndExplicitRescan() {
        SceneGate gate = new SceneGate();
        gate.observe(a,0);
        gate.submitted(2000);
        gate.observe(new int[]{0xff344557,0xff8499aa},3000);
        assertFalse(gate.ready(50000,false));
        assertTrue(gate.ready(50000,true));
    }

    @Test public void changesRequireCooldown() {
        SceneGate gate = new SceneGate();
        gate.observe(a,1);
        gate.submitted(2000);
        gate.observe(b,3000);
        assertFalse(gate.ready(16999,false));
        assertTrue(gate.ready(17000,false));
    }

    private static Gazetteer places;
    private static World world;
    private static java.util.List<String> countries,features,labels;
    private static float[] similarity() { return new float[countries.size()+features.size()]; }
    private static int feature(String name) {
        for (int i=0;i<features.size();i++) if (features.get(i).contains("|"+name+"|")) return countries.size()+i;
        throw new AssertionError(name);
    }
    private static float[] local(String country) {
        float[] scores=new float[labels.size()];
        scores[labels.indexOf(country)]=.96f;
        return scores;
    }

    @BeforeClass public static void data() throws Exception {
        File assets = new File("src/main/assets");
        Vision.Assets files=name -> new FileInputStream(new File(assets,name));
        countries=Vision.lines(files,"world.tsv");
        features=Vision.lines(files,"visual-clues.tsv");
        labels=Vision.lines(files,"labels.txt");
        world=new World(files,labels);
        places=new Gazetteer(files);
    }

    @Test public void signsResolveCities() {
        Estimate e = places.estimate("France",.84f,Collections.singletonList("PARIS"));
        assertEquals("Paris, France",e.title);
        assertTrue(e.detail.contains("Eiffel Tower"));
        assertFalse(e.speech.contains("Near"));
    }

    @Test public void landmarkOverridesCountry() {
        Estimate e = places.estimate("Chile",.91f,Collections.singletonList("Tour Eiffel"));
        assertEquals("Paris, France",e.title);
        assertTrue(e.speech.contains("sign mentions Eiffel Tower"));
    }

    @Test public void matchesLocalSpellings() {
        assertEquals("Munich, Germany",places.estimate("Germany",.5f,
                Collections.singletonList("München")).title);
    }

    @Test public void avoidsGuessingCityFromInterface() {
        Estimate e = places.estimate("Canada",.5f,Collections.singletonList("Guess"));
        assertEquals("Canada",e.title);
        assertEquals("",places.estimate("Canada",.9f,Collections.singletonList("Next round")).speech);
    }

    @Test public void weakViewsStaySilent() {
        assertEquals("",Estimate.country("Australia",.12f).speech);
    }

    @Test public void readsTownsOutsideLandmarkList() {
        Estimate e = places.estimate("France",.6f,Collections.singletonList("Grenoble"));
        assertEquals("Grenoble, France",e.title);
        assertFalse(e.detail.contains("landmark"));
    }

    @Test public void distinctDomainsCanAddCountries() {
        assertEquals(237,countries.size());
        assertEquals("Iceland",world.combine(local("Norway"),similarity(),
                Collections.singletonList("www.vegagerdin.is")).country);
        assertEquals("Vietnam",world.combine(local("Thailand"),similarity(),
                Collections.singletonList("vietnamtourism.gov.vn")).country);
        assertEquals("France",world.combine(local("France"),similarity(),
                Collections.singletonList("example.com")).country);
    }

    @Test public void internationalDiallingCode() {
        assertEquals("Namibia",world.combine(local("South Africa"),similarity(),
                Collections.singletonList("+264 61 123456")).country);
        assertEquals("Canada",world.combine(local("Canada"),similarity(),
                Collections.singletonList("+1 604 555 0100")).country);
    }

    @Test public void routeAndLanguageRules() {
        assertEquals("United States",world.combine(local("Canada"),similarity(),
                Collections.singletonList("I-95 NORTH")).country);
        assertEquals("Brazil",world.combine(local("Argentina"),similarity(),
                Collections.singletonList("BR-101")).country);
        assertEquals("Slovenia",world.combine(local("Croatia"),similarity(),
                Collections.singletonList("IZHOD")).country);
        assertEquals("Portugal",world.combine(local("Portugal"),similarity(),
                Collections.singletonList("sAÍDa")).country);
    }

    @Test public void sceneSupportsCountryOutsideClassifier() {
        float[] sim=similarity();
        for (int i=0;i<countries.size();i++) if (countries.get(i).startsWith("IS\t")) sim[i]=.35f;
        sim[feature("Icelandic lava fields")]=.33f;
        World.Guess g=world.combine(local("Norway"),sim,Collections.emptyList());
        assertEquals("Iceland",g.country);
        assertEquals("Icelandic lava fields",g.reason);
    }

    @Test public void weakAnimalMatchIsIgnored() {
        float[] sim=similarity();
        sim[feature("kangaroo")]=.301f;
        sim[feature("street")]=.30f;
        assertEquals("France",world.combine(local("France"),sim,Collections.emptyList()).country);
        sim[feature("kangaroo")]=.36f;
        assertEquals("Australia",world.combine(local("France"),sim,Collections.emptyList()).country);
    }

    @Test public void trafficSignDoesNotPickArbitraryCountry() {
        float[] sim=similarity();
        sim[feature("yellow diamond sign")]=.35f;
        assertEquals("Australia",world.combine(local("Australia"),sim,Collections.emptyList()).country);
    }
}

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

    @Test public void firstViewAndRepeatsAreImmediateAtDeadline() {
        SceneGate gate = new SceneGate();
        gate.observe(a,300);
        for (int i=0;i<60;i++) {
            long due=300+i*10000L;
            assertTrue(gate.ready(due,false));
            gate.submitted(due);
            assertFalse(gate.ready(due+9999,false));
            assertEquals(1,gate.pollDelay(due+9999));
            assertEquals(350,gate.pollDelay(due+500));
        }
        gate.resetView();
        assertFalse(gate.ready(650000,true));
        assertFalse(gate.ready(650000,false));
    }

    @Test public void automaticDeadlineDoesNotWaitForMotionToStop() {
        SceneGate gate = new SceneGate();
        gate.observe(a,0);
        gate.submitted(0);
        gate.observe(b,9999);
        assertFalse(gate.ready(9999,false));
        assertTrue(gate.ready(10000,false));
        assertFalse(gate.changedAndStill(10000));
    }

    @Test public void manualRequestBypassesAndRestartsTimer() {
        SceneGate gate = new SceneGate();
        gate.observe(a,1);
        gate.submitted(2000);
        assertTrue(gate.ready(3000,true));
        gate.submitted(3000);
        assertFalse(gate.ready(12000,false));
        assertTrue(gate.ready(13000,false));
    }

    private static Gazetteer places;
    private static World world;
    private static Regions regions;
    private static Vision.Assets source;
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
        source=files;
        regions=new Regions(files);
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

    @Test public void weakGuessIsSpokenUnlessFiltered() {
        Estimate e=Estimate.country("Australia",.12f);
        assertEquals("Possibly Australia.",e.announcement(false));
        assertEquals("",e.announcement(true));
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

    @Test public void everyRegionResolvesItsSignNames() throws Exception {
        java.util.List<String> rows=Vision.lines(source,"regions.tsv");
        assertEquals(31,rows.size());
        for (String row:rows) {
            String[] f=row.split("\\|");
            for (String city:f[2].split(";")) {
                for (String alias:city.split("=")) {
                    Regions.Match found=regions.sign(f[0],Collections.singletonList(alias));
                    assertNotNull(alias,found);
                    assertEquals(alias,f[1],found.zone.name);
                    assertEquals(alias,city.split("=")[0],found.place);
                }
            }
        }
    }

    @Test public void ambiguousNamesDoNotOverrideCountry() {
        assertNull(regions.sign("Bolivia",Collections.singletonList("La Paz")));
        assertNull(regions.sign("Spain",Collections.singletonList("Córdoba")));
        assertNull(regions.sign("Argentina",java.util.Arrays.asList("Salta","Mendoza")));
        assertEquals("Yakutia",regions.sign("Russia",Collections.singletonList("ЯКУТСК")).zone.name);
    }

    @Test public void regionRequiresDistinctTerrainInBothViews() throws Exception {
        float[] scene=new float[512],empty=new float[512];
        try (java.io.DataInputStream in=new java.io.DataInputStream(source.open("regions.bin"))) {
            for (int i=0;i<512;i++) scene[i]=in.readFloat();
        }
        assertNull(regions.landscape("Argentina",empty,empty));
        assertNull(regions.landscape("Canada",scene,scene));
        assertEquals("Northwest",regions.landscape("Argentina",scene,scene).name);
        World.Guess g=new World.Guess("Argentina",.91f,null);
        Estimate estimate=regions.resolve(places,g,Collections.emptyList(),scene,scene);
        assertEquals("Northwest, Argentina",estimate.title);
        assertFalse(estimate.speech.contains("Salta"));
        Estimate signed=regions.resolve(places,g,Collections.singletonList("Mendoza"),scene,scene);
        assertEquals("Mendoza, Argentina",signed.title);
        assertTrue(signed.detail.contains("Cuyo"));
    }

    @Test public void usesCyrillicAndLocalSigns() {
        assertEquals("Ukraine",world.combine(local("Russia"),similarity(),
                Collections.singletonList("ВУЛИЦЯ")).country);
        assertEquals("Kyrgyzstan",world.combine(local("Russia"),similarity(),
                Collections.singletonList("БИШКЕК")).country);
        assertEquals("Turkey",world.combine(local("Spain"),similarity(),
                Collections.singletonList("DUR")).country);
        assertTrue(world.combine(local("Czechia"),similarity(),
                Collections.singletonList("Dvořák")).reason.contains("ř"));
    }

    @Test public void hiddenOrBlankScreenCannotReplayStaleGuess() {
        SceneGate gate=new SceneGate();
        gate.observe(a,100);
        gate.submitted(100);
        gate.observe(new int[]{0,0},3000);
        assertFalse(gate.ready(10100,false));
        gate.observe(b,20700);
        assertTrue(gate.ready(20700,false));
        gate.submitted(20700);
        assertFalse(gate.ready(20701,false));
    }

    @Test public void secondAngleMustChangeAndSettle() {
        SceneGate gate=new SceneGate();
        gate.observe(a,0);
        gate.submitted(1200);
        assertFalse(gate.changedAndStill(2000));
        gate.observe(b,2150);
        assertFalse(gate.changedAndStill(3149));
        assertTrue(gate.changedAndStill(3150));
        gate.resetView();
        assertFalse(gate.changedAndStill(3200));
    }

    private Vision.View view(float left,String text) {
        return new Vision.View(new float[]{left,1-left},new float[]{left},new float[]{1-left},
                Collections.singletonList(text));
    }

    @Test public void explicitViewsCombineButFreshScanResets() {
        Vision.Round round=new Vision.Round();
        round.accept(view(.1f,"alpha"),false);
        Vision.View combined=round.accept(view(.9f,"beta"),true);
        assertEquals(.5f,combined.scores[0],.0001f);
        assertEquals(.5f,combined.wide[0],.0001f);
        assertEquals(2,combined.signs.size());
        combined=round.accept(view(.99f,"beta"),true);
        assertEquals(2,combined.signs.size());
        assertTrue(combined.scores[0]>.8f);
        Vision.View fresh=round.accept(view(.2f,"gamma"),false);
        assertEquals(1,round.size());
        assertEquals(Collections.singletonList("gamma"),fresh.signs);
        assertEquals(.2f,fresh.scores[0],.0001f);
    }

    @Test public void roundLimitsAndZeroScores() {
        Vision.Round round=new Vision.Round();
        for(int i=0;i<4;i++) {
            Vision.View combined=round.accept(view(i%2,"sign"),true);
            assertEquals(1f,combined.scores[0]+combined.scores[1],.00001f);
        }
        assertEquals(4,round.size());
        round.accept(view(.5f,"new"),true);
        assertEquals(1,round.size());
    }

    @Test public void strongOnlyKeepsTheWrittenGuess() {
        Estimate weak=new Estimate("Japan","Tentative","Possibly Japan",false);
        assertEquals("",weak.announcement(true));
        assertEquals("Possibly Japan",weak.announcement(false));
        assertEquals("Japan",weak.title);
        Estimate strong=new Estimate("Japan","Strong country match","Japan",true);
        assertEquals("Japan",strong.announcement(true));
    }
}

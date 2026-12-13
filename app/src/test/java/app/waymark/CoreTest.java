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

    @Test public void blankNeverStartsTheTimer() {
        SceneGate gate=new SceneGate();
        gate.observe(new int[]{0,0},100);
        assertEquals(0,gate.advance(6000));
        assertEquals(0,gate.deadline());
        assertFalse(gate.automaticReady(6000));
    }

    @Test public void fixedCadenceEvenWhenStationary() {
        SceneGate gate=new SceneGate();
        gate.observe(a,300);
        gate.advance(300);
        for(int i=0;i<60;i++) {
            long due=18300+i*20000L;
            assertEquals(due,gate.deadline());
            assertTrue(gate.automaticReady(due-16000));
            gate.collected(due-16000);
            assertFalse(gate.automaticReady(due-12000));
            assertEquals(1,gate.pollDelay(due-1));
            assertEquals(due,gate.advance(due));
        }
    }

    @Test public void motionCannotStarveFirstFrame() {
        SceneGate gate=new SceneGate();
        gate.observe(a,0);
        gate.advance(0);
        gate.observe(b,3499);
        assertFalse(gate.automaticReady(3499));
        assertTrue(gate.automaticReady(3500));
        gate.collected(3500);
        gate.observe(a,17999);
        assertEquals(18000,gate.advance(18000));
    }

    @Test public void manualScanCancelsPriorWindow() {
        SceneGate gate=new SceneGate();
        gate.observe(a,1);
        gate.advance(1);
        java.util.function.BooleanSupplier valid=gate.collected(900);
        gate.submitted(3000);
        assertFalse(valid.getAsBoolean());
        gate.advance(3200);
        assertEquals(21200,gate.deadline());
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
        gate.advance(100);
        java.util.function.BooleanSupplier valid=gate.collected(800);
        gate.observe(new int[]{0,0},3000);
        assertFalse(valid.getAsBoolean());
        assertEquals(0,gate.deadline());
        gate.observe(b,20700);
        gate.advance(20700);
        assertEquals(38700,gate.deadline());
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

    @Test public void placeDirectionsFollowTheResolvedCountry() {
        Estimate a=places.estimate("Germany",.9f,Collections.singletonList("Eiffel Tower"));
        assertTrue(a.speech.contains("northern France"));
        assertTrue(a.speech.contains("Eiffel Tower"));
        Estimate b=places.estimate("Australia",.9f,Collections.singletonList("Perth"));
        assertTrue(b.speech.contains("western Australia"));
        assertTrue(b.detail.contains("western Australia"));
        Estimate c=places.estimate("United Kingdom",.8f,Collections.singletonList("London"));
        assertTrue(c.speech.contains("the southeastern United Kingdom"));
        assertTrue(places.estimate("Japan",1f,Collections.singletonList("Tokyo")).speech.contains("eastern Japan"));
    }

    @Test public void namedCityWinsOverLandscapeGuess() throws Exception {
        Directions directions=new Directions(source,labels);
        Estimate city=places.estimate("France",.9f,Collections.singletonList("Marseille"));
        assertTrue(city.speech.contains("southern France"));
        assertSame(city,directions.scene(city,"France",new float[512],new float[512]));
        Estimate region=regions.resolve(places,new World.Guess("Russia",.9f,null),
                Collections.singletonList("ИРКУТСК"),new float[512],new float[512]);
        assertTrue(region.speech.contains("southeastern Russia"));
        assertTrue(region.speech.contains("Baikal"));
    }

    @Test public void everyLockedCountryHasMatchingTerrainVectors() throws Exception {
        Directions directions=new Directions(source,labels);
        java.util.Set<String> covered=new java.util.HashSet<>();
        try(java.io.DataInputStream data=new java.io.DataInputStream(
                new java.io.BufferedInputStream(source.open("directions.bin")))) {
            for(String row:Vision.lines(source,"directions.tsv")) {
                String[] parts=row.split("[|]");
                String country=parts[0];
                assertTrue(covered.add(country));
                for(int i=1;i<parts.length;i++) {
                    float[] view=new float[512];
                    for(int j=0;j<view.length;j++) view[j]=data.readFloat();
                    Estimate guess=directions.scene(Estimate.country(country,1f),country,view,view);
                    String code=parts[i].split(":")[0];
                    String area=Directions.area(country,code);
                    assertEquals(country,guess.title);
                    assertTrue(area,guess.detail.contains(area));
                    assertTrue(area,guess.speech.contains(area));
                }
            }
            assertEquals(-1,data.read());
        }
        assertTrue(covered.containsAll(labels));
    }

    @Test public void noDirectionFromBlankOrUnsupportedViews() throws Exception {
        Directions directions=new Directions(source,labels);
        float[] blank=new float[512];
        Estimate country=Estimate.country("France",.9f);
        assertSame(country,directions.scene(country,"France",blank,blank));
        Estimate other=Estimate.country("Iceland",.9f);
        assertSame(other,directions.scene(other,"Iceland",blank,blank));
        Estimate menu=places.estimate("France",1f,Collections.singletonList("Next round"));
        assertEquals("",directions.scene(menu,"France",blank,blank).speech);
    }

    @Test public void portraitPhotoAboveCenterUsesActualPhotoPixels() {
        int[] phone=new int[360*800];
        int[] photo=new int[320*180];
        java.util.Arrays.fill(phone,0xff101010);
        for(int y=0;y<180;y++) for(int x=0;x<320;x++) {
            int pixel=0xff007700+(x+y)%256;
            phone[(y+64)*360+x+20]=photo[y*320+x]=pixel;
        }
        Frame visible=new Frame(phone,360,800).content();
        assertEquals(320,visible.width);
        assertEquals(180,visible.height);
        assertArrayEquals(photo,visible.thumbnail(visible.street(),320,180));
        assertArrayEquals(new Frame(photo,320,180).tensor(visible.full(),96,96,true,false),
                visible.tensor(visible.street(),96,96,true,false),0f);
        Frame.Box inset=visible.inset();
        assertEquals(26,inset.left);
        assertEquals(11,inset.top);
        assertEquals(294,inset.right);
        assertEquals(169,inset.bottom);
        assertNull(new Frame(new int[360*800],360,800).content());
    }

    @Test public void manualInvalidationSurvivesReturningToSameAngle() {
        SceneGate gate=new SceneGate();
        gate.observe(a,100);
        java.util.function.BooleanSupplier first=gate.submitted(100);
        gate.observe(a,450);
        assertTrue(first.getAsBoolean());
        gate.observe(b,800);
        gate.observe(a,1150);
        assertFalse(first.getAsBoolean());
        java.util.function.BooleanSupplier next=gate.submitted(1550);
        gate.resetView();
        assertFalse(next.getAsBoolean());
    }

    @Test public void conflictingInsetReducesConfidence() {
        float[] scores={.92f,.08f};
        assertTrue(Vision.needsRecheck(scores));
        Vision.blend(scores,new float[]{.02f,.98f});
        assertArrayEquals(new float[]{.47f,.53f},scores,.00001f);
        assertFalse(Vision.needsRecheck(new float[]{.98f,.02f}));
    }

    @Test public void oppositeTerrainVotesDoNotInventADirection() throws Exception {
        Directions directions=new Directions(source,labels);
        try(java.io.DataInputStream data=new java.io.DataInputStream(
                new java.io.BufferedInputStream(source.open("directions.bin")))) {
            String country=Vision.lines(source,"directions.tsv").get(0).split("[|]")[0];
            float[] one=new float[512],two=new float[512];
            for(float[] v:new float[][]{one,two}) for(int j=0;j<v.length;j++) v[j]=data.readFloat();
            Estimate prior=Estimate.country(country,1f);
            assertSame(prior,directions.scene(prior,country,one,two));
        }
    }

    @Test public void interstateCorridorsDoNotConflictOrMatchPartialNumbers() {
        assertEquals("E",World.corridor(Collections.singletonList("INTERSTATE 95")));
        assertEquals("W",World.corridor(Collections.singletonList("I-5 north")));
        assertNull(World.corridor(Collections.singletonList("I-595")));
        assertNull(World.corridor(Collections.singletonList("I-5 and I-10")));
    }

    @Test public void squarePanoramaHasTwoDifferentViews() {
        Frame panorama=new Frame(new int[512*512],512,512);
        Frame.Box wide=panorama.street(),center=panorama.center();
        assertEquals(512,wide.width());
        assertEquals(384,center.width());
        assertEquals(64,center.left);
        assertEquals(64,center.top);
        assertTrue(center.right<wide.right);
        assertTrue(center.bottom<wide.bottom);
    }

    @Test public void strictSpeechKeepsCountryButDropsSpeculativeTerrain() {
        Estimate guess=new Estimate("Italy","Terrain guess · southern Italy","Possibly southern Italy.");
        Estimate locked=guess.withConfidence("Strong country match · "+guess.detail,true,"Italy");
        assertEquals("Possibly southern Italy.",locked.announcement(false));
        assertEquals("My guess is Italy.",locked.announcement(true));
        Estimate city=places.estimate("France",.98f,Collections.singletonList("Marseille"));
        assertTrue(city.withConfidence(city.detail,true,"France").announcement(true).contains("southern France"));
    }

    @Test public void turnsKeepEarlierEvidenceAndDoNotMoveDeadline() {
        SceneGate gate=new SceneGate();
        gate.observe(a,0);
        gate.advance(0);
        assertTrue(gate.automaticReady(750));
        java.util.function.BooleanSupplier first=gate.collected(750);
        gate.observe(b,2200);
        assertFalse(gate.automaticReady(2600));
        assertTrue(gate.automaticReady(3000));
        gate.collected(3000);
        assertTrue(first.getAsBoolean());
        gate.observe(a,5000);
        assertFalse(gate.automaticReady(6000));
        assertEquals(18000,gate.advance(18000));
        assertTrue(first.getAsBoolean());
        assertTrue(gate.automaticReady(18500));
    }

    @Test public void geographyTableCoversAllProfiles() throws Exception {
        java.util.Set<String> known=new java.util.HashSet<>();
        for(String row:Vision.lines(source,"directions.tsv")) known.add(row.split("[|]")[0]);
        java.util.Map<String,Integer> counts=new java.util.HashMap<>();
        for(String row:Vision.lines(source,"areas.tsv")) {
            String[] f=row.split("\t",-1);
            known.add(f[1]);
            if(!f[2].isEmpty()) counts.put(f[1],counts.getOrDefault(f[1],0)+1);
        }
        for(String row:countries) assertTrue(row,known.contains(row.split("\t")[1]));
        assertEquals(51,(int)counts.get("United States"));
        assertEquals(13,(int)counts.get("Canada"));
        assertEquals(36,(int)counts.get("India"));
        assertEquals(83,(int)counts.get("Russia"));
    }

    @Test public void stateEvidenceOverridesUnrelatedVisualGuess() throws Exception {
        Areas areas=new Areas(source);
        for(String[] test:new String[][]{{"Karnataka","Karnataka","southern India"},
                {"Москва","Moscow","western Russia"},{"Austin TX 78701","Texas","southern United States"},
                {"Ottawa ON K1A 0B1","Ontario","southeastern Canada"},
                {"British Columbia","British Columbia","western Canada"},
                {"Казань","Tatarstan","western Russia"},{"Bengaluru","Karnataka","southern India"},
                {"New York City","New York","northeastern United States"}}) {
            Estimate result=areas.refine(Estimate.country("France",.9f),view(.8f,test[0]));
            assertTrue(result.speech,result.speech.contains(test[1]));
            assertTrue(result.speech,result.speech.contains(test[2]));
        }
    }

    @Test public void roadHintsAreTentativeAndYieldToDistinctiveSigns() {
        World.Guess india=world.combine(local("Japan"),similarity(),Collections.emptyList(),"India");
        assertEquals("India",india.country);
        assertTrue(india.support<.7f);
        World.Guess sign=world.combine(local("Japan"),similarity(),
                Collections.singletonList("www.vegagerdin.is"),"India");
        assertEquals("Iceland",sign.country);
        World.Guess us=world.combine(local("Canada"),similarity(),Collections.emptyList(),"United States");
        assertEquals("United States",us.country);
        assertTrue(us.support<.7f);
    }

    @Test public void noStateFromBarePostalAbbreviation() throws Exception {
        Areas areas=new Areas(source);
        Estimate prior=Estimate.country("France",.8f);
        assertSame(prior,areas.refine(prior,view(.2f,"IN")));
    }

    @Test public void sceneryProducesTentativeSubdivisionsForEachLargeCountry() throws Exception {
        Areas areas=new Areas(source);
        for(String country:new String[]{"United States","Canada","India","Russia"}) {
            float[] vector=new float[512];
            try(java.io.DataInputStream in=new java.io.DataInputStream(
                    new java.io.BufferedInputStream(source.open("areas.bin")))) {
                for(String line:Vision.lines(source,"areas.tsv")) {
                    for(int i=0;i<512;i++) vector[i]=in.readByte()/500f;
                    String[] f=line.split("\t");
                    if(!f[1].equals(country)) continue;
                    Vision.View v=new Vision.View(new float[55],vector,vector,Collections.emptyList());
                    Estimate guess=areas.refine(Estimate.country(country,.2f),v);
                    assertTrue(guess.speech,guess.speech.contains(f[2]));
                    assertTrue(guess.speech,guess.speech.contains(Directions.area(country,f[3])));
                    assertFalse(guess.strong);
                    break;
                }
            }
        }
    }
}

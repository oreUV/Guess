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
    @BeforeClass public static void data() throws Exception {
        File assets = new File("src/main/assets");
        places = new Gazetteer(name -> new FileInputStream(new File(assets,name)));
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
}

package morphotracer;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.*;

public class ExamplesTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    String home;

    @Before
    public void fakeHome() {
        home = System.getProperty("user.home");
        System.setProperty("user.home", tmp.getRoot().getPath());
    }

    @After
    public void realHome() {
        System.setProperty("user.home", home);
    }

    @Test
    public void anEditedExampleIsKeptAtTheNextStart() throws Exception {
        MorphoTracer_.writeExamples();
        File f = new File(MorphoTracer_.setupsDir(), "guppy_male_example.json");
        Setup s = Setup.load(f);
        s.items.remove(s.item("iridescent"));
        s.items.add(new Item("fin_angle", Item.Type.ANGLE, false, ""));
        s.save(f);                                                   // what Edit... > Save setup does
        MorphoTracer_.writeExamples();                               // next start of the plugin
        Setup back = Setup.load(f);
        assertNull(back.item("iridescent"));
        assertNotNull(back.item("fin_angle"));
    }

    @Test
    public void anUntouchedOldExampleIsUpdated() throws Exception {
        File dir = MorphoTracer_.setupsDir();
        dir.mkdirs();
        File f = new File(dir, "measures_only_example.json");
        java.nio.file.Files.write(f.toPath(), "{\"example_version\": 1, \"name\": \"measures_only_example\", \"items\": []}".getBytes("UTF-8"));
        MorphoTracer_.writeExamples();
        assertFalse(Setup.load(f).items.isEmpty());
    }
}

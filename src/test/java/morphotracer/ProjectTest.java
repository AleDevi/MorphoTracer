package morphotracer;

import ij.gui.Roi;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class ProjectTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    static void photo(File dir, String name) throws Exception {
        dir.mkdirs();
        new File(dir, name).createNewFile();
    }

    @Test
    public void severalPhotoFoldersOneResultsFolder() throws Exception {
        File base = tmp.newFolder("tank1");
        photo(base, "a.jpg");
        photo(new File(base, "day2"), "b.JPG");
        photo(new File(base, "results_test"), "not_a_photo.png");
        File other = tmp.newFolder("elsewhere", "tank2");
        photo(other, "c.tif");
        photo(new File(other, "day1"), "d.png");
        File same = tmp.newFolder("x", "tank2");                         // same name: label made unique
        photo(same, "e.jpg");

        File dir = Project.defaultDir(base, "test");
        Project p = Project.open(dir, base, "test");
        assertEquals("tank2", p.add(other).label);
        Project.Source s3 = p.add(same);
        assertEquals("tank2_2", s3.label);
        p.save();

        Project q = Project.open(dir, null, "x");
        assertEquals("test", q.setupName);
        assertEquals(3, q.sources.size());
        q.list();
        assertEquals(5, q.photos.size());
        assertEquals(".", q.folderOf(new File(base, "a.jpg")));
        assertEquals("day2", q.folderOf(new File(new File(base, "day2"), "b.JPG")));
        assertEquals("tank2", q.folderOf(new File(other, "c.tif")));
        assertEquals("tank2/day1", q.folderOf(new File(new File(other, "day1"), "d.png")));
        assertEquals("tank2_2", q.folderOf(new File(same, "e.jpg")));
        assertTrue(q.missing.isEmpty());
    }

    @Test
    public void resultsOutsideThePhotoFolderAndMissingFolders() throws Exception {
        File base = tmp.newFolder("photos");
        photo(base, "a.jpg");
        File out = new File(tmp.getRoot(), "my results");
        Project p = Project.open(out, base, "test");
        p.add(new File(tmp.getRoot(), "gone"));
        p.save();
        assertTrue(Project.isResults(out));
        assertEquals("test", Project.setupOf(out));
        Project q = Project.open(out, null, "test");
        q.list();
        assertEquals(1, q.photos.size());
        assertEquals(1, q.missing.size());
    }

    @Test
    public void resultsOfVersion03OpenWithTheirParentAsBase() throws Exception {
        File base = tmp.newFolder("old");
        File dir = new File(base, "results_test");
        dir.mkdirs();
        new File(dir, "morphology.csv").createNewFile();
        Project p = Project.open(dir, null, "test");
        assertEquals(base.getAbsoluteFile(), p.base());
        assertEquals(1, p.sources.size());
    }

    @Test
    public void subfolderNameIsNotReusedAsLabel() throws Exception {
        File base = tmp.newFolder("b");
        new File(base, "tank9").mkdirs();
        Project p = Project.open(Project.defaultDir(base, "t"), base, "t");
        assertEquals("tank9_2", p.add(tmp.newFolder("z", "tank9")).label);
    }

    @Test
    public void importOldResultsWithLabel() throws Exception {
        Setup s = CoreTest.setup(Setup.Purpose.BOTH);
        File oldDir = tmp.newFolder("tank2", "results_test");
        Store old = new Store(oldDir, s);
        List<Roi> rois = CoreTest.fish();
        Measures m = Measures.compute(s, rois, 10.0, 700, 400, Arrays.asList("orange", "black"));
        Map<String, String> row = Panel.row(s, "IMG_1.JPG", "day1", "M1", 700, 400,
                new Scale(10.0, Scale.SHARED, "IMG_1.JPG", 10), m, true, "", "");
        old.save("day1/IMG_1.JPG", row, m, rois, 700, 400);
        Map<String, String> row2 = Panel.row(s, "IMG_2.JPG", ".", "M2", 700, 400,
                new Scale(10.0, Scale.SHARED, "IMG_2.JPG", 10), m, true, "", "");
        old.save("IMG_2.JPG", row2, m, rois, 700, 400);

        File dir = tmp.newFolder("project");
        Store st = new Store(dir, s);
        assertEquals(2, st.importFrom(new Store(oldDir, s), "tank2"));
        assertEquals(0, st.importFrom(new Store(oldDir, s), "tank2"));   // already there: kept, not doubled

        Store again = new Store(dir, s);
        assertEquals("tank2/day1", again.row("tank2/day1/IMG_1.JPG").get("folder"));
        assertEquals("M2", again.row("tank2/IMG_2.JPG").get("fish_id"));
        assertEquals(4, again.points.size());
        for (Map<String, String> p : again.points)
            assertTrue(p.get("folder").startsWith("tank2"));
        assertEquals(rois.size(), Store.readRois(again.roiFile("tank2/day1/IMG_1.JPG")).size());
        assertTrue(new File(dir, "masks/tank2__day1__IMG_1_colours.png").exists());
        assertTrue(new File(oldDir, "morphology.csv").exists());          // the old folder is left as it was
    }

    @Test
    public void pastedPathsLoseTheirQuotes() {
        assertEquals("C:\\Users\\me\\photos", FolderDialog.clean("  \"C:\\Users\\me\\photos\" "));
        assertEquals("/data/photos", FolderDialog.clean("/data/photos"));
    }
}

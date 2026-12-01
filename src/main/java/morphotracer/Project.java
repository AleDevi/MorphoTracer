package morphotracer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A project = one results folder and the photo folders it measures. The first photo folder is the base: its
 *  photos keep the folder column they always had ("." or the subfolder). Photos of the other folders get the
 *  folder's label in front ("photos_2019/tank3"). The list is kept in project.json inside the results folder,
 *  so one morphology.csv holds the fish of every folder. */
public class Project {

    public static final String FILE = "project.json";
    static final String[] IMAGES = {".jpg", ".jpeg", ".png", ".tif", ".tiff", ".bmp"};

    /** One photo folder of the project; label "" for the base folder. */
    public static class Source {
        public final File path;
        public final String label;

        Source(File path, String label) {
            this.path = path;
            this.label = label;
        }
    }

    public final File dir;
    public String setupName;
    public final List<Source> sources = new ArrayList<Source>();
    /** Photos of all folders, folder by folder, and the folder column of each. */
    public final List<File> photos = new ArrayList<File>();
    final Map<File, String> folders = new LinkedHashMap<File, String>();
    /** Photo folders that are not reachable now (a disconnected drive, a renamed folder). */
    public final List<File> missing = new ArrayList<File>();

    Project(File dir, String setupName) {
        this.dir = dir;
        this.setupName = setupName;
    }

    /** The default results folder of a setup: inside the base photo folder, as in MorphoTracer 0.1-0.3. */
    public static File defaultDir(File base, String setupName) {
        return new File(base, "results_" + setupName);
    }

    /** Open the project kept in a results folder; a results folder made before 0.4 (no project.json) gets its
     *  parent as base. A folder with no results yet starts a new project on the given base. */
    @SuppressWarnings("unchecked")
    public static Project open(File dir, File base, String setupName) throws IOException {
        Project p = new Project(dir, setupName);
        File f = new File(dir, FILE);
        if (f.exists()) {
            Object o = Json.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (!(o instanceof Map))
                throw new IOException(f.getPath() + " is not a MorphoTracer project.");
            Map<String, Object> m = (Map<String, Object>) o;
            p.setupName = Json.str(m, "setup", setupName);
            Object fs = m.get("folders");
            if (fs instanceof List)
                for (Object x : (List<Object>) fs)
                    if (x instanceof Map) {
                        String path = Json.str((Map<String, Object>) x, "path", "");
                        String label = Json.str((Map<String, Object>) x, "label", "");
                        if (!path.isEmpty())
                            p.sources.add(new Source(new File(path), p.sources.isEmpty() ? "" : cleanLabel(label)));
                    }
        }
        if (p.sources.isEmpty()) {
            File b = base != null ? base : dir.getParentFile();
            if (b == null)
                throw new IOException("Choose a photo folder first.");
            p.sources.add(new Source(b.getAbsoluteFile(), ""));
        }
        return p;
    }

    /** Is there a project or results in this folder? */
    public static boolean isResults(File dir) {
        return new File(dir, FILE).exists() || new File(dir, "morphology.csv").exists();
    }

    /** The setup a results folder was made with (project.json, else setup.json), or null. */
    @SuppressWarnings("unchecked")
    public static String setupOf(File dir) {
        for (String name : new String[] {FILE, "setup.json"}) {
            File f = new File(dir, name);
            if (!f.exists())
                continue;
            try {
                Object o = Json.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                if (o instanceof Map) {
                    String s = Json.str((Map<String, Object>) o, name.equals(FILE) ? "setup" : "name", "");
                    if (!s.isEmpty())
                        return s;
                }
            } catch (Exception e) {
                // fall through to the next file
            }
        }
        return null;
    }

    public File base() {
        return sources.get(0).path;
    }

    public boolean has(File folder) {
        File a = folder.getAbsoluteFile();
        for (Source s : sources)
            if (s.path.getAbsoluteFile().equals(a))
                return true;
        return false;
    }

    /** Add a photo folder; its label is its name, made unique. */
    public Source add(File folder) {
        String base = cleanLabel(folder.getName());
        if (base.isEmpty())
            base = "folder";
        String label = base;
        int n = 2;
        while (labelTaken(label))
            label = base + "_" + n++;
        Source s = new Source(folder.getAbsoluteFile(), label);
        sources.add(s);
        return s;
    }

    private boolean labelTaken(String label) {
        for (Source s : sources)
            if (s.label.equalsIgnoreCase(label))
                return true;
        // a subfolder of the base with that name would give the same folder column
        return new File(base(), label).isDirectory();
    }

    static String cleanLabel(String s) {
        return s == null ? "" : s.replaceAll("[^A-Za-z0-9_-]", "_");
    }

    public void save() throws IOException {
        dir.mkdirs();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("setup", setupName);
        List<Object> fs = new ArrayList<Object>();
        for (Source s : sources) {
            Map<String, Object> x = new LinkedHashMap<String, Object>();
            x.put("path", s.path.getPath());
            x.put("label", s.label);
            fs.add(x);
        }
        m.put("folders", fs);
        m.put("version", MorphoTracer_.VERSION);
        File f = new File(dir, FILE);
        File tmp = new File(f.getPath() + ".tmp");
        Files.write(tmp.toPath(), Json.write(m).getBytes(StandardCharsets.UTF_8));
        Store.replace(tmp, f);
    }

    /** List the photos of every folder (subfolders included, results folders left out). */
    public void list() {
        photos.clear();
        folders.clear();
        missing.clear();
        for (Source s : sources) {
            if (!s.path.isDirectory()) {
                missing.add(s.path);
                continue;
            }
            List<File> fs = new ArrayList<File>();
            collect(s.path, fs, 0);
            java.util.Collections.sort(fs);
            for (File f : fs) {
                photos.add(f);
                folders.put(f, folderColumn(s, f));
            }
        }
    }

    /** The folder column of a photo: path below its photo folder, with the folder's label in front. */
    static String folderColumn(Source s, File photo) {
        String rel = s.path.toURI().relativize(photo.getParentFile().toURI()).getPath();
        if (rel.endsWith("/"))
            rel = rel.substring(0, rel.length() - 1);
        if (s.label.isEmpty())
            return rel.isEmpty() ? "." : rel;
        return rel.isEmpty() ? s.label : s.label + "/" + rel;
    }

    public String folderOf(File photo) {
        String f = folders.get(photo);
        return f == null ? "." : f;
    }

    private void collect(File d, List<File> out, int depth) {
        File[] fs = d.listFiles();
        if (fs == null || depth > 6)
            return;
        for (File f : fs) {
            if (f.isDirectory()) {
                if (!f.getName().startsWith(".") && !f.getName().startsWith("results_")
                        && !f.getAbsoluteFile().equals(dir.getAbsoluteFile()) && !isResults(f))
                    collect(f, out, depth + 1);
            } else {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (n.startsWith("."))
                    continue;
                for (String e : IMAGES)
                    if (n.endsWith(e))
                        out.add(f);
            }
        }
    }
}

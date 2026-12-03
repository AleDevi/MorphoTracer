package morphotracer;

import ij.IJ;
import ij.ImagePlus;
import ij.Prefs;
import ij.gui.ImageCanvas;
import ij.gui.ImageWindow;
import ij.gui.Line;
import ij.gui.Overlay;
import ij.gui.PointRoi;
import ij.gui.Roi;
import ij.gui.Toolbar;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The MorphoTracer window: pick a setup and a photo folder, then for each photo set the scale, mark every item,
 *  and Save fish. Keys on the photo: A add the selection, N skip a point, S / Shift+S scale, 1-9 pick an item. */
public class Panel extends JFrame {

    static Panel instance;

    Setup setup;
    Store store;
    Project project;
    List<File> photos = new ArrayList<File>();
    int index = -1;
    ImagePlus imp;
    int origW, origH;
    ij.process.ImageProcessor origIp;
    View view = View.NONE;
    final javax.swing.JCheckBox viewForNext = new javax.swing.JCheckBox("also for the next photos of this folder", true);
    final JLabel viewLabel = new JLabel("as taken");
    final Map<String, View> folderViews = new java.util.HashMap<String, View>();
    List<Roi> rois = new ArrayList<Roi>();
    List<String> done = new ArrayList<String>();
    Scale scale = Scale.toSet();
    boolean dirty;
    boolean updating;

    final JComboBox<String> setups = new JComboBox<String>();
    final JLabel folderLabel = new JLabel("No photo folder yet");
    final JLabel resultsLabel = new JLabel(" ");
    final JComboBox<String> photoBox = new JComboBox<String>();
    final JTextField fishId = new JTextField(10);
    final JLabel scaleLabel = new JLabel(" ");
    final DefaultListModel<String> itemModel = new DefaultListModel<String>();
    final JList<String> itemList = new JList<String>(itemModel);
    final JLabel hint = new JLabel(" ");
    final JTextField notes = new JTextField(24);
    final JButton doneButton = new JButton("All spots done [D]");
    final javax.swing.JCheckBox fillAreas = new javax.swing.JCheckBox("Fill areas with their colour",
            Prefs.get("morphotracer.fill_areas", true));
    final MouseAdapter pointClick = new MouseAdapter() {
        @Override
        public void mouseReleased(MouseEvent e) {
            Item it = selected();
            if (it != null && it.type == Item.Type.POINT && imp != null && imp.getRoi() instanceof PointRoi
                    && Toolbar.getToolId() == Toolbar.POINT)
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        add();
                    }
                });
        }
    };
    final KeyEventDispatcher keys = new KeyEventDispatcher() {
        public boolean dispatchKeyEvent(KeyEvent e) {
            return key(e);
        }
    };

    Panel() throws IOException {
        super("MorphoTracer " + MorphoTracer_.VERSION);
        MorphoTracer_.writeExamples();
        build();
        loadSetupNames(Prefs.get("morphotracer.setup", MorphoTracer_.EXAMPLES[0]));
        reopenLastFolder();
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keys);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                close();
            }
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        pack();
        setLocation(20, 80);
    }

    private void build() {
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(row(new JLabel("Setup:"), setups, button("Edit...", new Runnable() {
            public void run() {
                editSetup(false);
            }
        }), button("New...", new Runnable() {
            public void run() {
                editSetup(true);
            }
        })));
        top.add(row(button("Photo folder...", new Runnable() {
            public void run() {
                choosePhotos();
            }
        }), button("Add photo folder...", new Runnable() {
            public void run() {
                addFolder();
            }
        }), button("Open results...", new Runnable() {
            public void run() {
                openResults();
            }
        })));
        top.add(row(folderLabel));
        top.add(row(resultsLabel));
        top.add(row(button("< Prev", new Runnable() {
            public void run() {
                go(index - 1);
            }
        }), photoBox, button("Next >", new Runnable() {
            public void run() {
                go(index + 1);
            }
        })));
        top.add(row(new JLabel("Fish id:"), fishId));
        top.add(row(new JLabel("View:"), viewLabel, button("Rotate left", new Runnable() {
            public void run() {
                setView(view.turnLeft());
            }
        }), button("Rotate right", new Runnable() {
            public void run() {
                setView(view.turnRight());
            }
        }), button("Mirror", new Runnable() {
            public void run() {
                setView(view.flip());
            }
        }), viewForNext));
        top.add(row(new JLabel("Scale:"), scaleLabel));
        top.add(row(button("Draw scale [S]", new Runnable() {
            public void run() {
                drawScale(false);
            }
        }), button("...for next photos too [Shift+S]", new Runnable() {
            public void run() {
                drawScale(true);
            }
        }), button("No scale possible", new Runnable() {
            public void run() {
                noScale();
            }
        })));

        itemList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        itemList.setCellRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean focus) {
                super.getListCellRendererComponent(l, v, i, sel, focus);
                if (setup != null && i >= 0 && i < setup.items.size())
                    setIcon(new SetupDialog.Swatch(parse(setup.items.get(i).colour)));
                return this;
            }
        });
        itemList.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        itemList.setVisibleRowCount(16);
        itemList.addListSelectionListener(new javax.swing.event.ListSelectionListener() {
            public void valueChanged(javax.swing.event.ListSelectionEvent e) {
                if (!e.getValueIsAdjusting() && !updating)
                    selectTool();
            }
        });
        JPanel middle = new JPanel(new BorderLayout());
        middle.setBorder(BorderFactory.createTitledBorder("Items: [x] done, [!] required, [ ] optional (click one, or press 1-9)"));
        middle.add(new JScrollPane(itemList), BorderLayout.CENTER);
        hint.setForeground(new Color(0, 90, 160));
        JPanel actions = new JPanel();
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
        actions.add(row(hint));
        actions.add(row(toolLabel, tool("Line", "line"), tool("Segmented line", "polyline"),
                tool("Polygon", "polygon"), tool("Freehand", "freehand"), tool("Point", "point"),
                tool("Multi-point", "multipoint"), tool("Angle", "angle")));
        actions.add(row(button("Add selection [A]", new Runnable() {
            public void run() {
                add();
            }
        }), button("Remove last [R]", new Runnable() {
            public void run() {
                removeLast();
            }
        }), doneButton, button("Skip point [N]", new Runnable() {
            public void run() {
                skip();
            }
        })));
        fillAreas.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                Prefs.set("morphotracer.fill_areas", fillAreas.isSelected());
                drawOverlay();
            }
        });
        actions.add(row(fillAreas));
        doneButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                toggleDone();
            }
        });
        middle.add(actions, BorderLayout.SOUTH);

        JPanel bottom = new JPanel();
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.add(row(new JLabel("Notes:"), notes));
        JButton save = button("Save fish [F]", new Runnable() {
            public void run() {
                save();
            }
        });
        save.setFont(save.getFont().deriveFont(Font.BOLD));
        bottom.add(row(save, button("Next photo without saving", new Runnable() {
            public void run() {
                go(index + 1);
            }
        })));

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(top, BorderLayout.NORTH);
        getContentPane().add(middle, BorderLayout.CENTER);
        getContentPane().add(bottom, BorderLayout.SOUTH);

        setups.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (!updating && setups.getSelectedItem() != null)
                    useSetup((String) setups.getSelectedItem());
            }
        });
        photoBox.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (!updating && photoBox.getSelectedIndex() >= 0 && photoBox.getSelectedIndex() != index)
                    go(photoBox.getSelectedIndex());
            }
        });
        photoBox.setPrototypeDisplayValue("[x] some_folder/IMG_0000_long_name.JPG");
        fishId.getDocument().addDocumentListener(new Changed());
        notes.getDocument().addDocumentListener(new Changed());
    }

    class Changed implements javax.swing.event.DocumentListener {
        public void insertUpdate(javax.swing.event.DocumentEvent e) {
            if (!updating)
                dirty = true;
        }

        public void removeUpdate(javax.swing.event.DocumentEvent e) {
            insertUpdate(e);
        }

        public void changedUpdate(javax.swing.event.DocumentEvent e) {
        }
    }

    static JPanel row(java.awt.Component... cs) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        for (java.awt.Component c : cs)
            p.add(c);
        return p;
    }

    final JLabel toolLabel = new JLabel("Tool:");
    final Map<String, JButton> tools = new LinkedHashMap<String, JButton>();

    /** A tool button; only the tools that fit the selected item are enabled. */
    JButton tool(String text, final String name) {
        JButton b = button(text, new Runnable() {
            public void run() {
                IJ.setTool(name);
            }
        });
        b.setMargin(new java.awt.Insets(1, 4, 1, 4));
        tools.put(name, b);
        return b;
    }

    static JButton button(String text, final Runnable r) {
        JButton b = new JButton(text);
        b.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                r.run();
            }
        });
        return b;
    }

    // ---- setups and folders

    void loadSetupNames(String select) {
        updating = true;
        setups.removeAllItems();
        File[] fs = MorphoTracer_.setupsDir().listFiles();
        List<String> names = new ArrayList<String>();
        if (fs != null)
            for (File f : fs)
                if (f.getName().endsWith(".json"))
                    names.add(f.getName().substring(0, f.getName().length() - 5));
        java.util.Collections.sort(names);
        for (String n : names)
            setups.addItem(n);
        updating = false;
        if (names.contains(select))
            setups.setSelectedItem(select);
        if (setups.getSelectedItem() != null)
            useSetup((String) setups.getSelectedItem());
    }

    void useSetup(String name) {
        if (setup != null && name.equals(setup.name) && store != null)
            return;
        if (!askSave())
            return;
        try {
            setup = Setup.load(new File(MorphoTracer_.setupsDir(), name + ".json"));
            Prefs.set("morphotracer.setup", name);
            openStore();
        } catch (Exception e) {
            error("Could not read the setup " + name + ": " + e.getMessage());
        }
    }

    void editSetup(boolean fresh) {
        if (!askSave())
            return;
        Setup s = fresh || setup == null ? new Setup() : setup.copy();
        Setup out = SetupDialog.edit(this, s, fresh);
        if (out == null)
            return;
        setup = null;
        store = null;
        loadSetupNames(out.name);
    }

    /** A new project: its base photo folder and where the results go (by default inside the photo folder). */
    void choosePhotos() {
        if (setup == null) {
            error("Choose or make a setup first.");
            return;
        }
        if (!askSave())
            return;
        List<String> recent = FolderDialog.recent();
        File[] r = FolderDialog.ask(this, "Photo folder",
                "Folder with the photos (subfolders included). It is the base of the project:\n"
                        + "add more photo folders later with <b>Add photo folder...</b>",
                new String[] {"Photo folder:", "Results folder:"},
                new String[] {recent.isEmpty() ? "" : recent.get(0), ""}, new boolean[] {true, false},
                "results_" + setup.name);
        if (r == null)
            return;
        openProject(r[1], r[0]);
    }

    /** Open the results of an earlier session (a results_... folder, or any folder holding a project). */
    void openResults() {
        if (!askSave())
            return;
        File[] r = FolderDialog.ask(this, "Open results",
                "Results folder of a project (the folder holding <i>morphology.csv</i>, e.g. results_guppy_male_example)",
                new String[] {"Results folder:"}, new String[] {project == null ? "" : project.dir.getPath()},
                new boolean[] {true}, null);
        if (r == null)
            return;
        if (!Project.isResults(r[0])) {
            error("No MorphoTracer results in\n" + r[0].getPath());
            return;
        }
        openProject(r[0], null);
    }

    /** Add a photo folder to the open project; its fish go into the same results. */
    void addFolder() {
        if (project == null || store == null) {
            error("Choose the first photo folder with Photo folder... first.");
            return;
        }
        if (!askSave())
            return;
        File[] r = FolderDialog.ask(this, "Add photo folder",
                "Another folder with photos for this project (subfolders included).\nResults: " + project.dir.getPath(),
                new String[] {"Photo folder:"}, new String[] {""}, new boolean[] {true}, null);
        if (r == null)
            return;
        File f = r[0];
        if (project.has(f)) {
            error("This folder is already in the project.");
            return;
        }
        for (Project.Source s : project.sources)
            if (inside(f, s.path) || inside(s.path, f)) {
                error("This folder is inside another folder of the project (or holds one):\n" + s.path.getPath()
                        + "\nSubfolders are already included.");
                return;
            }
        Project.Source src = project.add(f);
        try {
            project.save();
            importOld(src);
        } catch (IOException e) {
            error("Could not add the folder: " + e.getMessage());
        }
        openStore();
    }

    static boolean inside(File a, File b) {
        String pa = a.getAbsolutePath() + File.separator, pb = b.getAbsolutePath() + File.separator;
        return pa.startsWith(pb);
    }

    /** A photo folder measured before with this setup has its own results_<setup>: offer to copy them in. */
    void importOld(Project.Source src) throws IOException {
        File old = Project.defaultDir(src.path, setup.name);
        if (!new File(old, "morphology.csv").exists() || old.getAbsoluteFile().equals(project.dir.getAbsoluteFile()))
            return;
        int a = JOptionPane.showConfirmDialog(this, "This folder already has results of the setup " + setup.name
                + ":\n" + old.getPath() + "\n\nCopy its fish into the project? (The old folder is not changed.)",
                "MorphoTracer", JOptionPane.YES_NO_OPTION);
        if (a != JOptionPane.YES_OPTION)
            return;
        int n = store.importFrom(new Store(old, setup), src.label);
        IJ.showStatus("MorphoTracer: " + n + " fish copied into the project");
    }

    /** Open (or start) the project kept in a results folder and pick its setup. */
    void openProject(File dir, File base) {
        String s = Project.setupOf(dir);
        if (s == null && setup == null) {
            error("Choose or make a setup first.");
            return;
        }
        if (s != null && setup != null && !s.equals(setup.name) && !installSetup(dir, s))
            return;
        try {
            Project p = Project.open(dir, Project.isResults(dir) && !new File(dir, Project.FILE).exists() ? null : base,
                    s != null ? s : setup.name);
            if (base != null && !p.has(base) && Project.isResults(dir))
                p.add(base);
            boolean fresh = !Project.isResults(dir);
            project = p;
            if (s != null && setup != null && !s.equals(setup.name)) {
                loadSetupNames(s);
            } else {
                openStore();
            }
            if (fresh && store != null && !project.dir.equals(Project.defaultDir(project.base(), setup.name).getAbsoluteFile())) {
                importOld(project.sources.get(0));
                openStore();
            }
        } catch (IOException e) {
            error("Could not open the project: " + e.getMessage());
        }
    }

    /** Make the setup of a results folder available (copied from its setup.json if this PC does not have it). */
    boolean installSetup(File dir, String name) {
        File mine = new File(MorphoTracer_.setupsDir(), name + ".json");
        if (mine.exists())
            return true;
        File theirs = new File(dir, "setup.json");
        if (!theirs.exists()) {
            error("These results were made with the setup " + name + ", which is not on this computer.");
            return false;
        }
        try {
            Setup.load(theirs).save(mine);
            return true;
        } catch (Exception e) {
            error("Could not read the setup of these results: " + e.getMessage());
            return false;
        }
    }

    /** Start where the last session stopped: the last project (or photo folder of 0.3), at its first photo not done. */
    void reopenLastFolder() {
        String last = Prefs.get("morphotracer.project", "");
        File dir = last.isEmpty() ? null : new File(last);
        if (dir == null || !Project.isResults(dir)) {
            String photos = Prefs.get("morphotracer.photos", "");
            if (photos.isEmpty() || !new File(photos).isDirectory() || setup == null)
                return;
            openProject(Project.defaultDir(new File(photos), setup.name), new File(photos));
            return;
        }
        openProject(dir, null);
    }

    /** Results of this setup for the open project. Another setup on the same photos gets its own results folder
     *  in the base photo folder (results_<setup>), with the same photo folders. */
    void openStore() {
        if (setup == null || project == null) {
            refreshAll();
            return;
        }
        try {
            if (!setup.name.equals(project.setupName)) {
                File d = Project.defaultDir(project.base(), setup.name);
                Project p = Project.open(d, project.base(), setup.name);
                if (!new File(d, Project.FILE).exists())
                    for (Project.Source src : project.sources)
                        if (!p.has(src.path))
                            p.add(src.path);
                project = p;
            }
            store = new Store(project.dir, setup);
            completeNow.clear();
        } catch (IOException e) {
            error("Could not read the results: " + e.getMessage());
            return;
        }
        project.list();
        photos = project.photos;
        Prefs.set("morphotracer.project", project.dir.getPath());
        Prefs.set("morphotracer.photos", project.base().getPath());
        resultsLabel.setText("Results: " + store.dir.getPath());
        if (!project.missing.isEmpty())
            error("These photo folders of the project cannot be found now (their photos are left out):\n"
                    + join(paths(project.missing), "\n"));
        int first = 0;
        for (int k = 0; k < photos.size(); k++)
            if (!complete(keyOf(k))) {
                first = k;
                break;
            }
        index = -1;
        if (photos.isEmpty()) {
            refreshAll();
            error("No photos (jpg, png, tif, bmp) in " + project.base().getPath());
        } else
            go(first);
    }

    static List<String> paths(List<File> fs) {
        List<String> out = new ArrayList<String>();
        for (File f : fs)
            out.add(f.getPath());
        return out;
    }

    /** Colour classes confirmed "all spots done" in a saved row. */
    static List<String> doneIn(Setup s, Map<String, String> row) {
        List<String> out = new ArrayList<String>();
        for (Item it : s.items(Item.Type.COLOUR))
            if (row != null && ("TRUE".equals(row.get(it.name + "_complete"))
                    || row.get(it.name + "_complete") == null && row.get(it.name + "_n") != null
                    && !Csv.NA.equals(row.get(it.name + "_n"))))
                out.add(it.name);
        return out;
    }

    /** Photo key -> complete with the setup as it is now (cleared when the results or the setup change). */
    final Map<String, Boolean> completeNow = new java.util.HashMap<String, Boolean>();

    /** Saved as complete AND nothing required by the current setup is missing: a fish saved before a required item
     *  was added to the setup counts as not complete ([~]) until that item is marked. */
    boolean complete(String key) {
        Map<String, String> row = store == null ? null : store.row(key);
        if (row == null || !"TRUE".equals(row.get("complete")))
            return false;
        Boolean c = completeNow.get(key);
        if (c == null) {
            c = stillComplete(setup, row, store.roiFile(key));
            completeNow.put(key, c);
        }
        return c;
    }

    static boolean stillComplete(Setup s, Map<String, String> row, File rois) {
        try {
            List<Roi> r = Store.readRois(rois);
            List<String> d = doneIn(s, row);
            Double w = Csv.parseNum(row.get("image_width")), h = Csv.parseNum(row.get("image_height"));
            Measures m = Measures.compute(s, r, null, w == null ? 0 : w.intValue(), h == null ? 0 : h.intValue(), d);
            return Measures.missing(s, r, d, m).isEmpty();
        } catch (Exception e) {
            return true;                                              // unreadable marks: trust what was saved
        }
    }

    String folderOf(File f) {
        return project == null ? "." : project.folderOf(f);
    }

    String keyOf(int k) {
        File f = photos.get(k);
        return Store.key(folderOf(f), f.getName());
    }

    Map<String, String> rowOf(int k) {
        return store == null ? null : store.row(keyOf(k));
    }

    // ---- photos

    void go(int k) {
        if (store == null || photos.isEmpty() || k < 0 || k >= photos.size()) {
            refreshPhotoBox();
            return;
        }
        if (k != index && !askSave()) {
            refreshPhotoBox();
            return;
        }
        File f = photos.get(k);
        ImagePlus next = IJ.openImage(f.getPath());
        if (next == null) {
            error("Could not open " + f.getName());
            return;
        }
        index = k;
        origW = next.getWidth();
        origH = next.getHeight();
        origIp = next.getProcessor();
        String key = keyOf(k);
        Map<String, String> saved = store.row(key);
        if (saved != null && saved.get("view") != null)
            view = View.parse(saved.get("view"));
        else if (folderViews.containsKey(folderOf(f)))
            view = folderViews.get(folderOf(f));
        else
            view = store.lastView(folderOf(f));
        show(f.getName());
        try {
            rois = Store.readRois(store.roiFile(key));
        } catch (IOException e) {
            rois = new ArrayList<Roi>();
            error("Could not read the saved marks of this photo: " + e.getMessage());
        }
        Map<String, String> row = store.row(key);
        done = doneIn(setup, row);
        scale = Scale.forPhoto(setup, store, key, folderOf(f), rois);
        updating = true;
        String id = row == null || Csv.NA.equals(row.get("fish_id")) ? setup.idFromFile(f.getName()) : row.get("fish_id");
        fishId.setText(id == null ? "" : id.replaceFirst("^'", ""));
        String n = row == null || row.get("notes") == null || Csv.NA.equals(row.get("notes")) ? "" : row.get("notes");
        notes.setText(n.replaceFirst("^'", ""));
        updating = false;
        dirty = false;
        refreshAll();
        selectFirstMissing();
        if (!scale.set())
            hint("Scale first: draw a line over a known length (line tool), then press S.");
        IJ.setTool(scale.set() ? Toolbar.POINT : Toolbar.LINE);
    }

    /** Show the photo as the view says (the original is kept for the marks). */
    void show(String title) {
        java.awt.Point at = imp != null && imp.getWindow() != null ? imp.getWindow().getLocation() : null;
        if (imp != null) {
            imp.changes = false;
            imp.close();
        }
        imp = new ImagePlus(title, view.apply(origIp));
        imp.show();
        ImageWindow win = imp.getWindow();
        if (win != null) {
            if (at != null)
                win.setLocation(at);
            ImageCanvas c = win.getCanvas();
            c.addMouseListener(pointClick);
        }
        viewLabel.setText(view.describe());
    }

    void setView(View v) {
        if (imp == null)
            return;
        view = v;
        File f = photos.get(index);
        if (viewForNext.isSelected())
            folderViews.put(folderOf(f), v);
        dirty = true;
        show(f.getName());
        drawOverlay();
    }

    boolean askSave() {
        if (!dirty || imp == null)
            return true;
        int a = JOptionPane.showConfirmDialog(this, "Save this fish before leaving it?", "MorphoTracer",
                JOptionPane.YES_NO_CANCEL_OPTION);
        if (a == JOptionPane.CANCEL_OPTION || a == JOptionPane.CLOSED_OPTION)
            return false;
        if (a == JOptionPane.YES_OPTION)
            return save(false);
        dirty = false;
        return true;
    }

    // ---- items

    Item selected() {
        int i = itemList.getSelectedIndex();
        return setup == null || i < 0 || i >= setup.items.size() ? null : setup.items.get(i);
    }

    boolean has(Item it, Measures m) {
        switch (it.type) {
            case LENGTH_FROM_POINTS: return m.xy.containsKey(it.from) && m.xy.containsKey(it.to);
            case COLOUR: return done.contains(it.name);
            default: return !Measures.of(rois, it.name).isEmpty();
        }
    }

    void selectFirstMissing() {
        if (setup == null)
            return;
        Measures m = measures();
        for (int k = 0; k < setup.items.size(); k++) {
            Item it = setup.items.get(k);
            if (it.drawn() && !has(it, m)) {
                itemList.setSelectedIndex(k);
                return;
            }
        }
        itemList.setSelectedIndex(0);
    }

    /** Next item to do after the selected one (points go on by themselves). */
    void selectNext() {
        int i = itemList.getSelectedIndex();
        Measures m = measures();
        for (int k = i + 1; k < setup.items.size(); k++) {
            Item it = setup.items.get(k);
            if (it.drawn() && !has(it, m)) {
                itemList.setSelectedIndex(k);
                return;
            }
        }
        hint("Everything after this item is done: check the list, then Save fish.");
        drawOverlay();
    }

    void selectTool() {
        Item it = selected();
        if (it == null)
            return;
        doneButton.setEnabled(it.type == Item.Type.COLOUR);
        List<String> ok = Measures.tools(it.type);
        for (Map.Entry<String, JButton> e : tools.entrySet())
            e.getValue().setEnabled(ok.contains(e.getKey()));
        toolLabel.setText("Tools for " + it.name + ":");
        doneButton.setText(done.contains(it.name) ? "Not all spots done [D]" : "All spots done [D]");
        String chosen = it.toolName();
        for (Map.Entry<String, JButton> e : tools.entrySet())
            e.getValue().setFont(e.getValue().getFont().deriveFont(e.getKey().equals(chosen) ? Font.BOLD : Font.PLAIN));
        String toolText = Measures.toolLabel(chosen);
        String what = it.label.isEmpty() ? it.name : it.name + " (" + it.label + ")";
        switch (it.type) {
            case LENGTH:
                IJ.setTool(chosen);
                if (it.continues.isEmpty())
                    hint(what + ": " + (chosen.equals("line") ? "straight line" : "segmented line (click each bend, double-click to end)")
                            + ", then press A.");
                else
                    hint(what + ": go on from the end of " + it.continues + " (the line is joined there), double-click, A.");
                break;
            case POINT:
                IJ.setTool(Toolbar.POINT);
                hint(what + ": click on the photo." + (it.required ? "" : " Not there? Press N."));
                break;
            case PART:
                IJ.setTool(chosen);
                hint(what + ": draw around it (" + toolText + "), then press A.");
                break;
            case COLOUR:
                IJ.setTool(chosen);
                hint(what + ": draw around one spot (" + toolText + "), press A; repeat for every spot, then D (all spots done).");
                break;
            case ANGLE:
                IJ.setTool(chosen);
                hint(what + ": click the first arm, the vertex, then the second arm (Angle tool), then press A.");
                break;
            case COUNT:
                IJ.setTool(chosen);
                hint(what + ": click each one (" + toolText + "), then press A.");
                break;
            default:
                hint(what + ": computed from " + it.from + " and " + it.to + ", nothing to draw.");
        }
        drawOverlay();
    }

    void add() {
        Item it = selected();
        if (imp == null || it == null)
            return;
        Roi r = imp.getRoi();
        if (r == null) {
            hint("Draw on the photo first.");
            return;
        }
        if (!Measures.accepts(it.type, r)) {
            java.awt.Toolkit.getDefaultToolkit().beep();
            error(it.name + " is " + Measures.needs(it.type) + ".\nThe selection on the photo is a "
                    + r.getTypeAsString().toLowerCase(Locale.ROOT) + ": it was not added. Draw it again with the right tool.");
            imp.deleteRoi();
            selectTool();
            return;
        }
        // marks are kept in the coordinates of the original photo, whatever the view
        r = view.toOriginal(r, origW, origH);
        Roi c;
        if (it.type == Item.Type.POINT) {
            ij.process.FloatPolygon p = r.getFloatPolygon();
            c = new PointRoi(p.xpoints[p.npoints - 1], p.ypoints[p.npoints - 1]);
        } else {
            c = (Roi) r.clone();
        }
        c.setProperty(Measures.ITEM, it.name);
        List<Roi> same = Measures.of(rois, it.name);
        if (it.type == Item.Type.LENGTH) {
            Measures.placeLength(setup, it, c, rois);
        } else if (it.many()) {
            int max = 0;
            for (Roi x : same) {
                String n = x.getName() == null ? "" : x.getName();
                java.util.regex.Matcher mm = java.util.regex.Pattern.compile("_(\\d+)$").matcher(n);
                max = Math.max(max, mm.find() ? Integer.parseInt(mm.group(1)) : 1);
            }
            c.setName(it.type == Item.Type.COLOUR ? it.name + "_" + (max + 1)
                    : same.isEmpty() ? it.name : it.name + "_" + (max + 1));
            rois.add(c);
        } else {
            rois.removeAll(same);
            c.setName(it.name);
            rois.add(c);
        }
        imp.deleteRoi();
        dirty = true;
        refreshItems();
        // one mark per item: go on to the next one; colour classes stay for the next spot
        if (it.type != Item.Type.COLOUR)
            selectNext();
        else
            drawOverlay();
    }

    void skip() {
        Item it = selected();
        if (it == null)
            return;
        if (it.required)
            hint(it.name + " is required; it can be left out only with Save fish > Save anyway.");
        int i = itemList.getSelectedIndex();
        if (i + 1 < setup.items.size())
            itemList.setSelectedIndex(i + 1);
    }

    void removeLast() {
        Item it = selected();
        if (it == null)
            return;
        List<Roi> same = Measures.of(rois, it.name);
        if (same.isEmpty()) {
            hint("Nothing marked for " + it.name + ".");
            return;
        }
        rois.remove(same.get(same.size() - 1));
        dirty = true;
        refreshItems();
        drawOverlay();
    }

    void toggleDone() {
        Item it = selected();
        if (it == null || it.type != Item.Type.COLOUR)
            return;
        boolean nowDone = !done.remove(it.name);
        if (nowDone)
            done.add(it.name);
        dirty = true;
        refreshItems();
        // all spots of this class are traced: go on to the next item
        if (nowDone)
            selectNext();
        else
            selectTool();
    }

    // ---- scale

    void drawScale(boolean forNext) {
        if (imp == null)
            return;
        Roi r = imp.getRoi();
        if (!(r instanceof Line) || r.getType() != Roi.LINE) {
            IJ.setTool(Toolbar.LINE);
            hint("Draw a straight line over a known length, then press S (or Shift+S).");
            return;
        }
        double last = Prefs.get("morphotracer.scale_mm." + setup.name, setup.scaleMm);
        String in = (String) JOptionPane.showInputDialog(imp.getWindow(), "Length of this line in mm:", "Scale",
                JOptionPane.QUESTION_MESSAGE, null, null, Csv.num(last));
        if (in == null)
            return;
        double mm;
        try {
            mm = Double.parseDouble(in.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            error("Not a number: " + in);
            return;
        }
        if (mm <= 0) {
            error("The length must be more than 0 mm.");
            return;
        }
        Prefs.set("morphotracer.scale_mm." + setup.name, mm);
        boolean shared = setup.scaleMode != Setup.ScaleMode.EVERY_PHOTO && (forNext || !scale.set()
                || scale.source.equals(Scale.SHARED));
        Line l = (Line) view.toOriginal(r, origW, origH);
        l.setName(Measures.SCALE);
        l.setProperty(Measures.ITEM, Measures.SCALE);
        l.setProperty("mm", Csv.num(mm));
        removeScale();
        rois.add(l);
        scale = Scale.drawn(l, mm, shared, photos.get(index).getName());
        imp.deleteRoi();
        dirty = true;
        refreshAll();
        selectFirstMissing();
    }

    void noScale() {
        if (imp == null)
            return;
        removeScale();
        scale = new Scale(null, Scale.NONE, "", 0);
        dirty = true;
        refreshAll();
    }

    private void removeScale() {
        for (int k = rois.size() - 1; k >= 0; k--)
            if (Measures.SCALE.equals(Measures.itemOf(rois.get(k))))
                rois.remove(k);
    }

    // ---- saving

    Measures measures() {
        return Measures.compute(setup, rois, scale.ppm, origW, origH, done);
    }

    void save() {
        save(true);
    }

    boolean save(boolean thenNext) {
        if (imp == null || store == null)
            return false;
        Measures m = measures();
        List<String> problems = Measures.missing(setup, rois, done, m);
        if (!scale.set())
            problems.add(0, "no scale (press S, or No scale possible)");
        int[] shown = view.size(origW, origH);
        boolean resized = imp.getWidth() != shown[0] || imp.getHeight() != shown[1];
        if (resized)
            problems.add(0, "the photo was cropped, rotated or resized in ImageJ: the marks no longer match the original");
        if (resized && setup.training()) {
            error("This photo was cropped, rotated or resized: open it again (Prev / Next) and mark the original.");
            return false;
        }
        if (!problems.isEmpty()) {
            Object[] options = {"Go back", "Save anyway (marked incomplete)"};
            int a = JOptionPane.showOptionDialog(this, "Not complete:\n- " + join(problems, "\n- "), "Save fish",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
            if (a != 1)
                return false;
        }
        File f = photos.get(index);
        Map<String, String> row = row(setup, f.getName(), folderOf(f), fishId.getText().trim(), origW, origH, scale, m,
                problems.isEmpty(), join(problems, "; "), notes.getText().trim());
        row.put("view", view.toString());
        row.put("view_for_next", Csv.bool(viewForNext.isSelected()));
        try {
            project.save();
            store.save(keyOf(index), row, m, rois, origW, origH);
            completeNow.remove(keyOf(index));
        } catch (IOException e) {
            error("Could not save: " + e.getMessage());
            return false;
        }
        dirty = false;
        refreshPhotoBox();
        IJ.showStatus("MorphoTracer: saved " + f.getName());
        if (thenNext && index + 1 < photos.size())
            go(index + 1);
        else if (thenNext)
            hint("Saved. That was the last photo of the folder.");
        return true;
    }

    /** One row of morphology.csv. */
    static Map<String, String> row(Setup s, String photo, String folder, String fishId, int w, int h, Scale scale,
                                   Measures m, boolean complete, String flags, String notes) {
        Map<String, String> r = new LinkedHashMap<String, String>();
        r.put("photo", Csv.text(photo));
        r.put("folder", Csv.text(folder));
        r.put("fish_id", Csv.text(fishId));
        r.put("setup", s.name);
        r.put("purpose", s.purpose.name().toLowerCase(Locale.ROOT));
        r.put("annotator", Csv.text(s.annotator));
        r.put("date", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).format(new Date()));
        r.put("image_width", String.valueOf(w));
        r.put("image_height", String.valueOf(h));
        r.put("px_per_mm", Csv.num(scale.ppm));
        r.put("scale_source", scale.set() ? scale.source : Csv.NA);
        r.put("scale_photo", Csv.text(scale.photo));
        r.put("view", "none");
        r.put("view_for_next", "FALSE");
        r.putAll(m.columns);
        r.put("complete", Csv.bool(complete));
        r.put("flags", Csv.text(flags));
        r.put("notes", Csv.text(notes));
        return r;
    }

    static String join(List<String> l, String sep) {
        StringBuilder b = new StringBuilder();
        for (String s : l)
            b.append(b.length() == 0 ? "" : sep).append(s);
        return b.toString();
    }

    // ---- display

    void refreshAll() {
        refreshPhotoBox();
        refreshItems();
        scaleLabel.setText(scale.describe());
        scaleLabel.setForeground(scale.set() ? Color.BLACK : new Color(180, 0, 0));
        drawOverlay();
        pack();
    }

    void refreshPhotoBox() {
        updating = true;
        photoBox.removeAllItems();
        int nDone = 0;
        for (int k = 0; k < photos.size(); k++) {
            Map<String, String> r = rowOf(k);
            boolean ok = complete(keyOf(k));
            String mark = r == null ? "[ ] " : ok ? "[x] " : "[~] ";
            if (ok)
                nDone++;
            photoBox.addItem(mark + keyOf(k));
        }
        if (index >= 0 && index < photos.size())
            photoBox.setSelectedIndex(index);
        if (project != null)
            folderLabel.setText(project.sources.size() == 1
                    ? project.base().getName() + ": " + nDone + " / " + photos.size() + " done"
                    : project.sources.size() + " photo folders: " + nDone + " / " + photos.size() + " done");
        if (project != null) {
            StringBuilder t = new StringBuilder("<html>Photo folders of this project:");
            for (Project.Source src : project.sources)
                t.append("<br>").append(src.label.isEmpty() ? "(base)" : src.label).append(": ").append(src.path.getPath());
            folderLabel.setToolTipText(t.append("</html>").toString());
        }
        updating = false;
    }

    void refreshItems() {
        if (setup == null)
            return;
        updating = true;
        int sel = itemList.getSelectedIndex();
        if (itemModel.size() != setup.items.size())
            itemModel.clear();
        Measures m = measures();
        for (int k = 0; k < setup.items.size(); k++) {
            Item it = setup.items.get(k);
            String mark = has(it, m) ? "[x]" : it.required ? "[!]" : "[ ]";
            String shown = m.shown.get(it.name);
            String text = String.format("%s %2d %-20s %s", mark, k + 1, it.name, shown == null ? "" : shown);
            if (k < itemModel.size())
                itemModel.set(k, text);
            else
                itemModel.addElement(text);
        }
        if (sel >= 0 && sel < itemModel.size())
            itemList.setSelectedIndex(sel);
        updating = false;
        setTitle("MorphoTracer " + MorphoTracer_.VERSION + (setup == null ? "" : " - " + setup.name + " (" + setup.purpose + ")"));
    }

    void drawOverlay() {
        if (imp == null || setup == null)
            return;
        Overlay ov = new Overlay();
        Item sel = selected();
        for (Roi r : rois) {
            Roi c = view.toDisplay(r, origW, origH);
            String item = Measures.itemOf(r);
            Item it = setup.item(item);
            Color col = item.equals(Measures.SCALE) ? Color.CYAN : it == null ? Color.WHITE : parse(it.colour);
            if (fillAreas.isSelected() && c.isArea() && it != null) {
                Roi f = (Roi) c.clone();
                f.setName(" ");
                f.setFillColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), sel != null && sel.name.equals(item) ? 110 : 70));
                ov.add(f);
            }
            c.setStrokeColor(col);
            c.setStrokeWidth(sel != null && sel.name.equals(item) ? 2 : 1);
            ov.add(c);
        }
        // marks already made cannot be picked up and moved by mistake
        ov.selectable(false);
        ov.drawNames(true);
        ov.drawLabels(true);
        ov.setLabelColor(Color.WHITE);
        imp.setOverlay(ov);
    }

    static Color parse(String hex) {
        try {
            return Color.decode(hex);
        } catch (RuntimeException e) {
            return Color.YELLOW;
        }
    }

    void hint(String s) {
        hint.setText(s);
    }

    void error(String s) {
        JOptionPane.showMessageDialog(this, s, "MorphoTracer", JOptionPane.WARNING_MESSAGE);
    }

    /** Keys typed on the photo or the panel: handled here and not passed to ImageJ. */
    boolean key(KeyEvent e) {
        if (imp == null || imp.getWindow() == null || e.isControlDown() || e.isAltDown() || e.isMetaDown())
            return false;
        KeyboardFocusManager fm = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        Window w = fm.getFocusedWindow();
        boolean photo = w instanceof ImageWindow && ((ImageWindow) w).getImagePlus() == imp;
        // in the panel too, except while typing in a text field
        boolean panel = w == this && !(fm.getFocusOwner() instanceof javax.swing.text.JTextComponent);
        if (!photo && !panel)
            return false;
        int code = e.getKeyCode();
        char ch = Character.toLowerCase(e.getKeyChar());
        boolean ours = code == KeyEvent.VK_A || code == KeyEvent.VK_N || code == KeyEvent.VK_S
                || code == KeyEvent.VK_R || code == KeyEvent.VK_D || code == KeyEvent.VK_F
                || code >= KeyEvent.VK_1 && code <= KeyEvent.VK_9
                || ch == 'a' || ch == 'n' || ch == 's' || ch == 'r' || ch == 'd' || ch == 'f' || ch >= '1' && ch <= '9';
        if (!ours)
            return false;
        if (e.getID() == KeyEvent.KEY_PRESSED) {
            if (code == KeyEvent.VK_A)
                add();
            else if (code == KeyEvent.VK_N)
                skip();
            else if (code == KeyEvent.VK_S)
                drawScale(e.isShiftDown());
            else if (code == KeyEvent.VK_R)
                removeLast();
            else if (code == KeyEvent.VK_D)
                toggleDone();
            else if (code == KeyEvent.VK_F)
                save();
            else if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_9 && code - KeyEvent.VK_1 < itemModel.size())
                itemList.setSelectedIndex(code - KeyEvent.VK_1);
        }
        return true;
    }

    void close() {
        if (!askSave())
            return;
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keys);
        instance = null;
        dispose();
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(520, 500);
    }
}

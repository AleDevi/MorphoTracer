package morphotracer;

import ij.Prefs;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Choose folders by pasting their path (Windows "Copy as path" quotes are removed), by Browse..., or from the
 *  folders used last. Replaces ImageJ's folder chooser, where a path cannot be pasted. */
public class FolderDialog extends JDialog {

    static final String RECENT = "morphotracer.recent_folders";
    static final int MAX_RECENT = 12;

    final List<JComboBox<String>> fields = new ArrayList<JComboBox<String>>();
    final boolean[] mustExist;
    File[] result;
    boolean followEdited;

    /** Ask for one or more folders. With follow != null the second field follows the first as
     *  "<first>/<follow>" until the user changes it. Returns null when cancelled. */
    public static File[] ask(Frame owner, String title, String message, String[] labels, String[] values,
            boolean[] mustExist, String follow) {
        FolderDialog d = new FolderDialog(owner, title, message, labels, values, mustExist, follow);
        d.setVisible(true);
        return d.result;
    }

    FolderDialog(Frame owner, String title, String message, String[] labels, String[] values, boolean[] mustExist,
            final String follow) {
        super(owner, title, true);
        this.mustExist = mustExist;
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        int y = 0;
        if (message != null) {
            c.gridx = 0;
            c.gridy = y++;
            c.gridwidth = 3;
            grid.add(new JLabel("<html>" + message.replace("\n", "<br>") + "</html>"), c);
            c.gridwidth = 1;
        }
        List<String> recent = recent();
        for (int k = 0; k < labels.length; k++) {
            final JComboBox<String> box = new JComboBox<String>();
            box.setEditable(true);
            for (String r : recent)
                box.addItem(r);
            box.setSelectedItem(values != null && k < values.length && values[k] != null ? values[k] : "");
            box.setPrototypeDisplayValue("C:\\Users\\someone\\Documents\\photos\\a rather long folder name");
            box.setToolTipText("Paste a path (Ctrl+V), pick a recent folder from the list, or use Browse...");
            fields.add(box);
            c.gridx = 0;
            c.gridy = y;
            c.fill = GridBagConstraints.NONE;
            c.weightx = 0;
            grid.add(new JLabel(labels[k]), c);
            c.gridx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.weightx = 1;
            grid.add(box, c);
            c.gridx = 2;
            c.fill = GridBagConstraints.NONE;
            c.weightx = 0;
            final int idx = k;
            JButton browse = new JButton("Browse...");
            browse.addActionListener(e -> browse(idx));
            grid.add(browse, c);
            y++;
        }
        if (follow != null && fields.size() > 1) {
            final JTextField first = editor(fields.get(0));
            final JTextField second = editor(fields.get(1));
            final boolean[] setting = {false};
            first.getDocument().addDocumentListener(listener(() -> {
                if (followEdited)
                    return;
                String t = clean(first.getText());
                setting[0] = true;
                second.setText(t.isEmpty() ? "" : new File(t, follow).getPath());
                setting[0] = false;
            }));
            second.getDocument().addDocumentListener(listener(() -> {
                if (!setting[0])
                    followEdited = true;
            }));
            if (clean(second.getText()).isEmpty() && !clean(first.getText()).isEmpty())
                second.setText(new File(clean(first.getText()), follow).getPath());
            followEdited = false;
        }
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton ok = new JButton("OK");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(e -> ok());
        cancel.addActionListener(e -> dispose());
        buttons.add(cancel);
        buttons.add(ok);
        getRootPane().setDefaultButton(ok);
        getContentPane().add(grid, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
    }

    static JTextField editor(JComboBox<String> box) {
        return (JTextField) box.getEditor().getEditorComponent();
    }

    static DocumentListener listener(final Runnable r) {
        return new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                r.run();
            }

            public void removeUpdate(DocumentEvent e) {
                r.run();
            }

            public void changedUpdate(DocumentEvent e) {
                r.run();
            }
        };
    }

    void browse(int k) {
        JTextField t = editor(fields.get(k));
        File start = new File(clean(t.getText()));
        while (start != null && !start.isDirectory())
            start = start.getParentFile();
        JFileChooser fc = new JFileChooser(start);
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setDialogTitle("Choose a folder (you can also paste its path in the name field)");
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION)
            t.setText(fc.getSelectedFile().getPath());
    }

    void ok() {
        File[] out = new File[fields.size()];
        for (int k = 0; k < fields.size(); k++) {
            String t = clean(editor(fields.get(k)).getText());
            if (t.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Write or choose a folder.", "MorphoTracer", JOptionPane.WARNING_MESSAGE);
                return;
            }
            File f = new File(t).getAbsoluteFile();
            boolean must = mustExist == null || k >= mustExist.length || mustExist[k];
            if (must && !f.isDirectory()) {
                JOptionPane.showMessageDialog(this, "This folder does not exist:\n" + f.getPath(), "MorphoTracer",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (!must && !f.isDirectory() && (f.getParentFile() == null || !f.getParentFile().isDirectory())) {
                JOptionPane.showMessageDialog(this, "The folder that should hold it does not exist:\n" + f.getParent(),
                        "MorphoTracer", JOptionPane.WARNING_MESSAGE);
                return;
            }
            out[k] = f;
        }
        for (File f : out)
            if (f.isDirectory())
                remember(f);
        result = out;
        dispose();
    }

    /** A pasted path without the quotes Windows adds with "Copy as path", and without spaces around it. */
    static String clean(String s) {
        if (s == null)
            return "";
        s = s.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\""))
            s = s.substring(1, s.length() - 1).trim();
        return s;
    }

    static List<String> recent() {
        List<String> out = new ArrayList<String>();
        for (String s : Prefs.get(RECENT, "").split("\\|"))
            if (!s.trim().isEmpty() && !out.contains(s))
                out.add(s);
        return out;
    }

    static void remember(File f) {
        List<String> r = recent();
        r.remove(f.getPath());
        r.add(0, f.getPath());
        while (r.size() > MAX_RECENT)
            r.remove(r.size() - 1);
        StringBuilder b = new StringBuilder();
        for (String s : r)
            b.append(b.length() == 0 ? "" : "|").append(s);
        Prefs.set(RECENT, b.toString());
    }
}

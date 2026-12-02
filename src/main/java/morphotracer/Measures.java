package morphotracer;

import ij.gui.PointRoi;
import ij.gui.Roi;
import ij.process.ByteProcessor;
import ij.process.FloatPolygon;
import ij.process.ImageProcessor;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything computed from the ROIs of one photo: sizes for morphology.csv, points, spots and their positions.
 *  Pure computation on ROIs in photo pixels, no window: it is what the tests check. */
public class Measures {

    public static final String ITEM = "mt_item";
    public static final String SCALE = "scale";
    /** Property of a point set by the end of a line: the length item that set it. */
    public static final String AUTO = "mt_auto";

    /** Column -> value, in the setup's order (morphology.csv). */
    public final Map<String, String> columns = new LinkedHashMap<String, String>();
    /** One map per point (landmarks.csv). */
    public final List<Map<String, String>> points = new ArrayList<Map<String, String>>();
    /** One map per spot (spots.csv). */
    public final List<Map<String, String>> spots = new ArrayList<Map<String, String>>();
    /** Item -> short text for the panel, e.g. "15.1 mm" or "3 spots, 1.2 mm²". */
    public final Map<String, String> shown = new LinkedHashMap<String, String>();
    /** Item -> point (x, y) in pixels. */
    public final Map<String, double[]> xy = new LinkedHashMap<String, double[]>();

    /** The item a ROI belongs to: its mt_item property, else its name without a trailing _N. */
    public static String itemOf(Roi r) {
        String p = r.getProperty(ITEM);
        if (p != null && !p.isEmpty())
            return p;
        String n = r.getName();
        if (n == null)
            return "";
        return n.replaceFirst("_\\d+$", "");
    }

    public static List<Roi> of(List<Roi> rois, String item) {
        List<Roi> out = new ArrayList<Roi>();
        for (Roi r : rois)
            if (itemOf(r).equals(item))
                out.add(r);
        return out;
    }

    /** ImageJ tools that may draw an item: points with the point tool, lengths with a straight or segmented line,
     *  areas with a polygon or freehand outline, counts with the multi-point tool. */
    public static List<String> tools(Item.Type t) {
        switch (t) {
            case POINT: return java.util.Arrays.asList("point");
            case COUNT: return java.util.Arrays.asList("multipoint", "point");
            case ANGLE: return java.util.Arrays.asList("angle");
            case LENGTH: return java.util.Arrays.asList("line", "polyline");
            case PART: case COLOUR: return java.util.Arrays.asList("polygon", "freehand");
            default: return new ArrayList<String>();
        }
    }

    /** Angle at the vertex (the middle click), 0-180 degrees, on the original photo (turning or mirroring the view
     *  does not change it). */
    public static Double angle(Roi r) {
        ij.process.FloatPolygon fp = r.getFloatPolygon();
        if (fp.npoints != 3)
            return null;
        double ax = fp.xpoints[0] - fp.xpoints[1], ay = fp.ypoints[0] - fp.ypoints[1];
        double bx = fp.xpoints[2] - fp.xpoints[1], by = fp.ypoints[2] - fp.ypoints[1];
        double la = Math.hypot(ax, ay), lb = Math.hypot(bx, by);
        if (la == 0 || lb == 0)
            return null;
        double c = Math.max(-1, Math.min(1, (ax * bx + ay * by) / (la * lb)));
        return Math.toDegrees(Math.acos(c));
    }

    static final String[][] TOOL_LABELS = {{"line", "Line"}, {"polyline", "Segmented line"}, {"polygon", "Polygon"},
            {"freehand", "Freehand"}, {"point", "Point"}, {"multipoint", "Multi-point"}, {"angle", "Angle"}};

    /** "polyline" -> "Segmented line", as on the panel's buttons. */
    public static String toolLabel(String tool) {
        for (String[] t : TOOL_LABELS)
            if (t[0].equals(tool))
                return t[1];
        return tool == null ? "" : tool;
    }

    /** "Segmented line" -> "polyline". */
    public static String toolKey(String label) {
        for (String[] t : TOOL_LABELS)
            if (t[1].equalsIgnoreCase(label) || t[0].equalsIgnoreCase(label))
                return t[0];
        return "";
    }

    /** Is this selection the right kind for the item? (an area traced with a segmented line is refused, etc.) */
    public static boolean accepts(Item.Type t, Roi r) {
        if (r == null)
            return false;
        int k = r.getType();
        switch (t) {
            case POINT: return r instanceof PointRoi && r.getFloatPolygon().npoints >= 1;
            case COUNT: return r instanceof PointRoi;
            case ANGLE: return k == Roi.ANGLE && r.getFloatPolygon().npoints == 3;
            case LENGTH: return k == Roi.LINE || k == Roi.POLYLINE;
            case PART: case COLOUR: return k == Roi.POLYGON || k == Roi.FREEROI;
            default: return false;
        }
    }

    /** What an item needs, in words. */
    public static String needs(Item.Type t) {
        switch (t) {
            case POINT: return "a point: use the Point tool";
            case COUNT: return "a count: use the Multi-point tool";
            case ANGLE: return "an angle: use the Angle tool (three clicks, the middle one is the vertex)";
            case LENGTH: return "a length: use Line or Segmented line";
            case PART: case COLOUR: return "an area: use Polygon or Freehand";
            default: return "computed: nothing to draw";
        }
    }

    /** Morphology columns of a setup, after the fixed ones. */
    public static List<String> columnNames(Setup s) {
        List<String> c = new ArrayList<String>();
        for (Item it : s.items) {
            switch (it.type) {
                case LENGTH: case LENGTH_FROM_POINTS: c.add(it.name + "_mm"); break;
                case PART: c.add(it.name + "_area_mm2"); break;
                case COLOUR:
                    c.add(it.name + "_area_mm2");
                    c.add(it.name + "_n");
                    if (!s.percentOf.isEmpty())
                        c.add(it.name + "_percent");
                    if (s.training())
                        c.add(it.name + "_complete");
                    break;
                case COUNT: c.add(it.name + "_n"); break;
                case ANGLE: c.add(it.name + "_deg"); break;
                default: break;
            }
        }
        return c;
    }

    /** ppm = pixels per mm, null when the photo has no scale. done = colour classes confirmed complete. */
    public static Measures compute(Setup s, List<Roi> rois, Double ppm, int width, int height, List<String> done) {
        Measures m = new Measures();
        for (Item it : s.items)
            if (it.type == Item.Type.POINT) {
                List<Roi> r = of(rois, it.name);
                if (!r.isEmpty()) {
                    FloatPolygon p = r.get(0).getFloatPolygon();
                    if (p.npoints > 0)
                        m.xy.put(it.name, new double[] {p.xpoints[0], p.ypoints[0]});
                }
            }
        Double reference = null;
        if (!s.percentOf.isEmpty()) {
            double a = 0;
            boolean all = true;
            for (String n : s.percentOf) {
                List<Roi> r = of(rois, n);
                all &= !r.isEmpty();
                for (Roi x : r)
                    a += areaPx(x);
            }
            reference = all && a > 0 ? a : null;
        }
        for (Item it : s.items) {
            List<Roi> r = of(rois, it.name);
            switch (it.type) {
                case LENGTH: {
                    Double px = lengthPx(s, it, rois, 0);
                    m.columns.put(it.name + "_mm", Csv.num(mm(px, ppm)));
                    m.shown.put(it.name, px == null ? "" : len(px, ppm));
                    break;
                }
                case LENGTH_FROM_POINTS: {
                    double[] a = m.xy.get(it.from), b = m.xy.get(it.to);
                    Double px = a == null || b == null ? null : Math.hypot(a[0] - b[0], a[1] - b[1]);
                    m.columns.put(it.name + "_mm", Csv.num(mm(px, ppm)));
                    m.shown.put(it.name, px == null ? "needs " + it.from + " and " + it.to : len(px, ppm));
                    break;
                }
                case POINT: {
                    double[] p = m.xy.get(it.name);
                    m.shown.put(it.name, p == null ? "" : "done");
                    break;
                }
                case PART: {
                    double a = 0;
                    for (Roi x : r)
                        a += areaPx(x);
                    Double v = r.isEmpty() ? null : a;
                    m.columns.put(it.name + "_area_mm2", Csv.num(mm2(v, ppm)));
                    m.shown.put(it.name, v == null ? "" : area(v, ppm) + (r.size() > 1 ? " (" + r.size() + " pieces)" : ""));
                    break;
                }
                case COLOUR: {
                    double a = 0;
                    for (Roi x : r)
                        a += areaPx(x);
                    boolean complete = done.contains(it.name);
                    // no spot and not confirmed: unknown, not zero
                    Double v = r.isEmpty() && !complete ? null : a;
                    m.columns.put(it.name + "_area_mm2", Csv.num(mm2(v, ppm)));
                    m.columns.put(it.name + "_n", r.isEmpty() && !complete ? Csv.NA : String.valueOf(r.size()));
                    if (!s.percentOf.isEmpty())
                        m.columns.put(it.name + "_percent", Csv.num(v == null || reference == null ? null : 100 * v / reference));
                    if (s.training())
                        m.columns.put(it.name + "_complete", Csv.bool(complete));
                    m.shown.put(it.name, r.size() + (r.size() == 1 ? " spot" : " spots")
                            + (r.isEmpty() ? "" : ", " + area(a, ppm)) + (complete ? ", all done" : ""));
                    break;
                }
                case ANGLE: {
                    Double deg = r.isEmpty() ? null : angle(r.get(r.size() - 1));
                    m.columns.put(it.name + "_deg", Csv.num(deg));
                    m.shown.put(it.name, deg == null ? "" : String.format(java.util.Locale.ROOT, "%.1f deg", deg));
                    break;
                }
                case COUNT: {
                    int n = 0;
                    for (Roi x : r)
                        n += x.getFloatPolygon().npoints;
                    m.columns.put(it.name + "_n", r.isEmpty() ? Csv.NA : String.valueOf(n));
                    m.shown.put(it.name, r.isEmpty() ? "" : String.valueOf(n));
                    break;
                }
                default: break;
            }
        }
        for (Item it : s.items(Item.Type.POINT)) {
            double[] p = m.xy.get(it.name);
            if (p == null)
                continue;
            Map<String, String> row = new LinkedHashMap<String, String>();
            row.put("landmark", it.name);
            row.put("x_px", Csv.num(p[0]));
            row.put("y_px", Csv.num(p[1]));
            row.put("x_mm", Csv.num(mm(p[0], ppm)));
            row.put("y_mm", Csv.num(mm(p[1], ppm)));
            m.points.add(row);
        }
        Axis axis = Axis.of(s, m.xy, rois, width, height);
        for (Item it : s.items(Item.Type.COLOUR)) {
            int k = 0;
            for (Roi x : of(rois, it.name)) {
                k++;
                double[] c = centroid(x);
                Map<String, String> row = new LinkedHashMap<String, String>();
                row.put("class", it.name);
                row.put("spot", String.valueOf(k));
                double a = areaPx(x);
                row.put("area_px", Csv.num(a));
                row.put("area_mm2", Csv.num(mm2(a, ppm)));
                row.put("centroid_x_px", Csv.num(c[0]));
                row.put("centroid_y_px", Csv.num(c[1]));
                double[] pos = axis == null ? null : axis.position(c);
                row.put("along_sl", Csv.num(pos == null ? null : pos[0]));
                row.put("along_mm", Csv.num(pos == null ? null : mm(pos[1], ppm)));
                row.put("across_depth", Csv.num(pos == null ? null : pos[2]));
                m.spots.add(row);
            }
        }
        return m;
    }

    /** Required items that are missing, in plain words (training adds its own rules). */
    public static List<String> missing(Setup s, List<Roi> rois, List<String> done, Measures m) {
        List<String> out = new ArrayList<String>();
        for (Item it : s.items) {
            boolean has = it.type == Item.Type.LENGTH_FROM_POINTS
                    ? m.xy.containsKey(it.from) && m.xy.containsKey(it.to) : !of(rois, it.name).isEmpty();
            if (it.required && !has && !(it.type == Item.Type.COLOUR && done.contains(it.name)))
                out.add(it.name + " is missing");
            if (s.training() && it.type == Item.Type.COLOUR && !done.contains(it.name))
                out.add(it.name + ": not confirmed 'all spots done'");
        }
        return out;
    }

    /** Length of a line in pixels, plus the length it continues (TL = SL + tail); null when something is missing. */
    static Double lengthPx(Setup s, Item it, List<Roi> rois, int depth) {
        List<Roi> r = of(rois, it.name);
        if (r.isEmpty() || depth > s.items.size())
            return null;
        double px = r.get(0).getLength();
        if (it.continues.isEmpty())
            return px;
        Item base = s.item(it.continues);
        Double b = base == null ? null : lengthPx(s, base, rois, depth + 1);
        return b == null ? null : b + px;
    }

    /** {x start, y start, x end, y end} of a line ROI. */
    public static double[] ends(Roi r) {
        if (r instanceof ij.gui.Line && r.getType() == Roi.LINE) {
            ij.gui.Line l = (ij.gui.Line) r;
            return new double[] {l.x1d, l.y1d, l.x2d, l.y2d};
        }
        FloatPolygon p = r.getFloatPolygon();
        int n = p.npoints - 1;
        return new double[] {p.xpoints[0], p.ypoints[0], p.xpoints[n], p.ypoints[n]};
    }

    /** The same line with its first vertex moved to (x, y). */
    public static Roi withStart(Roi r, double x, double y) {
        Roi out;
        if (r instanceof ij.gui.Line && r.getType() == Roi.LINE) {
            ij.gui.Line l = (ij.gui.Line) r;
            out = new ij.gui.Line(x, y, l.x2d, l.y2d);
        } else {
            FloatPolygon p = r.getFloatPolygon();
            float[] xs = p.xpoints.clone(), ys = p.ypoints.clone();
            xs[0] = (float) x;
            ys[0] = (float) y;
            out = new ij.gui.PolygonRoi(xs, ys, p.npoints, Roi.POLYLINE);
        }
        View.copyLabels(r, out);
        return out;
    }

    /** After a length is drawn: snap it to the end of the length it continues, set its end points, and move the
     *  lengths that continue it. Works on ROIs in original photo coordinates; returns the (snapped) line. */
    public static Roi placeLength(Setup s, Item it, Roi line, List<Roi> rois) {
        if (!it.continues.isEmpty()) {
            List<Roi> base = of(rois, it.continues);
            if (!base.isEmpty()) {
                double[] e = ends(base.get(0));
                line = withStart(line, e[2], e[3]);
            }
        }
        rois.removeAll(of(rois, it.name));
        line.setName(it.name);
        line.setProperty(ITEM, it.name);
        rois.add(line);
        double[] e = ends(line);
        setPoint(rois, it.from, e[0], e[1], it.name);
        setPoint(rois, it.to, e[2], e[3], it.name);
        for (Item f : s.items)
            if (f.type == Item.Type.LENGTH && f.continues.equals(it.name) && !of(rois, f.name).isEmpty())
                placeLength(s, f, of(rois, f.name).get(0), rois);
        return line;
    }

    static void setPoint(List<Roi> rois, String item, double x, double y, String by) {
        if (item == null || item.isEmpty())
            return;
        rois.removeAll(of(rois, item));
        PointRoi p = new PointRoi(x, y);
        p.setName(item);
        p.setProperty(ITEM, item);
        p.setProperty(AUTO, by);
        rois.add(p);
    }

    static Double mm(Double px, Double ppm) {
        return px == null || ppm == null ? null : px / ppm;
    }

    static Double mm2(Double px, Double ppm) {
        return px == null || ppm == null ? null : px / (ppm * ppm);
    }

    private static String len(double px, Double ppm) {
        return ppm == null ? Csv.num(px) + " px" : Csv.num(round2(px / ppm)) + " mm";
    }

    private static String area(double px, Double ppm) {
        return ppm == null ? Csv.num(px) + " px²" : Csv.num(round2(px / (ppm * ppm))) + " mm²";
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** Area in pixels as ImageJ's Measure counts it: the pixels inside the ROI mask. */
    public static double areaPx(Roi r) {
        Rectangle b = r.getBounds();
        ImageProcessor mask = r.getMask();
        if (mask == null)
            return (double) b.width * b.height;
        byte[] p = (byte[]) mask.getPixels();
        int n = 0;
        for (byte v : p)
            if (v != 0)
                n++;
        return n;
    }

    /** Centre of the pixels inside the ROI (pixel centres at +0.5). */
    public static double[] centroid(Roi r) {
        Rectangle b = r.getBounds();
        ImageProcessor mask = r.getMask();
        double sx = 0, sy = 0;
        long n = 0;
        for (int y = 0; y < b.height; y++)
            for (int x = 0; x < b.width; x++)
                if (mask == null || mask.get(x, y) != 0) {
                    sx += b.x + x + 0.5;
                    sy += b.y + y + 0.5;
                    n++;
                }
        return n == 0 ? new double[] {b.x, b.y} : new double[] {sx / n, sy / n};
    }

    /** Full-size mask of a list of ROIs: 255 inside. */
    public static ByteProcessor mask(List<Roi> rois, int width, int height) {
        ByteProcessor bp = new ByteProcessor(width, height);
        bp.setValue(255);
        for (Roi r : rois)
            if (r.isArea())
                bp.fill(r);
        return bp;
    }

    /** Body axis from two points: position along it as a fraction of its length, and across the body. */
    static class Axis {
        final double ax, ay, ux, uy, length;
        final ByteProcessor body;

        Axis(double[] a, double[] b, ByteProcessor body) {
            ax = a[0];
            ay = a[1];
            length = Math.hypot(b[0] - a[0], b[1] - a[1]);
            ux = (b[0] - a[0]) / length;
            uy = (b[1] - a[1]) / length;
            this.body = body;
        }

        static Axis of(Setup s, Map<String, double[]> xy, List<Roi> rois, int width, int height) {
            double[] a = xy.get(s.axisFrom), b = xy.get(s.axisTo);
            if (a == null || b == null || Math.hypot(b[0] - a[0], b[1] - a[1]) < 1)
                return null;
            List<Roi> parts = s.bodyPart.isEmpty() ? new ArrayList<Roi>() : Measures.of(rois, s.bodyPart);
            return new Axis(a, b, parts.isEmpty() || width <= 0 ? null : mask(parts, width, height));
        }

        /** {along as fraction of the axis, along in px, across as fraction of body depth (0 = edge on the left
         *  of the axis direction: the back for a fish with the head on the left and the back up)}. */
        double[] position(double[] c) {
            double dx = c[0] - ax, dy = c[1] - ay;
            double along = dx * ux + dy * uy;
            // left of the direction of travel in image coordinates (y down)
            double nx = uy, ny = -ux;
            double t = dx * nx + dy * ny;
            Double across = null;
            if (body != null) {
                double fx = ax + ux * along, fy = ay + uy * along;
                double[] edges = run(fx, fy, nx, ny, t);
                if (edges != null && edges[1] - edges[0] > 0)
                    across = (edges[1] - t) / (edges[1] - edges[0]);
            }
            return new double[] {along / length, along, across == null ? Double.NaN : across};
        }

        /** Inside-body run along the normal through (fx, fy) closest to offset t: {low t, high t}. */
        private double[] run(double fx, double fy, double nx, double ny, double t) {
            double reach = Math.hypot(body.getWidth(), body.getHeight());
            double step = 0.5, lo = Double.NaN, hi = Double.NaN, best = Double.MAX_VALUE;
            double[] out = null;
            boolean in = false;
            for (double k = -reach; k <= reach; k += step) {
                int x = (int) Math.floor(fx + nx * k), y = (int) Math.floor(fy + ny * k);
                boolean inside = x >= 0 && y >= 0 && x < body.getWidth() && y < body.getHeight() && body.get(x, y) != 0;
                if (inside && !in)
                    lo = k;
                if (inside)
                    hi = k;
                if (!inside && in || inside && k + step > reach) {
                    double d = t < lo ? lo - t : t > hi ? t - hi : 0;
                    if (d < best) {
                        best = d;
                        out = new double[] {lo, hi};
                    }
                }
                in = inside;
            }
            return out;
        }
    }

    /** A point ROI at (x, y), as clicked. */
    public static PointRoi point(double x, double y) {
        return new PointRoi(x, y);
    }
}

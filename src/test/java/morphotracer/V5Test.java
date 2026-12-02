package morphotracer;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.*;

public class V5Test {

    @Test
    public void eachItemHasItsToolWithinItsType() {
        Item part = new Item("body", Item.Type.PART, true, "");
        assertEquals("polygon", part.toolName());
        part.tool = "freehand";
        assertEquals("freehand", part.toolName());
        part.tool = "polyline";                                       // not an area tool: back to the default
        assertEquals("polygon", part.toolName());
        Item len = new Item("sl", Item.Type.LENGTH, true, "");
        assertEquals("polyline", len.toolName());
        len.tool = "line";
        assertEquals("line", len.toolName());
        assertEquals("multipoint", new Item("rays", Item.Type.COUNT, false, "").toolName());
    }

    @Test
    public void toolIsSavedAndChecked() throws Exception {
        Setup s = CoreTest.setup(Setup.Purpose.BOTH);
        s.item("body").tool = "freehand";
        Setup back = s.copy();
        assertEquals("freehand", back.item("body").tool);
        assertTrue(back.problems().isEmpty());
        back.item("body").tool = "line";
        assertFalse(back.problems().isEmpty());
        Map<String, Object> m = new Item("x", Item.Type.PART, false, "").toMap();
        assertFalse(m.containsKey("tool"));                          // default tool: not written
    }

    @Test
    public void toolNamesAsOnTheButtons() {
        assertEquals("Segmented line", Measures.toolLabel("polyline"));
        assertEquals("polyline", Measures.toolKey("Segmented line"));
        assertEquals("freehand", Measures.toolKey("Freehand"));
    }

    @Test
    public void angleItem() {
        ij.gui.Roi r = new ij.gui.PolygonRoi(new float[] {100, 0, 0}, new float[] {0, 0, 50}, 3, ij.gui.Roi.ANGLE);
        assertEquals(90.0, Measures.angle(r), 1e-9);
        assertTrue(Measures.accepts(Item.Type.ANGLE, r));
        assertFalse(Measures.accepts(Item.Type.ANGLE, new ij.gui.PolygonRoi(new float[] {100, 0, 0}, new float[] {0, 0, 50}, 3, ij.gui.Roi.POLYLINE)));
        View v = new View(1, true);                                   // turned and mirrored: same angle, still an angle
        ij.gui.Roi back = v.toOriginal(v.toDisplay(r, 700, 400), 700, 400);
        assertEquals(ij.gui.Roi.ANGLE, back.getType());
        assertEquals(90.0, Measures.angle(v.toDisplay(r, 700, 400)), 1e-6);
        Setup s = new Setup();
        s.name = "a";
        Item a = new Item("head_angle", Item.Type.ANGLE, true, "");
        s.items.add(a);
        assertEquals("angle", a.toolName());
        assertTrue(Measures.columnNames(s).contains("head_angle_deg"));
        r.setProperty(Measures.ITEM, "head_angle");
        Measures m = Measures.compute(s, java.util.Arrays.asList(r), null, 700, 400, new java.util.ArrayList<String>());
        assertEquals("90", m.columns.get("head_angle_deg"));
    }
}

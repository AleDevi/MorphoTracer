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
}

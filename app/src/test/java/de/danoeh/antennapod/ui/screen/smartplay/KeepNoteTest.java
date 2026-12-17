package de.danoeh.antennapod.ui.screen.smartplay;

import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;

import static org.junit.Assert.assertEquals;

public class KeepNoteTest {

    @Test
    public void testNoteText() {
        assertEquals("Security Now (Audio) - 1109 - 12/15/26\n1:11:03\n",
                KeepNote.text("Security Now (Audio)", "SN 1109: Content Control via DNS - DNS Filtering Fiasco",
                        "1109", "12/15/26", 4263000));
    }

    @Test
    public void testDate() {
        assertEquals("12/15/26", KeepNote.date(new GregorianCalendar(2026, Calendar.DECEMBER, 15).getTime()));
        assertEquals("3/5/27", KeepNote.date(new GregorianCalendar(2027, Calendar.MARCH, 5).getTime()));
    }

    @Test
    public void testPosition() {
        assertEquals("0:00", KeepNote.position(0));
        assertEquals("5:07", KeepNote.position(307000));
        assertEquals("1:11:03", KeepNote.position(4263999));
        assertEquals("0:00", KeepNote.position(-1));
    }

    @Test
    public void testMissingParts() {
        assertEquals("Some episode\n2:00\n", KeepNote.text(null, "Some episode", null, null, 120000));
        assertEquals("Show - 42\n0:05\n", KeepNote.text("Show", "Episode title", "42", "", 5000));
    }
}

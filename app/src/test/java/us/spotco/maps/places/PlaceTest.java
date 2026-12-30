package us.spotco.maps.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class PlaceTest {

    @Test
    public void onlyOneEmojiIsKept() {
        assertEquals("🍕", Place.firstEmoji(" 🍕🍺 "));
        assertEquals("👍🏽", Place.firstEmoji("👍🏽x"));
        assertEquals("👨‍👩‍👧", Place.firstEmoji("👨‍👩‍👧"));
        assertEquals("🇩🇪", Place.firstEmoji("🇩🇪🇫🇷"));
        assertEquals("❤️", Place.firstEmoji("❤️"));
        assertEquals("ℹ️", Place.firstEmoji("ℹ️"));
        assertEquals("1️⃣", Place.firstEmoji("1️⃣"));
        assertNull(Place.firstEmoji("abc"));
        assertNull(Place.firstEmoji("7"));
        assertNull(Place.firstEmoji(""));
    }

    @Test
    public void eitherListOrIcon() {
        assertNull(new Place("A", 1, 2, null, null, "🍕", "Food").icon);
        assertEquals("🍕", new Place("A", 1, 2, null, null, "🍕", " ").icon);
    }
}

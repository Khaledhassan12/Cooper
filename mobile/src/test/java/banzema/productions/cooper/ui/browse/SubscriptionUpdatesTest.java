package banzema.productions.cooper.ui.browse;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class SubscriptionUpdatesTest {
    @Test public void countsRecentUnwatchedUniqueUploadsAfterLastVisit() {
        long now = 4 * 24 * 60 * 60_000L;
        Map<String, Integer> counts = SubscriptionUpdates.count(Arrays.asList(
                new SubscriptionUpdates.Upload("a", "old", 1, false),
                new SubscriptionUpdates.Upload("a", "seen", now - 100, false),
                new SubscriptionUpdates.Upload("a", "fresh", now - 10, false),
                new SubscriptionUpdates.Upload("a", "fresh", now - 10, false),
                new SubscriptionUpdates.Upload("a", "watched", now - 5, false),
                new SubscriptionUpdates.Upload("a", "watched", now - 5, true),
                new SubscriptionUpdates.Upload("b", "future", now + 10, false),
                new SubscriptionUpdates.Upload("c", "fresh2", now - 5, false)
        ), Collections.singletonMap("a", now - 50), now);
        assertEquals(Integer.valueOf(1), counts.get("a"));
        assertEquals(Integer.valueOf(1), counts.get("c"));
        assertFalse(counts.containsKey("b"));
    }
}

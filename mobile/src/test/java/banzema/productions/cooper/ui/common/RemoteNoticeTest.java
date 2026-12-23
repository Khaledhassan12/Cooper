package banzema.productions.cooper.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
public class RemoteNoticeTest {
    @Test
    public void disabledOrEmptyPayloadReturnsNull() {
        assertNull(RemoteNotice.parse("{\"enabled\":false,\"id\":\"n1\",\"message\":\"Hi\"}", 10));
        assertNull(RemoteNotice.parse("{\"enabled\":true,\"id\":\"\",\"message\":\"Hi\"}", 10));
        assertNull(RemoteNotice.parse("{\"enabled\":true,\"id\":\"n1\",\"message\":\"\"}", 10));
        assertNull(RemoteNotice.parse("not json", 10));
    }

    @Test
    public void parsesValidNoticeWithActionAndReportFlag() {
        String json = "{"
                + "\"enabled\":true,"
                + "\"id\":\"notice-42\","
                + "\"title\":\"Heads up\","
                + "\"message\":\"New build soon.\","
                + "\"buttonText\":\"Open\","
                + "\"buttonUrl\":\"https://github.com/Khaledhassan12/Cooper\","
                + "\"showReportButton\":true,"
                + "\"dismissible\":false"
                + "}";
        RemoteNotice.Notice notice = RemoteNotice.parse(json, 100);
        assertNotNull(notice);
        assertEquals("notice-42", notice.id);
        assertEquals("Heads up", notice.title);
        assertEquals("New build soon.", notice.message);
        assertEquals("Open", notice.buttonText);
        assertEquals("https://github.com/Khaledhassan12/Cooper", notice.buttonUrl);
        assertTrue(notice.showReportButton);
        assertFalse(notice.dismissible);
    }

    @Test
    public void respectsVersionBoundsAndSafeUrls() {
        String json = "{\"enabled\":true,\"id\":\"n2\",\"message\":\"Update\",\"minVersionCode\":20,\"maxVersionCode\":30}";
        assertNull(RemoteNotice.parse(json, 19));
        assertNotNull(RemoteNotice.parse(json, 20));
        assertNotNull(RemoteNotice.parse(json, 30));
        assertNull(RemoteNotice.parse(json, 31));

        assertTrue(RemoteNotice.isSafeWebUrl("https://example.com"));
        assertTrue(RemoteNotice.isSafeWebUrl("http://example.com"));
        assertFalse(RemoteNotice.isSafeWebUrl("javascript:alert(1)"));
        assertFalse(RemoteNotice.isSafeWebUrl("file:///etc/passwd"));
    }
}

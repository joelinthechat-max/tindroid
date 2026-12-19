package co.tinode.tindroid.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class FcmPayloadSanitizerTest {
    @Test
    public void retainsOnlyFieldsRequiredForOutOfBandRouting() {
        Map<String, String> payload = new HashMap<>();
        payload.put("what", "msg");
        payload.put("topic", "grp123");
        payload.put("seq", "42");
        payload.put("xfrom", "usr123");
        payload.put("content", "private message");
        payload.put("rc", "private rich preview");
        payload.put("attachment", "private-file-name.jpg");
        payload.put("key", "sensitive-key");

        Map<String, String> result = FcmPayloadSanitizer.routingFields(payload);

        assertEquals(4, result.size());
        assertEquals("msg", result.get("what"));
        assertEquals("grp123", result.get("topic"));
        assertEquals("42", result.get("seq"));
        assertEquals("usr123", result.get("xfrom"));
        assertFalse(result.containsKey("content"));
        assertFalse(result.containsKey("rc"));
        assertFalse(result.containsKey("attachment"));
        assertFalse(result.containsKey("key"));
    }
}

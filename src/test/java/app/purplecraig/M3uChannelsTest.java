package app.purplecraig;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class M3uChannelsTest {
    private static final String URL = "https://media.example.invalid/a.m3u8";
    private static Map<String, Map<String, String>> parse(String fixture) throws Exception {
        return M3uChannels.read(new BufferedReader(new StringReader("#EXTM3U\n" + fixture)));
    }

    @Test public void groupOmissionDoesNotInheritPreviousChannel() throws Exception {
        Map<String, Map<String, String>> data = parse(
            "#EXTINF:-1 group-title=\"News\",First\n" + URL + "\n#EXTINF:-1,Second\n" + URL);
        assertEquals(URL, data.get("News").get("First"));
        assertEquals(URL, data.get("Other").get("Second"));
    }

    @Test public void commasInMetadataDoNotChangeTheName() throws Exception {
        assertEquals(URL, parse("#EXTINF:-1 group-title=\"News, local\",Actual, title\n"
            + URL).get("News, local").get("Actual, title"));
    }

    @Test public void malformedMetadataDoesNotCrashOrAttachToNextUrl() throws Exception {
        assertTrue(parse("#EXTINF:-1 group-title=\"broken,Bad\n" + URL
            + "\n#EXTINF:-1 no-title-separator\n" + URL + "\n#EXTINF:-1,   \n" + URL).isEmpty());
    }

    @Test public void unsupportedUrlConsumesItsRecord() throws Exception {
        assertTrue(parse("#EXTINF:-1,Not supported\nhttp://example.invalid\n" + URL).isEmpty());
    }

    @Test public void harmlessCommentsAndSpacingRemainSupported() throws Exception {
        assertEquals(URL, parse("  #EXTINF:-1 group-title=\"\", Local \n# note\n\n  "
            + URL).get("Other").get("Local"));
    }

    @Test public void newRecordReplacesUnfinishedRecord() throws Exception {
        Map<String, Map<String, String>> data = parse("#EXTINF:-1,First\n#EXTINF:-1,Next\n" + URL);
        assertFalse(data.get("Other").containsKey("First"));
        assertEquals(URL, data.get("Other").get("Next"));
    }
    @Test public void incompleteOrMalformedHttpsDoesNotBecomeAChannel() throws Exception {
        String[] bad = {"https://", "https:///missing-authority.m3u8", "https://example.invalid:0/live",
            "https://example.invalid:65536/live", "https://example.invalid/white space/live",
            "https://example.invalid/%invalid", "https://bad host/live"};
        for (String url : bad) {
            assertTrue(parse("#EXTINF:-1,Bad\n" + url + "\n" + URL).isEmpty());
        }
    }

    @Test public void rejectsEmbeddedCredentialsAndKeepsFollowingIndependentRecord() throws Exception {
        Map<String, Map<String, String>> data = parse("#EXTINF:-1,Do not show\n"
            + "https://example-user:example-secret@media.example.invalid/live\n"
            + "#EXTINF:-1,Safe fixture\n" + URL);
        assertFalse(data.get("Other").containsKey("Do not show"));
        assertEquals(URL, data.get("Other").get("Safe fixture"));
    }

    @Test public void preservesValidEncodedQueryAndExplicitPort() throws Exception {
        String encoded = "https://media.example.invalid:8443/a%20b.m3u8?label=example%20only&count=2";
        assertEquals(encoded, parse("#EXTINF:-1,Fixture\n" + encoded).get("Other").get("Fixture"));
    }
}

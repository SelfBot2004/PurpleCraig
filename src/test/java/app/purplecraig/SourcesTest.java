package app.purplecraig;
import org.junit.Test;
import org.json.JSONObject;
import static org.junit.Assert.*;

public class SourcesTest {
    @Test public void movie() { assertTrue(Sources.stream("tt1254207").endsWith("/movie/tt1254207.json")); }
    @Test public void episode() { assertTrue(Sources.stream("tt0096697:2:3").endsWith("/series/tt0096697:2:3.json")); }
    @Test(expected=IllegalArgumentException.class) public void incomplete() { Sources.stream("tt0096697:2"); }
    @Test public void pack() throws Exception {
        String hash="0123456789012345678901234567890123456789";
        assertEquals("magnet:?xt=urn:btih:"+hash+"&so=0",Sources.link(new JSONObject().put("infoHash",hash).put("fileIdx",0)));
    }
    @Test public void invalid() throws Exception { assertEquals("",Sources.link(new JSONObject().put("url","intent://bad"))); }
}

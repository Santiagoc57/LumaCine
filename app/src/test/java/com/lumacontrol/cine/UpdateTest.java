package com.lumacontrol.cine;

import static org.junit.Assert.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class UpdateTest {
    private static final String CHANNEL = "https://github.com/Santiagoc57/LumaCine/releases";

    private static JSONObject release(String version) throws Exception {
        String tag = "cine-v" + version, file = "LumaCine-" + version + ".apk";
        JSONObject asset = new JSONObject().put("name", file).put("state", "uploaded")
                .put("browser_download_url", CHANNEL + "/download/" + tag + "/" + file);
        return new JSONObject().put("tag_name", tag).put("draft", false).put("prerelease", false)
                .put("assets", new JSONArray().put(asset));
    }

    private static JSONObject asset(JSONObject r) throws Exception {
        return r.getJSONArray("assets").getJSONObject(0);
    }

    @Test public void offersTheHighestVersionOfThisApp() throws Exception {
        JSONArray list = new JSONArray().put(release("4.0").put("draft", true))
                .put(release("3.8").put("prerelease", true)).put(release("3.7.5").put("body", " nuevo "))
                .put(release("3.7.4")).put(release("3.7"));
        assertArrayEquals(new String[]{"3.7.5", CHANNEL + "/download/cine-v3.7.5/LumaCine-3.7.5.apk", "nuevo"},
                Update.pick(list.toString()));
    }

    @Test public void requiresExactProjectTagVersionAndAsset() throws Exception {
        JSONObject r = release("3.7.5");
        String url = asset(r).getString("browser_download_url");
        for (String other : new String[]{url.replace("LumaCine/", "Other/"), url.replace("https:", "http:"),
                url.replace("cine-v3.7.5", "cine-v3.7"), url.replace("5.apk", "6.apk"),
                url.replace("github.com", "example.com"), url + "?file=other.apk"}) {
            asset(r).put("browser_download_url", other);
            assertNull(Update.pick(new JSONArray().put(r).toString()));
        }
        asset(r).put("browser_download_url", url).put("state", "starter");
        assertNull(Update.pick(new JSONArray().put(r).toString()));
        asset(r).put("state", "uploaded").put("name", "Test.apk");
        assertNull(Update.pick(new JSONArray().put(r).toString()));
    }

    @Test public void invalidMetadataDoesNotHideValidUpdates() throws Exception {
        JSONArray list = new JSONArray().put(JSONObject.NULL).put(release("13.1-test"))
                .put(release("10.1.0.0")).put(release("6.0").put("tag_name", "via-v6.0"))
                .put(release("4.0").put("assets", new JSONArray().put(7))).put(release("3.7"));
        assertEquals("3.7", Update.pick(list.toString())[0]);
        assertNull(Update.pick("[]"));
    }

    @Test public void inviteIncludesTheOfficialChannel() {
        assertTrue(Invite.message().contains(CHANNEL + "/latest"));
    }

    @Test public void comparesVersionsAsNumbers() {
        assertTrue(Update.newer("1.10", "1.9"));
        assertTrue(Update.newer("1.2.1", "1.2"));
        assertFalse(Update.newer("1.2", "1.2"));
        assertFalse(Update.newer("1.2", "1.2.1"));
        assertTrue(Update.newer("2.0", "1.9.9"));
    }
}

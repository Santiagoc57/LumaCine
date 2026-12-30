package com.lumacontrol.cine;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class GuestOffersTest {
    private JSONObject film() throws Exception {
        JSONObject d=new JSONObject("{id:841,runtime:90,offers:{region:CO,flatrate:[{id:8,name:Netflix}],"
                +"rent:[{id:2,name:'Apple TV'}],buy:[{id:3,name:Netflix}],free:[],ads:[]}}");
        d.put("offersAt",System.currentTimeMillis());
        return new JSONObject("{type:movie,id:841}").put("details",d);
    }

    private Tonight rules(String country, String id) {
        return new Tonight("both",90,country,Collections.emptySet(),Collections.singleton(id),Collections.emptySet(),true);
    }

    @Test public void countryAccessTypeAndDurationMustAllMatch() throws Exception {
        JSONObject item=film();
        assertTrue(rules("CO","8").fits(item));
        assertFalse(rules("CO","2").fits(item));
        assertFalse(rules("CO","3").fits(item));
        assertFalse(rules("ES","8").fits(item));
        assertEquals("Netflix",GuestOffers.summary(item,"CO",Collections.singleton("8")));
        item.getJSONObject("details").put("runtime",91);
        assertFalse(rules("CO","8").fits(item));
        item.getJSONObject("details").put("runtime",0);
        assertTrue(rules("CO","8").needsVerification(item));
    }

    @Test public void staleIncompleteWrongIdentityAndMissingOffersFailClosed() throws Exception {
        JSONObject stale=film(), wrong=film(), broken=film(), empty=film();
        stale.getJSONObject("details").put("offersAt",1);
        wrong.getJSONObject("details").put("id",438631);
        broken.getJSONObject("details").getJSONObject("offers").remove("flatrate");
        empty.getJSONObject("details").remove("offers");
        for(JSONObject item:Arrays.asList(stale,wrong,broken,empty,film().put("type","tv"))) {
            assertTrue(rules("CO","8").needsVerification(item));
            assertFalse(rules("CO","8").fits(item));
        }
    }

    @Test public void validEmptySubscriptionIsDistinctFromFailure() throws Exception {
        JSONObject it=film();
        it.getJSONObject("details").getJSONObject("offers").put("flatrate",new JSONArray());
        assertFalse(rules("CO","8").needsVerification(it));
        assertFalse(rules("CO","8").fits(it));
        assertTrue(GuestOffers.summary(it,"CO",Collections.emptySet()).contains("Apple TV"));
        assertTrue(new Tonight("new",90,"CO",Collections.emptySet(),Collections.emptySet(),Collections.emptySet(),true).fits(it));
    }

    @Test public void selectionsContainIdsOnlyAndRejectInvalidOptions() throws Exception {
        JSONObject body=GuestOffers.discoverBody("CO",new LinkedHashSet<>(Arrays.asList("8","1899")),120,1);
        assertEquals(6,body.length());
        assertEquals("discover",body.getString("action"));
        assertEquals("CO",body.getString("region"));
        assertEquals(120,body.getInt("maxMinutes"));
        assertEquals("[8,1899]",body.getJSONArray("providers").toString());
        assertThrows(IllegalArgumentException.class,()->GuestOffers.discoverBody("CO",Collections.singleton("8|9"),90,1));
        JSONArray rows=new JSONArray("[null,{id:8,name:Netflix},{id:8,name:Repeated},{id:0,name:Bad},{id:10,name:''}]");
        assertEquals(Collections.singletonMap("8","Netflix"),GuestOffers.providers(rows));
    }
}

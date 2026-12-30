package com.lumacontrol.cine;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
import java.io.StringReader;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public class GoogleShelfTest {
    private JSONObject accountPage(int n, int id) throws JSONException {
        JSONObject film = new JSONObject().put("id",id).put("original_title","Dune")
                .put("release_date","1984-12-14").put("rating",8.5).put("poster_path",JSONObject.NULL);
        return new JSONObject().put("page",n).put("total_pages",2).put("total_results",2)
                .put("results",new JSONArray().put(film));
    }

    @Test public void migrationIncludesEntriesWithoutPostersAndOriginalTitles() throws Exception {
        List<JSONObject> rows = ShelfMigration.snapshot("movie",n -> accountPage(n,800+n));
        assertEquals(2,rows.size());
        assertEquals("Dune",rows.get(0).getString("title"));
        assertEquals(802,rows.get(1).getInt("id"));
        assertEquals(8.5,rows.get(0).getDouble("mine"),0.001);
        assertTrue(ShelfMigration.snapshot("tv",n -> accountPage(n,1).put("total_pages",0)
                .put("total_results",0).put("results",new JSONArray())).isEmpty());
    }

    @Test public void incompleteOrRepeatedAccountPagesAbortTheTransfer() {
        assertThrows(IOException.class,() -> ShelfMigration.snapshot("movie",n -> accountPage(n,841)));
        assertThrows(IOException.class,() -> ShelfMigration.snapshot("movie",n -> accountPage(n,n).put("total_results",3)));
        assertThrows(IOException.class,() -> ShelfMigration.snapshot("movie",n -> {
            if (n==2) throw new IOException();
            return accountPage(n,841);
        }));
    }

    private JSONObject dune() throws Exception {
        return new JSONObject().put("type","movie").put("id",841).put("title","Dune").put("year","1984")
                .put("session","LOCAL_SESSION").put("tmdb","UNRELATED").put("overview","LONG_TEXT");
    }

    static class FakeDrive implements DriveVault.Transport {
        String owner = "owner1";
        Map<String,String> names = new LinkedHashMap<>(), files = new LinkedHashMap<>();
        boolean fail;
        int reads, creates, updates;
        @Override public String call(String path,String type,byte[] bytes,boolean patch) throws Exception {
            if (path.contains("/about?")) return new JSONObject().put("user",new JSONObject().put("permissionId",owner)).toString();
            assertFalse(path.contains("access_token"));
            if (bytes == null && path.contains("spaces=appDataFolder")) {
                JSONArray a = new JSONArray();
                for (String id : names.keySet()) a.put(new JSONObject().put("name",names.get(id)).put("id",id));
                return new JSONObject().put("files",a).toString();
            }
            String id=path.split("\\?")[0].replaceAll("^.*/","");
            if (bytes == null) { reads++; return files.get(id); }
            if (fail) throw new IOException("offline");
            String payload = new String(bytes,StandardCharsets.UTF_8);
            if (patch) {
                assertTrue(files.containsKey(id));
                updates++;
            } else {
                assertTrue(type.startsWith("multipart/related"));
                String boundary = type.split("boundary=")[1];
                String[] parts = payload.split("--" + boundary);
                JSONObject meta = new JSONObject(parts[1].split("\r\n\r\n")[1]);
                assertEquals("appDataFolder",meta.getJSONArray("parents").getString(0));
                id = "file" + (++creates);
                names.put(id,meta.getString("name"));
                payload = parts[2].split("\r\n\r\n")[1].trim();
            }
            files.put(id,payload);
            return new JSONObject().put("id",id).toString();
        }
    }

    @Test public void restoresHistoryWatchlistCollectionsAndRatingsOnAnotherDevice() throws Exception {
        GoogleShelf old=new GoogleShelf("old"), fresh=new GoogleShelf("new");
        FakeDrive f=new FakeDrive();
        DriveVault cloud=new DriveVault(f);
        old.view(dune(),"1999-12-31",7.5);
        old.view(dune(),"2021-10-16",8);
        old.change(dune(),GoogleShelf.WATCH,true);
        old.change(dune(),GoogleShelf.FAV,true);
        old.change(null,"list:friday","Viernes");
        old.change(dune(),"list:friday",true);
        cloud.sync("owner1",old,true);
        GoogleShelf restored=cloud.sync("owner1",fresh,false);
        assertEquals(2,restored.rows(GoogleShelf.VIEW).size());
        assertEquals("2021-10-16",restored.rows(GoogleShelf.VIEW).get(0).getString("date"));
        assertEquals(8,restored.rating(GoogleShelf.movie(dune())),0);
        assertEquals("Viernes",restored.collections().get("list:friday"));
        for (String field : Arrays.asList("list:friday",GoogleShelf.WATCH,GoogleShelf.FAV))
            assertEquals("movie:841",restored.rows(field).get(0).getString("key"));
        assertEquals(1,f.creates);
        assertEquals(0,f.updates);
        for (String secret : Arrays.asList("LOCAL_SESSION","UNRELATED","LONG_TEXT","session","access_token"))
            assertFalse(f.files.get("file1").contains(secret));
    }

    @Test public void closureAcrossTwoDevicesDoesNotResurrectADeletedTitle() throws Exception {
        GoogleShelf a=new GoogleShelf("a"), b=new GoogleShelf("b");
        FakeDrive f=new FakeDrive();
        DriveVault cloud=new DriveVault(f);
        a.change(dune(),GoogleShelf.WATCH,true);
        a=cloud.sync("owner1",a,true);
        b=cloud.sync("owner1",b,false);
        b.change(dune(),GoogleShelf.WATCH,false);
        b.change(dune(),GoogleShelf.FAV,true);
        a.change(dune(),GoogleShelf.SCORE,8.5);
        cloud.sync("owner1",b,true);
        a=cloud.sync("owner1",a,true);
        assertEquals(2,f.creates);
        assertEquals(1,f.updates);
        GoogleShelf c=cloud.sync("owner1",new GoogleShelf("third"),false);
        assertEquals(0,c.rows(GoogleShelf.WATCH).size());
        assertEquals(1,c.rows(GoogleShelf.FAV).size());
        assertEquals(8.5,c.rating(GoogleShelf.movie(dune())),0);
    }

    @Test public void refusesMismatchedDriveBeforeReadingOrWriting() throws Exception {
        FakeDrive f=new FakeDrive();
        assertThrows(IOException.class,() -> new DriveVault(f).sync("other",new GoogleShelf("B"),true));
        assertEquals(0,f.creates+f.reads+f.updates);
        assertThrows(IOException.class,() -> DriveVault.authorized(""));
    }

    @Test public void failuresDoNotReplaceLocalOrRemoteData() throws Exception {
        FakeDrive f=new FakeDrive();
        GoogleShelf shelf=new GoogleShelf("old");
        shelf.change(dune(),GoogleShelf.WATCH,true);
        f.fail=true;
        assertThrows(IOException.class,()->new DriveVault(f).sync("owner1",shelf,true));
        assertEquals(1,shelf.rows(GoogleShelf.WATCH).size());
        f.fail=false;
        new DriveVault(f).sync("owner1",shelf,true);
        f.files.put("file1","{\"schema\":2}");
        assertThrows(JSONException.class,()->new DriveVault(f).sync("owner1",shelf,true));
        assertEquals(0,f.updates);
        assertTrue(f.files.get("file1").contains("schema"));
    }

    @Test public void importRequiresNoTmdbSessionAndNeverInventsDates() throws Exception {
        GoogleShelf s=new GoogleShelf("A");
        HistoryCsv csv=HistoryCsv.read(new StringReader("Name,Year,Rating,Watched Date\nDune,1984,4,\nDune,2021,4.5,2021-10-25"),false);
        s.importCsv(csv,false);
        s.importCsv(csv,false);
        assertEquals(2,s.rows(GoogleShelf.VIEW).size());
        assertEquals(2,s.rows(GoogleShelf.SCORE).size());
        assertEquals("?",s.rows(GoogleShelf.VIEW).get(1).getString("date"));
        s.importCsv(HistoryCsv.read(new StringReader("Title,Const,Year\nCoco,tt2380307,2017"),true),true);
        assertEquals("tt2380307",s.rows(GoogleShelf.WATCH).get(0).getString("key"));
        assertEquals(2,s.rows(GoogleShelf.VIEW).size());
    }

    @Test public void repeatedDatesAndBackupMigration() throws Exception {
        GoogleShelf lib=new GoogleShelf("old");
        String rows=new JSONArray().put(dune().put("score",7).put("date","2020-03-12")).toString();
        ShelfMigration.diary(lib,rows);
        ShelfMigration.diary(lib,rows);
        assertEquals(1,lib.rows(GoogleShelf.VIEW).size());
        assertEquals(7,lib.rating(GoogleShelf.movie(dune())),0);
        assertThrows(JSONException.class,()->lib.change(dune(),"view:not-a-date",true));
        assertThrows(JSONException.class,()->lib.change(dune(),"session","UNRELATED"));
    }
}

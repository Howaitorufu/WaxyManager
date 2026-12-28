package com.waxy.manager;
import org.json.*;
import java.util.*;

public class CatalogTest {
    static JSONObject asset(String name,String hash) throws Exception {
        return new JSONObject().put("name",name).put("browser_download_url","https://github.com/x/y/releases/download/v1/"+name).put("digest",hash).put("state","uploaded").put("size",123);
    }
    static JSONObject release(String tag,String date,boolean pre,boolean draft,JSONArray assets)throws Exception{
        return new JSONObject().put("tag_name",tag).put("published_at",date).put("prerelease",pre).put("draft",draft).put("body","notes").put("assets",assets);
    }
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        String h="sha256:"+new String(new char[64]).replace('\0','a'), other="sha256:"+new String(new char[64]).replace('\0','b');
        JSONArray files=new JSONArray().put(asset("WaxyTV-latest.apk",h)).put(asset("WaxyTV.v0.5.18.apk",h)).put(asset("other.apk",other)).put(asset("notes.zip",""));
        JSONArray raw=new JSONArray()
            .put(release("v0.5.17","2026-12-27T09:00:00Z",false,false,files))
            .put(release("v0.5.18","2026-12-28T09:00:00Z",false,false,files))
            .put(release("v0.5.19-alpha","2026-12-29T09:00:00Z",true,false,files))
            .put(release("v0.5.20","2026-12-30T09:00:00Z",false,true,files))
            .put(release("v0.5.21","2026-12-31T09:00:00Z",false,false,new JSONArray()));
        JSONArray history=Github.parseHistory(raw);
        check(history.length()==3,"Exclude drafts and releases without APK");
        Entry e=new Entry();e.history=history;Github.applyLatest(e,true);check(e.tag.equals("v0.5.19-alpha"),"Latest pre-release");
        Github.applyLatest(e,false);check(e.tag.equals("v0.5.18"),"Latest stable");
        check(Github.distinctAssets(e.assets).size()==2,"Collapse same hash aliases, retain distinct variants");
        check(Github.distinctAssets(e.assets).get(0).name.equals("WaxyTV.v0.5.18.apk"),"Prefer versioned file");
        e.localDowngrade=true;Entry saved=Entry.from(e.json());check(saved.history.length()==3&&saved.localDowngrade,"Persist history and prepared downgrade");
        List<Entry> list=new ArrayList<>();Entry old=new Entry();old.name="WaxyManager";old.repo="Howaitorufu/WaxyManager";old.pkg="com.waxy.manager";list.add(old);list.add(e);Store.ensureManager(list);
        check(list.size()==2&&Store.manager(list)==old&&old.signer.equals("b754d84c4f62b5a52af16ad6b3bd1dc55dea3de7c234e3d5cdb368425fd3b84d"),"Migrate manager entry");
        check(InstalledApps.isWaxy("fr.waxy.iptv","TV")&&InstalledApps.isWaxy("com.example.some","Waxy Example")&&!InstalledApps.isWaxy("com.android.settings","Paramètres"),"Identify installed Waxy applications");
        check(ReleaseVersion.compare("v0.5.17","0.5.18")<0&&ReleaseVersion.compare("v0.5.19","0.5.18")>0,"Version direction");
        System.out.println("Catalog/history/migration: 9 tests passed");
    }
}

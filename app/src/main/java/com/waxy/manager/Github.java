package com.waxy.manager;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

final class Github {
    static String repo(String raw){
        String s=raw.trim().replaceFirst("(?i)^https://github\\.com/","").replaceAll("/+$","").replaceFirst("\\.git$","");
        if(!s.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}")||s.contains(".."))throw new IllegalArgumentException("Dépôt attendu : propriétaire/nom");
        return s;
    }
    static String owner(String raw){String s=raw.trim();if(!s.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}"))throw new IllegalArgumentException("Nom GitHub invalide");return s;}
    static JSONArray apkAssets(JSONObject release){
        JSONArray a=release.optJSONArray("assets"),valid=new JSONArray();
        for(int i=0;a!=null&&i<a.length();i++){
            JSONObject p=a.optJSONObject(i);if(p==null)continue;String n=p.optString("name");
            if(!n.toLowerCase(Locale.ROOT).endsWith(".apk")||!p.optString("state","uploaded").equals("uploaded"))continue;
            try{Net.https(p.optString("browser_download_url"));valid.put(p);}catch(Exception ignored){}
        }
        return valid;
    }
    // Keep distinct APK variants, but collapse identical aliases such as WaxyTV-latest.apk.
    static List<Entry.Asset> distinctAssets(JSONArray raw){
        ArrayList<Entry.Asset> all=new ArrayList<>();
        HashSet<String> seen=new HashSet<>();
        ArrayList<Entry.Asset> parsed=new ArrayList<>();
        for(int i=0;i<raw.length();i++){JSONObject j=raw.optJSONObject(i);if(j!=null)parsed.add(Entry.Asset.from(j));}
        parsed.sort((x,y)->Boolean.compare(x.name.toLowerCase(Locale.ROOT).contains("latest"),y.name.toLowerCase(Locale.ROOT).contains("latest")));
        for(Entry.Asset a:parsed){String h=a.hash;
            String key=h!=null&&h.matches("(?i)sha256:[a-f0-9]{64}")?h.toLowerCase(Locale.ROOT):a.url;
            if(seen.add(key))all.add(a);
        }
        return all;
    }
    static JSONArray parseHistory(JSONArray rs){
        ArrayList<JSONObject> good=new ArrayList<>();
        for(int i=0;i<rs.length();i++){
            JSONObject r=rs.optJSONObject(i);if(r==null||r.optBoolean("draft"))continue;
            String date=r.optString("published_at");if(date.isEmpty()||date.equals("null"))continue;
            JSONArray files=apkAssets(r);if(files.length()==0)continue;
            try{JSONObject clean=new JSONObject();clean.put("tag_name",r.optString("tag_name")).put("body",r.optString("body")).put("published_at",date).put("prerelease",r.optBoolean("prerelease")).put("assets",files);good.add(clean);}catch(JSONException ignored){}
        }
        good.sort((x,y)->y.optString("published_at").compareTo(x.optString("published_at")));
        JSONArray a=new JSONArray();for(JSONObject item:good)a.put(item);return a;
    }
    static void applyLatest(Entry e,boolean includePre){
        JSONObject best=null;for(int i=0;i<e.history.length();i++){JSONObject r=e.history.optJSONObject(i);if(r!=null&&(includePre||!r.optBoolean("prerelease"))){best=r;break;}}
        if(best==null){clearRelease(e,includePre?"Aucune Release publique avec APK":"Aucune Release stable avec APK");return;}
        e.tag=best.optString("tag_name");e.notes=best.optString("body");e.published=best.optString("published_at");e.assets=best.optJSONArray("assets");
        e.checked=System.currentTimeMillis();e.status=best.optBoolean("prerelease")?"Préversion publiée":"Release stable";
    }
    static boolean release(Entry e,boolean includePre,AtomicBoolean cancel)throws Exception{
        JSONArray rs;
        try{rs=new JSONArray(Net.json("https://api.github.com/repos/"+repo(e.repo)+"/releases?per_page=30&page=1",cancel));}
        catch(Net.HttpError f){if(f.code==404){clearRelease(e,"Dépôt public introuvable ou inaccessible");e.history=new JSONArray();return false;}throw f;}
        e.history=parseHistory(rs);applyLatest(e,includePre);
        return e.assets.length()>0;
    }
    // Query the full available version history on demand (up to 300 published releases).
    static JSONArray fullHistory(Entry e,AtomicBoolean cancel)throws Exception{
        JSONArray raw=new JSONArray();HashSet<String> tags=new HashSet<>();
        for(int page=1;page<=10;page++){
            JSONArray one=new JSONArray(Net.json("https://api.github.com/repos/"+repo(e.repo)+"/releases?per_page=30&page="+page,cancel));
            for(int i=0;i<one.length();i++){JSONObject r=one.optJSONObject(i);if(r!=null&&tags.add(r.optString("tag_name")))raw.put(r);}
            if(one.length()<30)break;
        }
        return parseHistory(raw);
    }
    private static void clearRelease(Entry e,String status){e.status=status;e.tag="";e.assets=new JSONArray();e.notes="";e.published="";e.checked=System.currentTimeMillis();}
    static List<String> discover(String name,AtomicBoolean cancel)throws Exception{
        JSONArray a=new JSONArray(Net.json("https://api.github.com/users/"+owner(name)+"/repos?type=owner&sort=updated&per_page=100",cancel));List<String> all=new ArrayList<>();
        for(int i=0;i<a.length();i++){
            JSONObject r=a.optJSONObject(i);if(r==null||r.optBoolean("private")||r.optBoolean("fork")||r.optBoolean("archived"))continue;
            if(!r.optString("name").toLowerCase(Locale.ROOT).startsWith("waxy"))continue;
            try{all.add(repo(r.getString("full_name")));}catch(Exception ignored){}
            if(all.size()>=16)break;
        }
        return all;
    }
}

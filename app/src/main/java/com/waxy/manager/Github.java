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
    static boolean release(Entry e,boolean includePre,AtomicBoolean cancel)throws Exception{
        JSONArray rs;
        try{rs=new JSONArray(Net.json("https://api.github.com/repos/"+repo(e.repo)+"/releases?per_page=30",cancel));}
        catch(Net.HttpError f){if(f.code==404){clearRelease(e,"Dépôt public introuvable ou inaccessible");return false;}throw f;}
        JSONObject best=null;JSONArray selected=null;
        for(int i=0;i<rs.length();i++){
            JSONObject r=rs.optJSONObject(i);
            if(r==null||r.optBoolean("draft")||(!includePre&&r.optBoolean("prerelease")))continue;
            String published=r.optString("published_at");
            if(published.isEmpty()||published.equals("null"))continue;
            JSONArray files=apkAssets(r);if(files.length()==0)continue;
            if(best==null||published.compareTo(best.optString("published_at"))>0){best=r;selected=files;}
        }
        if(best==null){clearRelease(e,includePre?"Aucune Release publique avec APK":"Aucune Release stable avec APK");return false;}
        e.tag=best.optString("tag_name");e.notes=best.optString("body");e.published=best.optString("published_at");e.assets=selected;
        e.checked=System.currentTimeMillis();e.status=best.optBoolean("prerelease")?"Préversion publiée":"Release stable";
        return true;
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

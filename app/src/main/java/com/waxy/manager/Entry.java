package com.waxy.manager;
import org.json.*;
import java.util.*;

final class Entry {
    String id=UUID.randomUUID().toString(), name="", repo="", direct="", pkg="", signer="";
    String tag="", notes="", published="", status="", localVersion="", localSha="", localOrigin="";
    long localCode=0, checked=0;
    boolean bundled=false, hidden=false, localDowngrade=false;
    JSONArray assets=new JSONArray(), history=new JSONArray();
    static Entry from(JSONObject j){
        Entry e=new Entry();
        e.id=j.optString("id",e.id); e.name=j.optString("name"); e.repo=j.optString("repo"); e.direct=j.optString("direct");
        e.pkg=j.optString("pkg");e.signer=j.optString("signer");e.tag=j.optString("tag");e.notes=j.optString("notes");e.published=j.optString("published");e.status=j.optString("status");
        e.localVersion=j.optString("localVersion");e.localSha=j.optString("localSha");e.localOrigin=j.optString("localOrigin");e.localCode=j.optLong("localCode");e.checked=j.optLong("checked");e.bundled=j.optBoolean("bundled");e.hidden=j.optBoolean("hidden");e.localDowngrade=j.optBoolean("localDowngrade");
        JSONArray a=j.optJSONArray("assets");if(a!=null)e.assets=a;JSONArray h=j.optJSONArray("history");if(h!=null)e.history=h;return e;
    }
    JSONObject json(){
        JSONObject j=new JSONObject();
        try{j.put("id",id).put("name",name).put("repo",repo).put("direct",direct).put("pkg",pkg).put("signer",signer).put("tag",tag).put("notes",notes).put("published",published).put("status",status).put("localVersion",localVersion).put("localSha",localSha).put("localOrigin",localOrigin).put("localCode",localCode).put("checked",checked).put("bundled",bundled).put("hidden",hidden).put("assets",assets).put("history",history).put("localDowngrade",localDowngrade);}
        catch(JSONException e){throw new IllegalStateException(e);}return j;
    }
    boolean isManager(){return pkg.equals("com.waxy.manager")||repo.equalsIgnoreCase("Howaitorufu/WaxyManager")||(pkg.isEmpty()&&Store.normalize(name).equals("waxymanager"));}
    String source(){return !repo.isEmpty()?"GitHub · "+repo:!direct.isEmpty()?"Lien APK HTTPS":bundled?"APK intégré · hors ligne":!pkg.isEmpty()?"Application du téléphone":"APK local";}
    static final class Asset {
        final String name,url,hash; final long size;
        Asset(String n,String u,String h,long s){name=n;url=u;hash=h;size=s;}
        static Asset from(JSONObject j){return new Asset(j.optString("name"),j.optString("browser_download_url"),j.optString("digest"),j.optLong("size",-1));}
    }
    List<Asset> choices(){List<Asset> all=new ArrayList<>();for(int i=0;i<assets.length();i++){JSONObject j=assets.optJSONObject(i);if(j!=null)all.add(Asset.from(j));}return all;}
}

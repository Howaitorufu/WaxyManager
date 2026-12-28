package com.waxy.manager;
import android.content.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class Store {
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("manager",Context.MODE_PRIVATE);}
    static List<Entry> load(Context c){
        List<Entry> result=new ArrayList<>();
        if(!prefs(c).contains("entries")){
            Entry tv=new Entry();tv.name="WaxyTV";tv.repo="Howaitorufu/WaxyTV";tv.pkg="fr.waxy.iptv";result.add(tv);
            Entry auto=new Entry();auto.name="Waxy Automation";auto.pkg="com.waxy.automation";auto.signer="186c5fec2040c137b207be43726dfdaa1a5bf812959c6c52c60d68097df8766e";auto.bundled=true;result.add(auto);
            save(c,result);return result;
        }
        try{JSONArray a=new JSONArray(prefs(c).getString("entries","[]"));for(int i=0;i<a.length();i++)result.add(Entry.from(a.getJSONObject(i)));}catch(JSONException ignored){}
        return result;
    }
    static void save(Context c,List<Entry> es){JSONArray a=new JSONArray();for(Entry e:es)a.put(e.json());prefs(c).edit().putString("entries",a.toString()).commit();}
    static File dir(Context c){File d=new File(c.getFilesDir(),"apks");d.mkdirs();return d;}
    static File apk(Context c,Entry e){return file(c,e.id+".apk");}
    static File file(Context c,String name){if(!name.matches("[a-f0-9-]{36}\\.apk"))throw new IllegalArgumentException("Nom de fichier invalide");return new File(dir(c),name);}
    static Entry find(List<Entry> es,String id){for(Entry e:es)if(e.id.equals(id))return e;return null;}
    static String normalize(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
}

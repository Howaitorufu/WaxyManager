package com.waxy.manager;
import android.content.*;
import android.content.pm.*;
import java.util.*;

final class InstalledApps {
    static boolean isWaxy(String pkg,String label){return pkg.startsWith("com.waxy.")||pkg.startsWith("fr.waxy.")||pkg.startsWith("io.waxy.")||Store.normalize(label).startsWith("waxy");}
    static boolean scan(Context c,List<Entry> es){
        PackageManager pm=c.getPackageManager();
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen=new HashSet<>();boolean changed=false;
        for(ResolveInfo ri:pm.queryIntentActivities(launcher,0)){
            if(ri.activityInfo==null)continue;String pkg=ri.activityInfo.packageName;
            if(pkg.equals(c.getPackageName())||!seen.add(pkg))continue;
            try{
                PackageInfo installed=Apks.installed(c,pkg);if(installed==null||installed.applicationInfo==null)continue;
                String label=pm.getApplicationLabel(installed.applicationInfo).toString();
                if(!isWaxy(pkg,label))continue;
                Entry entry=null;for(Entry e:es)if(pkg.equals(e.pkg)){entry=e;break;}
                if(entry==null){
                    ArrayList<Entry> match=new ArrayList<>();
                    for(Entry e:es)if(!e.isManager()&&e.pkg.isEmpty()&&Store.normalize(label).equals(Store.normalize(e.name)))match.add(e);
                    if(match.size()==1)entry=match.get(0);
                }
                if(entry==null){entry=new Entry();entry.name=label;es.add(entry);changed=true;}
                if(entry.pkg.isEmpty()){entry.pkg=pkg;changed=true;}
                if(entry.signer.isEmpty()){try{entry.signer=Apks.cert(installed);changed=true;}catch(Exception ignored){}}
            }catch(RuntimeException ignored){}
        }
        return changed;
    }
}

package com.waxy.manager;
import java.util.*;
import java.util.regex.*;

final class ReleaseVersion {
    // Returns null when the tag cannot be compared safely with versionName.
    static Integer compare(String a,String b){
        Pattern p=Pattern.compile("(?i)^v?(\\d+(?:\\.\\d+){0,5})(?:[-_ .]?(alpha|beta|rc|preview|dev)(?:[.-]?(\\d+))?)?(?:\\+[-a-z0-9.]+)?$");
        Matcher x=p.matcher(a.trim()),y=p.matcher(b.trim());if(!x.matches()||!y.matches())return null;
        try{
            String[] m=x.group(1).split("\\."),n=y.group(1).split("\\.");
            for(int i=0;i<Math.max(m.length,n.length);i++){
                long u=i<m.length?Long.parseLong(m[i]):0,v=i<n.length?Long.parseLong(n[i]):0;
                if(u!=v)return Long.compare(u,v);
            }
            int l=rank(x.group(2)),r=rank(y.group(2));if(l!=r)return Integer.compare(l,r);
            return Long.compare(x.group(3)==null?0:Long.parseLong(x.group(3)),y.group(3)==null?0:Long.parseLong(y.group(3)));
        }catch(NumberFormatException e){return null;}
    }
    private static int rank(String s){if(s==null)return 5;switch(s.toLowerCase(Locale.ROOT)){case "dev":return 0;case "alpha":return 1;case "beta":return 2;case "preview":return 3;case "rc":return 4;default:return 0;}}
}

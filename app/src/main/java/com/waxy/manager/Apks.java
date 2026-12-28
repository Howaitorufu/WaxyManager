package com.waxy.manager;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;

final class Apks {
    static final class Info {
        String pkg,version,label,cert;long code;
    }
    static int flags(){return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;}
    static long code(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static String cert(PackageInfo p)throws Exception{
        Signature[] sig=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
        if(sig==null||sig.length==0)throw new IOException("Certificat APK introuvable");
        TreeSet<String> hashes=new TreeSet<>();for(Signature s:sig)hashes.add(Net.hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray())));return String.join(",",hashes);
    }
    static PackageInfo installed(Context c,String pkg){if(pkg==null||pkg.isEmpty())return null;try{return c.getPackageManager().getPackageInfo(pkg,flags());}catch(Exception e){return null;}}
    static Info inspect(Context c,File f)throws Exception{
        PackageManager pm=c.getPackageManager();PackageInfo p=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags());
        if(p==null||p.applicationInfo==null||p.packageName==null)throw new IOException("Ce fichier n'est pas un APK Android valide");
        if(p.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT)throw new IOException("APK incompatible avec cette version Android");
        Info i=new Info();i.pkg=p.packageName;i.version=p.versionName==null?String.valueOf(code(p)):p.versionName;i.code=code(p);i.cert=cert(p);
        p.applicationInfo.sourceDir=f.getAbsolutePath();p.applicationInfo.publicSourceDir=f.getAbsolutePath();
        try{i.label=pm.getApplicationLabel(p.applicationInfo).toString();}catch(Exception ex){i.label=i.pkg;}return i;
    }
    static void verify(Context c,Entry e,Info info)throws Exception{verify(c,e,info,false);}
    static void verify(Context c,Entry e,Info info,boolean allowOlder)throws Exception{
        if(!e.pkg.isEmpty()&&!e.pkg.equals(info.pkg))throw new IOException("Package inattendu : "+info.pkg+" (attendu : "+e.pkg+")");
        if(!e.signer.isEmpty()&&!e.signer.equals(info.cert))throw new IOException("Certificat différent du certificat mémorisé");
        PackageInfo old=installed(c,info.pkg);
        if(old!=null&&!cert(old).equals(info.cert))throw new IOException("La signature ne correspond pas à l'application installée");
        if(old!=null&&code(old)>info.code&&!allowOlder)throw new IOException("Cette version est plus ancienne que la version installée");
    }
    static void commit(Context c,Entry e,Info info,File temp,String sha,String origin)throws Exception{commit(c,e,info,temp,sha,origin,false);}
    static void commit(Context c,Entry e,Info info,File temp,String sha,String origin,boolean downgrade)throws Exception{
        verify(c,e,info,downgrade);
        File dest=Store.apk(c,e);
        // Same private filesystem, POSIX rename atomically replaces the previous validated file.
        android.system.Os.rename(temp.getAbsolutePath(),dest.getAbsolutePath());
        e.pkg=info.pkg;e.signer=info.cert;e.localVersion=info.version;e.localCode=info.code;e.localSha=sha;e.localOrigin=origin;e.localDowngrade=downgrade;
        if(e.name.isEmpty())e.name=info.label;
    }
}

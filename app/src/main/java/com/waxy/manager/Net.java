package com.waxy.manager;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

final class Net {
    static final long APK_MAX=512L*1024*1024;
    interface Progress {void update(long done,long total);}
    static final class HttpError extends IOException {final int code;HttpError(int c,String msg){super(msg);code=c;}}
    static String https(String s)throws IOException{
        try{URI u=new URI(s.trim());if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)throw new IOException("URL HTTPS requise");return u.toASCIIString();}catch(URISyntaxException e){throw new IOException("URL invalide");}
    }
    static HttpsURLConnection connect(String s,String accept)throws IOException{
        URL url=new URL(https(s));
        for(int i=0;i<7;i++){
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent","WaxyManager/0.1.0");c.setRequestProperty("Accept",accept);
            int code;
            try{code=c.getResponseCode();}catch(IOException e){c.disconnect();throw e;}
            if(Arrays.asList(301,302,303,307,308).contains(code)){
                String loc=c.getHeaderField("Location");c.disconnect();if(loc==null)throw new IOException("Redirection invalide");url=new URL(https(new URL(url,loc).toString()));continue;
            }
            if(code>=200&&code<300)return c;
            String detail=code==403||code==429?"Limite GitHub ou accès refusé":code==404?"Aucune Release publique": "HTTP "+code;
            c.disconnect();throw new HttpError(code,detail);
        }
        throw new IOException("Trop de redirections");
    }
    static String json(String url,AtomicBoolean cancel)throws Exception{
        if(cancel.get())throw new InterruptedIOException("Annulé");
        HttpsURLConnection c=connect(url,"application/vnd.github+json");
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1){if(cancel.get())throw new InterruptedIOException("Annulé");if(out.size()+n>3_000_000)throw new IOException("Réponse trop volumineuse");out.write(buf,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }finally{c.disconnect();}
    }
    static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    static String copy(InputStream in,File dest,long expected,AtomicBoolean cancel,Progress progress)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");long done=0,last=0;
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(dest))){
            byte[] buf=new byte[65536];int n;
            while((n=in.read(buf))!=-1){
                if(cancel.get())throw new InterruptedIOException("Annulé");
                done+=n;if(done>APK_MAX||(expected>0&&done>expected))throw new IOException("Taille APK invalide ou supérieure à 512 Mio");
                out.write(buf,0,n);md.update(buf,0,n);
                long now=System.currentTimeMillis();if(now-last>180){progress.update(done,expected);last=now;}
            }
        }
        if(done==0||(expected>0&&done!=expected))throw new IOException("Téléchargement incomplet");
        progress.update(done,expected);return hex(md.digest());
    }
    static String download(Entry.Asset asset,File dest,AtomicBoolean cancel,Progress progress)throws Exception{
        HttpsURLConnection c=connect(asset.url,"application/octet-stream");
        try(InputStream in=c.getInputStream()){
            long len=c.getContentLengthLong(),expected=asset.size>0?asset.size:len;
            if(expected>APK_MAX)throw new IOException("APK supérieur à 512 Mio");
            String sha=copy(in,dest,expected,cancel,progress);
            if(asset.hash!=null&&!asset.hash.isEmpty()&&!asset.hash.equals("null")){
                String h=asset.hash.toLowerCase(Locale.ROOT);if(h.startsWith("sha256:"))h=h.substring(7);
                if(!h.matches("[0-9a-f]{64}")||!sha.equals(h))throw new IOException("SHA-256 GitHub différent : téléchargement refusé");
            }
            return sha;
        }finally{c.disconnect();}
    }
}

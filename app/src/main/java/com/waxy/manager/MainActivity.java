package com.waxy.manager;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

public class MainActivity extends Activity {
    private static final int BG=0xff0B1018, SURFACE=0xff151F2B, PANEL=0xff202E3C, TXT=0xffF0F6FA, MUTED=0xffA0B1BE, MINT=0xff73E8C4, GOLD=0xffFFC682, RED=0xffFF9699;
    private static final String BUNDLE_SHA="231d642d256194acc390fa10fc140b9c1b35d6bd757ceaa8d1f9961855df13ba";
    private static final int PICK_APK=410, EXPORT_MANAGER=411;
    private static final int INSTALL=0, UPDATE=1, DOWNGRADE=-1;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancel=new AtomicBoolean();
    private List<Entry> entries;
    private LinearLayout root,body;private TextView taskText;private ProgressBar progress;
    private String tab="catalogue",job="",pendingInstall="";
    private boolean busy=false,ready=false;
    private String promptedManagerTag="";
    private long jobDone=0,jobTotal=-1;
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        entries=Store.load(this);InstalledApps.scan(this,entries);Store.save(this,entries);if(b!=null){tab=b.getString("tab","catalogue");pendingInstall=b.getString("pending","");}
        File[] orphan=Store.dir(this).listFiles((dir,name)->name.endsWith(".part.apk"));if(orphan!=null)for(File f:orphan)f.delete();
        ready=true;render();
        if(Store.prefs(this).getBoolean("auto",true)&&System.currentTimeMillis()-Store.prefs(this).getLong("lastAttempt",0)>10*60000L)refresh();else maybePromptManager(false);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("tab",tab);out.putString("pending",pendingInstall);}
    @Override protected void onResume(){
        super.onResume();if(!ready)return;if(!busy&&InstalledApps.scan(this,entries))Store.save(this,entries);render();
        if(!pendingInstall.isEmpty()){
            String id=pendingInstall;pendingInstall="";
            if(getPackageManager().canRequestPackageInstalls()){Entry e=Store.find(entries,id);if(e!=null)confirmInstall(e);}
        }
    }
    @Override protected void onDestroy(){cancel.set(true);worker.shutdown();super.onDestroy();}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout horizontal(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private GradientDrawable shape(int bg,int radius){GradientDrawable d=new GradientDrawable();d.setColor(bg);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private void add(LinearLayout parent,View view){parent.addView(view,new LinearLayout.LayoutParams(-1,-2));}
    private void gap(LinearLayout p,int size){View v=new View(this);p.addView(v,new LinearLayout.LayoutParams(1,dp(size)));}
    private void flex(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private Button btn(String label,boolean primary,Runnable click,boolean locked){
        Button b=new Button(this);b.setText(label);b.setTextSize(13);b.setAllCaps(false);b.setTextColor(primary?BG:TXT);b.setMinHeight(dp(44));b.setMinimumHeight(dp(44));b.setPadding(dp(9),dp(8),dp(9),dp(8));b.setBackground(shape(primary?MINT:PANEL,13));
        if(locked&&busy){b.setEnabled(false);b.setAlpha(.5f);}b.setOnClickListener(v->click.run());return b;
    }
    private void pair(LinearLayout p,String a,Runnable ra,String b,Runnable rb){LinearLayout r=horizontal();flex(r,btn(a,true,ra,true));View g=new View(this);r.addView(g,new LinearLayout.LayoutParams(dp(9),1));flex(r,btn(b,false,rb,true));add(p,r);}
    private LinearLayout card(LinearLayout p){LinearLayout c=vertical();c.setPadding(dp(16),dp(15),dp(16),dp(15));c.setBackground(shape(SURFACE,20));add(p,c);gap(p,12);return c;}
    private void paragraph(LinearLayout p,String s,int color){add(p,text(s,13,color,false));gap(p,8);}
    private void title(LinearLayout p,String s){add(p,text(s,21,TXT,true));gap(p,11);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void render(){
        if(isFinishing()||isDestroyed())return;root=vertical();root.setBackgroundColor(BG);setContentView(root);
        root.setPadding(dp(16),dp(12),dp(16),dp(10));
        root.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(16)+a.left,dp(12)+a.top,dp(16)+a.right,dp(10)+a.bottom);}else v.setPadding(dp(16),dp(12)+i.getSystemWindowInsetTop(),dp(16),dp(10)+i.getSystemWindowInsetBottom());return i;});
        root.requestApplyInsets();
        LinearLayout h=horizontal();android.widget.ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_manager);logo.setBackground(shape(PANEL,14));h.addView(logo,new LinearLayout.LayoutParams(dp(47),dp(47)));
        LinearLayout name=vertical();name.setPadding(dp(13),0,0,0);add(name,text("Waxy Manager",23,TXT,true));add(name,text("GitHub · "+owner(),12,MUTED,false));flex(h,name);add(root,h);gap(root,15);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);body=vertical();body.setPadding(0,0,0,dp(8));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(busy){LinearLayout c=card(body);taskText=text(job,15,TXT,true);add(c,taskText);gap(c,8);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setProgressTintList(ColorStateList.valueOf(MINT));add(c,progress);updateProgress();gap(c,8);add(c,btn("Annuler l'opération",false,()->{cancel.set(true);taskText.setText("Annulation en cours…");},false));}
        else {taskText=null;progress=null;}
        switch(tab){case "downloads":downloads();break;case "settings":settings();break;default:catalogue();}
        LinearLayout nav=horizontal();String[] ids={"catalogue","downloads","settings"},labels={"Catalogue","APK locaux","Réglages"};
        for(int i=0;i<ids.length;i++){String dest=ids[i];Button b=btn(labels[i],tab.equals(dest),()->{tab=dest;render();},false);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),0,dp(2),0);nav.addView(b,lp);}
        add(root,nav);
    }
    private String owner(){return Store.prefs(this).getString("owner","Howaitorufu");}
    private String bytes(long b){if(b<0)return "Taille inconnue";if(b<1024)return b+" o";if(b<1024*1024)return String.format(Locale.FRANCE,"%.1f Kio",b/1024.0);return String.format(Locale.FRANCE,"%.1f Mio",b/1048576.0);}
    private String age(long t){if(t<=0)return "Jamais";long d=Math.max(0,System.currentTimeMillis()-t);if(d<60000)return "À l'instant";if(d<3600000)return (d/60000)+" min";if(d<86400000)return (d/3600000)+" h";return new java.text.SimpleDateFormat("dd/MM HH:mm",Locale.FRANCE).format(new Date(t));}
    private PackageInfo installed(Entry e){return Apks.installed(this,e.pkg);}
    private String version(PackageInfo p){return p==null?"—":p.versionName==null?String.valueOf(Apks.code(p)):p.versionName;}
    private boolean local(Entry e){return Store.apk(this,e).isFile();}
    private String latest(Entry e){if(!e.tag.isEmpty())return e.tag;if(e.bundled)return "0.1.4-alpha (intégré)";if(!e.direct.isEmpty())return "Lien direct";return "—";}
    private boolean available(Entry e){return e.assets.length()>0||!e.direct.isEmpty()||e.bundled;}
    private Integer compareRemote(Entry e,PackageInfo p){return p==null||e.tag.isEmpty()?null:ReleaseVersion.compare(e.tag,version(p));}
    private boolean newer(Entry e,PackageInfo p){Integer v=compareRemote(e,p);if(v!=null&&v>0)return true;return p!=null&&local(e)&&e.localCode>Apks.code(p)&&!e.localDowngrade;}
    private boolean lowerReady(Entry e,PackageInfo p){return e.localDowngrade&&local(e)&&(p==null||e.localCode<Apks.code(p));}
    private String updateState(Entry e,PackageInfo p){
        if(p==null)return e.pkg.isEmpty()?"Package à identifier":"Non installée";
        Integer cmp=compareRemote(e,p);
        if(cmp!=null){if(cmp>0)return "Mise à jour disponible";if(cmp<0)return "Version installée plus récente";return "À jour";}
        if(newer(e,p))return "Mise à jour locale";
        if(e.bundled&&"com.waxy.automation".equals(e.pkg)){Integer q=ReleaseVersion.compare("0.1.4-alpha",version(p));if(q!=null)return q>0?"Mise à jour intégrée":q<0?"Version installée plus récente":"À jour";}
        return !e.tag.isEmpty()?"Version GitHub à comparer":"Installée";
    }
    private void managerPanel(LinearLayout parent){
        Entry e=Store.manager(entries);if(e==null)return;
        PackageInfo installed=installed(e);boolean update=newer(e,installed);
        LinearLayout c=card(parent);add(c,text("Mises à jour de Waxy Manager",17,TXT,true));
        gap(c,5);paragraph(c,"Installée : "+version(installed)+(e.tag.isEmpty()?"":"  ·  GitHub : "+e.tag),MUTED);
        if(update)paragraph(c,"Une mise à jour est disponible !",GOLD);
        else if(!e.status.isEmpty())paragraph(c,e.status+(compareRemote(e,installed)!=null&&compareRemote(e,installed)==0?" · À jour":""),MUTED);
        pair(c,update?"Mettre à jour":"Vérifier les mises à jour",()->{if(update)chooseVersions(e,UPDATE);else checkManager();},"Versions / downgrade",()->chooseVersions(e,DOWNGRADE));
        if(local(e)&&installed!=null&&e.localCode>Apks.code(installed)){gap(c,7);add(c,btn("Installer la mise à jour téléchargée",true,()->install(e),true));}
        if(lowerReady(e,installed)){gap(c,7);add(c,btn("Exporter l'ancienne version",false,()->exportManager(e),true));}
    }
    private void catalogue(){
        title(body,"Mes applications");
        int count=0,updates=0,installedCount=0;for(Entry e:entries)if(!e.hidden&&!e.isManager()){count++;PackageInfo p=installed(e);if(p!=null)installedCount++;if(newer(e,p))updates++;}
        LinearLayout summary=card(body);LinearLayout stats=horizontal();LinearLayout colA=vertical(),colB=vertical();add(colA,text(String.valueOf(installedCount)+" / "+count,29,MINT,true));add(colA,text("Applications installées",12,MUTED,false));add(colB,text(String.valueOf(updates),29,updates>0?GOLD:TXT,true));add(colB,text("Mises à jour",12,MUTED,false));flex(stats,colA);flex(stats,colB);add(summary,stats);gap(summary,11);
        paragraph(summary,"Dernière synchronisation : "+age(Store.prefs(this).getLong("lastRefresh",0)),MUTED);
        pair(summary,"Actualiser GitHub",()->refresh(),"+ Ajouter",()->addMenu());
        Entry manager=Store.manager(entries);gap(summary,7);
        add(summary,btn(manager!=null&&newer(manager,installed(manager))?"Waxy Manager · mise à jour disponible":"Mise à jour de Waxy Manager",false,()->{tab="settings";render();},false));
        List<Entry> sorted=new ArrayList<>(entries);
        sorted.sort((a,b)->Boolean.compare(installed(b)!=null,installed(a)!=null));
        for(Entry e:sorted)if(!e.hidden&&!e.isManager())appCard(e,false);
        if(count==0)paragraph(body,"Ajoute un dépôt GitHub public ou importe un fichier APK.",MUTED);
    }
    private void appCard(Entry e,boolean downloadTab){
        PackageInfo installed=installed(e);boolean has=local(e);LinearLayout c=card(body);LinearLayout row=horizontal();
        android.graphics.drawable.Drawable icon=null;
        if(installed!=null)try{icon=getPackageManager().getApplicationIcon(installed.packageName);}catch(Exception ignored){}
        if(icon!=null){ImageView image=new ImageView(this);image.setImageDrawable(icon);image.setBackground(shape(PANEL,15));image.setPadding(dp(5),dp(5),dp(5),dp(5));row.addView(image,new LinearLayout.LayoutParams(dp(48),dp(48)));}
        else{TextView glyph=text(e.name.isEmpty()?"W":e.name.substring(0,1).toUpperCase(Locale.ROOT),23,MINT,true);glyph.setGravity(Gravity.CENTER);glyph.setBackground(shape(PANEL,15));row.addView(glyph,new LinearLayout.LayoutParams(dp(48),dp(48)));}
        LinearLayout label=vertical();label.setPadding(dp(12),0,0,0);add(label,text(e.name,19,TXT,true));add(label,text(e.source(),11,MUTED,false));flex(row,label);add(c,row);gap(c,12);
        String state=updateState(e,installed);add(c,text(state,13,newer(e,installed)?GOLD:installed!=null?MINT:MUTED,true));gap(c,8);
        if(!downloadTab){
            add(c,text("Installée  ·  "+version(installed),15,TXT,true));add(c,text("Dernière version APK  ·  "+latest(e),13,MUTED,false));
            if(!e.repo.isEmpty()){gap(c,6);paragraph(c,e.status.isEmpty()?"Vérification GitHub en attente":e.status+(e.checked>0?" · "+age(e.checked):""),e.status.startsWith("Erreur")?GOLD:MUTED);}
        }
        if(has&&(downloadTab||lowerReady(e,installed)||(installed!=null&&e.localCode>Apks.code(installed))||installed==null)){gap(c,4);paragraph(c,(lowerReady(e,installed)?"Downgrade préparé  ":"APK local  ")+e.localVersion+"  ·  "+bytes(Store.apk(this,e).length()),MINT);}
        if(downloadTab){
            if(has)pair(c,lowerReady(e,installed)?"Continuer downgrade":"Installer APK",()->install(e),"Partager APK",()->share(e));gap(c,7);add(c,btn("Supprimer le fichier local",false,()->deleteLocal(e),true));
        }else if(installed!=null){
            // Installed is authoritative, regardless of whether an APK is cached locally.
            add(c,btn("Ouvrir",true,()->openApp(e),true));
            if(lowerReady(e,installed)){gap(c,7);add(c,btn("Continuer le downgrade "+e.localVersion,false,()->install(e),true));}
            else if(has&&e.localCode>Apks.code(installed)){gap(c,7);add(c,btn("Installer la mise à jour "+e.localVersion,true,()->install(e),true));}
            if(!e.repo.isEmpty()){
                gap(c,7);
                if(newer(e,installed))pair(c,"Mettre à jour",()->chooseVersions(e,UPDATE),"Downgrade",()->chooseVersions(e,DOWNGRADE));
                else pair(c,"Vérifier update",()->chooseVersions(e,UPDATE),"Downgrade",()->chooseVersions(e,DOWNGRADE));
            }else if(e.bundled&&ReleaseVersion.compare("0.1.4-alpha",version(installed))!=null&&ReleaseVersion.compare("0.1.4-alpha",version(installed))>0){gap(c,7);add(c,btn("Mettre à jour (APK intégré)",true,()->download(e,null,true,UPDATE),true));}else if(e.repo.isEmpty()){gap(c,7);paragraph(c,"Historique de versions : relie le dépôt GitHub de cette application.",MUTED);}
        }else if(has){
            add(c,btn("Installer "+e.localVersion,true,()->install(e),true));
            if(!e.repo.isEmpty()){gap(c,7);add(c,btn("Choisir une autre version",false,()->chooseVersions(e,INSTALL),true));}
        }else if(available(e)){
            add(c,btn(e.bundled&&e.assets.length()==0&&e.direct.isEmpty()?"Installer APK intégré":"Télécharger",true,()->chooseDownload(e),true));
            if(!e.repo.isEmpty()){gap(c,7);add(c,btn("Choisir la version",false,()->chooseVersions(e,INSTALL),true));}
        }else if(!e.repo.isEmpty())add(c,btn("Voir le dépôt GitHub",false,()->browser("https://github.com/"+e.repo),true));
        gap(c,7);
        if(!downloadTab){LinearLayout actions=horizontal();flex(actions,btn("Détails",false,()->details(e),false));View g=new View(this);actions.addView(g,new LinearLayout.LayoutParams(dp(8),1));flex(actions,btn("Source",false,()->edit(e),true));add(c,actions);}
    }
    private void downloads(){
        title(body,"APK locaux");add(body,btn("Importer un APK",true,()->pick(),true));gap(body,12);int n=0;
        for(Entry e:entries)if(!e.isManager()&&local(e)){n++;appCard(e,true);}
        if(n==0){LinearLayout c=card(body);paragraph(c,"Aucun fichier téléchargé. Les APK récupérés dans le catalogue et les imports apparaîtront ici.",MUTED);}
    }
    private void settings(){
        title(body,"Réglages");managerPanel(body);LinearLayout c=card(body);add(c,text("Compte GitHub public",17,TXT,true));paragraph(c,owner(),MUTED);add(c,btn("Changer de compte",false,()->changeOwner(),true));gap(c,12);
        Switch auto=new Switch(this);auto.setText("Vérifier au lancement");auto.setTextColor(TXT);auto.setChecked(Store.prefs(this).getBoolean("auto",true));auto.setEnabled(!busy);auto.setOnCheckedChangeListener((v,on)->Store.prefs(this).edit().putBoolean("auto",on).apply());add(c,auto);
        paragraph(c,"Au lancement, vérification si la dernière synchronisation date de plus de 10 minutes.",MUTED);
        Switch scan=new Switch(this);scan.setText("Découvrir automatiquement les dépôts Waxy");scan.setTextColor(TXT);scan.setChecked(Store.prefs(this).getBoolean("discover",true));scan.setEnabled(!busy);scan.setOnCheckedChangeListener((v,on)->Store.prefs(this).edit().putBoolean("discover",on).apply());add(c,scan);
        paragraph(c,"Dépôts publics non archivés commençant par Waxy, avec une Release contenant un APK. Jusqu'à 16 dépôts parmi les 100 derniers modifiés.",MUTED);
        Switch pre=new Switch(this);pre.setText("Inclure les versions alpha et bêta");pre.setTextColor(TXT);pre.setChecked(Store.prefs(this).getBoolean("pre",true));pre.setEnabled(!busy);pre.setOnCheckedChangeListener((v,on)->{Store.prefs(this).edit().putBoolean("pre",on).putLong("lastAttempt",0).commit();toast("Actualise GitHub pour appliquer ce choix");});add(c,pre);
        paragraph(c,"Dernière publication contenant un APK parmi les 30 Releases récentes. Désactive pour limiter aux versions stables.",MUTED);
        LinearLayout perms=card(body);add(perms,text("Installation Android",17,TXT,true));paragraph(perms,getPackageManager().canRequestPackageInstalls()?"Installation depuis Waxy Manager autorisée.":"Autorise cette source pour installer les APK téléchargés.",MUTED);add(perms,btn("Autorisations d'installation",true,()->installSettings(),true));
        LinearLayout info=card(body);add(info,text("Waxy Manager 0.1.1-alpha",17,TXT,true));paragraph(info,"Aucun compte requis · aucun suivi · pas de root. GitHub public et fichiers APK locaux. Android demande confirmation avant chaque installation. Les APK restent dans l'espace privé de Waxy Manager.",MUTED);
        paragraph(info,"Les fichiers GitHub privés et les bundles fractionnés (APKS/XAPK) ne sont pas pris en charge.",MUTED);
        add(info,btn("Afficher les applications masquées",false,()->showHidden(),true));
    }
    private void changeOwner(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(owner());
        new AlertDialog.Builder(this).setTitle("Propriétaire GitHub").setView(input).setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",(d,w)->{try{Store.prefs(this).edit().putString("owner",Github.owner(input.getText().toString())).putLong("lastRefresh",0).putLong("lastAttempt",0).commit();render();}catch(Exception ex){toast(ex.getMessage());}}).show();
    }
    private void addMenu(){new AlertDialog.Builder(this).setTitle("Ajouter une application").setItems(new String[]{"Dépôt GitHub public","Lien APK HTTPS direct","Importer un APK du téléphone"},(d,w)->{if(w==2)pick();else editSource(null,w==0);}).show();}
    private void edit(Entry e){new AlertDialog.Builder(this).setTitle(e.name).setItems(new String[]{"Modifier le dépôt GitHub","Modifier l'URL APK directe","Masquer du catalogue"},(d,w)->{
        if(w==2){e.hidden=true;Store.save(this,entries);render();}else editSource(e,w==0);
    }).setNegativeButton("Annuler",null).show();}
    private EditText field(LinearLayout p,String hint,String value){EditText e=new EditText(this);e.setSingleLine(true);e.setText(value);e.setHint(hint);add(p,e);gap(p,8);return e;}
    private void editSource(Entry current,boolean github){
        LinearLayout p=vertical();p.setPadding(dp(21),dp(10),dp(21),0);
        EditText name=field(p,"Nom de l'application",current==null?"":current.name);
        EditText source=field(p,github?"propriétaire/dépôt ou URL GitHub":"https://…/application.apk",current==null?(github?owner()+"/":""):(github?current.repo:current.direct));
        EditText pkg=field(p,"Package Android (facultatif)",current==null?"":current.pkg);if(current!=null&&!current.pkg.isEmpty())pkg.setEnabled(false);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(github?"Source GitHub":"Lien direct APK").setView(p).setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",null).create();
        d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                Entry e=current==null?new Entry():current;String raw=source.getText().toString();String src=github?Github.repo(raw):Net.https(raw);
                String pName=pkg.getText().toString().trim();if(!pName.isEmpty()&&!pName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))throw new IllegalArgumentException("Package Android invalide");
                if((github&&src.equalsIgnoreCase("Howaitorufu/WaxyManager"))||pName.equals("com.waxy.manager"))throw new IllegalArgumentException("Le manager se met à jour depuis sa section dédiée.");
                if(github)for(Entry other:entries)if(other!=e&&other.repo.equalsIgnoreCase(src))throw new IllegalArgumentException("Ce dépôt est déjà présent");
                e.name=name.getText().toString().trim();if(e.name.isEmpty())e.name=github?src.substring(src.indexOf('/')+1):"Mon application";
                e.repo=github?src:"";e.direct=github?"":src;e.pkg=pName;e.tag="";e.assets=new JSONArray();e.history=new JSONArray();e.notes="";e.published="";e.status="";e.checked=0;e.hidden=false;
                if(current==null)entries.add(e);Store.save(this,entries);d.dismiss();tab="catalogue";render();if(github)refresh();
            }catch(Exception ex){source.setError(ex.getMessage());}
        }));d.show();
    }
    private void showHidden(){
        List<Entry> list=new ArrayList<>();for(Entry e:entries)if(e.hidden&&!e.isManager())list.add(e);if(list.isEmpty()){toast("Aucune application masquée");return;}
        String[] names=new String[list.size()];for(int i=0;i<list.size();i++)names[i]=list.get(i).name;
        new AlertDialog.Builder(this).setTitle("Réafficher une application").setItems(names,(d,w)->{list.get(w).hidden=false;Store.save(this,entries);render();}).show();
    }
    private List<Entry> snapshot(){List<Entry> es=new ArrayList<>();for(Entry e:entries)es.add(Entry.from(e.json()));return es;}
    private void begin(String label){busy=true;cancel.set(false);job=label;jobDone=0;jobTotal=-1;render();}
    private void finish(List<Entry> updated,String message){
        runOnUiThread(()->{if(isDestroyed())return;entries=updated;busy=false;job="";render();if(message!=null&&!message.isEmpty())toast(message);});
    }
    private void jobLabel(String label){runOnUiThread(()->{job=label;if(taskText!=null)taskText.setText(label);});}
    private void report(long n,long total){runOnUiThread(()->{jobDone=n;jobTotal=total;updateProgress();});}
    private void updateProgress(){if(progress==null||taskText==null)return;progress.setIndeterminate(jobTotal<=0);if(jobTotal>0)progress.setProgress((int)Math.min(1000,jobDone*1000/jobTotal));taskText.setText(job+(jobDone>0?"\n"+bytes(jobDone)+(jobTotal>0?" / "+bytes(jobTotal):""):""));}
    private void refresh(){
        if(busy)return;InstalledApps.scan(this,entries);Store.save(this,entries);List<Entry> work=snapshot();String account=owner();boolean detect=Store.prefs(this).getBoolean("discover",true),includePre=Store.prefs(this).getBoolean("pre",true);
        Store.prefs(this).edit().putLong("lastAttempt",System.currentTimeMillis()).commit();
        begin("Synchronisation GitHub…");
        worker.execute(()->{
            int errors=0,newCount=0;String lastError="";
            for(Entry e:work){
                if(cancel.get())break;if(e.repo.isEmpty()||e.hidden)continue;jobLabel("Vérification de "+e.name+"…");
                try{Github.release(e,e.isManager()||includePre,cancel);}catch(Exception ex){if(cancel.get())break;e.status="Erreur : "+message(ex);errors++;lastError=message(ex);}
            }
            if(detect&&!cancel.get()){
                try{
                    jobLabel("Recherche de nouvelles applications…");
                    for(String repo:Github.discover(account,cancel)){
                        if(cancel.get())break;
                        boolean known=false;for(Entry x:work)if(x.repo.equalsIgnoreCase(repo)){known=true;break;}if(known)continue;
                        String name=repo.substring(repo.indexOf('/')+1);Entry previous=null;
                        for(Entry x:work)if(x.repo.isEmpty()&&Store.normalize(x.name).equals(Store.normalize(name))){previous=x;break;}
                        Entry candidate=previous==null?new Entry():Entry.from(previous.json());candidate.name=previous==null?name:previous.name;candidate.repo=repo;candidate.direct="";
                        if(Store.normalize(name).equals("waxymanager"))continue;
                        if(Store.normalize(name).equals("waxyautomation"))candidate.pkg="com.waxy.automation";
                        jobLabel("Recherche d'APK · "+name);
                        try{if(Github.release(candidate,includePre,cancel)){if(previous!=null)work.set(work.indexOf(previous),candidate);else work.add(candidate);newCount++;}}catch(Exception ex){if(cancel.get())break;errors++;lastError=message(ex);if(ex instanceof Net.HttpError&&(((Net.HttpError)ex).code==403||((Net.HttpError)ex).code==429))break;}
                    }
                }catch(Exception ex){if(!cancel.get()){errors++;lastError=message(ex);}}
            }
            Store.save(this,work);
            if(!cancel.get()&&errors==0)Store.prefs(this).edit().putLong("lastRefresh",System.currentTimeMillis()).commit();
            String summary=cancel.get()?"Synchronisation annulée":errors==0?"Catalogue actualisé · "+newCount+" nouveau(x)":("Synchronisation partielle · "+lastError);
            finish(work,summary);if(!cancel.get())runOnUiThread(()->maybePromptManager(false));
        });
    }
    private String message(Throwable t){String s=t.getMessage();return s==null||s.trim().isEmpty()?t.getClass().getSimpleName():s;}
    private void details(Entry e){
        String s=e.source()+"\n\nDernière version : "+latest(e)+"\nInstallée : "+version(installed(e))+"\nPackage : "+(e.pkg.isEmpty()?"Non identifié":e.pkg);
        if(!e.published.isEmpty())s+="\nPublication : "+e.published.replace("T"," ").replace("Z"," UTC");
        if(local(e))s+="\nAPK local : "+e.localVersion+" (code "+e.localCode+")\nSHA-256 : "+e.localSha;
        if(!e.signer.isEmpty())s+="\nCertificat SHA-256 : "+e.signer;
        if(!e.notes.isEmpty())s+="\n\nNotes de la Release :\n"+e.notes;
        AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle(e.name).setMessage(s).setPositiveButton("Fermer",null);
        if(!e.repo.isEmpty())d.setNeutralButton("GitHub",(v,w)->browser("https://github.com/"+e.repo+"/releases/latest"));d.show();
    }
    private void browser(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("Aucun navigateur disponible");}}
    private void openApp(Entry e){try{Intent i=getPackageManager().getLaunchIntentForPackage(e.pkg);if(i==null)throw new IOException();startActivity(i);}catch(Exception ex){toast("Application non accessible");}}
    private void checkManager(){
        if(busy)return;List<Entry> work=snapshot();Entry e=Store.manager(work);if(e==null)return;
        begin("Vérification de Waxy Manager…");worker.execute(()->{
            String msg="Waxy Manager · vérification terminée";
            try{Github.release(e,true,cancel);Store.save(this,work);}catch(Exception ex){if(!cancel.get())e.status="Erreur : "+message(ex);msg=message(ex);}
            finish(work,msg);if(!cancel.get())runOnUiThread(()->maybePromptManager(true));
        });
    }
    private void maybePromptManager(boolean manual){
        if(busy||isFinishing()||isDestroyed()||!pendingInstall.isEmpty())return;Entry e=Store.manager(entries);if(e==null)return;
        PackageInfo p=installed(e);if(!newer(e,p)){if(manual)toast("Aucune version plus récente confirmée");return;}
        if(!manual&&(e.tag.equals(promptedManagerTag)||e.tag.equals(Store.prefs(this).getString("ignoredManagerTag",""))))return;
        promptedManagerTag=e.tag;
        new AlertDialog.Builder(this).setTitle("Mise à jour de Waxy Manager")
          .setMessage("Version "+latest(e)+" disponible (installée : "+version(p)+").\nTu veux la télécharger et l'installer ?")
          .setPositiveButton("Mettre à jour",(d,w)->chooseVersions(e,UPDATE))
          .setNegativeButton("Plus tard",null)
          .setNeutralButton("Ignorer cette version",(d,w)->Store.prefs(this).edit().putString("ignoredManagerTag",e.tag).apply()).show();
    }
    private void chooseVersions(Entry entry,int direction){
        if(busy)return;if(entry.repo.isEmpty()){toast("Relie d'abord cette application à un dépôt GitHub.");return;}
        List<Entry> work=snapshot();Entry e=Store.find(work,entry.id);
        begin("Récupération des versions · "+e.name);worker.execute(()->{
            String msg="";try{e.history=Github.fullHistory(e,cancel);Github.applyLatest(e,e.isManager()||Store.prefs(this).getBoolean("pre",true));Store.save(this,work);}
            catch(Exception ex){msg=cancel.get()?"Annulé":"Historique : "+message(ex)+(e.history.length()>0?" · cache utilisé":"");}
            finish(work,msg);
            if(!cancel.get())runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())showVersionList(Store.find(entries,e.id),direction);});
        });
    }
    private void showVersionList(Entry e,int direction){
        if(e==null)return;PackageInfo p=installed(e);String current=version(p);
        ArrayList<JSONObject> versions=new ArrayList<>();
        for(int i=0;i<e.history.length();i++){
            JSONObject r=e.history.optJSONObject(i);if(r==null)continue;String tag=r.optString("tag_name");
            Integer cmp=p==null?null:ReleaseVersion.compare(tag,current);
            if(direction==UPDATE&&cmp!=null&&cmp<=0)continue;
            if(direction==DOWNGRADE&&cmp!=null&&cmp>=0)continue;
            versions.add(r);
        }
        if(versions.isEmpty()){
            toast(direction==DOWNGRADE?"Aucune ancienne version APK disponible sur GitHub":direction==UPDATE?"Aucune version plus récente disponible":"Aucun APK publié");return;
        }
        String[] names=new String[versions.size()];
        for(int i=0;i<names.length;i++){JSONObject r=versions.get(i);String tag=r.optString("tag_name"),date=r.optString("published_at");Integer cmp=p==null?null:ReleaseVersion.compare(tag,current);
            names[i]=tag+(r.optBoolean("prerelease")?"  ·  Alpha/bêta":"  ·  Stable")+(date.length()>=10?"  ·  "+date.substring(0,10):"")+(p!=null&&cmp==null?"  ·  à vérifier":"");
        }
        new AlertDialog.Builder(this).setTitle((direction==DOWNGRADE?"Downgrade":direction==UPDATE?"Choisir la mise à jour":"Choisir la version")+" · "+e.name)
            .setItems(names,(d,w)->{JSONObject r=versions.get(w);JSONArray assets=r.optJSONArray("assets");if(assets!=null)selectAsset(e,Github.distinctAssets(assets),direction);})
            .setNegativeButton("Annuler",null).show();
    }
    private void chooseDownload(Entry e){
        if(busy)return;List<Entry.Asset> a=Github.distinctAssets(e.assets);
        if(!a.isEmpty())selectAsset(e,a,INSTALL);
        else if(!e.direct.isEmpty())download(e,new Entry.Asset(e.name+".apk",e.direct,"",-1),false,INSTALL);
        else if(e.bundled)download(e,null,true,INSTALL);else toast("Aucun APK disponible. Publie une Release GitHub avec un fichier APK.");
    }
    private void selectAsset(Entry e,List<Entry.Asset> a,int direction){
        if(a.isEmpty()){toast("Aucun APK disponible");return;}
        if(a.size()==1){prepareSelected(e,a.get(0),direction);return;}
        String[] labels=new String[a.size()];for(int i=0;i<a.size();i++)labels[i]=a.get(i).name+" · "+bytes(a.get(i).size);
        new AlertDialog.Builder(this).setTitle("Choisir le fichier APK").setItems(labels,(d,w)->prepareSelected(e,a.get(w),direction)).setNegativeButton("Annuler",null).show();
    }
    private void prepareSelected(Entry e,Entry.Asset asset,int direction){
        Runnable go=()->{
            PackageInfo current=installed(e);
            String hash=asset.hash==null?"":asset.hash.toLowerCase(Locale.ROOT).replaceFirst("^sha256:","");
            boolean sameHash=hash.isEmpty()||hash.equals("null")||hash.equals(e.localSha);
            boolean rightDirection=current==null||direction==INSTALL||direction==UPDATE&&e.localCode>Apks.code(current)||direction==DOWNGRADE&&e.localCode<Apks.code(current);
            if(local(e)&&e.localOrigin.equals(asset.url)&&sameHash&&rightDirection&&e.localDowngrade==(direction==DOWNGRADE)){install(e);return;}
            download(e,asset,false,direction);
        };
        if(direction==DOWNGRADE)new AlertDialog.Builder(this).setTitle("Préparer une ancienne version ?")
            .setMessage("Android refuse généralement une version plus ancienne par-dessus une application installée. Une désinstallation manuelle peut effacer les réglages et données. Sauvegarde-les avant de poursuivre. Aucun effacement ne sera effectué par Waxy Manager.")
            .setNegativeButton("Annuler",null).setPositiveButton("Télécharger l'ancienne version",(d,w)->go.run()).show();
        else go.run();
    }
    private void download(Entry entry,Entry.Asset asset,boolean bundled,int direction){
        if(busy)return;List<Entry> work=snapshot();Entry e=Store.find(work,entry.id);begin(bundled?"Préparation de "+e.name:"Téléchargement de "+e.name);
        worker.execute(()->{
            File temp=new File(Store.dir(this),e.id+".part.apk");String result;boolean done=false;
            try{
                String sha;
                if(bundled){try(InputStream in=getAssets().open("waxy-automation.apk")){sha=Net.copy(in,temp,57990,cancel,this::report);}if(!BUNDLE_SHA.equals(sha))throw new IOException("APK intégré corrompu");}
                else sha=Net.download(asset,temp,cancel,this::report);
                if(cancel.get())throw new InterruptedIOException("Annulé");jobLabel("Vérification de l'APK…");
                Apks.Info info=Apks.inspect(this,temp);
                PackageInfo old=Apks.installed(this,info.pkg);
                if(old!=null&&direction==UPDATE&&info.code<=Apks.code(old))throw new IOException("Ce fichier n'est pas une mise à jour : versionCode "+info.code);
                if(old!=null&&direction==DOWNGRADE&&info.code>=Apks.code(old))throw new IOException("Ce fichier n'est pas plus ancien que la version installée.");
                Apks.commit(this,e,info,temp,sha,bundled?"bundled":asset.url,direction==DOWNGRADE);
                Store.save(this,work);result=e.name+" · APK prêt ("+info.version+")";done=true;
            }catch(Exception ex){result="Téléchargement : "+message(ex);}finally{temp.delete();}
            finish(work,result);
            if(done)runOnUiThread(()->{if(isDestroyed()||isFinishing())return;Entry x=Store.find(entries,e.id);if(x!=null)new AlertDialog.Builder(this).setTitle(direction==DOWNGRADE?"Ancienne version prête":"APK prêt à installer").setMessage(x.name+" · "+x.localVersion+"\nPackage : "+x.pkg).setNegativeButton("Plus tard",null).setPositiveButton(direction==DOWNGRADE?"Continuer":"Installer",(d,w)->install(x)).show();});
        });
    }
    private void pick(){
        if(busy)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(i,PICK_APK);}catch(Exception ex){toast("Sélecteur de fichiers indisponible");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request==PICK_APK&&result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy)importApk(data.getData());else if(request==EXPORT_MANAGER&&result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy)writeManagerExport(data.getData());
    }
    private void importApk(Uri uri){
        List<Entry> work=snapshot();begin("Import de l'APK…");
        worker.execute(()->{
            File temp=new File(Store.dir(this),UUID.randomUUID()+".part.apk");String msg;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Fichier inaccessible");
                String sha=Net.copy(in,temp,-1,cancel,this::report);if(cancel.get())throw new InterruptedIOException("Annulé");
                Apks.Info info=Apks.inspect(this,temp);Entry e=null;
                for(Entry x:work)if(info.pkg.equals(x.pkg)){e=x;break;}
                boolean fresh=e==null;if(fresh){e=new Entry();e.name=info.label;}
                Apks.commit(this,e,info,temp,sha,"import");e.hidden=false;if(fresh)work.add(e);
                Store.save(this,work);msg=e.name+" · "+e.localVersion+" importé";
            }catch(Exception ex){msg="Import : "+message(ex);}finally{temp.delete();}
            finish(work,msg);
        });
    }
    private void installSettings(){try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("Ouvre les paramètres d'installation Android");}}
    private void install(Entry e){
        if(busy)return;if(!local(e)){toast("Télécharge d'abord l'APK");return;}
        if(lowerReady(e,installed(e))&&installed(e)!=null){prepareDowngradeInstall(e);return;}
        if(!getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(this).setTitle("Autoriser cette source ?").setMessage("Android exige l'autorisation d'installation pour Waxy Manager. Active-la, puis reviens ici.").setNegativeButton("Annuler",null).setPositiveButton("Ouvrir les réglages",(d,w)->{pendingInstall=e.id;installSettings();}).show();return;
        }
        confirmInstall(e);
    }
    private void prepareDowngradeInstall(Entry e){
        try{
            Apks.Info info=Apks.inspect(this,Store.apk(this,e));Apks.verify(this,e,info,true);
            if(e.isManager()){exportManager(e);return;}
            new AlertDialog.Builder(this).setTitle("Downgrade · "+e.name)
                .setMessage("APK "+e.localVersion+" vérifié. Android impose une désinstallation de la version actuelle avant une rétrogradation. Les données de "+e.name+" peuvent être perdues. Sauvegarde-les, puis désinstalle toi-même dans les paramètres. Reviens ici pour installer "+e.localVersion+".")
                .setNegativeButton("Annuler",null)
                .setPositiveButton("Ouvrir les paramètres",(d,w)->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+e.pkg)));}catch(Exception ex){toast("Ouvre manuellement les paramètres de l'application");}}).show();
        }catch(Exception ex){toast("Downgrade refusé : "+message(ex));}
    }
    private void exportManager(Entry e){
        if(!local(e))return;
        new AlertDialog.Builder(this).setTitle("Exporter Waxy Manager "+e.localVersion)
            .setMessage("Pour rétrograder le manager lui-même, enregistre d'abord l'APK hors de Waxy Manager (par exemple Téléchargements). Désinstaller le manager effacera son catalogue et ses paramètres. Après sauvegarde, désinstalle-le manuellement puis ouvre le fichier exporté.")
            .setNegativeButton("Annuler",null).setPositiveButton("Enregistrer APK",(d,w)->{
                try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/vnd.android.package-archive").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Waxy-Manager-"+e.localVersion+".apk"),EXPORT_MANAGER);}catch(Exception ex){toast(message(ex));}
            }).show();
    }
    private void writeManagerExport(Uri uri){
        Entry e=Store.manager(entries);if(e==null||!local(e))return;
        begin("Export de Waxy Manager…");List<Entry> work=snapshot();worker.execute(()->{
            String msg;try(InputStream in=new FileInputStream(Store.apk(this,e));OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new IOException("Fichier inaccessible");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(cancel.get())throw new InterruptedIOException("Annulé");out.write(b,0,n);}msg="APK exporté. Sauvegarde tes données avant de désinstaller manuellement le manager.";
            }catch(Exception ex){msg="Export : "+message(ex);}finish(work,msg);
        });
    }
    private void confirmInstall(Entry e){
        try{
            Apks.Info info=Apks.inspect(this,Store.apk(this,e));Apks.verify(this,e,info);
            new AlertDialog.Builder(this).setTitle("Installer "+e.name+" ?").setMessage(info.version+" · "+info.pkg+"\n\nCertificat : "+info.cert.substring(0,Math.min(16,info.cert.length()))+"…\nAndroid vérifiera la signature et demandera confirmation.").setNegativeButton("Annuler",null).setPositiveButton("Continuer",(d,w)->launchInstaller(e)).show();
        }catch(Exception ex){toast("Installation refusée : "+message(ex));}
    }
    private void launchInstaller(Entry e){
        try{
            Uri u=ApkProvider.uri(e);Intent i=new Intent(Intent.ACTION_INSTALL_PACKAGE).setData(u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("APK",u));startActivity(i);
        }catch(Exception ex){toast("Installateur Android indisponible : "+message(ex));}
    }
    private void share(Entry e){
        if(!local(e))return;Uri u=ApkProvider.uri(e);Intent i=new Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("APK",u));startActivity(Intent.createChooser(i,"Partager "+e.name));
    }
    private void deleteLocal(Entry e){new AlertDialog.Builder(this).setTitle("Supprimer l'APK téléchargé ?").setMessage("L'application installée n'est pas désinstallée.").setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(d,w)->{if(local(e)&&!Store.apk(this,e).delete()){toast("Suppression impossible");return;}e.localVersion="";e.localCode=0;e.localOrigin="";e.localSha="";e.localDowngrade=false;Store.save(this,entries);render();}).show();}
    @Override public void onBackPressed(){if(busy){new AlertDialog.Builder(this).setTitle("Opération en cours").setMessage("Annuler l'opération ?").setNegativeButton("Rester",null).setPositiveButton("Annuler",(d,w)->cancel.set(true)).show();}else if(!tab.equals("catalogue")){tab="catalogue";render();}else super.onBackPressed();}
}

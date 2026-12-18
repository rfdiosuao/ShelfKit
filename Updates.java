package cn.shelfkit.scan;

import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.net.*;
import android.os.ParcelFileDescriptor;
import android.provider.*;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

// Only the installer and individually granted temporary product photos are readable.
public final class Updates extends ContentProvider {
 static final String MIME="application/vnd.android.package-archive";
 static File file(Context c){return new File(c.getCacheDir(),"ShelfKit.apk");}
 static Uri uri(Context c){return Uri.parse("content://"+c.getPackageName()+".updates/ShelfKit.apk");}
 public boolean onCreate(){return true;}
 static Uri imageUri(Context c,String name){
  return Uri.parse("content://"+c.getPackageName()+".updates/shared/"+name);
 }
 private File resolve(Uri u){
  if(uri(getContext()).equals(u))return file(getContext());
  String name=u.getLastPathSegment();
  if(name==null||!name.matches("[0-9a-f-]{36}[.]jpg")||!imageUri(getContext(),name).equals(u))return null;
  return new File(new File(getContext().getCacheDir(),"shared"),name);
 }
 public String getType(Uri u){return resolve(u)==null?null:uri(getContext()).equals(u)?MIME:"image/jpeg";}
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
  if(getType(u)==null||!"r".equals(mode))throw new FileNotFoundException();
  return ParcelFileDescriptor.open(resolve(u),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 public Cursor query(Uri u,String[] fields,String where,String[] args,String sort){
  if(getType(u)==null)return null;
  if(fields==null)fields=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor cursor=new MatrixCursor(fields);MatrixCursor.RowBuilder row=cursor.newRow();
  for(String f:fields)row.add(OpenableColumns.SIZE.equals(f)?Long.valueOf(resolve(u).length()):OpenableColumns.DISPLAY_NAME.equals(f)?resolve(u).getName():null);
  return cursor;
 }
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}

 static final class Client {
  static final AtomicBoolean busy=new AtomicBoolean();
  static final String REPO="rfdiosuao/ShelfKit";
  final Main app;
  final SharedPreferences prefs;
  final PackageInfo installed;
  volatile JSONObject latest;
  boolean awaitingSettings;
  Client(Main main){
   app=main;prefs=app.getSharedPreferences("updates",0);
   try{installed=app.getPackageManager().getPackageInfo(app.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);}
   catch(Exception e){throw new IllegalStateException(e);}
  }
  static boolean newer(String tag,String current){
   if(!tag.matches("v[0-9]{1,7}([.][0-9]{1,7}){2}")||!current.matches("[0-9]{1,7}([.][0-9]{1,7}){2}"))return false;
   String[] a=tag.substring(1).split("[.]"),b=current.split("[.]");
   for(int i=0;i<3;i++){int n=Integer.parseInt(a[i])-Integer.parseInt(b[i]);if(n!=0)return n>0;}
   return false;
  }
  HttpsURLConnection open(URL url)throws Exception{
   for(int i=0;i<5;i++){
    String host=url.getHost();
    if(!url.getProtocol().equals("https")||url.getUserInfo()!=null||url.getPort()!=-1||
     !(host.equals("api.github.com")||host.equals("github.com")||host.equals("release-assets.githubusercontent.com")||host.equals("objects.githubusercontent.com")))throw new IOException();
    HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
    c.setConnectTimeout(12000);c.setReadTimeout(30000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
    c.setRequestProperty("User-Agent","ShelfKit/"+installed.versionName);
    int status=c.getResponseCode();
    if(status==200)return c;
    String next=c.getHeaderField("Location");c.disconnect();
    if(status<300||status>=400||next==null)throw new IOException();
    url=new URL(url,next);
   }
   throw new IOException();
  }
  JSONObject check()throws Exception{
   HttpsURLConnection c=open(new URL("https://api.github.com/repos/"+REPO+"/releases/latest"));
   try{
    JSONObject r=new JSONObject(new String(app.read(c.getInputStream()),"UTF-8"));
    String tag=r.getString("tag_name");
    if(r.optBoolean("draft")||r.optBoolean("prerelease")||!newer(tag,installed.versionName))return null;
    JSONArray assets=r.getJSONArray("assets");
    for(int i=0;i<assets.length();i++){
     JSONObject a=assets.getJSONObject(i);
     if(!"ShelfKit.apk".equals(a.getString("name")))continue;
     long size=a.getLong("size");
     String digest=a.getString("digest");
     if(size<1||size>64000000||!digest.matches("sha256:[0-9a-f]{64}"))throw new IOException();
     String body=r.optString("body","").trim();
     return new JSONObject().put("tag",tag).put("size",size).put("hash",digest)
      .put("notes",body.substring(0,Math.min(500,body.length())));
    }
    throw new IOException();
   }finally{c.disconnect();}
  }
  boolean valid(File f,JSONObject info)throws Exception{
   if(!f.isFile()||f.length()!=info.getLong("size"))return false;
   MessageDigest md=MessageDigest.getInstance("SHA-256");
   try(InputStream in=new FileInputStream(f)){
    byte[] buf=new byte[65536];int n;while((n=in.read(buf))>0)md.update(buf,0,n);
   }
   StringBuilder hash=new StringBuilder("sha256:");
   for(byte b:md.digest())hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
   if(!hash.toString().equals(info.getString("hash")))return false;
   PackageInfo apk=app.getPackageManager().getPackageArchiveInfo(f.getPath(),PackageManager.GET_SIGNING_CERTIFICATES);
   return apk!=null&&installed.packageName.equals(apk.packageName)&&apk.getLongVersionCode()>installed.getLongVersionCode()
    &&("v"+apk.versionName).equals(info.getString("tag"))&&apk.signingInfo!=null&&installed.signingInfo!=null
    &&Arrays.equals(installed.signingInfo.getApkContentsSigners(),apk.signingInfo.getApkContentsSigners());
  }
  void emit(String state,int percent){
   app.call("updateState("+JSONObject.quote(state)+","+percent+","+(latest==null?"null":latest.toString())+")");
  }
  void download(boolean auto)throws Exception{
   File part=new File(app.getCacheDir(),"ShelfKit.part.apk");
   HttpsURLConnection c=open(new URL("https://github.com/"+REPO+"/releases/download/"+latest.getString("tag")+"/ShelfKit.apk"));
   try{
    long size=latest.getLong("size"),count=0;int last=-1;
    try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(part)){
     byte[] buf=new byte[65536];int n;
     while((n=in.read(buf))>0){
      if(auto&&(!prefs.getBoolean("preload",true)||metered()))throw new IOException();
      count+=n;if(count>size)throw new IOException();out.write(buf,0,n);
      int p=(int)(100*count/size);if(p!=last){emit("loading",p);last=p;}
     }
    }
    if(!valid(part,latest)||!part.renameTo(file(app)))throw new IOException();
   }finally{c.disconnect();part.delete();}
  }
  boolean metered(){return app.getSystemService(ConnectivityManager.class).isActiveNetworkMetered();}
  void install(){
   try{
    if(!app.getPackageManager().canRequestPackageInstalls()){
     awaitingSettings=true;
     app.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+app.getPackageName())));
     return;
    }
    app.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri(app),MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    emit("ready",100);
   }catch(Exception e){awaitingSettings=false;emit("blocked",0);}
  }
  void run(String action){
   if("auto".equals(action)&&!prefs.getBoolean("preload",true))return;
   if(!busy.compareAndSet(false,true)){emit("busy",0);return;}
   new Thread(()->{
    boolean auto="auto".equals(action);
    try{
     if(auto||"check".equals(action)||latest==null){
      String cache=prefs.getString("release","");
      long age=System.currentTimeMillis()-prefs.getLong("checked",0);
      if(auto&&age>=0&&age<86400000L){
       if(cache.isEmpty()){emit("current",0);return;}
       latest=new JSONObject(cache);
       if(!newer(latest.getString("tag"),installed.versionName)){file(app).delete();latest=null;emit("current",0);return;}
      }else{
       emit("checking",0);
       latest=null;latest=check();
       prefs.edit().putLong("checked",System.currentTimeMillis()).putString("release",latest==null?"":latest.toString()).apply();
      }
     }
     if(latest==null){file(app).delete();emit("current",0);return;}
     if(valid(file(app),latest)){
      if("install".equals(action))app.runOnUiThread(this::install);
      else emit("ready",100);
      return;
     }
     if("download".equals(action)||(auto&&!metered()&&prefs.getBoolean("preload",true))){
      download(auto);emit("ready",100);
     }else emit("available",0);
    }catch(Exception e){emit(auto&&latest!=null?"available":"error",0);}
    finally{busy.set(false);}
   }).start();
  }
 }
}

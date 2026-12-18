package cn.shelfkit.scan;

import android.app.job.*;
import android.content.*;
import android.graphics.*;
import android.util.Base64;
import java.io.*;
import java.net.URL;
import java.nio.file.Files;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

// Persist the original before scheduling. Results are acknowledged only after IndexedDB commits.
public final class PhotoJobs extends JobService {
 static final int JOB=33105;
 static final Map<String,String> active=new HashMap<>();
 static final Set<String> cancelled=new HashSet<>();
 static final java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(2);
 static int generation;
 static boolean running;
 static File dir(Context c){return new File(c.getFilesDir(),"studio");}
 static File path(Context c,String id,String suffix){
  if(!id.matches("[0-9]{1,19}"))throw new IllegalArgumentException();
  return new File(dir(c),id+suffix);
 }
 static void atomic(File f,byte[] bytes)throws IOException{
  File tmp=new File(f.getPath()+".tmp");
  try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
  if(!tmp.renameTo(f))throw new IOException();
 }
 static synchronized boolean add(Context c,String id,String style,String pic){
  try{
   if(!style.matches("styledBag|styledOther|truePhoto"))return false;
   File dir=dir(c);
   if(!dir.isDirectory()&&!dir.mkdirs())return false;
   if(active.containsKey(id)||path(c,id,".job").exists()||path(c,id,".done").exists())return false;
   byte[] raw=Base64.decode(pic.substring(pic.indexOf(',')+1),Base64.DEFAULT);
   if(raw.length<1||raw.length>6000000)return false;
   atomic(path(c,id,".src"),raw);
   path(c,id,".err").delete();
   atomic(path(c,id,".job"),style.getBytes("UTF-8"));
   return true;
  }catch(Exception e){return false;}
 }
 static synchronized void clear(Context c,String id){
  if(active.containsKey(id))cancelled.add(id);
  for(String ext:new String[]{".job",".src",".done",".err"})path(c,id,ext).delete();
 }
 static synchronized String status(Context c){
  JSONObject j=new JSONObject();
  File[] files=dir(c).listFiles();
  if(files!=null)for(File f:files){
   String[] a=f.getName().split("[.]");
   if(a.length!=2||!a[0].matches("[0-9]{1,19}"))continue;
   try{
    if(a[1].equals("done"))j.put(a[0],"done");
    if(a[1].equals("err"))j.put(a[0],new String(Files.readAllBytes(f.toPath()),"UTF-8"));
    if(a[1].equals("job")&&!j.has(a[0]))j.put(a[0],active.containsKey(a[0])?"running":"waiting");
   }catch(Exception ignored){}
  }
  return j.toString();
 }
 static String result(Context c,String id){
  try{return new String(Files.readAllBytes(path(c,id,".done").toPath()),"US-ASCII");}
  catch(Exception e){return "";}
 }
 static synchronized boolean schedule(Context c){
  if(running)return true;
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);
  if(scheduler.getPendingJob(JOB)!=null)return true;
  JobInfo info=new JobInfo.Builder(JOB,new ComponentName(c,PhotoJobs.class))
    .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
    .setMinimumLatency(0).build();
  return scheduler.schedule(info)==JobScheduler.RESULT_SUCCESS;
 }
 static synchronized String take(Context c,int gen)throws IOException{
  if(!running||gen!=generation)return null;
  File[] jobs=dir(c).listFiles((d,n)->n.matches("[0-9]{1,19}[.]job"));
  if(jobs==null)return null;
  Arrays.sort(jobs,Comparator.comparingLong(File::lastModified));
  for(File f:jobs){
   String id=f.getName().split("[.]")[0];
   if(active.containsKey(id))continue;
   if(path(c,id,".done").exists()||path(c,id,".err").exists()){f.delete();continue;}
   active.put(id,"running");return id;
  }
  return null;
 }
 void process(String id,int gen){
  String err="生成失败",photo=null;
  HttpsURLConnection conn=null;
  try{
   String style=new String(Files.readAllBytes(path(this,id,".job").toPath()),"UTF-8");
   byte[] data=Files.readAllBytes(path(this,id,".src").toPath());
   conn=(HttpsURLConnection)new URL(StarKey.HOST+"/photo").openConnection();
   conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(18000);conn.setReadTimeout(300000);conn.setDoOutput(true);
   conn.setRequestProperty("Content-Type","application/octet-stream");conn.setRequestProperty("X-Style",style);
   conn.setFixedLengthStreamingMode(data.length);
   try(OutputStream out=conn.getOutputStream()){out.write(data);}
   int status=conn.getResponseCode();
   if(status==429){err="今日次数已用完";return;}
   if(status!=200)return;
   String raw=new JSONObject(new String(Main.read(conn.getInputStream()),"UTF-8")).getJSONArray("data").getJSONObject(0).getString("b64_json");
   byte[] bytes=Base64.decode(raw,0);
   Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes)),(d,info,src)->Main.resize(d,info,1280));
   photo=Main.jpeg(b,94);
  }catch(Exception ignored){}
  finally{
   if(conn!=null)conn.disconnect();
   synchronized(PhotoJobs.class){
    active.remove(id);
    if(!cancelled.remove(id)&&path(this,id,".job").exists()){
     try{
      if(photo!=null||generation==gen){
       atomic(path(this,id,photo==null?".err":".done"),(photo==null?err:photo).getBytes("UTF-8"));
       path(this,id,".job").delete();path(this,id,".src").delete();
      }
     }catch(IOException ignored){path(this,id,".job").delete();path(this,id,".src").delete();}
    }
   }
  }
 }
 @Override public boolean onStartJob(JobParameters params){
  final int gen;
  synchronized(PhotoJobs.class){running=true;gen=++generation;}
  final java.util.concurrent.atomic.AtomicInteger workers=new java.util.concurrent.atomic.AtomicInteger(2);
  Runnable task=()->{
   try{
    for(String id;(id=take(this,gen))!=null;)process(id,gen);
   }catch(Exception ignored){}
   finally{
    if(workers.decrementAndGet()==0)getMainExecutor().execute(()->{
     synchronized(PhotoJobs.class){
      if(gen!=generation)return;
      running=false;
      File[] pending=dir(this).listFiles((d,n)->n.endsWith(".job"));
      jobFinished(params,pending!=null&&pending.length>0);
     }
    });
   }
  };
  pool.execute(task);pool.execute(task);return true;
 }
 @Override public boolean onStopJob(JobParameters p){
  synchronized(PhotoJobs.class){running=false;generation++;}
  return true;
 }
}

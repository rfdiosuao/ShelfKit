package cn.shelfkit.scan;

import android.app.job.*;
import android.content.*;
import android.graphics.*;
import android.util.Base64;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

// Persist the original before scheduling. Results are acknowledged only after IndexedDB commits.
public final class PhotoJobs extends JobService {
 static final int JOB=33105;
 private static PhotoQueue queue;
 static synchronized PhotoQueue queue(Context c){
  if(queue==null)queue=new PhotoQueue(new File(c.getFilesDir(),"studio"));
  return queue;
 }
 static final java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(2);
 static int generation;
 static boolean running;
 static boolean add(Context c,String id,String style,String pic){
  try{return queue(c).add(id,style,Base64.decode(pic.substring(pic.indexOf(',')+1),Base64.DEFAULT));}
  catch(Exception e){return false;}
 }
 static synchronized boolean schedule(Context c){
  if(running||!queue(c).hasWork())return true;
  try{
   JobScheduler scheduler=c.getSystemService(JobScheduler.class);
   if(scheduler.getPendingJob(JOB)!=null)return true;
   JobInfo info=new JobInfo.Builder(JOB,new ComponentName(c,PhotoJobs.class))
     .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
     .setMinimumLatency(0).build();
   return scheduler.schedule(info)==JobScheduler.RESULT_SUCCESS;
  }catch(IllegalStateException e){return false;}
 }
 static synchronized PhotoQueue.Task take(Context c,int gen){
  return running&&gen==generation?queue(c).take():null;
 }
 void process(PhotoQueue.Task task,int gen){
  PhotoQueue store=queue(this);
  boolean deferred=false;
  String err="生成失败",photo=null;
  HttpsURLConnection conn=null;
  try{
   String style=store.style(task);
   byte[] data=store.source(task);
   conn=(HttpsURLConnection)new URL(StarKey.HOST+"/photo").openConnection();
   conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(18000);conn.setReadTimeout(300000);conn.setDoOutput(true);
   conn.setRequestProperty("Content-Type","application/octet-stream");conn.setRequestProperty("X-Style",style);
   conn.setFixedLengthStreamingMode(data.length);
   synchronized(PhotoJobs.class){
    if(gen!=generation||!store.canSend(task)){deferred=true;return;}
   }
   try(OutputStream out=conn.getOutputStream()){
    // TLS setup can take seconds. A pause during that time must still prevent the upload.
    synchronized(PhotoJobs.class){
     if(gen!=generation||!store.canSend(task)){deferred=true;return;}
    }
    out.write(data);
   }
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
    store.finish(task,photo,!deferred&&gen==generation?err:null);
   }
  }
 }
 @Override public boolean onStartJob(JobParameters params){
  final int gen;
  synchronized(PhotoJobs.class){if(!queue(this).hasWork())return false;running=true;gen=++generation;}
  final java.util.concurrent.atomic.AtomicInteger workers=new java.util.concurrent.atomic.AtomicInteger(2);
  Runnable task=()->{
   try{
    for(PhotoQueue.Task next;(next=take(this,gen))!=null;)process(next,gen);
   }catch(Exception ignored){}
   finally{
    if(workers.decrementAndGet()==0)getMainExecutor().execute(()->{
     synchronized(PhotoJobs.class){
      if(gen!=generation)return;
      running=false;
      jobFinished(params,queue(this).hasWork());
     }
    });
   }
  };
  pool.execute(task);pool.execute(task);return true;
 }
 @Override public boolean onStopJob(JobParameters p){
  synchronized(PhotoJobs.class){running=false;generation++;return queue(this).hasWork();}
 }
}

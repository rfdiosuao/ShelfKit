package cn.shelfkit.scan;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

// All queue transitions share one lock. Files are compatible with the original Android jobs.
final class PhotoQueue {
 private final File dir, pauseFile;
 private final Map<String,Task> active=new HashMap<>();
 private String held;
 static final class Task {
  final String id;
  Task(String id){this.id=id;}
 }
 PhotoQueue(File dir){
  this.dir=dir;
  pauseFile=new File(dir,"paused");
 }
 private File path(String id,String suffix){
  if(!id.matches("[0-9]{1,19}"))throw new IllegalArgumentException();
  return new File(dir,id+suffix);
 }
 private void ensureDir()throws IOException{
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
 }
 private void atomic(File f,byte[] bytes)throws IOException{
  File tmp=new File(f.getPath()+".tmp");
  try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
  if(!tmp.renameTo(f))throw new IOException();
 }
 synchronized boolean paused(){return pauseFile.exists();}
 synchronized boolean setPaused(boolean value){
  try{
   if(value){ensureDir();pauseFile.createNewFile();}
   else if(paused()&&!pauseFile.delete())return false;
   return paused()==value;
  }catch(IOException e){return false;}
 }
 // A camera visit holds just that product. Cancelling releases the original job unchanged.
 synchronized void hold(String id){held=id;}
 synchronized void release(String id){if(id.equals(held))held=null;}
 synchronized boolean add(String id,String style,byte[] raw){
  try{
   if(!style.matches("styledBag|styledOther|truePhoto")||raw.length<1||raw.length>6000000)return false;
   ensureDir();
   if(active.containsKey(id)||path(id,".job").exists()||path(id,".done").exists())return false;
   atomic(path(id,".src"),raw);
   path(id,".err").delete();
   atomic(path(id,".job"),style.getBytes(UTF_8));
   return true;
  }catch(IOException e){return false;}
 }
 synchronized void clear(String id){
  active.remove(id);
  release(id);
  for(String ext:new String[]{".job",".src",".done",".err"})path(id,ext).delete();
 }
 synchronized Map<String,String> status(){
  Map<String,String> result=new TreeMap<>();
  File[] files=dir.listFiles();
  if(files!=null)for(File f:files){
   String[] a=f.getName().split("[.]");
   if(a.length!=2||!a[0].matches("[0-9]{1,19}"))continue;
   try{
    if(a[1].equals("done"))result.put(a[0],"done");
    if(a[1].equals("err"))result.put(a[0],new String(Files.readAllBytes(f.toPath()),UTF_8));
    if(a[1].equals("job"))result.putIfAbsent(a[0],active.containsKey(a[0])?"running":"waiting");
   }catch(IOException ignored){}
  }
  return result;
 }
 synchronized String result(String id){
  try{return new String(Files.readAllBytes(path(id,".done").toPath()),UTF_8);}
  catch(IOException e){return "";}
 }
 private File[] pending(){return dir.listFiles((d,n)->n.matches("[0-9]{1,19}[.]job"));}
 synchronized boolean hasWork(){
  if(paused())return false;
  File[] jobs=pending();
  if(jobs!=null)for(File f:jobs)if(!f.getName().equals(held+".job"))return true;
  return false;
 }
 synchronized Task take(){
  if(paused()||active.size()>=2)return null;
  File[] jobs=pending();
  if(jobs==null)return null;
  Arrays.sort(jobs,Comparator.comparingLong(File::lastModified).thenComparing(File::getName));
  for(File f:jobs){
   String id=f.getName().split("[.]")[0];
   if(id.equals(held)||active.containsKey(id))continue;
   if(path(id,".done").exists()||path(id,".err").exists()){f.delete();continue;}
   Task job=new Task(id);active.put(id,job);return job;
  }
  return null;
 }
 String style(Task job)throws IOException{return new String(Files.readAllBytes(path(job.id,".job").toPath()),UTF_8);}
 byte[] source(Task job)throws IOException{return Files.readAllBytes(path(job.id,".src").toPath());}
 synchronized boolean canSend(Task job){
  return !paused()&&!job.id.equals(held)&&active.get(job.id)==job;
 }
 // No completion from a discarded task may overwrite its replacement.
 synchronized void finish(Task job,String photo,String error){
  String id=job.id;
  if(active.get(id)!=job)return;
  active.remove(id);
  if(photo==null&&error==null)return;
  try{
   atomic(path(id,photo==null?".err":".done"),(photo==null?error:photo).getBytes(UTF_8));
  }catch(IOException failed){
   try{atomic(path(id,".err"),"保存失败".getBytes(UTF_8));}catch(IOException ignored){}
  }
  path(id,".job").delete();path(id,".src").delete();
 }
}

package cn.shelfkit.scan;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.*;

// A real on-disk queue, with no Android device or remote image requests.
public final class PhotoQueueTest {
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 static byte[] photo(int n){return new byte[]{(byte)n,2,3,4};}
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("shelfkit-queue-").toFile();
  ExecutorService workers=Executors.newFixedThreadPool(2);
  try{
   PhotoQueue queue=new PhotoQueue(dir);
   check(!queue.paused()&&!queue.hasWork(),"initial state");
   for(int i=1;i<=4;i++)check(queue.add(""+i,"styledBag",photo(i)),"add");
   PhotoQueue.Task first=queue.take(),second=queue.take();
   check(first.id.equals("1")&&second.id.equals("2")&&queue.take()==null,"FIFO, two at once");
   check(queue.canSend(first),"first sent");
   check(queue.setPaused(true)&&queue.paused(),"pause");
   check(!queue.canSend(second),"pause before upload");
   queue.finish(second,null,null);
   queue.finish(first,"original result",null);
   check(queue.take()==null&&!queue.hasWork(),"no dispatch while paused");
   check(queue.add("5","styledOther",photo(5)),"new item while paused");
   PhotoQueue restarted=new PhotoQueue(dir);
   check(restarted.paused()&&restarted.take()==null,"process restart");
   check(restarted.result("1").equals("original result"),"completion preserved");
   check(restarted.status().get("2").equals("waiting"),"unsent task retained");
   restarted.clear("1");
   restarted.hold("2");
   check(restarted.setPaused(false)&&restarted.hasWork(),"resume");
   PhotoQueue.Task third=restarted.take();
   check(third.id.equals("3"),"pending retake holds just one product");
   restarted.release("2");
   PhotoQueue.Task original=restarted.take();
   check(original.id.equals("2")&&restarted.canSend(original),"camera cancellation restores place");
   CountDownLatch returned=new CountDownLatch(1);
   Future<?> late=workers.submit(()->{
    returned.await();restarted.finish(original,"stale result",null);return null;
   });
   restarted.clear("2");
   check(restarted.add("2","truePhoto",photo(8)),"replacement");
   returned.countDown();late.get(4,TimeUnit.SECONDS);
   check(restarted.result("2").isEmpty()&&restarted.status().get("2").equals("waiting"),"late old result ignored");
   restarted.finish(third,null,"生成失败");
   check(restarted.status().get("3").equals("生成失败"),"error");
   check(restarted.add("3","styledBag",photo(3)),"failed job retried");
   int count=0;
   for(PhotoQueue.Task job;(job=restarted.take())!=null;){
    if(job.id.equals("2"))check(Arrays.equals(restarted.source(job),photo(8))&&restarted.style(job).equals("truePhoto"),"new source");
    restarted.finish(job,"result"+job.id,null);count++;
   }
   check(count==4&&restarted.result("2").equals("result2")&&!restarted.hasWork(),"drain only outstanding tasks");
   System.out.println("PASS: pause on disk, resume, in-flight results, camera hold, replacement, retry, FIFO and concurrency");
  }finally{
   workers.shutdownNow();
   for(File f:dir.listFiles())Files.delete(f.toPath());
   Files.delete(dir.toPath());
  }
 }
}

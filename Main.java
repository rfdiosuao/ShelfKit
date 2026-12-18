package cn.shelfkit.scan;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.graphics.*;
import android.media.*;
import android.webkit.*;
import android.util.Base64;
import android.util.Base64OutputStream;
import java.io.*;
import java.net.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
public class Main extends Activity {
 Shutter sound;
 @Override public void onWindowFocusChanged(boolean focus){
  super.onWindowFocusChanged(focus);
  if(focus&&sound!=null)sound.focus();
 }
 static final int RETAKE=7;
 WebView w; Uri photo; File pending;
 volatile String retakeKey;
 boolean pageReady;
 Runnable deferredResult;
 final ExecutorService videoWorker=Executors.newSingleThreadExecutor();
 VideoReader video;
 int videoSerial;
 protected void onCreate(Bundle b){
  super.onCreate(b);sound=new Shutter(this);star=new StarKey(this);updates=new Updates.Client(this);
  if(b!=null){
   photo=b.getParcelable("capture");
   retakeKey=b.getString("retakeKey");
   if(retakeKey!=null)PhotoJobs.queue(this).hold(retakeKey);
   String name=b.getString("export");
   if(name!=null&&name.matches("shelfkit-[0-9]+[.](xlsx|zip)"))pending=new File(getCacheDir(),name);
  }
  w=new WebView(this);w.setBackgroundColor(Color.TRANSPARENT);setContentView(w);
  // A bare WebView consumes alert() and cancels confirm() without showing them.
  w.setWebChromeClient(new WebChromeClient(){
   public boolean onJsAlert(WebView view,String url,String message,JsResult result){
    return prompt(message,result,false);
   }
   public boolean onJsConfirm(WebView view,String url,String message,JsResult result){
    return prompt(message,result,true);
   }
   private boolean prompt(String message,JsResult result,boolean confirm){
    if(isFinishing()||isDestroyed()){result.cancel();return true;}
    AlertDialog.Builder box=new AlertDialog.Builder(Main.this).setMessage(message)
     .setOnCancelListener(d->result.cancel())
     .setPositiveButton("确定",(d,b)->result.confirm());
    if(confirm)box.setNegativeButton("取消",(d,b)->result.cancel());
    box.show();return true;
   }
  });
  WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);
  w.setWebViewClient(new WebViewClient(){
   public void onPageFinished(WebView v,String url){
    // Keep the launch drawable visible while the WebView is still blank.
    v.postVisualStateCallback(0,new WebView.VisualStateCallback(){
     public void onComplete(long id){
      if(isDestroyed()||isFinishing())return;
      v.setBackgroundColor(Color.WHITE);
      getWindow().setBackgroundDrawableResource(android.R.color.white);
     }
    });
   }
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
   public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    Uri url=r.getUrl();
    if("https".equals(url.getScheme())&&"shelf.invalid".equals(url.getHost())){
     String p=url.getLastPathSegment(),mime=null;
     switch(p==null?"":p){
      case "bags.mp4":mime="video/mp4";break;
      case "bag1.jpg":case "bag2.jpg":case "bag3.jpg":mime="image/jpeg";break;
      case "ui.woff2":mime="font/woff2";break;
      case "index.html":mime="text/html";break;
      case "goods.js":case "updates.js":case "excel.js":case "intro.js":mime="application/javascript";break;
      case "app.css":mime="text/css";break;
      case "camera.webp":case "sample.webp":mime="image/webp";break;
     }
     if(mime!=null)try{return new WebResourceResponse(mime,mime.startsWith("video/")||mime.startsWith("image/")||mime.startsWith("font/")?null:"UTF-8",getAssets().open(p));}catch(IOException ignored){}
    }
    return new WebResourceResponse("text/plain","UTF-8",null);
   }
  });
  w.addJavascriptInterface(new Bridge(),"Phone");w.loadUrl("https://shelf.invalid/index.html");
 }
 @Override public void onBackPressed(){w.evaluateJavascript("typeof goBack==='function' && goBack()",v->{if(!"true".equals(v))super.onBackPressed();});}
 @Override protected void onSaveInstanceState(Bundle out){
  super.onSaveInstanceState(out);
  out.putParcelable("capture",photo);
  if(photo!=null)out.putString("retakeKey",retakeKey);
  // Only the cache filename travels through the activity state, never the workbook.
  if(pending!=null)out.putString("export",pending.getName());
 }
 void discardExport(){
  if(pending!=null){pending.delete();pending=null;}
 }
 @Override protected void onDestroy(){
  stopVideo();videoWorker.shutdown();sound.release();
  if(isFinishing())discardExport();
  if(retakeKey!=null)releaseRetake(retakeKey);
  w.removeJavascriptInterface("Phone");
  if(w.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)w.getParent()).removeView(w);
  w.destroy();super.onDestroy();
 }
 void call(String code){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())w.evaluateJavascript(code,null);});}
 void fail(Exception e){call("problem("+JSONObject.quote(e.toString())+")");}
 StarKey star; Updates.Client updates;

 @Override protected void onResume(){
  super.onResume();
  if(updates.awaitingSettings){
   updates.awaitingSettings=false;
   if(getPackageManager().canRequestPackageInstalls())updates.run("install");
   else updates.emit("blocked",0);
  }

 }
 void releaseRetake(String key){
  PhotoJobs.queue(this).release(key);
  if(key.equals(retakeKey))retakeKey=null;
  PhotoJobs.schedule(this);
 }
 void retakeResult(String key,String src,String error){
  if(src.isEmpty()&&key!=null)releaseRetake(key);
  call("receiveRetake("+JSONObject.quote(key==null?"":key)+",'"+src+"',"+JSONObject.quote(error)+")");
 }
 class Bridge {
  @JavascriptInterface public boolean queuePhoto(String id,String style,String pic){return PhotoJobs.add(Main.this,id,style,pic);}
  @JavascriptInterface public boolean runPhotos(){return PhotoJobs.schedule(Main.this);}
  @JavascriptInterface public boolean photosPaused(){return PhotoJobs.queue(Main.this).paused();}
  @JavascriptInterface public boolean setPhotosPaused(boolean pause){
   if(!PhotoJobs.queue(Main.this).setPaused(pause))return false;
   if(!pause)PhotoJobs.schedule(Main.this);
   return true;
  }
  @JavascriptInterface public String photoState(){return new JSONObject(PhotoJobs.queue(Main.this).status()).toString();}
  @JavascriptInterface public String photoResult(String id){return PhotoJobs.queue(Main.this).result(id);}
  @JavascriptInterface public void clearPhoto(String id){PhotoJobs.queue(Main.this).clear(id);}
  @JavascriptInterface public boolean remembered(String url){return star.remembered(url);}
  @JavascriptInterface public boolean remember(String url,String key){return star.remember(url,key);}
  @JavascriptInterface public String version(){return updates.installed.versionName;}
  @JavascriptInterface public boolean preload(){return updates.prefs.getBoolean("preload",true);}
  @JavascriptInterface public void setPreload(boolean yes){updates.prefs.edit().putBoolean("preload",yes).apply();}
  @JavascriptInterface public void update(String action){updates.run(action);}
  @JavascriptInterface public void ready(){
   runOnUiThread(()->{
    if(isDestroyed()||isFinishing())return;
    pageReady=true;
    if(deferredResult!=null){
     Runnable action=deferredResult;deferredResult=null;
     action.run();
    }
   });
  }
  @JavascriptInterface public void shutter(){runOnUiThread(()->sound.play(false));}
  @JavascriptInterface public void audition(){runOnUiThread(()->sound.play(true));}
  @JavascriptInterface public void nextFrame(int token,int index){runOnUiThread(()->{if(video!=null&&video.id==token)video.request(index);});}
  @JavascriptInterface public void stopVideo(int token){runOnUiThread(()->{if(video!=null&&video.id==token)Main.this.stopVideo();});}
  @JavascriptInterface public void retakePhoto(String key){
   if(!key.matches("[0-9]{1,19}"))return;
   retakeKey=key;
   PhotoJobs.queue(Main.this).hold(key);
   pick(RETAKE);
  }
  @JavascriptInterface public void endRetake(String key){if(key.equals(retakeKey))releaseRetake(key);}
  @JavascriptInterface public void pick(int n){runOnUiThread(()->{try{
   if(isDestroyed()||isFinishing())return;
   Main.this.stopVideo();
   Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(n==2?"image/*":n==3?"video/*":"*/*");
   if(n==1||n==RETAKE){
    ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
    photo=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
    if(photo==null)throw new IOException("无法创建照片");
    i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,photo).addFlags(3);
   }
   if(n==6)i=new Intent(MediaStore.ACTION_VIDEO_CAPTURE).putExtra(MediaStore.EXTRA_DURATION_LIMIT,20);
   boolean zip=n==5&&pending!=null&&pending.getName().endsWith(".zip");
   if(n==5)i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(zip?"application/zip":"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet").putExtra(Intent.EXTRA_TITLE,"扫货册-"+System.currentTimeMillis()+(zip?".zip":".xlsx"));
   startActivityForResult(i,n);
  }catch(Exception e){
   if(n==RETAKE){photo=null;retakeResult(retakeKey,"","无法打开相机，请重试。");return;}
   if(n==5)discardExport();fail(e);
  }});}
  @JavascriptInterface public void save(String data){saveData(data,".xlsx");}
  @JavascriptInterface public void saveZip(String data){saveData(data,".zip");}
  void saveData(String data,String suffix){
   // The system document picker can outlive this activity or its entire process.
   // Decode on a worker and release the large JS string before waiting for it.
   new Thread(()->{
    File cache=null;
    try{
     cache=File.createTempFile("shelfkit-", suffix,getCacheDir());
     try(OutputStream out=new FileOutputStream(cache)){
      for(int i=0;i<data.length();i+=65536)
       out.write(Base64.decode(data.substring(i,Math.min(i+65536,data.length())),Base64.DEFAULT));
     }
     File book=cache;
     runOnUiThread(()->{
      if(isFinishing()||isDestroyed()){book.delete();return;}
      discardExport();pending=book;pick(5);
     });
    }catch(Exception e){
     if(cache!=null)cache.delete();
     fail(e);
    }
   }).start();
  }
  private final java.util.ArrayList<Uri> attachments=new java.util.ArrayList<>();
  @JavascriptInterface public synchronized boolean stageImage(String data,boolean first){
   try{
    File dir=new File(getCacheDir(),"shared");
    if(!dir.isDirectory()&&!dir.mkdir())return false;
    if(first){
     attachments.clear();
     File[] files=dir.listFiles();
     if(files!=null)for(File f:files)if(f.lastModified()<System.currentTimeMillis()-86400000L)f.delete();
    }
    if(data.length()>24000000||attachments.size()>=100)return false;
    byte[] bytes=Base64.decode(data.substring(data.indexOf(',')+1),Base64.DEFAULT);
    File f=new File(dir,java.util.UUID.randomUUID()+".jpg");
    try(FileOutputStream out=new FileOutputStream(f)){out.write(bytes);}
    attachments.add(Updates.imageUri(Main.this,f.getName()));
    return true;
   }catch(Exception e){return false;}
  }
  @JavascriptInterface public synchronized void shareImages(){
   java.util.ArrayList<Uri> pics=new java.util.ArrayList<>(attachments);
   attachments.clear();
   runOnUiThread(()->{
    try{
     Intent send=new Intent(pics.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE);
     send.setType("image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
     if(pics.size()==1)send.putExtra(Intent.EXTRA_STREAM,pics.get(0));
     else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,pics);
     ClipData clip=ClipData.newRawUri("商品图",pics.get(0));
     for(int i=1;i<pics.size();i++)clip.addItem(new ClipData.Item(pics.get(i)));
     send.setClipData(clip);
     startActivity(Intent.createChooser(send,"分享商品图"));
     call("idle()");
    }catch(Exception e){call("idle('暂时无法打开分享面板')");}
   });
  }
  void sendPicture(HttpsURLConnection c,String src,String style)throws Exception{
   byte[] data=Base64.decode(src.substring(src.indexOf(',')+1),0);
   c.setRequestProperty("Content-Type","application/octet-stream");
   if(style!=null)c.setRequestProperty("X-Style",style);
   c.setFixedLengthStreamingMode(data.length);
   try(OutputStream out=c.getOutputStream()){out.write(data);}
  }
  void checkAI(HttpsURLConnection c,boolean official)throws Exception{
   int status=c.getResponseCode();
   if(status==200)return;
   if(!official)throw new IOException("模型接口 HTTP "+status);
   if(status==429)throw new IOException("今日免费次数已用完，明天再试");
   if(status==413)throw new IOException("图片太大，请换一张");
   throw new IOException("免费服务繁忙，请稍后再试");
  }
  @JavascriptInterface public void white(String token,String endpoint,String key,String pic,String prompt){
   new Thread(()->{
    HttpsURLConnection c=null;
    try{
     String boundary="Shelf"+java.util.UUID.randomUUID().toString();
     boolean official=endpoint.isEmpty();

     c=(HttpsURLConnection)new URL(official?StarKey.HOST+"/photo":endpoint).openConnection();
     c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(300000);c.setDoOutput(true);
     if(official)sendPicture(c,pic,prompt);
     else{
     String auth=star.provider(endpoint,key,true);
     c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
     c.setRequestProperty("Authorization","Bearer "+auth);
     String ext=pic.startsWith("data:image/png")?"png":"jpeg";
     try(DataOutputStream o=new DataOutputStream(c.getOutputStream())){
      for(String[] f:new String[][]{{"model",StarKey.THIRD_IMAGE},{"prompt",prompt},{"size","1024x1024"},{"n","1"},{"output_format","jpeg"}})
       o.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+f[0]+"\"\r\n\r\n"+f[1]+"\r\n");
      o.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\"image\"; filename=\"photo."+ext+"\"\r\nContent-Type: image/"+ext+"\r\n\r\n");
      o.write(Base64.decode(pic.substring(pic.indexOf(',')+1),0));
      o.writeBytes("\r\n--"+boundary+"--\r\n");
     }
     }
     checkAI(c,official);
     String raw=new JSONObject(new String(read(c.getInputStream()),"UTF-8")).getJSONArray("data").getJSONObject(0).getString("b64_json");
     byte[] bytes=Base64.decode(raw,0);
     Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes)),(d,info,source)->resize(d,info,850));
     call("whiteDone("+JSONObject.quote(token)+",'"+jpeg(b,92)+"','')");
    }catch(Exception e){call("whiteDone("+JSONObject.quote(token)+",'',"+JSONObject.quote(e.toString())+")");}
    finally{if(c!=null)c.disconnect();}
   }).start();
  }
  @JavascriptInterface public void ai(String endpoint,String key,String body){
   new Thread(()->{
    HttpsURLConnection c=null;
    try{
     boolean official=endpoint.isEmpty();
     c=(HttpsURLConnection)new URL(official?StarKey.HOST+"/scan":endpoint).openConnection();
     c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(official?170000:120000);c.setDoOutput(true);
     if(official){
      String src=new JSONObject(body).getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(1).getJSONObject("image_url").getString("url");
      sendPicture(c,src,null);
     }else{
      c.setRequestProperty("Content-Type","application/json");
      c.setRequestProperty("Authorization","Bearer "+star.provider(endpoint,key,false));
      byte[] payload=body.getBytes("UTF-8");c.setFixedLengthStreamingMode(payload.length);
      try(OutputStream o=c.getOutputStream()){o.write(payload);}
     }
     checkAI(c,official);
     String result=new JSONObject(new String(read(c.getInputStream()),"UTF-8")).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
     call("answer("+JSONObject.quote(result)+")");
    }catch(Exception e){fail(e);}
    finally{if(c!=null)c.disconnect();}
   }).start();
  }
 }
 static byte[] read(InputStream in)throws Exception{
  try(InputStream i=in;ByteArrayOutputStream o=new ByteArrayOutputStream()){
   byte[] buf=new byte[32768];int k;while((k=i.read(buf))!=-1){o.write(buf,0,k);if(o.size()>24000000)throw new IOException("文件超过 24 MB");}return o.toByteArray();
  }
 }
 static void resize(ImageDecoder decoder,ImageDecoder.ImageInfo info,int limit){
  int x=info.getSize().getWidth(),y=info.getSize().getHeight();
  double f=Math.min(1,limit/(double)Math.max(x,y));
  decoder.setTargetSize(Math.max(1,(int)(x*f)),Math.max(1,(int)(y*f)));
  decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
 }
 static String jpeg(Bitmap b,int quality)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  try(Base64OutputStream encoded=new Base64OutputStream(bytes,Base64.NO_WRAP)){
   if(!b.compress(Bitmap.CompressFormat.JPEG,quality,encoded))throw new IOException("图片编码失败");
  }finally{b.recycle();}
  return "data:image/jpeg;base64,"+bytes.toString("US-ASCII");
 }
 void stopVideo(){
  if(video==null)return;
  VideoReader old=video;video=null;old.cancelled=true;
  videoWorker.execute(old::close);
 }
 // Decode only when the previous frame has been processed. The retriever is
 // created, used and released on the same worker, including on early exit.
 class VideoReader {
  final int id=++videoSerial;
  final Uri uri;
  int expected=0; // UI thread only; -1 while a request is in flight.
  volatile boolean cancelled;
  MediaMetadataRetriever reader;
  long ms;
  int count;
  VideoReader(Uri source){uri=source;}
  void request(int index){
   if(index<0||index!=expected)return;
   expected=-1;
   videoWorker.execute(()->{
    if(cancelled)return;
    try{
     if(reader==null){
      reader=new MediaMetadataRetriever();reader.setDataSource(Main.this,uri);
      ms=Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
      count=(int)Math.min(12,1+ms/1800);
     }
     for(int i=index;i<count&&!cancelled;i++){
      long timeUs=(long)((i+0.5)*ms*1000/count);
      Bitmap frame=reader.getScaledFrameAtTime(timeUs,MediaMetadataRetriever.OPTION_CLOSEST,1800,1800);
      if(frame==null)continue;
      if(cancelled){frame.recycle();return;}
      deliver(i+1,"receiveVideo("+id+","+i+","+count+",'"+jpeg(frame,93)+"')");
      return;
     }
     deliver(-1,"endVideo()");
    }catch(Exception e){deliver(-1,"idle('无法读取视频，请更换视频或导入照片。已录入的商品会保留。')");}
   });
  }
  void deliver(int next,String code){
   runOnUiThread(()->{
    if(video!=this)return;
    expected=next;
    if(next<0||next>=count)stopVideo();
    call(code);
   });
  }
  void close(){if(reader!=null)try{reader.release();}catch(Exception ignored){}}
 }
 protected void onActivityResult(int n,int result,Intent data){
  super.onActivityResult(n,result,data);
  if(n<1||n>RETAKE)return;
  // Activity recreation can deliver the result before IndexedDB opens.
  if(!pageReady){deferredResult=()->acceptResult(n,result,data);return;}
  acceptResult(n,result,data);
 }
 void acceptResult(int n,int result,Intent data){
  // Never treat a returning retake as a fresh scan, even after Android has recreated the activity.
  if(n==RETAKE){
   String key=retakeKey;
   Uri source=photo;photo=null;
   if(result!=RESULT_OK){retakeResult(key,"","");return;}
   if(key==null||source==null){retakeResult(key,"","重拍没有保存，请重新拍摄。");return;}
   new Thread(()->{
    try{
     Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),source),(d,info,src)->resize(d,info,1800));
     retakeResult(key,jpeg(b,93),"");
    }catch(Exception e){retakeResult(key,"","照片读取失败，请重新拍摄。");}
   }).start();
   return;
  }
  if(result!=RESULT_OK){
   if(n==5)discardExport();
   if(n==1)photo=null;
   call("idle()");return;
  }
  Uri u=n==1?photo:(data==null?null:data.getData());
  if(n==1)photo=null;
  if(u==null){
   if(n==5)discardExport();
   call("idle('没有拿到文件，请重新选择。')");return;
  }
  call("wait('正在处理文件…')");
  if(n==3||n==6){
   stopVideo();video=new VideoReader(u);video.request(0);return;
  }
  File book=n==5?pending:null;
  if(n==5)pending=null;
  new Thread(()->{try{
   if(n==5){
    if(book==null||!book.isFile())throw new IOException("临时文件已被清理，请重新导出表格");
    try(InputStream in=new FileInputStream(book);
        OutputStream o=getContentResolver().openOutputStream(u,"wt")){
     if(o==null)throw new IOException("无法写入，请更换保存位置");
     byte[] chunk=new byte[65536];
     for(int len;(len=in.read(chunk))!=-1;)o.write(chunk,0,len);
    }
    call(book.getName().endsWith(".zip")?"idle('已保存建站资料包')":"idle('已保存 Excel')");
   }
   else if(n==4)call("importBook('"+Base64.encodeToString(read(getContentResolver().openInputStream(u)),2)+"')");
   else{
    Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),u),(d,info,src)->resize(d,info,3000));
    call("receive('"+jpeg(b,93)+"')");
   }
  }catch(Exception e){fail(e);}finally{if(book!=null)book.delete();}}).start();
 }
}

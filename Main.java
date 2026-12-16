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
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
public class Main extends Activity {
 WebView w; Uri photo; String pending;
 protected void onCreate(Bundle b){
  super.onCreate(b);getWindow().setStatusBarColor(0xffffffff);getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
  w=new WebView(this);setContentView(w);
  WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);
  w.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
   public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    String p=r.getUrl().getLastPathSegment();
    try{if("ui.woff2".equals(p))return new WebResourceResponse("font/woff2",null,getAssets().open(p));if("index.html".equals(p)||"excel.js".equals(p))return new WebResourceResponse(p.endsWith("js")?"application/javascript":"text/html","UTF-8",getAssets().open(p));}catch(Exception ignored){}
    return new WebResourceResponse("text/plain","UTF-8",null);
   }
  });
  w.addJavascriptInterface(new Bridge(),"Phone");w.loadUrl("https://shelf.invalid/index.html");
 }
 @Override public void onBackPressed(){w.evaluateJavascript("typeof goBack==='function' && goBack()",v->{if(!"true".equals(v))super.onBackPressed();});}
 void call(String code){w.post(()->w.evaluateJavascript(code,null));}
 void fail(Exception e){call("problem("+JSONObject.quote(e.toString())+")");}
 class Bridge {
  @JavascriptInterface public void pick(int n){runOnUiThread(()->{try{
   Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(n==2?"image/*":n==3?"video/*":"*/*");
   if(n==1){
    ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
    photo=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
    if(photo==null)throw new IOException("无法创建照片");
    i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,photo).addFlags(3);
   }
   if(n==5)i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet").putExtra(Intent.EXTRA_TITLE,"扫货册-"+System.currentTimeMillis()+".xlsx");
   startActivityForResult(i,n);
  }catch(Exception e){fail(e);}});}
  @JavascriptInterface public void save(String data){pending=data;pick(5);}
  @JavascriptInterface public void white(String token,String endpoint,String key,String pic,String prompt){
   new Thread(()->{
    HttpsURLConnection c=null;
    try{
     String boundary="Shelf"+java.util.UUID.randomUUID().toString();
     c=(HttpsURLConnection)new URL(endpoint).openConnection();
     c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(300000);c.setDoOutput(true);
     c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
     c.setRequestProperty("Authorization","Bearer "+key);
     String ext=pic.startsWith("data:image/png")?"png":"jpeg";
     try(DataOutputStream o=new DataOutputStream(c.getOutputStream())){
      for(String[] f:new String[][]{{"model","gpt-image-2.5"},{"prompt",prompt},{"size","1024x1024"},{"n","1"},{"output_format","jpeg"}})
       o.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+f[0]+"\"\r\n\r\n"+f[1]+"\r\n");
      o.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\"image\"; filename=\"photo."+ext+"\"\r\nContent-Type: image/"+ext+"\r\n\r\n");
      o.write(Base64.decode(pic.substring(pic.indexOf(',')+1),0));
      o.writeBytes("\r\n--"+boundary+"--\r\n");
     }
     if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
     String raw=new JSONObject(new String(read(c.getInputStream()),"UTF-8")).getJSONArray("data").getJSONObject(0).getString("b64_json");
     byte[] bytes=Base64.decode(raw,0);
     Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes)),(d,info,source)->{
      int x=info.getSize().getWidth(),y=info.getSize().getHeight();double f=Math.min(1,850.0/Math.max(x,y));d.setTargetSize((int)(x*f),(int)(y*f));d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
     });
     ByteArrayOutputStream out=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.JPEG,92,out);b.recycle();
     call("whiteDone("+JSONObject.quote(token)+",'data:image/jpeg;base64,"+Base64.encodeToString(out.toByteArray(),2)+"','')");
    }catch(Exception e){call("whiteDone("+JSONObject.quote(token)+",'',"+JSONObject.quote(e.toString())+")");}
    finally{if(c!=null)c.disconnect();}
   }).start();
  }
  @JavascriptInterface public void ai(String endpoint,String key,String body){
   new Thread(()->{try{
    HttpsURLConnection c=(HttpsURLConnection)new URL(endpoint).openConnection();
    c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(120000);c.setDoOutput(true);
    c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Authorization","Bearer "+key);
    try(OutputStream o=c.getOutputStream()){o.write(body.getBytes("UTF-8"));}
    if(c.getResponseCode()!=200)throw new IOException("模型接口 HTTP "+c.getResponseCode());
    String result=new JSONObject(new String(read(c.getInputStream()),"UTF-8")).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
    call("answer("+JSONObject.quote(result)+")");c.disconnect();
   }catch(Exception e){fail(e);}}).start();
  }
 }
 byte[] read(InputStream in)throws Exception{
  try(InputStream i=in;ByteArrayOutputStream o=new ByteArrayOutputStream()){
   byte[] buf=new byte[32768];int k;while((k=i.read(buf))!=-1){o.write(buf,0,k);if(o.size()>24000000)throw new IOException("文件超过 24 MB");}return o.toByteArray();
  }
 }
 void frame(Bitmap b,boolean last){
  if(b==null)return;
  ByteArrayOutputStream o=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.JPEG,93,o);b.recycle();
  call("receive('data:image/jpeg;base64,"+Base64.encodeToString(o.toByteArray(),2)+"',"+last+")");
 }
 protected void onActivityResult(int n,int result,Intent data){
  super.onActivityResult(n,result,data);
  if(result!=RESULT_OK){pending=null;call("idle()");return;}
  new Thread(()->{try{
   Uri u=n==1?photo:data.getData();
   if(n==5){try(OutputStream o=getContentResolver().openOutputStream(u,"wt")){o.write(Base64.decode(pending,0));}pending=null;call("idle('已保存 Excel')");}
   else if(n==4)call("importBook('"+Base64.encodeToString(read(getContentResolver().openInputStream(u)),2)+"')");
   else if(n==3){
    MediaMetadataRetriever m=new MediaMetadataRetriever();
    try{m.setDataSource(this,u);long ms=Long.parseLong(m.extractMetadata(9));int count=(int)Math.min(12,1+ms/1800);
     for(int j=0;j<count;j++){Bitmap b=m.getScaledFrameAtTime((long)((j+0.5)*ms*1000/count),MediaMetadataRetriever.OPTION_CLOSEST,1800,1800);frame(b,false);}
     call("beginScan()");
    }finally{m.release();}
   }else frame(ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),u),(decoder,info,src)->{
    int x=info.getSize().getWidth(),y=info.getSize().getHeight();double f=Math.min(1,3000.0/Math.max(x,y));decoder.setTargetSize((int)(x*f),(int)(y*f));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
   }),true);
  }catch(Exception e){fail(e);}}).start();
 }
}

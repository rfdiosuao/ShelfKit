package cn.shelfkit.scan;

import android.content.SharedPreferences;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.net.URL;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class StarKey {
 static final String HOST="https://cpa.heang.top/shelfkit/v1", THIRD_IMAGE="gpt-image-2.5";
 static final String ALIAS="shelfkit.starkey.v1";
 private final Main app;
 StarKey(Main a){
  app=a;
  a.getSharedPreferences("starkey",0).edit().clear().apply();
 }
 private synchronized SecretKey secret() throws Exception {
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
  KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
  g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
  return g.generateKey();
 }
 // Separate from the dashboard session. Bind the provider secret to the exact user-approved URL.
 private SharedPreferences vault(){return app.getSharedPreferences("provider",0);}
 boolean remembered(String url){return !url.isEmpty()&&url.equals(vault().getString("url",""))&&vault().contains("sealed");}
 boolean remember(String url,String key){
  if(key.isEmpty())return vault().edit().clear().commit();
  try{
   URL address=new URL(url);
   if(!"https".equals(address.getProtocol())||address.getHost().isEmpty()||address.getUserInfo()!=null)return false;
   Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,secret());
   c.updateAAD(("provider:"+url).getBytes("UTF-8"));
   String sealed=Base64.encodeToString(c.getIV(),2)+"."+Base64.encodeToString(c.doFinal(key.getBytes("UTF-8")),2);
   return vault().edit().putString("url",url).putString("sealed",sealed).commit();
  }catch(Exception e){return false;}
 }
 String provider(String url,String supplied,boolean image)throws Exception{
  if(!supplied.isEmpty())return supplied;
  String allowed=vault().getString("url","");
  if(!remembered(allowed)||!(image?allowed.endsWith("/chat/completions")&&url.equals(allowed.substring(0,allowed.length()-17)+"/images/edits"):url.equals(allowed)))
   throw new IOException("服务地址已变，请重新填写密钥");
  try{
   String[] parts=vault().getString("sealed","").split("[.]");
   Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
   c.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(parts[0],2)));
   c.updateAAD(("provider:"+allowed).getBytes("UTF-8"));
   return new String(c.doFinal(Base64.decode(parts[1],2)),"UTF-8");
  }catch(Exception e){throw new IOException("请重新保存第三方密钥");}
 }
}

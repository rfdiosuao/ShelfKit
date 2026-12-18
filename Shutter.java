package cn.shelfkit.scan;

import android.app.Activity;
import android.app.NotificationManager;
import android.media.*;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;

// Preload before WebView startup so the sound lands with the shutter, not after it.
final class Shutter {
    private SoundPool pool;
    private int sample;
    private boolean ready;
    private long pending;
    private final Activity owner;
    Shutter(Activity a){
        owner=a;
        try{
            AudioAttributes attr=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            pool=new SoundPool.Builder().setAudioAttributes(attr).setMaxStreams(1).build();
            pool.setOnLoadCompleteListener((p,id,status)->{
                if(p!=pool)return;
                ready=status==0;
                if(ready&&pending>SystemClock.uptimeMillis())play(false);
            });
            try(android.content.res.AssetFileDescriptor fd=a.getAssets().openFd("shutter.wav")){
                sample=pool.load(fd,1);
            }
        }catch(Exception e){release();}
    }
    void play(boolean preview){
        if(owner.isFinishing()||owner.isDestroyed())return;
        AudioManager am=owner.getSystemService(AudioManager.class);
        NotificationManager nm=owner.getSystemService(NotificationManager.class);
        if(am==null||nm==null||am.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL||
           nm.getCurrentInterruptionFilter()!=NotificationManager.INTERRUPTION_FILTER_ALL||
           am.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
            if(preview)android.widget.Toast.makeText(owner,"请检查媒体音量、静音和勿扰设置",0).show();
            return;
        }
        if(!ready||!owner.hasWindowFocus()){pending=SystemClock.uptimeMillis()+500;return;}
        pending=0;
        owner.getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if(pool.play(sample,1,1,1,0,1)==0&&preview)
            android.widget.Toast.makeText(owner,"暂时无法播放快门声",0).show();
    }
    void focus(){if(pending>SystemClock.uptimeMillis())play(false);}
    void release(){if(pool!=null)pool.release();pool=null;ready=false;pending=0;}
}

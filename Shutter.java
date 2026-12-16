package cn.shelfkit.scan;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import java.io.IOException;

/** A short local UI sound. Never request audio focus or change system volume. */
final class Shutter {
    private static MediaPlayer player;

    private static boolean audible(Activity activity) {
        AudioManager audio = activity.getSystemService(AudioManager.class);
        NotificationManager notices = activity.getSystemService(NotificationManager.class);
        return !activity.isFinishing() && !activity.isDestroyed()
            && audio != null && audio.getRingerMode() == AudioManager.RINGER_MODE_NORMAL
            && audio.getStreamVolume(AudioManager.STREAM_SYSTEM) > 0
            && audio.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
            && notices != null
            && notices.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
    }

    // All callbacks and bridge entry points run on the activity's main thread.
    static void play(Activity activity) {
        if (player != null) return;
        try (AssetFileDescriptor sound = activity.getAssets().openFd("shutter.wav")) {
            if (!audible(activity)) return;
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            player.setDataSource(sound);
            player.setOnCompletionListener(p -> { if (p == player) release(); });
            player.setOnErrorListener((p, what, extra) -> {
                if (p == player) release();
                return true;
            });
            player.setOnPreparedListener(p -> {
                if (p != player) return;
                try {
                    if (activity.hasWindowFocus() && audible(activity)) p.start();
                    else release();
                } catch (RuntimeException ignored) {
                    release();
                }
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException ignored) {
            // A missing sound or an unavailable audio device must not block launch.
            release();
        }
    }

    static void release() {
        if (player == null) return;
        player.release();
        player = null;
    }
}

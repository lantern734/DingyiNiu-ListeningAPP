package com.wavplayer.app;

import android.os.Bundle;
import android.view.KeyEvent;
import android.support.v4.media.session.MediaControllerCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // Route foreground headset keys before the focused WebView can consume them.
        // Forward the original down/up events so MediaSession keeps click semantics.
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_STOP:
                MediaControllerCompat controller = MediaControllerCompat.getMediaController(this);
                if (controller != null && controller.dispatchMediaButtonEvent(event)) {
                    return true;
                }
                break;
            default:
                break;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(SafPlugin.class);
        registerPlugin(MediaButtonPlugin.class);
        super.onCreate(savedInstanceState);
    }
}

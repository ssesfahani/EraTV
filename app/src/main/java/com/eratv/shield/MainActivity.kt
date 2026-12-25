package com.eratv.shield

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.eratv.shield.ui.EraTvViewModel
import com.eratv.shield.ui.LiveTvScreen
import com.eratv.shield.ui.OverlayMode
import com.eratv.shield.ui.theme.EraTvTheme

class MainActivity : ComponentActivity() {

    private val viewModel: EraTvViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            EraTvTheme {
                LiveTvScreen(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val mode = viewModel.uiState.value.overlayMode
            if (mode == OverlayMode.NONE) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_PLAY,
                    KeyEvent.KEYCODE_MEDIA_PAUSE,
                    KeyEvent.KEYCODE_SPACE -> {
                        viewModel.togglePlayPause()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        viewModel.channelUp()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        viewModel.channelDown()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_INFO -> {
                        viewModel.setOverlayMode(OverlayMode.CHANNEL_OSD)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_MENU,
                    KeyEvent.KEYCODE_GUIDE,
                    KeyEvent.KEYCODE_TV_CONTENTS_MENU -> {
                        viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
                        return true
                    }
                }
            } else if (mode == OverlayMode.CHANNEL_OSD) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_PLAY,
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        viewModel.togglePlayPause()
                        return true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        viewModel.channelUp()
                        return true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        viewModel.channelDown()
                        return true
                    }
                    KeyEvent.KEYCODE_MENU,
                    KeyEvent.KEYCODE_GUIDE -> {
                        viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

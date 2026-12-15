package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;

import androidx.annotation.NonNull;

import java.util.List;

public class AudioRoute {
    public static final String BLUETOOTH = "BLUETOOTH";
    public static final String SPEAKER = "SPEAKER";
    public static final String WIRED = "WIRED";
    public static final String OTHER = "OTHER";
    public static final int QUIET_PERCENT = 10;
    public static final int UNKNOWN_VOLUME = -1;

    @NonNull
    public final String route;
    public final int volumePercent;

    AudioRoute(@NonNull String route, int volumePercent) {
        this.route = route;
        this.volumePercent = volumePercent;
    }

    @NonNull
    public static AudioRoute current(@NonNull Context context) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) {
            return new AudioRoute(OTHER, UNKNOWN_VOLUME);
        }
        return new AudioRoute(currentRoute(audioManager), volumePercent(
                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
                audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)));
    }

    @SuppressWarnings("deprecation")
    private static String currentRoute(AudioManager audioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            List<AudioDeviceInfo> devices = audioManager.getAudioDevicesForAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            return devices.isEmpty() ? OTHER : routeOf(devices.get(0).getType());
        } else if (audioManager.isBluetoothA2dpOn()) {
            return BLUETOOTH;
        } else if (audioManager.isWiredHeadsetOn()) {
            return WIRED;
        }
        return SPEAKER;
    }

    @NonNull
    static String routeOf(int deviceType) {
        switch (deviceType) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:
            case AudioDeviceInfo.TYPE_BLE_BROADCAST:
            case AudioDeviceInfo.TYPE_HEARING_AID:
                return BLUETOOTH;
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE:
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:
                return SPEAKER;
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_ACCESSORY:
            case AudioDeviceInfo.TYPE_LINE_ANALOG:
            case AudioDeviceInfo.TYPE_LINE_DIGITAL:
            case AudioDeviceInfo.TYPE_AUX_LINE:
                return WIRED;
            default:
                return OTHER;
        }
    }

    static int volumePercent(int volume, int maxVolume) {
        if (maxVolume <= 0 || volume < 0) {
            return UNKNOWN_VOLUME;
        }
        return Math.round(volume * 100f / maxVolume);
    }
}

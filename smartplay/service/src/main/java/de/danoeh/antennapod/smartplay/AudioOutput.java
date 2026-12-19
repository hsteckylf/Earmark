package de.danoeh.antennapod.smartplay;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.UiModeManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.Locale;

import de.danoeh.antennapod.smartplay.service.R;

public class AudioOutput {
    static final String KEY_SPEAKER = "speaker";
    static final String KEY_WIRED = "wired";

    @NonNull
    public final String key;
    @NonNull
    public final String name;
    @NonNull
    public final String category;
    public final boolean categoryKnown;

    AudioOutput(@NonNull String key, @NonNull String name, @NonNull String category, boolean categoryKnown) {
        this.key = key;
        this.name = name;
        this.category = category;
        this.categoryKnown = categoryKnown;
    }

    public static boolean needsBluetoothPermission(@NonNull Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ContextCompat.checkSelfPermission(context,
                Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED;
    }

    @NonNull
    public static AudioOutput current(@NonNull Context context) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        AudioDeviceInfo device = audioManager == null ? null : currentDevice(audioManager);
        UiModeManager uiModeManager = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
        boolean carMode = uiModeManager != null
                && uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_CAR;
        if (device == null) {
            return speaker(context);
        }
        int type = device.getType();
        String route = AudioRoute.routeOf(type);
        String productName = device.getProductName() == null ? "" : device.getProductName().toString().trim();
        if (AudioRoute.BLUETOOTH.equals(route)) {
            String address = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? device.getAddress() : "";
            Integer deviceClass = bluetoothClass(context, address);
            String name = productName.isEmpty() ? context.getString(R.string.device_unnamed_bluetooth) : productName;
            return new AudioOutput(bluetoothKey(name, address), name, categoryOf(type, deviceClass, carMode),
                    carMode || isCategoryKnown(type, deviceClass));
        } else if (AudioRoute.WIRED.equals(route)) {
            String name = productName.isEmpty() ? context.getString(R.string.device_wired) : productName;
            return new AudioOutput(wiredKey(type, productName), name, categoryOf(type, null, carMode), carMode);
        } else if (AudioRoute.SPEAKER.equals(route)) {
            return speaker(context);
        }
        String name = productName.isEmpty() ? context.getString(R.string.device_other) : productName;
        return new AudioOutput("other:" + type, name, categoryOf(type, null, carMode), false);
    }

    private static AudioOutput speaker(Context context) {
        return new AudioOutput(KEY_SPEAKER, context.getString(R.string.device_category_speaker),
                DeviceSpeedSettings.SPEAKER, true);
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private static AudioDeviceInfo currentDevice(AudioManager audioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            List<AudioDeviceInfo> devices = audioManager.getAudioDevicesForAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            return devices.isEmpty() ? null : devices.get(0);
        }
        String route = audioManager.isBluetoothA2dpOn() ? AudioRoute.BLUETOOTH
                : audioManager.isWiredHeadsetOn() ? AudioRoute.WIRED : AudioRoute.SPEAKER;
        for (AudioDeviceInfo device : audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (route.equals(AudioRoute.routeOf(device.getType()))
                    && device.getType() != AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    && device.getType() != AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) {
                return device;
            }
        }
        return null;
    }

    @NonNull
    static String bluetoothKey(@NonNull String name, @Nullable String address) {
        String suffix = address == null || address.length() < 5 ? "" : address.substring(address.length() - 5);
        return "bt:" + name + "|" + suffix.toUpperCase(Locale.ROOT);
    }

    @NonNull
    static String wiredKey(int deviceType, @NonNull String productName) {
        switch (deviceType) {
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_ACCESSORY:
                return productName.isEmpty() ? KEY_WIRED : KEY_WIRED + ":" + productName;
            default:
                return KEY_WIRED;
        }
    }

    @NonNull
    static String categoryOf(int deviceType, @Nullable Integer bluetoothDeviceClass, boolean carMode) {
        String route = AudioRoute.routeOf(deviceType);
        if (AudioRoute.SPEAKER.equals(route)) {
            return DeviceSpeedSettings.SPEAKER;
        } else if (carMode) {
            return DeviceSpeedSettings.CAR;
        }
        if (bluetoothDeviceClass != null) {
            switch (bluetoothDeviceClass) {
                case BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO:
                    return DeviceSpeedSettings.CAR;
                case BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER:
                case BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO:
                case BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO:
                    return DeviceSpeedSettings.BLUETOOTH_SPEAKER;
                default:
                    break;
            }
        }
        switch (deviceType) {
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:
                return DeviceSpeedSettings.BLUETOOTH_SPEAKER;
            default:
                return DeviceSpeedSettings.EARBUDS;
        }
    }

    static boolean isCategoryKnown(int deviceType, @Nullable Integer bluetoothDeviceClass) {
        if (bluetoothDeviceClass != null) {
            switch (bluetoothDeviceClass) {
                case BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO:
                case BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER:
                case BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO:
                case BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO:
                case BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET:
                case BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES:
                    return true;
                default:
                    break;
            }
        }
        switch (deviceType) {
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_HEARING_AID:
                return true;
            default:
                return false;
        }
    }

    @Nullable
    @SuppressLint("MissingPermission")
    private static Integer bluetoothClass(Context context, @Nullable String address) {
        if (address == null || !BluetoothAdapter.checkBluetoothAddress(address)
                || needsBluetoothPermission(context)) {
            return null;
        }
        try {
            BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) {
                return null;
            }
            BluetoothDevice device = adapter.getRemoteDevice(address);
            BluetoothClass bluetoothClass = device.getBluetoothClass();
            return bluetoothClass == null ? null : bluetoothClass.getDeviceClass();
        } catch (RuntimeException e) {
            return null;
        }
    }
}

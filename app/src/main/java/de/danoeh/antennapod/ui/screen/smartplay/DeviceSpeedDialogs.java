package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.smartplay.AudioDeviceProfiles;
import de.danoeh.antennapod.smartplay.DeviceSpeedImpl;
import de.danoeh.antennapod.smartplay.DeviceSpeedSettings;

public final class DeviceSpeedDialogs {
    private DeviceSpeedDialogs() {
    }

    public static void showDevices(@NonNull Context context) {
        List<AudioDeviceProfiles.Profile> profiles = new AudioDeviceProfiles(context).getAll();
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.device_speed_devices)
                .setPositiveButton(R.string.close_label, null);
        if (profiles.isEmpty()) {
            builder.setMessage(R.string.device_speed_devices_empty);
        } else {
            CharSequence[] items = new CharSequence[profiles.size()];
            for (int i = 0; i < items.length; i++) {
                items[i] = profiles.get(i).displayName + "\n" + summary(context, profiles.get(i));
            }
            builder.setItems(items, (dialog, which) -> showDevice(context, profiles.get(which).key));
        }
        builder.show();
    }

    public static void showDevice(@NonNull Context context, @NonNull String key) {
        AudioDeviceProfiles profiles = new AudioDeviceProfiles(context);
        AudioDeviceProfiles.Profile profile = profiles.get(key);
        if (profile == null) {
            return;
        }
        CharSequence[] items = {
            context.getString(R.string.device_speed_type) + "\n"
                    + DeviceSpeedSettings.categoryLabel(context, profile.category),
            context.getString(R.string.device_speed_speed) + "\n" + speedLabel(context, profile)};
        new MaterialAlertDialogBuilder(context)
                .setTitle(profile.displayName)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        chooseCategory(context, profile);
                    } else {
                        chooseSpeed(context, profile);
                    }
                })
                .setNeutralButton(R.string.device_speed_forget, (dialog, which) -> {
                    profiles.delete(key);
                    DeviceSpeedImpl.reload();
                })
                .setPositiveButton(R.string.close_label, null)
                .show();
    }

    private static void chooseCategory(Context context, AudioDeviceProfiles.Profile profile) {
        String[] categories = DeviceSpeedSettings.CATEGORIES;
        CharSequence[] labels = new CharSequence[categories.length];
        int checked = 0;
        for (int i = 0; i < categories.length; i++) {
            labels[i] = DeviceSpeedSettings.categoryLabel(context, categories[i]);
            if (categories[i].equals(profile.category)) {
                checked = i;
            }
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.device_speed_type)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    new AudioDeviceProfiles(context).setCategory(profile.key, categories[which]);
                    DeviceSpeedImpl.reload();
                    dialog.dismiss();
                    showDevice(context, profile.key);
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private static void chooseSpeed(Context context, AudioDeviceProfiles.Profile profile) {
        int count = (DeviceSpeedSettings.MAX_PERCENT - DeviceSpeedSettings.MIN_PERCENT)
                / DeviceSpeedSettings.PERCENT_STEP + 1;
        CharSequence[] labels = new CharSequence[count + 1];
        labels[0] = context.getString(R.string.device_speed_use_category,
                DeviceSpeedSettings.categoryPercent(context, profile.category));
        int checked = 0;
        for (int i = 0; i < count; i++) {
            int percent = DeviceSpeedSettings.MIN_PERCENT + i * DeviceSpeedSettings.PERCENT_STEP;
            labels[i + 1] = context.getString(R.string.device_speed_percent, percent);
            if (profile.speedPercent != null && profile.speedPercent == percent) {
                checked = i + 1;
            }
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.device_speed_speed)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    new AudioDeviceProfiles(context).setSpeedPercent(profile.key, which == 0 ? null
                            : DeviceSpeedSettings.MIN_PERCENT + (which - 1) * DeviceSpeedSettings.PERCENT_STEP);
                    DeviceSpeedImpl.reload();
                    dialog.dismiss();
                    showDevice(context, profile.key);
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private static String summary(Context context, AudioDeviceProfiles.Profile profile) {
        String category = DeviceSpeedSettings.categoryLabel(context, profile.category);
        int percent = DeviceSpeedSettings.percentFor(profile.speedPercent,
                DeviceSpeedSettings.categoryPercent(context, profile.category));
        return context.getString(profile.speedPercent == null ? R.string.device_speed_device_summary
                : R.string.device_speed_device_summary_override, category, percent);
    }

    private static String speedLabel(Context context, AudioDeviceProfiles.Profile profile) {
        if (profile.speedPercent == null) {
            return context.getString(R.string.device_speed_use_category,
                    DeviceSpeedSettings.categoryPercent(context, profile.category));
        }
        return context.getString(R.string.device_speed_percent, profile.speedPercent);
    }
}

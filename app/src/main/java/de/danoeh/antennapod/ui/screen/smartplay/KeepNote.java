package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class KeepNote {
    static final String KEEP_PACKAGE = "com.google.android.keep";

    private KeepNote() {
    }

    @NonNull
    static String text(@Nullable String podcast, @Nullable String title, @Nullable String number,
                       @Nullable String date, long positionMs) {
        List<String> parts = new ArrayList<>();
        if (podcast != null && !podcast.isEmpty()) {
            parts.add(podcast);
        }
        if (number != null && !number.isEmpty()) {
            parts.add(number);
        } else if (title != null && !title.trim().isEmpty()) {
            parts.add(title.trim());
        }
        if (date != null && !date.isEmpty()) {
            parts.add(date);
        }
        return String.join(" - ", parts) + "\n" + position(positionMs) + "\n";
    }

    @NonNull
    static String date(@NonNull Date date) {
        return new SimpleDateFormat("M/d/yy", Locale.US).format(date);
    }

    @NonNull
    static String position(long positionMs) {
        long seconds = Math.max(0, positionMs) / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds % 60);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds % 60);
    }

    public static void open(@NonNull Context context, @NonNull String text, @NonNull String chooserTitle) {
        Intent intent = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)
                .setPackage(KEEP_PACKAGE);
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            context.startActivity(Intent.createChooser(intent.setPackage(null), chooserTitle));
        }
    }
}

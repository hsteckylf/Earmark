package de.danoeh.antennapod.ui.screen.smartplay;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.ui.screen.playback.audio.AudioPlayerFragment;

public final class PlayerLayout {
    private PlayerLayout() {
    }

    public static void replace(@NonNull MainActivity activity, @NonNull FragmentTransaction transaction,
                               @NonNull AudioPlayerFragment classic) {
        boolean compact = PlayerSettings.isCompact(activity);
        if (compact) {
            transaction.replace(R.id.audioplayerFragment, new CompactPlayerFragment(), CompactPlayerFragment.TAG);
        } else {
            transaction.replace(R.id.audioplayerFragment, classic, AudioPlayerFragment.TAG);
        }
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onResume(@NonNull LifecycleOwner owner) {
                if (PlayerSettings.isCompact(activity) != compact) {
                    activity.recreate();
                }
            }
        });
    }
}

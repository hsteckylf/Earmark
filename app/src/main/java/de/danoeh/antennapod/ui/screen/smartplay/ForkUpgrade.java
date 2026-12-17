package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import androidx.preference.PreferenceManager;
import java.util.Arrays;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.screen.AddFeedFragment;
import de.danoeh.antennapod.ui.screen.AllEpisodesFragment;
import de.danoeh.antennapod.ui.screen.FavoritesFragment;
import de.danoeh.antennapod.ui.screen.InboxFragment;
import de.danoeh.antennapod.ui.screen.PlaybackHistoryFragment;
import de.danoeh.antennapod.ui.screen.download.CompletedDownloadsFragment;
import de.danoeh.antennapod.ui.screen.home.HomeFragment;
import de.danoeh.antennapod.ui.screen.queue.QueueFragment;
import de.danoeh.antennapod.ui.screen.subscriptions.SubscriptionFragment;
import de.danoeh.antennapod.ui.statistics.StatisticsFragment;

public final class ForkUpgrade {
    static final String PREF_TIME_RESPECTS_SPEED = "prefPlaybackTimeRespectsSpeed";
    static final int FIRST_UPSTREAM_VERSION = 3130095;
    private static final int FORK_VERSION_START = 100000;
    private static final int FORK_VERSION_END = 1000000;

    private ForkUpgrade() {
    }

    public static int upstreamVersion(int versionCode) {
        if (versionCode >= FORK_VERSION_START && versionCode < FORK_VERSION_END) {
            return FIRST_UPSTREAM_VERSION;
        }
        return versionCode;
    }

    public static void newInstall(Context context) {
        UserPreferences.setDefaultPage(QueueFragment.TAG);
        UserPreferences.setShowRemainTimeSetting(true);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(UserPreferences.PREF_TINTED_COLORS, true)
                .putBoolean(PREF_TIME_RESPECTS_SPEED, true)
                .apply();
        UserPreferences.setDrawerItemOrder(
                Arrays.asList(InboxFragment.TAG, AddFeedFragment.TAG, AllEpisodesFragment.TAG, FavoritesFragment.TAG),
                Arrays.asList(QueueFragment.TAG, SubscriptionFragment.TAG, StatisticsFragment.TAG,
                        CompletedDownloadsFragment.TAG, PlaybackHistoryFragment.TAG, HomeFragment.TAG));
    }
}

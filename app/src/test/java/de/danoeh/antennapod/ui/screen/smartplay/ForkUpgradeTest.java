package de.danoeh.antennapod.ui.screen.smartplay;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.Arrays;
import de.danoeh.antennapod.BuildConfig;
import de.danoeh.antennapod.PreferenceUpgrader;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class)
public class ForkUpgradeTest {

    @Test
    public void testForkVersionsMapToTheirUpstreamVersion() {
        assertEquals(ForkUpgrade.FIRST_UPSTREAM_VERSION, ForkUpgrade.upstreamVersion(100002));
        assertEquals(ForkUpgrade.FIRST_UPSTREAM_VERSION, ForkUpgrade.upstreamVersion(100015));
        assertEquals(ForkUpgrade.FIRST_UPSTREAM_VERSION, ForkUpgrade.upstreamVersion(999999));
        assertEquals(-1, ForkUpgrade.upstreamVersion(-1));
        assertEquals(3120000, ForkUpgrade.upstreamVersion(3120000));
        assertEquals(3130095, ForkUpgrade.upstreamVersion(3130095));
    }

    @Test
    public void testUpstreamVersionCodeIsUpstreams() {
        assertTrue(BuildConfig.UPSTREAM_VERSION_CODE >= ForkUpgrade.FIRST_UPSTREAM_VERSION);
        assertEquals(BuildConfig.UPSTREAM_VERSION_CODE, ForkUpgrade.upstreamVersion(BuildConfig.UPSTREAM_VERSION_CODE));
    }

    @Test
    public void testEarmarkUpdateKeepsSettings() {
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences versionPrefs = context.getSharedPreferences("app_version", Context.MODE_PRIVATE);
        versionPrefs.edit().putInt("version_code", 100015).commit();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().putString(UserPreferences.PREF_UPDATE_INTERVAL_MINUTES, "60").commit();

        PreferenceUpgrader.checkUpgrades(context);

        assertEquals("60", prefs.getString(UserPreferences.PREF_UPDATE_INTERVAL_MINUTES, null));
        assertEquals(100015, versionPrefs.getInt("version_code", -1));
        assertFalse(prefs.contains(UserPreferences.PREF_DEFAULT_PAGE));
        assertFalse(prefs.contains(UserPreferences.PREF_HIDDEN_DRAWER_ITEMS));
    }

    @Test
    public void testNewInstallUsesEarmarkDefaults() {
        Context context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);

        PreferenceUpgrader.checkUpgrades(context);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        assertEquals("QueueFragment", UserPreferences.getDefaultPage());
        assertTrue(UserPreferences.shouldShowRemainingTime());
        assertTrue(UserPreferences.timeRespectsSpeed());
        assertTrue(prefs.getBoolean(UserPreferences.PREF_TINTED_COLORS, false));
        assertEquals(Arrays.asList("NewEpisodesFragment", "AddFeedFragment", "EpisodesFragment", "FavoritesFragment"),
                UserPreferences.getHiddenDrawerItems());
        assertEquals(Arrays.asList("QueueFragment", "SubscriptionFragment", "StatisticsFragment",
                "DownloadsFragment", "PlaybackHistoryFragment", "HomeFragment", "SubscriptionList"),
                UserPreferences.getVisibleDrawerItemOrder());
    }
}

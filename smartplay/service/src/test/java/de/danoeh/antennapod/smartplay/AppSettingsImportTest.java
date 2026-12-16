package de.danoeh.antennapod.smartplay;

import android.content.Context;
import androidx.preference.PreferenceManager;
import org.json.JSONException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import java.util.Arrays;
import java.util.List;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class AppSettingsImportTest {
    private static final String BEYONDPOD = "{\"version\": 1, \"lists\": [], \"appSettings\": {"
            + "\"refreshIntervalMinutes\": 120, \"playbackSpeed\": 2.3, \"playbackSpeedPresets\": [1.8, 2.3],"
            + "\"pauseOnHeadsetDisconnect\": false, \"mobileFeedRefresh\": true, \"mobileEpisodeDownload\": true,"
            + "\"mobileAutoDownload\": true, \"autoDownload\": true, \"episodeLimit\": -1,"
            + "\"autoDownloadOnBattery\": true, \"fastForwardSeconds\": 30, \"rewindSeconds\": 10}}";

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit();
        UserPreferences.init(context);
        UserPreferences.setUpdateInterval(240);
    }

    @Test
    public void testOnlyDifferencesAreListed() throws JSONException {
        List<AppSettingsImport.Change> changes = AppSettingsImport.read(BEYONDPOD);
        assertEquals(Arrays.asList(AppSettingsImport.Setting.REFRESH_INTERVAL,
                AppSettingsImport.Setting.PLAYBACK_SPEED, AppSettingsImport.Setting.SPEED_PRESETS,
                AppSettingsImport.Setting.PAUSE_ON_HEADSET_DISCONNECT, AppSettingsImport.Setting.MOBILE_FEED_REFRESH,
                AppSettingsImport.Setting.MOBILE_EPISODE_DOWNLOAD, AppSettingsImport.Setting.MOBILE_AUTO_DOWNLOAD,
                AppSettingsImport.Setting.AUTO_DOWNLOAD, AppSettingsImport.Setting.EPISODE_LIMIT),
                settings(changes));
        assertEquals(240, changes.get(0).current);
        assertEquals(120, changes.get(0).value);
        assertTrue(AppSettingsImport.changesRefreshInterval(changes));
    }

    @Test
    public void testApplyChangesTheSettings() throws JSONException {
        AppSettingsImport.apply(context, AppSettingsImport.read(BEYONDPOD));
        assertEquals(120, UserPreferences.getUpdateInterval());
        assertEquals(2.3f, UserPreferences.getPlaybackSpeed(), 0.001f);
        assertEquals(Arrays.asList(1.0f, 1.25f, 1.5f, 1.8f, 2.3f), UserPreferences.getPlaybackSpeedArray());
        assertFalse(UserPreferences.isPauseOnHeadsetDisconnect());
        assertTrue(UserPreferences.isAllowMobileFeedRefresh());
        assertTrue(UserPreferences.isAllowMobileEpisodeDownload());
        assertTrue(UserPreferences.isAllowMobileAutoDownload());
        assertFalse(UserPreferences.isAllowMobileStreaming());
        assertTrue(UserPreferences.isEnableAutodownloadGlobal());
        assertEquals(UserPreferences.EPISODE_CACHE_SIZE_UNLIMITED, UserPreferences.getEpisodeCacheSize());
        assertTrue(AppSettingsImport.read(BEYONDPOD).isEmpty());
    }

    @Test
    public void testDescribeListsEachChange() throws JSONException {
        String text = AppSettingsImport.describe(context, AppSettingsImport.read(BEYONDPOD));
        assertTrue(text, text.contains("Refresh podcasts: Every 4 hours → Every 2 hours"));
        assertTrue(text, text.contains("Mobile data: Podcast refresh: Disabled → Enabled"));
        assertTrue(text, text.contains("Episode limit: 20 → Unlimited"));
    }

    @Test
    public void testMissingBlockChangesNothing() throws JSONException {
        assertTrue(AppSettingsImport.read("{\"version\": 1, \"lists\": []}").isEmpty());
    }

    @Test
    public void testInvalidValuesAreRejected() {
        assertThrows(JSONException.class, () -> AppSettingsImport.read(
                "{\"appSettings\": {\"refreshIntervalMinutes\": 90}}"));
        assertThrows(JSONException.class, () -> AppSettingsImport.read(
                "{\"appSettings\": {\"playbackSpeed\": 9}}"));
        assertThrows(JSONException.class, () -> AppSettingsImport.read(
                "{\"appSettings\": {\"rewindSeconds\": 12}}"));
        assertThrows(JSONException.class, () -> AppSettingsImport.read(
                "{\"appSettings\": {\"autoDownload\": \"maybe\"}}"));
    }

    private static List<AppSettingsImport.Setting> settings(List<AppSettingsImport.Change> changes) {
        AppSettingsImport.Setting[] result = new AppSettingsImport.Setting[changes.size()];
        for (int i = 0; i < changes.size(); i++) {
            result[i] = changes.get(i).setting;
        }
        return Arrays.asList(result);
    }
}

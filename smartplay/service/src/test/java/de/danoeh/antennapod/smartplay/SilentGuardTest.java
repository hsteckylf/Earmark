package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SilentGuardTest {
    private SharedPreferences prefs;
    private SilentPlaybackGuardImpl guard;
    private AudioRoute route;
    private int pauses;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        PlaybackPreferences.init(context);
        PodDBAdapter.init(context);
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        route = new AudioRoute(AudioRoute.SPEAKER, 0);
        guard = new SilentPlaybackGuardImpl(context, () -> route);
    }

    @After
    public void tearDown() {
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testShouldPause() {
        assertTrue(SilentGuard.shouldPause(SilentGuard.MODE_SPEAKER, AudioRoute.SPEAKER, 0, 0));
        assertFalse(SilentGuard.shouldPause(SilentGuard.MODE_SPEAKER, AudioRoute.SPEAKER, 4, 0));
        assertTrue(SilentGuard.shouldPause(SilentGuard.MODE_SPEAKER, AudioRoute.SPEAKER, 4, 5));
        assertTrue(SilentGuard.shouldPause(SilentGuard.MODE_SPEAKER, AudioRoute.SPEAKER, 10, 10));
        assertFalse(SilentGuard.shouldPause(SilentGuard.MODE_SPEAKER, AudioRoute.SPEAKER, 12, 10));
        assertFalse(SilentGuard.shouldPause(SilentGuard.MODE_SPEAKER, AudioRoute.BLUETOOTH, 0, 0));
        assertFalse(SilentGuard.shouldPause(SilentGuard.MODE_SPEAKER, AudioRoute.WIRED, 0, 10));
        assertTrue(SilentGuard.shouldPause(SilentGuard.MODE_ANY, AudioRoute.BLUETOOTH, 0, 0));
        assertTrue(SilentGuard.shouldPause(SilentGuard.MODE_ANY, AudioRoute.OTHER, 5, 5));
        assertFalse(SilentGuard.shouldPause(SilentGuard.MODE_OFF, AudioRoute.SPEAKER, 0, 10));
        assertFalse(SilentGuard.shouldPause(SilentGuard.MODE_ANY, AudioRoute.SPEAKER, AudioRoute.UNKNOWN_VOLUME, 10));
        assertFalse(SilentGuard.shouldPause(null, AudioRoute.SPEAKER, 0, 0));
    }

    @Test
    public void testDefaults() {
        assertEquals(SilentGuard.MODE_SPEAKER, SilentGuard.mode(prefs));
        assertEquals(0, SilentGuard.threshold(prefs));
        prefs.edit().putString(SilentGuard.KEY_THRESHOLD, "10").apply();
        assertEquals(10, SilentGuard.threshold(prefs));
    }

    @Test
    public void testNewEpisodeOnSilentSpeakerIsPausedUntilPlayedAnyway() {
        guard.onPlaybackStarted("1", this::pause);
        assertEquals(1, pauses);
        assertTrue(guard.isPausing("1"));
        assertFalse(guard.isPausing("2"));
        guard.onPlaybackStarted("1", this::pause);
        assertEquals(1, pauses);
        assertFalse(guard.isPausing("1"));
        guard.onPlaybackStarted("2", this::pause);
        assertEquals(2, pauses);
    }

    @Test
    public void testHeadphonesAndLoudSpeakerAreNotPaused() {
        route = new AudioRoute(AudioRoute.BLUETOOTH, 0);
        guard.onPlaybackStarted("1", this::pause);
        route = new AudioRoute(AudioRoute.SPEAKER, 40);
        guard.onPlaybackStarted("2", this::pause);
        assertEquals(0, pauses);
    }

    @Test
    public void testOffNeverPauses() {
        prefs.edit().putString(SilentGuard.KEY_MODE, SilentGuard.MODE_OFF).apply();
        guard.onPlaybackStarted("1", this::pause);
        assertEquals(0, pauses);
    }

    @Test
    public void testResumeIsCheckedOnlyWhenEnabled() {
        route = new AudioRoute(AudioRoute.SPEAKER, 50);
        guard.onPlaybackStarted("1", this::pause);
        route = new AudioRoute(AudioRoute.SPEAKER, 0);
        guard.onPlaybackStarted("1", this::pause);
        assertEquals(0, pauses);
        prefs.edit().putBoolean(SilentGuard.KEY_ON_RESUME, true).apply();
        guard.onPlaybackStarted("1", this::pause);
        assertEquals(1, pauses);
    }

    @Test
    public void testMidEpisodeVolumeDrop() {
        route = new AudioRoute(AudioRoute.SPEAKER, 50);
        guard.onPlaybackStarted("1", this::pause);
        PlaybackPreferences.setCurrentPlayerStatus(PlaybackPreferences.PLAYER_STATUS_PLAYING);
        route = new AudioRoute(AudioRoute.SPEAKER, 0);
        guard.onVolumeChanged();
        assertEquals(0, pauses);
        prefs.edit().putBoolean(SilentGuard.KEY_MID_EPISODE, true).apply();
        guard.onVolumeChanged();
        guard.onVolumeChanged();
        assertEquals(1, pauses);
        PlaybackPreferences.setCurrentPlayerStatus(PlaybackPreferences.PLAYER_STATUS_PAUSED);
        guard.onPlaybackStarted("1", this::pause);
        PlaybackPreferences.setCurrentPlayerStatus(PlaybackPreferences.PLAYER_STATUS_PAUSED);
        guard.onVolumeChanged();
        assertEquals(1, pauses);
    }

    private void pause() {
        pauses++;
    }
}

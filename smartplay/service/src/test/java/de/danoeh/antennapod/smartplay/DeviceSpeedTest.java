package de.danoeh.antennapod.smartplay;

import android.bluetooth.BluetoothClass;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.media.AudioDeviceInfo;

import androidx.preference.PreferenceManager;

import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class DeviceSpeedTest {
    private SmartPlayDatabase database;
    private AudioDeviceProfiles profiles;

    @Before
    public void setUp() {
        database = new SmartPlayDatabase(RuntimeEnvironment.getApplication());
        profiles = new AudioDeviceProfiles(database);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void testEffectiveSpeed() {
        assertEquals(1.6f, DeviceSpeedSettings.effectiveSpeed(2.3f, 70), 0);
        assertEquals(2.3f, DeviceSpeedSettings.effectiveSpeed(2.3f, 100), 0);
        assertEquals(1.3f, DeviceSpeedSettings.effectiveSpeed(1.5f, 85), 0);
        assertEquals(4.0f, DeviceSpeedSettings.effectiveSpeed(3.5f, 150), 0);
        assertEquals(0.5f, DeviceSpeedSettings.effectiveSpeed(0.6f, 50), 0);
    }

    @Test
    public void testDeviceOverrideBeatsCategory() {
        assertEquals(70, DeviceSpeedSettings.percentFor(null, 70));
        assertEquals(100, DeviceSpeedSettings.percentFor(100, 70));
        assertEquals(1.6f, DeviceSpeedSettings.effectiveSpeed(2.3f, DeviceSpeedSettings.percentFor(null, 70)), 0);
    }

    @Test
    public void testCategoryPercentFromSettings() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication());
        assertEquals(100, DeviceSpeedSettings.categoryPercent(prefs, DeviceSpeedSettings.SPEAKER));
        prefs.edit().putString(DeviceSpeedSettings.KEY_PERCENT_PREFIX + DeviceSpeedSettings.SPEAKER, "70").apply();
        assertEquals(70, DeviceSpeedSettings.categoryPercent(prefs, DeviceSpeedSettings.SPEAKER));
        prefs.edit().putString(DeviceSpeedSettings.KEY_PERCENT_PREFIX + DeviceSpeedSettings.CAR, "x").apply();
        assertEquals(100, DeviceSpeedSettings.categoryPercent(prefs, DeviceSpeedSettings.CAR));
        assertTrue(DeviceSpeedSettings.isEnabled(prefs));
    }

    @Test
    public void testCategoryMapping() {
        assertEquals(DeviceSpeedSettings.SPEAKER,
                AudioOutput.categoryOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, null, true));
        assertEquals(DeviceSpeedSettings.EARBUDS, AudioOutput.categoryOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET, false));
        assertEquals(DeviceSpeedSettings.EARBUDS, AudioOutput.categoryOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES, false));
        assertEquals(DeviceSpeedSettings.BLUETOOTH_SPEAKER, AudioOutput.categoryOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, false));
        assertEquals(DeviceSpeedSettings.BLUETOOTH_SPEAKER, AudioOutput.categoryOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO, false));
        assertEquals(DeviceSpeedSettings.CAR, AudioOutput.categoryOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO, false));
        assertEquals(DeviceSpeedSettings.CAR, AudioOutput.categoryOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, null, true));
        assertEquals(DeviceSpeedSettings.BLUETOOTH_SPEAKER,
                AudioOutput.categoryOf(AudioDeviceInfo.TYPE_BLE_SPEAKER, null, false));
        assertEquals(DeviceSpeedSettings.EARBUDS, AudioOutput.categoryOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                null, false));
        assertEquals(DeviceSpeedSettings.EARBUDS, AudioOutput.categoryOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                null, false));
        assertFalse(AudioOutput.isCategoryKnown(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, null));
        assertTrue(AudioOutput.isCategoryKnown(AudioDeviceInfo.TYPE_BLE_HEADSET, null));
        assertTrue(AudioOutput.isCategoryKnown(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER));
        assertTrue(AudioOutput.isCategoryKnown(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET));
        assertFalse(AudioOutput.isCategoryKnown(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE));
    }

    @Test
    public void testEachUsbAdapterHasItsOwnKey() {
        assertEquals("wired:USB-C Audio", AudioOutput.wiredKey(AudioDeviceInfo.TYPE_USB_HEADSET, "USB-C Audio"));
        assertEquals("wired:Dongle", AudioOutput.wiredKey(AudioDeviceInfo.TYPE_USB_DEVICE, "Dongle"));
        assertEquals("wired", AudioOutput.wiredKey(AudioDeviceInfo.TYPE_USB_DEVICE, ""));
        assertEquals("wired", AudioOutput.wiredKey(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, "Pixel 9 Pro"));
    }

    @Test
    public void testGuessedTypeIsCorrectedOnceIdentified() {
        String key = "bt:C12|AB:CD";
        profiles.touch(new AudioOutput(key, "C12", DeviceSpeedSettings.EARBUDS, false), 1000);
        assertTrue(profiles.get(key).categoryGuessed);
        profiles.setSpeedPercent(key, 70);

        profiles.touch(new AudioOutput(key, "C12", DeviceSpeedSettings.BLUETOOTH_SPEAKER, true), 2000);
        AudioDeviceProfiles.Profile profile = profiles.get(key);
        assertEquals(DeviceSpeedSettings.BLUETOOTH_SPEAKER, profile.category);
        assertEquals(Integer.valueOf(70), profile.speedPercent);
        assertFalse(profile.categoryGuessed);
    }

    @Test
    public void testChosenTypeIsKept() {
        String key = "bt:C12|AB:CD";
        profiles.touch(new AudioOutput(key, "C12", DeviceSpeedSettings.EARBUDS, false), 1000);
        profiles.setCategory(key, DeviceSpeedSettings.BLUETOOTH_SPEAKER);

        profiles.touch(new AudioOutput(key, "C12", DeviceSpeedSettings.EARBUDS, true), 2000);
        AudioDeviceProfiles.Profile profile = profiles.get(key);
        assertEquals(DeviceSpeedSettings.BLUETOOTH_SPEAKER, profile.category);
        assertFalse(profile.categoryGuessed);
    }

    @Test
    public void testBluetoothKeyIgnoresAddressMasking() {
        assertEquals("bt:Pixel Buds Pro 2|EE:FF", AudioOutput.bluetoothKey("Pixel Buds Pro 2", "AA:BB:CC:DD:EE:FF"));
        assertEquals("bt:Pixel Buds Pro 2|EE:FF", AudioOutput.bluetoothKey("Pixel Buds Pro 2", "XX:XX:XX:XX:ee:ff"));
        assertEquals("bt:JBL Flip 6|", AudioOutput.bluetoothKey("JBL Flip 6", ""));
    }

    @Test
    public void testProfiles() {
        AudioOutput speaker = new AudioOutput("bt:JBL Flip 6|AB:CD", "JBL Flip 6",
                DeviceSpeedSettings.BLUETOOTH_SPEAKER, true);
        assertTrue(profiles.touch(speaker, 1000));
        assertFalse(profiles.touch(speaker, 2000));
        AudioDeviceProfiles.Profile profile = profiles.get(speaker.key);
        assertEquals(DeviceSpeedSettings.BLUETOOTH_SPEAKER, profile.category);
        assertNull(profile.speedPercent);
        assertEquals(2000, profile.lastSeen);

        profiles.setSpeedPercent(speaker.key, 70);
        profiles.setCategory(speaker.key, DeviceSpeedSettings.EARBUDS);
        profile = profiles.get(speaker.key);
        assertEquals(Integer.valueOf(70), profile.speedPercent);
        assertEquals(DeviceSpeedSettings.EARBUDS, profile.category);

        profiles.delete(speaker.key);
        assertNull(profiles.get(speaker.key));
    }

    @Test
    public void testInvalidImportedDeviceIsRejected() {
        String json = "{\"version\": 1, \"lists\": [], \"audioDevices\": [{\"deviceKey\": \"speaker\","
                + "\"name\": \"Phone speaker\", \"category\": \"TOASTER\", \"speedPercent\": null}]}";
        assertThrows(JSONException.class, () -> SmartPlayJson.importAll(new SmartPlayRepository(database), json));
        String tooSlow = "{\"version\": 1, \"lists\": [], \"audioDevices\": [{\"deviceKey\": \"speaker\","
                + "\"name\": \"Phone speaker\", \"category\": \"SPEAKER\", \"speedPercent\": 10}]}";
        assertThrows(JSONException.class, () -> SmartPlayJson.importAll(new SmartPlayRepository(database), tooSlow));
    }

    @Test
    public void testUpgradeFromVersionThree() {
        SQLiteDatabase db = SQLiteDatabase.create(null);
        db.execSQL("CREATE TABLE audio_device_profile (device_key TEXT PRIMARY KEY, display_name TEXT NOT NULL,"
                + " category TEXT NOT NULL, speed_pct INTEGER, last_seen INTEGER NOT NULL)");
        db.execSQL("INSERT INTO audio_device_profile VALUES ('bt:C12|AB:CD', 'C12', 'EARBUDS', NULL, 1)");
        db.execSQL("INSERT INTO audio_device_profile VALUES ('bt:Car|AB:CD', 'Car', 'CAR', NULL, 1)");
        db.execSQL("INSERT INTO audio_device_profile VALUES ('speaker', 'Phone speaker', 'SPEAKER', NULL, 1)");
        database.onUpgrade(db, 3, 4);
        try (Cursor cursor = db.rawQuery("SELECT device_key FROM audio_device_profile"
                + " WHERE category_guessed = 1", null)) {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("bt:C12|AB:CD", cursor.getString(0));
        }
        db.close();
    }

    @Test
    public void testUpgradeFromVersionTwo() {
        SQLiteDatabase db = SQLiteDatabase.create(null);
        db.execSQL("CREATE TABLE episode_event (id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL)");
        database.onUpgrade(db, 2, 4);
        db.execSQL("INSERT INTO episode_event (at, device_name, speed) VALUES (1, 'Pixel Buds', 1.6)");
        db.execSQL("INSERT INTO audio_device_profile (device_key, display_name, category, last_seen)"
                + " VALUES ('speaker', 'Phone speaker', 'SPEAKER', 1)");
        db.close();
    }
}

package de.danoeh.antennapod.smartplay.serviceinterface;

public abstract class PlaybackGuard {
    private static PlaybackGuard instance = new PlaybackGuardStub();

    public static PlaybackGuard getInstance() {
        return instance;
    }

    public static void setInstance(PlaybackGuard instance) {
        PlaybackGuard.instance = instance;
    }

    public abstract void onPlaybackStarted(String mediaId, Runnable pause);

    public abstract boolean isPausing(String mediaId);
}

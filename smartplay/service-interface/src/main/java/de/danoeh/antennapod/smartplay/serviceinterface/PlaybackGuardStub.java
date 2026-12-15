package de.danoeh.antennapod.smartplay.serviceinterface;

public class PlaybackGuardStub extends PlaybackGuard {
    @Override
    public void onPlaybackStarted(String mediaId, Runnable pause) {
    }

    @Override
    public boolean isPausing(String mediaId) {
        return false;
    }
}

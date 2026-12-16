package de.danoeh.antennapod.smartplay.serviceinterface;

public abstract class FeedUrlListener {
    private static FeedUrlListener instance = new FeedUrlListenerStub();

    public static FeedUrlListener getInstance() {
        return instance;
    }

    public static void setInstance(FeedUrlListener instance) {
        FeedUrlListener.instance = instance;
    }

    public abstract void onFeedUrlChanged(String original, String updated);
}

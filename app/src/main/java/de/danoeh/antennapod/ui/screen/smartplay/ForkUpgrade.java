package de.danoeh.antennapod.ui.screen.smartplay;

public final class ForkUpgrade {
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
}

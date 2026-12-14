package de.danoeh.antennapod.ui.screen.preferences;

import de.danoeh.antennapod.BuildConfig;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * If this test fails, you are building a spin-off of Earmark with your own application ID.
 * Do not delete the test. Follow "If you fork Earmark" in FORK_CHANGES.md instead.
 */
public class ForkIdentityTest {

    @Test
    public void testApplicationIdMatchesForkDetails() {
        int packageHash = BuildConfig.APPLICATION_ID.hashCode();
        assertTrue("The application ID " + BuildConfig.APPLICATION_ID + " (hashCode " + packageHash + ") is not known to"
                + " MainPreferencesFragment, so the app hides its About screen and shows a GPL violation notice."
                + " First update the details on screens like \"About\" and \"Report bug\" to refer to your own project,"
                + " then update PACKAGE_HASH_RELEASE and PACKAGE_HASH_DEBUG."
                + " See \"If you fork Earmark\" in FORK_CHANGES.md.",
                packageHash == MainPreferencesFragment.PACKAGE_HASH_RELEASE
                        || packageHash == MainPreferencesFragment.PACKAGE_HASH_DEBUG);
    }
}

package de.test.antennapod.ui;

import android.content.Intent;
import androidx.annotation.StringRes;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.rule.ActivityTestRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.screen.preferences.PreferenceActivity;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static de.test.antennapod.EspressoTestUtils.clickPreference;

/**
 * If all of these tests fail to click "About", the application ID was changed without updating the fork details.
 * Do not delete the tests. Follow "If you fork Earmark" in FORK_CHANGES.md instead.
 */
@RunWith(AndroidJUnit4.class)
public class AboutFragmentTest {

    @Rule
    public ActivityTestRule<PreferenceActivity> activityTestRule = new ActivityTestRule<>(PreferenceActivity.class,
            false, false);

    @Test
    public void testAboutNavigation() {
        activityTestRule.launchActivity(new Intent());
        clickPreference(R.string.about_pref);
        onView(withText(R.string.about_pref)).check(matches(isDisplayed()));
        checkPreferenceDisplayed(R.string.contributors);
        checkPreferenceDisplayed(R.string.licenses);
    }

    @Test
    public void testForkNotice() {
        activityTestRule.launchActivity(new Intent());
        clickPreference(R.string.about_pref);
        checkPreferenceDisplayed(R.string.about_fork_title);
        checkPreferenceDisplayed(R.string.about_fork_summary);
        checkPreferenceDisplayed(R.string.about_upstream_title);
    }

    @Test
    public void testReportBug() {
        activityTestRule.launchActivity(new Intent());
        clickPreference(R.string.report_bug_title);
        onView(withText(R.string.report_bug_message)).check(matches(isDisplayed()));
        onView(withText(R.string.report_bug_github_title)).check(matches(isDisplayed()));
    }

    @Test
    public void testContributors() {
        activityTestRule.launchActivity(new Intent());
        clickPreference(R.string.about_pref);
        clickPreference(R.string.contributors);
        onView(withText(R.string.contributors)).check(matches(isDisplayed()));
    }

    @Test
    public void testLicenses() {
        activityTestRule.launchActivity(new Intent());
        clickPreference(R.string.about_pref);
        clickPreference(R.string.licenses);
        onView(withText(R.string.licenses)).check(matches(isDisplayed()));
    }

    @Test
    public void testPrivacyPolicy() {
        activityTestRule.launchActivity(new Intent());
        clickPreference(R.string.about_pref);
        checkPreferenceDisplayed(R.string.privacy_policy);
    }

    private void checkPreferenceDisplayed(@StringRes int text) {
        onView(withId(R.id.recycler_view)).perform(RecyclerViewActions.scrollTo(hasDescendant(withText(text))));
        onView(withText(text)).check(matches(isDisplayed()));
    }
}

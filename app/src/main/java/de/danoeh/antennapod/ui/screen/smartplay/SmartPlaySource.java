package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.smartplay.SmartPlayRule;
import de.danoeh.antennapod.smartplay.SourceType;
import de.danoeh.antennapod.storage.database.DBReader;

class SmartPlaySource {
    final SourceType type;
    @Nullable
    final String value;
    private final String label;

    private SmartPlaySource(SourceType type, @Nullable String value, String label) {
        this.type = type;
        this.value = value;
        this.label = label;
    }

    @NonNull
    static List<SmartPlaySource> load(@NonNull Context context, @NonNull List<SmartPlayRule> rules) {
        List<SmartPlaySource> feeds = new ArrayList<>();
        Set<String> tags = new HashSet<>();
        for (Feed feed : DBReader.getFeedList()) {
            if (feed.getState() != Feed.STATE_SUBSCRIBED || feed.getDownloadUrl() == null) {
                continue;
            }
            String title = feed.getTitle() == null ? feed.getDownloadUrl() : feed.getTitle();
            feeds.add(new SmartPlaySource(SourceType.FEED, feed.getDownloadUrl(), title));
            tags.addAll(feed.getPreferences().getTags());
        }
        tags.remove(FeedPreferences.TAG_ROOT);
        tags.remove(FeedPreferences.TAG_UNTAGGED);
        List<SmartPlaySource> categories = new ArrayList<>();
        for (String tag : tags) {
            categories.add(category(context, tag));
        }
        Collections.sort(feeds, (lhs, rhs) -> lhs.label.compareToIgnoreCase(rhs.label));
        Collections.sort(categories, (lhs, rhs) -> lhs.label.compareToIgnoreCase(rhs.label));

        List<SmartPlaySource> sources = new ArrayList<>();
        sources.add(new SmartPlaySource(SourceType.ALL, null, context.getString(R.string.smartplay_all_podcasts)));
        sources.addAll(feeds);
        sources.addAll(categories);
        for (SmartPlayRule rule : rules) {
            if (indexOf(sources, rule) >= 0) {
                continue;
            }
            if (rule.getSourceType() == SourceType.TAG) {
                sources.add(category(context, rule.getSourceValue()));
            } else {
                String host = Uri.parse(rule.getSourceValue()).getHost();
                sources.add(new SmartPlaySource(rule.getSourceType(), rule.getSourceValue(),
                        context.getString(R.string.smartplay_not_subscribed, host == null ? "?" : host)));
            }
        }
        return sources;
    }

    static int indexOf(@NonNull List<SmartPlaySource> sources, @NonNull SmartPlayRule rule) {
        for (int i = 0; i < sources.size(); i++) {
            if (sources.get(i).type == rule.getSourceType()
                    && Objects.equals(sources.get(i).value, rule.getSourceValue())) {
                return i;
            }
        }
        return -1;
    }

    private static SmartPlaySource category(Context context, String tag) {
        return new SmartPlaySource(SourceType.TAG, tag, context.getString(R.string.smartplay_category, tag));
    }

    @NonNull
    @Override
    public String toString() {
        return label;
    }
}

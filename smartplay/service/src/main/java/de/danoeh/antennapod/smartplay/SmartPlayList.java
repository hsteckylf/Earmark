package de.danoeh.antennapod.smartplay;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

public class SmartPlayList {
    private long id;
    private String name;
    private boolean isDefault = false;
    private boolean includeInProgress = true;
    private boolean keepManualItems = true;
    private boolean autoRegenerate = true;
    private final List<SmartPlayRule> rules = new ArrayList<>();

    public SmartPlayList(@NonNull String name) {
        this.name = name;
    }

    public long getId() {
        return id;
    }

    void setId(long id) {
        this.id = id;
    }

    @NonNull
    public String getName() {
        return name;
    }

    public void setName(@NonNull String name) {
        this.name = name;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public void setDefault(boolean isDefault) {
        this.isDefault = isDefault;
    }

    public boolean isIncludeInProgress() {
        return includeInProgress;
    }

    public void setIncludeInProgress(boolean includeInProgress) {
        this.includeInProgress = includeInProgress;
    }

    public boolean isKeepManualItems() {
        return keepManualItems;
    }

    public void setKeepManualItems(boolean keepManualItems) {
        this.keepManualItems = keepManualItems;
    }

    public boolean isAutoRegenerate() {
        return autoRegenerate;
    }

    public void setAutoRegenerate(boolean autoRegenerate) {
        this.autoRegenerate = autoRegenerate;
    }

    @NonNull
    public List<SmartPlayRule> getRules() {
        return rules;
    }
}

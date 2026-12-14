package de.danoeh.antennapod.smartplay;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class SmartPlayRule {
    public static final int COUNT_ALL = 0;

    private long id;
    private long listId;
    private int position;
    private SourceType sourceType;
    private String sourceValue;
    private int count;
    private PickOrder pickOrder;
    private boolean enabled = true;

    public SmartPlayRule(@NonNull SourceType sourceType, @Nullable String sourceValue, int count,
                         @NonNull PickOrder pickOrder) {
        this.sourceType = sourceType;
        this.sourceValue = sourceValue;
        this.count = count;
        this.pickOrder = pickOrder;
    }

    public long getId() {
        return id;
    }

    void setId(long id) {
        this.id = id;
    }

    public long getListId() {
        return listId;
    }

    void setListId(long listId) {
        this.listId = listId;
    }

    public int getPosition() {
        return position;
    }

    void setPosition(int position) {
        this.position = position;
    }

    @NonNull
    public SourceType getSourceType() {
        return sourceType;
    }

    @Nullable
    public String getSourceValue() {
        return sourceValue;
    }

    public void setSource(@NonNull SourceType sourceType, @Nullable String sourceValue) {
        this.sourceType = sourceType;
        this.sourceValue = sourceValue;
    }

    public int getCount() {
        return count;
    }

    public void setCount(int count) {
        this.count = count;
    }

    @NonNull
    public PickOrder getPickOrder() {
        return pickOrder;
    }

    public void setPickOrder(@NonNull PickOrder pickOrder) {
        this.pickOrder = pickOrder;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}

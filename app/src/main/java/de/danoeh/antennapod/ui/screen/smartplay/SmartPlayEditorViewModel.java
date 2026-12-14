package de.danoeh.antennapod.ui.screen.smartplay;

import androidx.lifecycle.ViewModel;

import java.util.List;

import de.danoeh.antennapod.smartplay.SmartPlayList;

public class SmartPlayEditorViewModel extends ViewModel {
    SmartPlayList list;
    List<SmartPlaySource> sources;
    boolean changed = false;
}

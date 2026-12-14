package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;

import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.smartplay.SmartPlayGenerator;
import de.danoeh.antennapod.smartplay.SmartPlayList;
import de.danoeh.antennapod.smartplay.SmartPlayRepository;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class SmartPlayMenuHandler {
    private static final String TAG = "SmartPlayMenuHandler";

    private SmartPlayMenuHandler() {
    }

    public static boolean onMenuItemClick(@NonNull MainActivity activity, int itemId) {
        if (itemId == R.id.smartplay_edit) {
            activity.loadChildFragment(new SmartPlayListFragment());
            return true;
        } else if (itemId == R.id.smartplay_generate) {
            chooseListAndGenerate(activity);
            return true;
        }
        return false;
    }

    private static void chooseListAndGenerate(MainActivity activity) {
        SmartPlayRepository repository = new SmartPlayRepository(activity);
        Single.fromCallable(repository::getLists)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(lists -> {
                    if (activity.isFinishing() || activity.getSupportFragmentManager().isStateSaved()) {
                        return;
                    }
                    if (lists.isEmpty()) {
                        activity.loadChildFragment(new SmartPlayListFragment());
                    } else if (lists.size() == 1) {
                        generate(activity.getApplicationContext(), repository, lists.get(0));
                    } else {
                        showChooser(activity, repository, lists);
                    }
                }, SmartPlayMenuHandler::showError);
    }

    private static void showChooser(MainActivity activity, SmartPlayRepository repository,
                                    List<SmartPlayList> lists) {
        for (int i = 1; i < lists.size(); i++) {
            if (lists.get(i).isDefault()) {
                lists.add(0, lists.remove(i));
            }
        }
        String[] names = new String[lists.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = lists.get(i).getName();
        }
        Context context = activity.getApplicationContext();
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.smartplay_generate)
                .setItems(names, (dialog, which) -> generate(context, repository, lists.get(which)))
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private static void generate(Context context, SmartPlayRepository repository, SmartPlayList list) {
        boolean wasKeepSorted = UserPreferences.isQueueKeepSorted();
        Completable.fromAction(() -> SmartPlayGenerator.generate(context, repository, list).get())
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    if (!wasKeepSorted) {
                        EventBus.getDefault().post(new MessageEvent(
                                context.getString(R.string.smartplay_generated, list.getName())));
                    }
                }, SmartPlayMenuHandler::showError);
    }

    private static void showError(Throwable error) {
        Log.e(TAG, Log.getStackTraceString(error));
        EventBus.getDefault().post(new MessageEvent(error.getLocalizedMessage()));
    }
}

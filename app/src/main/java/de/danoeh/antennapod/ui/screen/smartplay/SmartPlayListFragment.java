package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument;
import androidx.activity.result.contract.ActivityResultContracts.GetContent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Pair;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import org.apache.commons.io.IOUtils;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.databinding.SmartplayListFragmentBinding;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.net.download.serviceinterface.FeedUpdateManager;
import de.danoeh.antennapod.smartplay.AppSettingsImport;
import de.danoeh.antennapod.smartplay.LatestDownloads;
import de.danoeh.antennapod.smartplay.SmartPlayJson;
import de.danoeh.antennapod.smartplay.SmartPlayList;
import de.danoeh.antennapod.smartplay.SmartPlayRepository;
import de.danoeh.antennapod.ui.common.AnimatedFragment;
import de.danoeh.antennapod.ui.common.ConfirmationDialog;
import de.danoeh.antennapod.ui.common.EmptyViewHandler;
import de.danoeh.antennapod.ui.common.databinding.EditTextDialogBinding;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class SmartPlayListFragment extends AnimatedFragment {
    public static final String TAG = "SmartPlayListFragment";
    private static final String KEY_UP_ARROW = "up_arrow";
    private static final String CONTENT_TYPE = "application/json";
    private static final String EXPORT_FILENAME = "earmark-smartplay-%s.json";

    private final ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(new CreateDocument(CONTENT_TYPE), this::exportLists);
    private final ActivityResultLauncher<String> importLauncher =
            registerForActivityResult(new GetContent(), this::confirmImport);
    private final CompositeDisposable disposables = new CompositeDisposable();
    private SmartplayListFragmentBinding binding;
    private SmartPlayRepository repository;
    private EmptyViewHandler emptyView;
    private boolean displayUpArrow;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SmartplayListFragmentBinding.inflate(inflater, container, false);
        repository = new SmartPlayRepository(requireContext());
        displayUpArrow = getParentFragmentManager().getBackStackEntryCount() != 0;
        if (savedInstanceState != null) {
            displayUpArrow = savedInstanceState.getBoolean(KEY_UP_ARROW);
        }
        ((MainActivity) requireActivity()).setupToolbarToggle(binding.toolbar, displayUpArrow);
        binding.toolbar.inflateMenu(R.menu.smartplay_lists);
        binding.toolbar.setOnMenuItemClickListener(this::onMenuItemClick);
        binding.addButton.setOnClickListener(v -> showNewListDialog());
        binding.recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        emptyView = new EmptyViewHandler(getContext());
        emptyView.attachToRecyclerView(binding.recyclerView);
        emptyView.setIcon(R.drawable.ic_playlist_play);
        emptyView.setTitle(R.string.smartplay_no_lists_title);
        emptyView.setMessage(R.string.smartplay_no_lists_message);
        emptyView.hide();
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        load();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && binding != null) {
            load();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBoolean(KEY_UP_ARROW, displayUpArrow);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }

    private void load() {
        disposables.add(Single.fromCallable(() -> repository.getLists())
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::showLists, error -> Log.e(TAG, Log.getStackTraceString(error))));
    }

    private void showLists(List<SmartPlayList> lists) {
        long defaultListId = lists.isEmpty() ? 0 : lists.get(0).getId();
        for (SmartPlayList list : lists) {
            if (list.isDefault()) {
                defaultListId = list.getId();
            }
        }
        SmartPlayListAdapter adapter = new SmartPlayListAdapter(lists, defaultListId,
                list -> openEditor(SmartPlayEditorFragment.newInstance(list.getId())), this::setDefault);
        binding.recyclerView.setAdapter(adapter);
        emptyView.updateAdapter(adapter);
    }

    private void openEditor(SmartPlayEditorFragment fragment) {
        ((MainActivity) requireActivity()).loadChildFragment(fragment);
    }

    private void setDefault(SmartPlayList list) {
        list.setDefault(true);
        disposables.add(Completable.fromAction(() -> repository.updateList(list))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::load, error -> Log.e(TAG, Log.getStackTraceString(error))));
    }

    private void showNewListDialog() {
        EditTextDialogBinding dialogBinding = EditTextDialogBinding.inflate(getLayoutInflater());
        dialogBinding.textInputLayout.setHint(R.string.smartplay_list_name);
        dialogBinding.textInput.setText(R.string.smartplay_label);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.smartplay_new_list)
                .setView(dialogBinding.getRoot())
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = String.valueOf(dialogBinding.textInput.getText()).trim();
                    openEditor(SmartPlayEditorFragment.newInstance(
                            name.isEmpty() ? getString(R.string.smartplay_label) : name));
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private boolean onMenuItemClick(MenuItem item) {
        try {
            if (item.getItemId() == R.id.smartplay_export_item) {
                String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                exportLauncher.launch(String.format(Locale.US, EXPORT_FILENAME, date));
                return true;
            } else if (item.getItemId() == R.id.smartplay_import_item) {
                importLauncher.launch("*/*");
                return true;
            } else if (item.getItemId() == R.id.smartplay_download_latest_item) {
                findLatestDownloads();
                return true;
            }
        } catch (ActivityNotFoundException e) {
            Snackbar.make(binding.getRoot(), R.string.unable_to_start_system_file_manager, Snackbar.LENGTH_LONG)
                    .show();
            return true;
        }
        return false;
    }

    private void findLatestDownloads() {
        disposables.add(Single.fromCallable(() -> LatestDownloads.find(repository))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::confirmLatestDownloads,
                        error -> showMessage(R.string.error_label, error.getMessage())));
    }

    private void confirmLatestDownloads(List<FeedItem> items) {
        List<FeedItem> episodes = new ArrayList<>();
        for (FeedItem episode : items) {
            if (!DownloadServiceInterface.get().isDownloadingEpisode(episode.getMedia().getDownloadUrl())) {
                episodes.add(episode);
            }
        }
        if (episodes.isEmpty()) {
            showMessage(R.string.smartplay_download_latest, getString(R.string.smartplay_download_latest_none));
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.smartplay_download_latest)
                .setMessage(getResources().getQuantityString(R.plurals.smartplay_download_latest_message,
                        episodes.size(), episodes.size()))
                .setPositiveButton(R.string.download_label, (dialog, which) -> {
                    for (FeedItem episode : episodes) {
                        DownloadServiceInterface.get().download(requireContext(), episode);
                    }
                    Snackbar.make(binding.getRoot(), getResources().getQuantityString(
                            R.plurals.downloading_episodes_message, episodes.size(), episodes.size()),
                            Snackbar.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private void exportLists(@Nullable Uri uri) {
        if (uri == null) {
            return;
        }
        Context context = requireContext().getApplicationContext();
        disposables.add(Completable.fromAction(
                () -> {
                    String json = SmartPlayJson.exportAll(repository);
                    try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) {
                            throw new FileNotFoundException();
                        }
                        IOUtils.write(json, out, StandardCharsets.UTF_8);
                    }
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        () -> showMessage(R.string.export_success_title, getString(R.string.smartplay_export_done)),
                        error -> showMessage(R.string.export_error_label, error.getMessage())));
    }

    private void confirmImport(@Nullable Uri uri) {
        if (uri == null) {
            return;
        }
        new ConfirmationDialog(requireContext(), R.string.smartplay_import, R.string.smartplay_import_message) {
            @Override
            public void onConfirmButtonPressed(DialogInterface dialog) {
                dialog.dismiss();
                importLists(uri);
            }
        }.createNewDialog().show();
    }

    private void importLists(Uri uri) {
        Context context = requireContext().getApplicationContext();
        disposables.add(Single.fromCallable(() -> {
            String text = readText(context, uri);
            List<AppSettingsImport.Change> changes = AppSettingsImport.read(text);
            return new Pair<>(SmartPlayJson.importAll(repository, text), changes);
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(result -> confirmSettings(result.first, result.second),
                        error -> showMessage(R.string.import_error_label, error.getMessage())));
    }

    private void confirmSettings(Set<String> unmatchedFeeds, List<AppSettingsImport.Change> changes) {
        if (changes.isEmpty()) {
            showImportResult(unmatchedFeeds);
            return;
        }
        load();
        Context context = requireContext().getApplicationContext();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.smartplay_import_settings)
                .setMessage(getString(R.string.smartplay_import_settings_message,
                        AppSettingsImport.describe(requireContext(), changes)))
                .setCancelable(false)
                .setPositiveButton(R.string.smartplay_import_settings_apply, (dialog, which) -> {
                    AppSettingsImport.apply(context, changes);
                    if (AppSettingsImport.changesRefreshInterval(changes)) {
                        FeedUpdateManager.getInstance().restartUpdateAlarm(context, true);
                    }
                    showImportResult(unmatchedFeeds);
                })
                .setNegativeButton(R.string.smartplay_import_settings_keep,
                        (dialog, which) -> showImportResult(unmatchedFeeds))
                .show();
    }

    private static String readText(Context context, Uri uri) throws IOException {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new FileNotFoundException();
            }
            return IOUtils.toString(in, StandardCharsets.UTF_8);
        }
    }

    private void showImportResult(Set<String> unmatchedFeeds) {
        load();
        if (unmatchedFeeds.isEmpty()) {
            showMessage(R.string.smartplay_import, getString(R.string.smartplay_import_done));
        } else {
            showMessage(R.string.smartplay_import, getString(R.string.smartplay_import_unmatched,
                    String.join("\n", unmatchedFeeds)));
        }
    }

    private void showMessage(int title, String message) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}

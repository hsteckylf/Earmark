package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.databinding.SmartplayEditorFragmentBinding;
import de.danoeh.antennapod.databinding.SmartplaySettingsDialogBinding;
import de.danoeh.antennapod.smartplay.SmartPlayEpisode;
import de.danoeh.antennapod.smartplay.SmartPlayGenerator;
import de.danoeh.antennapod.smartplay.SmartPlayList;
import de.danoeh.antennapod.smartplay.SmartPlayRepository;
import de.danoeh.antennapod.ui.common.AnimatedFragment;
import de.danoeh.antennapod.ui.common.ConfirmationDialog;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class SmartPlayEditorFragment extends AnimatedFragment {
    public static final String TAG = "SmartPlayEditorFragment";
    private static final String ARG_LIST_ID = "listId";
    private static final String ARG_NAME = "name";

    private final CompositeDisposable disposables = new CompositeDisposable();
    private SmartplayEditorFragmentBinding binding;
    private SmartPlayEditorViewModel viewModel;
    private SmartPlayRepository repository;
    private OnBackPressedCallback backPressedCallback;

    public static SmartPlayEditorFragment newInstance(long listId) {
        SmartPlayEditorFragment fragment = new SmartPlayEditorFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_LIST_ID, listId);
        fragment.setArguments(args);
        return fragment;
    }

    public static SmartPlayEditorFragment newInstance(@NonNull String name) {
        SmartPlayEditorFragment fragment = new SmartPlayEditorFragment();
        Bundle args = new Bundle();
        args.putString(ARG_NAME, name);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SmartplayEditorFragmentBinding.inflate(inflater, container, false);
        viewModel = new ViewModelProvider(this).get(SmartPlayEditorViewModel.class);
        repository = new SmartPlayRepository(requireContext());
        binding.toolbar.inflateMenu(R.menu.smartplay_editor);
        binding.toolbar.getMenu().findItem(R.id.smartplay_delete_item)
                .setVisible(requireArguments().containsKey(ARG_LIST_ID));
        binding.toolbar.setOnMenuItemClickListener(this::onMenuItemClick);
        binding.toolbar.setNavigationOnClickListener(v -> cancel());
        binding.recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        backPressedCallback = new OnBackPressedCallback(viewModel.changed) {
            @Override
            public void handleOnBackPressed() {
                MainActivity activity = (MainActivity) requireActivity();
                if (activity.getBottomSheet().getState() == BottomSheetBehavior.STATE_EXPANDED) {
                    activity.getBottomSheet().setState(BottomSheetBehavior.STATE_COLLAPSED);
                } else {
                    cancel();
                }
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backPressedCallback);
        if (viewModel.list == null) {
            load();
        } else {
            showList();
        }
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }

    private void load() {
        Context context = requireContext();
        long listId = requireArguments().getLong(ARG_LIST_ID);
        String name = requireArguments().getString(ARG_NAME, "");
        disposables.add(Single.fromCallable(
                () -> {
                    SmartPlayList list = repository.getList(listId);
                    if (list == null) {
                        list = new SmartPlayList(name);
                    }
                    viewModel.sources = SmartPlaySource.load(context, list.getRules());
                    return list;
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(list -> {
                    viewModel.list = list;
                    showList();
                }, this::showError));
    }

    private void showList() {
        binding.toolbar.setTitle(viewModel.list.getName());
        binding.recyclerView.setAdapter(new SmartPlayRuleAdapter(requireContext(),
                viewModel.list.getRules(), viewModel.sources, this::setChanged));
    }

    private void setChanged() {
        viewModel.changed = true;
        backPressedCallback.setEnabled(true);
    }

    private boolean onMenuItemClick(MenuItem item) {
        if (viewModel.list == null) {
            return true;
        }
        if (item.getItemId() == R.id.smartplay_save_item) {
            runAndClose(Completable.fromAction(() -> repository.saveList(viewModel.list)));
        } else if (item.getItemId() == R.id.smartplay_preview_item) {
            loadPreview();
        } else if (item.getItemId() == R.id.smartplay_settings_item) {
            showSettings();
        } else if (item.getItemId() == R.id.smartplay_delete_item) {
            confirmDelete();
        } else {
            return false;
        }
        return true;
    }

    private void confirmDelete() {
        new ConfirmationDialog(requireContext(), R.string.smartplay_delete_list,
                getString(R.string.smartplay_delete_list_message, viewModel.list.getName())) {
            @Override
            public void onConfirmButtonPressed(DialogInterface dialog) {
                dialog.dismiss();
                runAndClose(Completable.fromAction(() -> repository.deleteList(viewModel.list.getId())));
            }
        }.createNewDialog().show();
    }

    private void runAndClose(Completable action) {
        disposables.add(action
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::close, this::showError));
    }

    private void cancel() {
        if (!viewModel.changed) {
            close();
            return;
        }
        new ConfirmationDialog(requireContext(), R.string.smartplay_discard, R.string.smartplay_discard_message) {
            @Override
            public void onConfirmButtonPressed(DialogInterface dialog) {
                dialog.dismiss();
                close();
            }
        }.createNewDialog().show();
    }

    private void close() {
        getParentFragmentManager().popBackStack();
    }

    private void showSettings() {
        SmartPlayList list = viewModel.list;
        SmartplaySettingsDialogBinding dialogBinding = SmartplaySettingsDialogBinding.inflate(getLayoutInflater());
        dialogBinding.nameInput.setText(list.getName());
        dialogBinding.includeInProgressSwitch.setChecked(list.isIncludeInProgress());
        dialogBinding.keepManualItemsSwitch.setChecked(list.isKeepManualItems());
        dialogBinding.autoRegenerateSwitch.setChecked(list.isAutoRegenerate());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.smartplay_list_settings)
                .setView(dialogBinding.getRoot())
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = String.valueOf(dialogBinding.nameInput.getText()).trim();
                    if (!name.isEmpty()) {
                        list.setName(name);
                    }
                    list.setIncludeInProgress(dialogBinding.includeInProgressSwitch.isChecked());
                    list.setKeepManualItems(dialogBinding.keepManualItemsSwitch.isChecked());
                    list.setAutoRegenerate(dialogBinding.autoRegenerateSwitch.isChecked());
                    binding.toolbar.setTitle(list.getName());
                    setChanged();
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private void loadPreview() {
        disposables.add(Single.fromCallable(() -> SmartPlayGenerator.preview(repository, viewModel.list))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::showPreview, this::showError));
    }

    private void showPreview(List<SmartPlayEpisode> episodes) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.smartplay_preview)
                .setPositiveButton(android.R.string.ok, null);
        if (episodes.isEmpty()) {
            builder.setMessage(R.string.smartplay_preview_empty);
        } else {
            builder.setAdapter(new SmartPlayPreviewAdapter(requireContext(), episodes), null);
        }
        builder.show();
    }

    private void showError(Throwable error) {
        Log.e(TAG, Log.getStackTraceString(error));
        Snackbar.make(binding.getRoot(), R.string.error_label, Snackbar.LENGTH_LONG).show();
    }
}

package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import org.greenrobot.eventbus.EventBus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.databinding.EpisodeHistoryFragmentBinding;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.smartplay.EpisodeEvent;
import de.danoeh.antennapod.smartplay.EpisodeHistory;
import de.danoeh.antennapod.ui.common.AnimatedFragment;
import de.danoeh.antennapod.ui.common.EmptyViewHandler;
import de.danoeh.antennapod.ui.screen.episode.ItemPagerFragment;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class EpisodeHistoryFragment extends AnimatedFragment {
    public static final String TAG = "EpisodeHistoryFragment";
    private static final String KEY_UP_ARROW = "up_arrow";
    private static final int[] PERIOD_DAYS = {3, 14, 30};
    private static final int[] PERIOD_LABELS = {R.string.episode_history_3_days, R.string.episode_history_2_weeks,
        R.string.episode_history_30_days};
    private static final int[] TYPE_LABELS = {R.string.episode_history_played, R.string.episode_history_downloaded,
        R.string.episode_history_deleted, R.string.episode_history_marked};
    private static final List<List<String>> TYPE_EVENTS = Arrays.asList(
            Arrays.asList(EpisodeEvent.STARTED, EpisodeEvent.COMPLETED, EpisodeEvent.PAUSED_SILENT),
            Collections.singletonList(EpisodeEvent.DOWNLOADED),
            Collections.singletonList(EpisodeEvent.DELETED),
            Arrays.asList(EpisodeEvent.MARKED_PLAYED, EpisodeEvent.MARKED_UNPLAYED));

    private final CompositeDisposable disposables = new CompositeDisposable();
    private final List<Chip> periodChips = new ArrayList<>();
    private final List<Chip> typeChips = new ArrayList<>();
    private EpisodeHistoryFragmentBinding binding;
    private EpisodeHistory history;
    private EmptyViewHandler emptyView;
    private Chip missedChip;
    private boolean displayUpArrow;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = EpisodeHistoryFragmentBinding.inflate(inflater, container, false);
        history = new EpisodeHistory(requireContext());
        displayUpArrow = getParentFragmentManager().getBackStackEntryCount() != 0;
        if (savedInstanceState != null) {
            displayUpArrow = savedInstanceState.getBoolean(KEY_UP_ARROW);
        }
        ((MainActivity) requireActivity()).setupToolbarToggle(binding.toolbar, displayUpArrow);
        periodChips.clear();
        for (int label : PERIOD_LABELS) {
            periodChips.add(addChip(binding.periodChips, label, periodChips.isEmpty()));
        }
        typeChips.clear();
        for (int label : TYPE_LABELS) {
            typeChips.add(addChip(binding.typeChips, label, true));
        }
        missedChip = addChip(binding.typeChips, R.string.episode_history_possibly_missed, false);
        binding.recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        emptyView = new EmptyViewHandler(getContext());
        emptyView.attachToRecyclerView(binding.recyclerView);
        emptyView.setIcon(R.drawable.ic_history);
        emptyView.setTitle(R.string.episode_history_empty_title);
        emptyView.setMessage(R.string.episode_history_empty_message);
        emptyView.hide();
        return binding.getRoot();
    }

    private Chip addChip(ChipGroup group, int label, boolean checked) {
        Chip chip = new Chip(requireContext());
        chip.setText(label);
        chip.setCheckable(true);
        chip.setId(View.generateViewId());
        group.addView(chip);
        chip.setChecked(checked);
        chip.setOnCheckedChangeListener((button, isChecked) -> load());
        return chip;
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
        if (binding == null) {
            return;
        }
        int days = PERIOD_DAYS[0];
        for (int i = 0; i < periodChips.size(); i++) {
            if (periodChips.get(i).isChecked()) {
                days = PERIOD_DAYS[i];
            }
        }
        List<String> types = new ArrayList<>();
        for (int i = 0; i < typeChips.size(); i++) {
            if (typeChips.get(i).isChecked()) {
                types.addAll(TYPE_EVENTS.get(i));
            }
        }
        boolean missed = missedChip.isChecked();
        long since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days);
        disposables.clear();
        disposables.add(Single.fromCallable(() -> EpisodeHistory.filter(history.getSince(since), types, missed))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::showEvents, error -> Log.e(TAG, Log.getStackTraceString(error))));
    }

    private void showEvents(List<EpisodeEvent> events) {
        EpisodeHistoryAdapter adapter = new EpisodeHistoryAdapter(events, this::showMenu);
        binding.recyclerView.setAdapter(adapter);
        emptyView.updateAdapter(adapter);
    }

    private void showMenu(View view, EpisodeEvent event) {
        PopupMenu menu = new PopupMenu(requireContext(), view);
        menu.getMenu().add(0, R.string.episode_history_replay, 0, R.string.episode_history_replay);
        menu.getMenu().add(0, R.string.episode_history_open, 1, R.string.episode_history_open);
        menu.setOnMenuItemClickListener(menuItem -> {
            boolean replay = menuItem.getItemId() == R.string.episode_history_replay;
            Context context = requireContext().getApplicationContext();
            disposables.add(Maybe.fromCallable(() -> EpisodeHistoryActions.findItem(event))
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(item -> {
                        if (replay) {
                            replay(context, item);
                        } else {
                            ((MainActivity) requireActivity()).loadChildFragment(
                                    ItemPagerFragment.newInstance(Collections.singletonList(item), item));
                        }
                    }, error -> Log.e(TAG, Log.getStackTraceString(error)),
                        () -> EventBus.getDefault().post(new MessageEvent(
                                context.getString(R.string.episode_history_episode_gone)))));
            return true;
        });
        menu.show();
    }

    private void replay(Context context, FeedItem item) {
        disposables.add(Single.fromCallable(() -> {
            EpisodeHistoryActions.replay(context, item);
            return true;
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(done -> {
                    EventBus.getDefault().post(new MessageEvent(context.getString(R.string.episode_history_replayed)));
                    load();
                }, error -> Log.e(TAG, Log.getStackTraceString(error))));
    }
}

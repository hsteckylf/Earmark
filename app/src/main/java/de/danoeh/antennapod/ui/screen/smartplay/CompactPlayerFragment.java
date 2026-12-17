package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.format.DateUtils;
import android.text.style.RelativeSizeSpan;
import android.util.Log;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat;
import androidx.fragment.app.Fragment;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.media3.session.MediaController;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.material.bottomsheet.BottomSheetBehavior;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Collections;
import java.util.List;

import de.danoeh.antennapod.BuildConfig;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.databinding.CompactPlayerFragmentBinding;
import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.PlayerErrorEvent;
import de.danoeh.antennapod.event.PlayerStatusEvent;
import de.danoeh.antennapod.event.playback.BufferUpdateEvent;
import de.danoeh.antennapod.event.playback.PlaybackPositionEvent;
import de.danoeh.antennapod.event.playback.PlaybackServiceEvent;
import de.danoeh.antennapod.event.playback.SleepTimerUpdatedEvent;
import de.danoeh.antennapod.event.playback.SpeedChangedEvent;
import de.danoeh.antennapod.model.feed.Chapter;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playback.Playable;
import de.danoeh.antennapod.playback.cast.CastEnabledActivity;
import de.danoeh.antennapod.playback.service.PlaybackController;
import de.danoeh.antennapod.playback.service.PlaybackService;
import de.danoeh.antennapod.playback.service.PlaybackServiceStarter;
import de.danoeh.antennapod.smartplay.DeviceSpeedImpl;
import de.danoeh.antennapod.smartplay.DeviceSpeedSettings;
import de.danoeh.antennapod.smartplay.EpisodeNumbers;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.appstartintent.MainActivityStarter;
import de.danoeh.antennapod.ui.appstartintent.MediaButtonStarter;
import de.danoeh.antennapod.ui.appstartintent.OnlineFeedviewActivityStarter;
import de.danoeh.antennapod.ui.chapters.ChapterUtils;
import de.danoeh.antennapod.ui.cleaner.HtmlToPlainText;
import de.danoeh.antennapod.ui.common.Converter;
import de.danoeh.antennapod.ui.episodes.ImageResourceUtils;
import de.danoeh.antennapod.ui.episodes.PlaybackSpeedUtils;
import de.danoeh.antennapod.ui.episodes.TimeSpeedConverter;
import de.danoeh.antennapod.ui.episodeslist.FeedItemMenuHandler;
import de.danoeh.antennapod.ui.screen.feed.preferences.SkipPreferenceDialog;
import de.danoeh.antennapod.ui.screen.playback.MediaPlayerErrorDialog;
import de.danoeh.antennapod.ui.screen.playback.SleepTimerDialog;
import de.danoeh.antennapod.ui.screen.playback.TranscriptDialogFragment;
import de.danoeh.antennapod.ui.screen.playback.VariableSpeedDialog;
import de.danoeh.antennapod.ui.screen.playback.audio.ExternalPlayerFragment;
import de.danoeh.antennapod.ui.screen.playback.audio.ItemDescriptionFragment;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class CompactPlayerFragment extends Fragment implements SeekBar.OnSeekBarChangeListener {
    public static final String TAG = "CompactPlayerFragment";
    private static final String NOTES_TAG = "f0";
    private static final float BLUR_RADIUS = 60f;

    private CompactPlayerFragmentBinding binding;
    private FeedMedia currentMedia;
    private String episodeNumber;
    private long notePosition;
    private Disposable disposable;
    private boolean seekedToChapterStart = false;
    private int currentChapterIndex = -1;
    private OnBackPressedCallback notesBackCallback;
    private int orientation;

    private final BottomSheetBehavior.BottomSheetCallback sheetCallback =
            new BottomSheetBehavior.BottomSheetCallback() {
                @Override
                public void onStateChanged(@NonNull View bottomSheet, int newState) {
                }

                @Override
                public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                    if (slideOffset == 0.0f) {
                        showNotes(false);
                    }
                    fadePlayerToToolbar(slideOffset);
                }
            };

    private static final class Loaded {
        final FeedMedia media;
        final String number;

        Loaded(FeedMedia media, String number) {
            this.media = media;
            this.number = number;
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = CompactPlayerFragmentBinding.inflate(inflater, container, false);
        orientation = getResources().getConfiguration().orientation;
        binding.getRoot().setOnTouchListener((v, event) -> true);
        binding.toolbar.setTitle("");
        binding.toolbar.setNavigationOnClickListener(v ->
                ((MainActivity) getActivity()).getBottomSheet().setState(BottomSheetBehavior.STATE_COLLAPSED));
        binding.toolbar.setOnMenuItemClickListener(this::onMenuItemClick);
        binding.toolbar.inflateMenu(R.menu.mediaplayer);
        getChildFragmentManager().beginTransaction()
                .replace(R.id.playerFragment, new ExternalPlayerFragment(), ExternalPlayerFragment.TAG)
                .commit();

        binding.txtvLength.setOnClickListener(v -> {
            if (currentMedia == null) {
                return;
            }
            UserPreferences.setShowRemainTimeSetting(!UserPreferences.shouldShowRemainingTime());
            updatePosition(new PlaybackPositionEvent(currentMedia.getPosition(), currentMedia.getDuration()));
        });
        setupControlButtons();
        binding.sbPosition.setOnSeekBarChangeListener(this);
        binding.butSpeed.setOnClickListener(v -> new VariableSpeedDialog().show(getChildFragmentManager(), null));
        binding.chipSleep.setOnClickListener(v ->
                new SleepTimerDialog().show(getChildFragmentManager(), "SleepTimerDialog"));
        binding.chipNotes.setOnClickListener(v -> showNotes(true));
        binding.chipKeep.setOnClickListener(v -> addKeepNote());
        binding.txtvDescription.setOnClickListener(v -> showNotes(true));
        binding.txtvDescription.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight,
                oldBottom) -> fitDescription());
        binding.notesToolbar.setNavigationOnClickListener(v -> showNotes(false));
        binding.notesPager.setUserInputEnabled(false);
        binding.notesPager.setAdapter(new FragmentStateAdapter(this) {
            @NonNull
            @Override
            public Fragment createFragment(int position) {
                return new ItemDescriptionFragment();
            }

            @Override
            public int getItemCount() {
                return 1;
            }
        });
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        notesBackCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                showNotes(false);
            }
        };
    }

    private void setupControlButtons() {
        binding.butRev.setOnClickListener(v -> {
            animateSkip(binding.butRev, R.drawable.smartplay_animate_fast_rewind);
            if (BuildConfig.USE_MEDIA3_PLAYBACK_SERVICE) {
                final FeedMedia media = currentMedia;
                PlaybackController.bindToMedia3Service(getContext(), controller -> {
                    if (controller.getCurrentMediaItem() != null) {
                        controller.seekBack();
                    } else if (media != null) {
                        seekWithoutPlaybackService(media,
                                Math.max(0, media.getPosition() - UserPreferences.getRewindSecs() * 1000));
                    }
                });
            } else {
                PlaybackController.bindToService(getActivity(), playbackService ->
                        playbackService.seekTo(playbackService.getCurrentPosition()
                                - UserPreferences.getRewindSecs() * 1000));
            }
        });
        binding.butRev.setOnLongClickListener(v -> {
            SkipPreferenceDialog.showSkipPreference(getContext(),
                    SkipPreferenceDialog.SkipDirection.SKIP_REWIND, binding.txtvRev);
            return true;
        });
        binding.butPlay.setOnClickListener(v -> {
            if (PlaybackService.isRunning
                    && PlaybackPreferences.getCurrentPlayerStatus() == PlaybackPreferences.PLAYER_STATUS_PLAYING) {
                if (BuildConfig.USE_MEDIA3_PLAYBACK_SERVICE) {
                    PlaybackController.bindToMedia3Service(getContext(), MediaController::pause);
                } else {
                    getActivity().sendBroadcast(
                            MediaButtonStarter.createIntent(getContext(), KeyEvent.KEYCODE_MEDIA_PAUSE));
                }
            } else {
                new PlaybackServiceStarter(getContext(), currentMedia)
                        .callEvenIfRunning(true)
                        .start();
            }
        });
        binding.butFF.setOnClickListener(v -> {
            animateSkip(binding.butFF, R.drawable.smartplay_animate_fast_forward);
            if (BuildConfig.USE_MEDIA3_PLAYBACK_SERVICE) {
                final FeedMedia media = currentMedia;
                PlaybackController.bindToMedia3Service(getContext(), controller -> {
                    if (controller.getCurrentMediaItem() != null) {
                        controller.seekForward();
                    } else if (media != null) {
                        seekWithoutPlaybackService(media, Math.min(media.getDuration(),
                                media.getPosition() + UserPreferences.getFastForwardSecs() * 1000));
                    }
                });
            } else {
                PlaybackController.bindToService(getActivity(), playbackService ->
                        playbackService.seekTo(playbackService.getCurrentPosition()
                                + UserPreferences.getFastForwardSecs() * 1000));
            }
        });
        binding.butFF.setOnLongClickListener(v -> {
            SkipPreferenceDialog.showSkipPreference(getContext(),
                    SkipPreferenceDialog.SkipDirection.SKIP_FORWARD, binding.txtvFF);
            return true;
        });
        binding.butSkip.setOnClickListener(v -> {
            if (BuildConfig.USE_MEDIA3_PLAYBACK_SERVICE) {
                PlaybackController.bindToMedia3Service(getContext(), MediaController::seekToNextMediaItem);
            } else {
                getActivity().sendBroadcast(
                        MediaButtonStarter.createIntent(getContext(), KeyEvent.KEYCODE_MEDIA_NEXT));
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        applySettings();
        loadMediaInfo(false);
        EventBus.getDefault().register(this);
        binding.txtvRev.setText(NumberFormat.getInstance().format(UserPreferences.getRewindSecs()));
        binding.txtvFF.setText(NumberFormat.getInstance().format(UserPreferences.getFastForwardSecs()));
        BottomSheetBehavior<?> sheet = ((MainActivity) requireActivity()).getBottomSheet();
        sheet.addBottomSheetCallback(sheetCallback);
        fadePlayerToToolbar(sheet.getState() == BottomSheetBehavior.STATE_EXPANDED ? 1.0f : 0.0f);
    }

    @Override
    public void onStop() {
        super.onStop();
        binding.progLoading.setVisibility(View.GONE);
        EventBus.getDefault().unregister(this);
        ((MainActivity) requireActivity()).getBottomSheet().removeBottomSheetCallback(sheetCallback);
        if (disposable != null) {
            disposable.dispose();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (binding != null && newConfig.orientation != orientation) {
            currentMedia = null;
            getParentFragmentManager().beginTransaction().detach(this).commitNowAllowingStateLoss();
            getParentFragmentManager().beginTransaction().attach(this).commitNowAllowingStateLoss();
        }
    }

    private void applySettings() {
        String artwork = PlayerSettings.artwork(requireContext());
        binding.largeCover.setVisibility(PlayerSettings.ARTWORK_LARGE.equals(artwork) ? View.VISIBLE : View.GONE);
        binding.txtvDescription.setVisibility(PlayerSettings.ARTWORK_LARGE.equals(artwork) ? View.GONE : View.VISIBLE);
        binding.thumbnail.setVisibility(PlayerSettings.ARTWORK_THUMBNAIL.equals(artwork) ? View.VISIBLE : View.GONE);
        binding.backdrop.setVisibility(PlayerSettings.ARTWORK_BLURRED.equals(artwork) ? View.VISIBLE : View.GONE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.backdrop.setRenderEffect(PlayerSettings.ARTWORK_BLURRED.equals(artwork)
                    ? RenderEffect.createBlurEffect(BLUR_RADIUS, BLUR_RADIUS, Shader.TileMode.CLAMP) : null);
        }
        binding.butSkip.setVisibility(PlayerSettings.showSkipButton(requireContext()) ? View.VISIBLE : View.GONE);
        binding.bottomRow.setLayoutDirection(PlayerSettings.speedOnLeft(requireContext())
                ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        for (int i = 0; i < binding.bottomRow.getChildCount(); i++) {
            binding.bottomRow.getChildAt(i).setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        }
    }

    private void showNotes(boolean show) {
        if (binding == null || (binding.notesContainer.getVisibility() == View.VISIBLE) == show) {
            return;
        }
        binding.notesContainer.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), notesBackCallback);
        } else {
            notesBackCallback.remove();
        }
        Fragment notes = getChildFragmentManager().findFragmentByTag(NOTES_TAG);
        if (show && notes != null) {
            ((ItemDescriptionFragment) notes).scrollToTop();
        }
        binding.notesContainer.post(() -> {
            if (getActivity() != null) {
                ((MainActivity) getActivity()).getBottomSheet().updateScrollingChild();
            }
        });
    }

    private void fadePlayerToToolbar(float slideOffset) {
        if (binding == null) {
            return;
        }
        float playerFadeProgress = Math.max(0.0f, Math.min(0.2f, slideOffset - 0.2f)) / 0.2f;
        binding.playerFragment.setAlpha(1 - playerFadeProgress);
        binding.playerFragment.setVisibility(playerFadeProgress > 0.99f ? View.INVISIBLE : View.VISIBLE);
        float toolbarFadeProgress = Math.max(0.0f, Math.min(0.2f, slideOffset - 0.6f)) / 0.2f;
        binding.toolbar.setAlpha(toolbarFadeProgress);
        binding.toolbar.setVisibility(toolbarFadeProgress < 0.01f ? View.INVISIBLE : View.VISIBLE);
    }

    private void loadMediaInfo(boolean includingChapters) {
        if (disposable != null) {
            disposable.dispose();
        }
        Context context = requireContext().getApplicationContext();
        disposable = Maybe.<Loaded>create(emitter -> {
            FeedMedia media = DBReader.getFeedMedia(PlaybackPreferences.getCurrentlyPlayingFeedMediaId());
            if (media != null) {
                if (media.getItem() != null) {
                    DBReader.loadDescriptionOfFeedItem(media.getItem());
                }
                if (includingChapters) {
                    ChapterUtils.loadChapters(media, context, false);
                }
                emitter.onSuccess(new Loaded(media, EpisodeNumbers.find(context, media.getItem())));
            } else {
                emitter.onComplete();
            }
        })
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(loaded -> {
                    boolean changed = currentMedia == null || currentMedia.getId() != loaded.media.getId();
                    currentMedia = loaded.media;
                    episodeNumber = loaded.number;
                    updateUi(changed);
                    if (loaded.media.getChapters() == null && !includingChapters) {
                        loadMediaInfo(true);
                    }
                }, error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    private void updateUi(boolean mediaChanged) {
        if (currentMedia == null || binding == null) {
            return;
        }
        updatePosition(new PlaybackPositionEvent(currentMedia.getPosition(), currentMedia.getDuration()));
        updatePlaybackSpeedButton(new SpeedChangedEvent(PlaybackSpeedUtils.getCurrentPlaybackSpeed(currentMedia)));
        setChapterDividers();
        setupOptionsMenu();
        boolean isPlaying = PlaybackService.isRunning
                && PlaybackPreferences.getCurrentPlayerStatus() == PlaybackPreferences.PLAYER_STATUS_PLAYING;
        binding.butPlay.setIsShowPlay(!isPlaying);
        FeedItem item = currentMedia.getItem();
        Feed feed = item != null ? item.getFeed() : null;
        binding.txtvPodcast.setText(feed != null ? feed.getTitle() : "");
        binding.txtvTitle.setText(currentMedia.getEpisodeTitle());
        binding.txtvDescription.setText(item != null
                ? HtmlToPlainText.getPlainText(item.getDescription()).replaceAll("\\s*\\n\\s*", "\n") : "");
        String date = item != null && item.getPubDate() != null
                ? DateUtils.formatDateTime(getContext(), item.getPubDate().getTime(),
                        DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH) : "";
        binding.txtvNumber.setText(episodeNumber != null
                ? getString(R.string.compact_player_number, episodeNumber, date) : date);
        binding.txtvNumber.setVisibility(PlayerSettings.showEpisodeNumber(requireContext()) ? View.VISIBLE : View.GONE);
        if (mediaChanged) {
            loadImages();
        }
    }

    private void fitDescription() {
        int lines = Math.max(1, binding.txtvDescription.getHeight() / binding.txtvDescription.getLineHeight());
        if (binding.txtvDescription.getMaxLines() != lines) {
            binding.txtvDescription.post(() -> {
                if (binding != null) {
                    binding.txtvDescription.setMaxLines(lines);
                }
            });
        }
    }

    private void loadImages() {
        String artwork = PlayerSettings.artwork(requireContext());
        if (PlayerSettings.ARTWORK_HIDDEN.equals(artwork)) {
            return;
        }
        ImageView target = PlayerSettings.ARTWORK_LARGE.equals(artwork) ? binding.largeCover
                : PlayerSettings.ARTWORK_BLURRED.equals(artwork) ? binding.backdrop : binding.thumbnail;
        RequestOptions options = new RequestOptions().dontAnimate();
        Glide.with(this)
                .load(currentMedia.getImageLocation())
                .error(Glide.with(this)
                        .load(ImageResourceUtils.getFallbackImageLocation(currentMedia))
                        .apply(options))
                .apply(options)
                .into(target);
    }

    private void setChapterDividers() {
        float[] dividerPos = null;
        if (currentMedia.getChapters() != null && !currentMedia.getChapters().isEmpty()) {
            List<Chapter> chapters = currentMedia.getChapters();
            int duration = currentMedia.getDuration();
            if (duration > 0) {
                dividerPos = new float[chapters.size()];
                for (int i = 0; i < chapters.size(); i++) {
                    dividerPos[i] = chapters.get(i).getStart() / (float) duration;
                }
            }
        }
        binding.sbPosition.setDividerPos(dividerPos);
    }

    private void setupOptionsMenu() {
        binding.toolbar.getMenu().findItem(R.id.open_feed_item).setVisible(true);
        FeedItemMenuHandler.onPrepareMenu(binding.toolbar.getMenu(),
                Collections.singletonList(currentMedia.getItem()));
        ((CastEnabledActivity) getActivity()).requestCastButton(binding.toolbar.getMenu());
    }

    private boolean onMenuItemClick(MenuItem item) {
        if (currentMedia == null) {
            return false;
        }
        final @Nullable FeedItem feedItem = currentMedia.getItem();
        if (feedItem != null && FeedItemMenuHandler.onMenuItemClicked(this, item.getItemId(), feedItem)) {
            return true;
        }
        final int itemId = item.getItemId();
        if (itemId == R.id.disable_sleeptimer_item || itemId == R.id.set_sleeptimer_item) {
            new SleepTimerDialog().show(getChildFragmentManager(), "SleepTimerDialog");
            return true;
        } else if (itemId == R.id.transcript_item) {
            new TranscriptDialogFragment().show(
                    getActivity().getSupportFragmentManager(), TranscriptDialogFragment.TAG);
            return true;
        } else if (itemId == R.id.open_feed_item) {
            if (feedItem != null) {
                openFeed(feedItem.getFeed());
            }
            return true;
        }
        return false;
    }

    private void openFeed(Feed feed) {
        if (feed == null) {
            return;
        }
        if (feed.getState() == Feed.STATE_NOT_SUBSCRIBED) {
            startActivity(new OnlineFeedviewActivityStarter(getContext(), feed.getDownloadUrl()).getIntent());
        } else {
            new MainActivityStarter(getContext()).withOpenFeed(feed.getId()).withClearTop().start();
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onItemsUpdate(FeedItemEvent event) {
        if (currentMedia == null) {
            return;
        }
        if (FeedItemEvent.indexOfItemWithId(event.items, currentMedia.getItemId()) != -1) {
            loadMediaInfo(false);
        }
        if (event.items.isEmpty()) {
            updatePosition(new PlaybackPositionEvent(currentMedia.getPosition(), currentMedia.getDuration()));
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlaybackServiceChanged(PlaybackServiceEvent event) {
        if (event.action == PlaybackServiceEvent.Action.SERVICE_SHUT_DOWN) {
            ((MainActivity) getActivity()).getBottomSheet().setState(BottomSheetBehavior.STATE_COLLAPSED);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void updatePlaybackSpeedButton(SpeedChangedEvent event) {
        DeviceSpeedImpl.Status status = DeviceSpeedImpl.status(event.getNewSpeed());
        String speed = getString(R.string.compact_player_speed,
                new DecimalFormat("0.0#").format(status == null ? event.getNewSpeed() : status.speed));
        if (status == null) {
            binding.butSpeed.setText(speed);
            return;
        }
        SpannableStringBuilder text = new SpannableStringBuilder(speed).append('\n');
        int start = text.length();
        text.append(getString(R.string.compact_player_speed_device,
                DeviceSpeedSettings.categoryShortLabel(requireContext(), status.category), status.percent));
        text.setSpan(new RelativeSizeSpan(0.5f), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.butSpeed.setText(text);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlayerStatusEvent(PlayerStatusEvent event) {
        loadMediaInfo(false);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void sleepTimerUpdate(SleepTimerUpdatedEvent event) {
        boolean timerActive = !event.isCancelled() && !event.isOver();
        binding.toolbar.getMenu().findItem(R.id.set_sleeptimer_item).setVisible(!timerActive);
        binding.toolbar.getMenu().findItem(R.id.disable_sleeptimer_item).setVisible(timerActive);
        binding.chipSleep.setChipIconResource(timerActive ? R.drawable.ic_sleep_off : R.drawable.ic_sleep);
        if (event.isCancelled() || event.wasJustEnabled() || event.isOver()) {
            loadMediaInfo(false);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void bufferUpdate(BufferUpdateEvent event) {
        if (event.hasStarted()) {
            binding.progLoading.setVisibility(View.VISIBLE);
        } else if (event.hasEnded()) {
            binding.progLoading.setVisibility(View.GONE);
        } else if (currentMedia != null && !currentMedia.localFileAvailable()) {
            binding.sbPosition.setSecondaryProgress((int) (event.getProgress() * binding.sbPosition.getMax()));
        } else {
            binding.sbPosition.setSecondaryProgress(0);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void updatePosition(PlaybackPositionEvent event) {
        if (binding == null) {
            return;
        }
        notePosition = event.getPosition();
        float playbackSpeed = currentMedia != null ? PlaybackSpeedUtils.getCurrentPlaybackSpeed(currentMedia) : 1.0f;
        TimeSpeedConverter converter = new TimeSpeedConverter(playbackSpeed);
        int convertedPosition = converter.convert(event.getPosition());
        int convertedDuration = converter.convert(event.getDuration());
        int remainingTime = converter.convert(Math.max(event.getDuration() - event.getPosition(), 0));
        if (currentMedia != null) {
            currentChapterIndex = Chapter.getAfterPosition(currentMedia.getChapters(), convertedPosition);
        }
        if (convertedPosition == Playable.INVALID_TIME || convertedDuration == Playable.INVALID_TIME) {
            return;
        }
        binding.txtvPosition.setText(Converter.getDurationStringLong(convertedPosition));
        binding.txtvPosition.setContentDescription(getString(R.string.position,
                Converter.getDurationStringLocalized(getContext(), convertedPosition)));
        if (UserPreferences.shouldShowRemainingTime()) {
            binding.txtvLength.setContentDescription(getString(R.string.remaining_time,
                    Converter.getDurationStringLocalized(getContext(), remainingTime)));
            binding.txtvLength.setText(((remainingTime > 0) ? "-" : "")
                    + Converter.getDurationStringLong(remainingTime));
        } else {
            binding.txtvLength.setContentDescription(getString(R.string.chapter_duration,
                    Converter.getDurationStringLocalized(getContext(), convertedDuration)));
            binding.txtvLength.setText(Converter.getDurationStringLong(convertedDuration));
        }
        if (!binding.sbPosition.isPressed()) {
            float progress = ((float) event.getPosition()) / event.getDuration();
            binding.sbPosition.setProgress((int) (progress * binding.sbPosition.getMax()));
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void mediaPlayerError(PlayerErrorEvent event) {
        MediaPlayerErrorDialog.show(getActivity(), event);
    }

    @Override
    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        if (currentMedia == null || !fromUser) {
            return;
        }
        float prog = progress / ((float) seekBar.getMax());
        TimeSpeedConverter converter = new TimeSpeedConverter(PlaybackSpeedUtils.getCurrentPlaybackSpeed(currentMedia));
        int position = converter.convert((int) (prog * currentMedia.getDuration()));
        int newChapterIndex = Chapter.getAfterPosition(currentMedia.getChapters(), position);
        if (newChapterIndex > -1) {
            if (!binding.sbPosition.isPressed() && currentChapterIndex != newChapterIndex) {
                currentChapterIndex = newChapterIndex;
                position = (int) currentMedia.getChapters().get(currentChapterIndex).getStart();
                seekedToChapterStart = true;
                final int positionFinal = position;
                if (BuildConfig.USE_MEDIA3_PLAYBACK_SERVICE) {
                    PlaybackController.bindToMedia3Service(getContext(), controller ->
                            controller.seekTo(positionFinal));
                } else {
                    PlaybackController.bindToService(getActivity(), playbackService ->
                            playbackService.seekTo(positionFinal));
                }
                binding.sbPosition.highlightCurrentChapter();
            }
            binding.txtvSeek.setText(currentMedia.getChapters().get(newChapterIndex).getTitle()
                    + "\n" + Converter.getDurationStringLong(position));
        } else {
            binding.txtvSeek.setText(Converter.getDurationStringLong(position));
        }
    }

    @Override
    public void onStartTrackingTouch(SeekBar seekBar) {
        binding.cardViewSeek.setScaleX(.8f);
        binding.cardViewSeek.setScaleY(.8f);
        binding.cardViewSeek.animate()
                .setInterpolator(new FastOutSlowInInterpolator())
                .alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(200)
                .start();
    }

    @Override
    public void onStopTrackingTouch(SeekBar seekBar) {
        if (seekedToChapterStart) {
            seekedToChapterStart = false;
        } else if (currentMedia != null) {
            final float prog = seekBar.getProgress() / ((float) seekBar.getMax());
            if (BuildConfig.USE_MEDIA3_PLAYBACK_SERVICE) {
                final FeedMedia media = currentMedia;
                PlaybackController.bindToMedia3Service(getContext(), controller -> {
                    if (controller.getCurrentMediaItem() != null) {
                        controller.seekTo((long) (controller.getDuration() * prog));
                    } else {
                        seekWithoutPlaybackService(media, (int) (media.getDuration() * prog));
                    }
                });
            } else {
                PlaybackController.bindToService(getActivity(), playbackService ->
                        playbackService.seekTo((int) (playbackService.getDuration() * prog)));
            }
        }
        binding.cardViewSeek.setScaleX(1f);
        binding.cardViewSeek.setScaleY(1f);
        binding.cardViewSeek.animate()
                .setInterpolator(new FastOutSlowInInterpolator())
                .alpha(0f).scaleX(.8f).scaleY(.8f)
                .setDuration(200)
                .start();
    }

    private void addKeepNote() {
        if (currentMedia == null) {
            return;
        }
        if (PlaybackService.isRunning
                && PlaybackPreferences.getCurrentPlayerStatus() == PlaybackPreferences.PLAYER_STATUS_PLAYING) {
            if (BuildConfig.USE_MEDIA3_PLAYBACK_SERVICE) {
                PlaybackController.bindToMedia3Service(getContext(), MediaController::pause);
            } else {
                requireActivity().sendBroadcast(
                        MediaButtonStarter.createIntent(getContext(), KeyEvent.KEYCODE_MEDIA_PAUSE));
            }
        }
        FeedItem item = currentMedia.getItem();
        Feed feed = item != null ? item.getFeed() : null;
        String date = item != null && item.getPubDate() != null ? KeepNote.date(item.getPubDate()) : null;
        KeepNote.open(requireContext(), KeepNote.text(feed != null ? feed.getTitle() : null,
                currentMedia.getEpisodeTitle(), episodeNumber, date, notePosition),
                getString(R.string.compact_player_keep_note));
    }

    private void animateSkip(ImageButton button, @DrawableRes int animation) {
        AnimatedVectorDrawableCompat icon = AnimatedVectorDrawableCompat.create(requireContext(), animation);
        if (icon != null) {
            button.setImageDrawable(icon);
            icon.start();
        }
    }

    private void seekWithoutPlaybackService(FeedMedia media, int position) {
        media.setPosition(position);
        DBWriter.setFeedMediaPlaybackInformation(media);
        EventBus.getDefault().post(new PlaybackPositionEvent(media.getPosition(), media.getDuration()));
    }
}

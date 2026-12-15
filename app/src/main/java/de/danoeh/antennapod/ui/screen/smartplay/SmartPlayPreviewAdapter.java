package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.SmartplayPreviewItemBinding;
import de.danoeh.antennapod.smartplay.SmartPlayEpisode;

class SmartPlayPreviewAdapter extends ArrayAdapter<SmartPlayEpisode> {
    SmartPlayPreviewAdapter(@NonNull Context context, @NonNull List<SmartPlayEpisode> episodes) {
        super(context, 0, episodes);
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        SmartplayPreviewItemBinding binding = convertView == null
                ? SmartplayPreviewItemBinding.inflate(LayoutInflater.from(getContext()), parent, false)
                : SmartplayPreviewItemBinding.bind(convertView);
        SmartPlayEpisode episode = getItem(position);
        String feedTitle = episode.item.getFeed().getTitle();
        binding.titleLabel.setText(episode.item.getTitle());
        if (episode.rule == SmartPlayEpisode.CURRENT) {
            binding.reasonLabel.setText(getContext().getString(R.string.smartplay_preview_current, feedTitle));
        } else if (episode.rule == SmartPlayEpisode.MANUAL) {
            binding.reasonLabel.setText(getContext().getString(R.string.smartplay_preview_manual, feedTitle));
        } else {
            binding.reasonLabel.setText(getContext().getString(
                    R.string.smartplay_preview_rule, episode.rule + 1, feedTitle));
        }
        return binding.getRoot();
    }

    @Override
    public boolean areAllItemsEnabled() {
        return false;
    }

    @Override
    public boolean isEnabled(int position) {
        return false;
    }
}

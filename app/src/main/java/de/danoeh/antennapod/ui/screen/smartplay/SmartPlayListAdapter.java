package de.danoeh.antennapod.ui.screen.smartplay;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.util.Consumer;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.SmartplayListItemBinding;
import de.danoeh.antennapod.smartplay.SmartPlayList;

class SmartPlayListAdapter extends RecyclerView.Adapter<SmartPlayListAdapter.Holder> {
    private final List<SmartPlayList> lists;
    private final long defaultListId;
    private final Consumer<SmartPlayList> onClick;
    private final Consumer<SmartPlayList> onSetDefault;

    SmartPlayListAdapter(@NonNull List<SmartPlayList> lists, long defaultListId,
                         @NonNull Consumer<SmartPlayList> onClick, @NonNull Consumer<SmartPlayList> onSetDefault) {
        this.lists = lists;
        this.defaultListId = defaultListId;
        this.onClick = onClick;
        this.onSetDefault = onSetDefault;
    }

    @Override
    public int getItemCount() {
        return lists.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(SmartplayListItemBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        SmartPlayList list = lists.get(position);
        boolean isDefault = list.getId() == defaultListId;
        int numRules = list.getRules().size();
        holder.binding.nameLabel.setText(list.getName());
        holder.binding.rulesLabel.setText(holder.itemView.getResources()
                .getQuantityString(R.plurals.smartplay_num_rules, numRules, numRules));
        holder.binding.defaultButton.setImageResource(isDefault ? R.drawable.ic_star : R.drawable.ic_star_border);
        holder.binding.defaultButton.setContentDescription(holder.itemView.getContext().getString(
                isDefault ? R.string.smartplay_default_list : R.string.smartplay_set_default));
        holder.binding.defaultButton.setOnClickListener(v -> onSetDefault.accept(list));
        holder.itemView.setOnClickListener(v -> onClick.accept(list));
    }

    static class Holder extends RecyclerView.ViewHolder {
        private final SmartplayListItemBinding binding;

        Holder(SmartplayListItemBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}

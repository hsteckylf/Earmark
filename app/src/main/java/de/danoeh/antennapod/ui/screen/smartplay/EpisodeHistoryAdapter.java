package de.danoeh.antennapod.ui.screen.smartplay;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.smartplay.EpisodeEvent;

class EpisodeHistoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int TYPE_DAY = 0;
    private static final int TYPE_EVENT = 1;

    interface Listener {
        void onEventClicked(View view, EpisodeEvent event);
    }

    private final List<Object> rows = new ArrayList<>();
    private final Listener listener;

    EpisodeHistoryAdapter(@NonNull List<EpisodeEvent> events, @NonNull Listener listener) {
        this.listener = listener;
        long currentDay = -1;
        for (EpisodeEvent event : events) {
            long day = startOfDay(event.at);
            if (day != currentDay) {
                rows.add(day);
                currentDay = day;
            }
            rows.add(event);
        }
    }

    private static long startOfDay(long at) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(at);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position) instanceof EpisodeEvent ? TYPE_EVENT : TYPE_DAY;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_DAY) {
            return new DayHolder(inflater.inflate(R.layout.episode_history_header, parent, false));
        }
        return new EventHolder(inflater.inflate(R.layout.episode_history_item, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object row = rows.get(position);
        if (holder instanceof DayHolder) {
            ((DayHolder) holder).dayLabel.setText(EpisodeHistoryText.day((Long) row));
            return;
        }
        EpisodeEvent event = (EpisodeEvent) row;
        EventHolder eventHolder = (EventHolder) holder;
        eventHolder.titleLabel.setText(event.episodeTitle);
        eventHolder.detailLabel.setText(EpisodeHistoryText.detail(holder.itemView.getContext(), event, false));
        holder.itemView.setOnClickListener(v -> listener.onEventClicked(v, event));
        holder.itemView.setOnLongClickListener(v -> {
            listener.onEventClicked(v, event);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class DayHolder extends RecyclerView.ViewHolder {
        final TextView dayLabel;

        DayHolder(@NonNull View itemView) {
            super(itemView);
            dayLabel = itemView.findViewById(R.id.dayLabel);
        }
    }

    static class EventHolder extends RecyclerView.ViewHolder {
        final TextView titleLabel;
        final TextView detailLabel;

        EventHolder(@NonNull View itemView) {
            super(itemView);
            titleLabel = itemView.findViewById(R.id.titleLabel);
            detailLabel = itemView.findViewById(R.id.detailLabel);
        }
    }
}

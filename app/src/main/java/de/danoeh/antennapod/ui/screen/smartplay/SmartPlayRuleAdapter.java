package de.danoeh.antennapod.ui.screen.smartplay;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.SmartplayAddRuleItemBinding;
import de.danoeh.antennapod.databinding.SmartplayRuleItemBinding;
import de.danoeh.antennapod.smartplay.PickOrder;
import de.danoeh.antennapod.smartplay.SmartPlayRule;
import de.danoeh.antennapod.smartplay.SourceType;

class SmartPlayRuleAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int TYPE_RULE = 0;
    private static final int TYPE_ADD = 1;
    private static final List<PickOrder> ORDERS =
            Arrays.asList(PickOrder.LATEST, PickOrder.OLDEST, PickOrder.RANDOM);
    private static final List<Integer> COUNTS =
            Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 15, 20, SmartPlayRule.COUNT_ALL);

    private final List<SmartPlayRule> rules;
    private final List<SmartPlaySource> sources;
    private final List<Integer> counts = new ArrayList<>(COUNTS);
    private final Runnable onChanged;
    private final ArrayAdapter<String> orderAdapter;
    private final ArrayAdapter<String> countAdapter;
    private final ArrayAdapter<SmartPlaySource> sourceAdapter;

    SmartPlayRuleAdapter(@NonNull Context context, @NonNull List<SmartPlayRule> rules,
                         @NonNull List<SmartPlaySource> sources, @NonNull Runnable onChanged) {
        this.rules = rules;
        this.sources = sources;
        this.onChanged = onChanged;
        for (SmartPlayRule rule : rules) {
            if (!counts.contains(rule.getCount())) {
                counts.add(counts.size() - 1, rule.getCount());
            }
        }

        orderAdapter = createAdapter(context, Arrays.asList(context.getString(R.string.smartplay_latest),
                context.getString(R.string.smartplay_oldest), context.getString(R.string.random)));
        List<String> countLabels = new ArrayList<>();
        for (int count : counts) {
            countLabels.add(count == SmartPlayRule.COUNT_ALL ? context.getString(R.string.smartplay_all_episodes)
                    : context.getResources().getQuantityString(R.plurals.num_episodes, count, count));
        }
        countAdapter = createAdapter(context, countLabels);
        sourceAdapter = createAdapter(context, sources);
    }

    private static <T> ArrayAdapter<T> createAdapter(Context context, List<T> items) {
        ArrayAdapter<T> adapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    @Override
    public int getItemCount() {
        return rules.size() + 1;
    }

    @Override
    public int getItemViewType(int position) {
        return position < rules.size() ? TYPE_RULE : TYPE_ADD;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_ADD) {
            return new AddHolder(SmartplayAddRuleItemBinding.inflate(inflater, parent, false));
        }
        return new RuleHolder(SmartplayRuleItemBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof RuleHolder) {
            ((RuleHolder) holder).bind(position);
        }
    }

    private void addRule() {
        rules.add(new SmartPlayRule(SourceType.ALL, null, 1, PickOrder.LATEST));
        notifyItemInserted(rules.size() - 1);
        notifyItemRangeChanged(0, rules.size() - 1);
        onChanged.run();
    }

    private void moveRule(int from, int to) {
        rules.add(to, rules.remove(from));
        notifyItemMoved(from, to);
        notifyItemRangeChanged(Math.min(from, to), 2);
        onChanged.run();
    }

    private void deleteRule(int position) {
        rules.remove(position);
        notifyItemRemoved(position);
        notifyItemRangeChanged(0, rules.size());
        onChanged.run();
    }

    private class AddHolder extends RecyclerView.ViewHolder {
        AddHolder(SmartplayAddRuleItemBinding binding) {
            super(binding.getRoot());
            binding.addRuleButton.setOnClickListener(v -> addRule());
        }
    }

    private class RuleHolder extends RecyclerView.ViewHolder {
        private final SmartplayRuleItemBinding binding;

        RuleHolder(SmartplayRuleItemBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            binding.orderSpinner.setAdapter(orderAdapter);
            binding.countSpinner.setAdapter(countAdapter);
            binding.sourceSpinner.setAdapter(sourceAdapter);
            onSelected(binding.orderSpinner, (rule, position) -> {
                if (rule.getPickOrder() != ORDERS.get(position)) {
                    rule.setPickOrder(ORDERS.get(position));
                    onChanged.run();
                }
            });
            onSelected(binding.countSpinner, (rule, position) -> {
                if (rule.getCount() != counts.get(position)) {
                    rule.setCount(counts.get(position));
                    onChanged.run();
                }
            });
            onSelected(binding.sourceSpinner, (rule, position) -> {
                if (position != SmartPlaySource.indexOf(sources, rule)) {
                    rule.setSource(sources.get(position).type, sources.get(position).value);
                    onChanged.run();
                }
            });
            binding.upButton.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position > 0) {
                    moveRule(position, position - 1);
                }
            });
            binding.downButton.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION && position < rules.size() - 1) {
                    moveRule(position, position + 1);
                }
            });
            binding.deleteButton.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION) {
                    deleteRule(position);
                }
            });
        }

        void bind(int position) {
            SmartPlayRule rule = rules.get(position);
            binding.headerLabel.setText(position == 0
                    ? R.string.smartplay_start_with : R.string.smartplay_then_play);
            binding.numberLabel.setText(String.valueOf(position + 1));
            binding.orderSpinner.setSelection(ORDERS.indexOf(rule.getPickOrder()));
            binding.countSpinner.setSelection(counts.indexOf(rule.getCount()));
            binding.sourceSpinner.setSelection(SmartPlaySource.indexOf(sources, rule));
            binding.upButton.setVisibility(position == 0 ? View.INVISIBLE : View.VISIBLE);
            binding.downButton.setVisibility(position == rules.size() - 1 ? View.INVISIBLE : View.VISIBLE);
        }

        private void onSelected(Spinner spinner, SelectionListener listener) {
            spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    int rulePosition = getBindingAdapterPosition();
                    if (rulePosition != RecyclerView.NO_POSITION && rulePosition < rules.size()) {
                        listener.onSelected(rules.get(rulePosition), position);
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        }
    }

    private interface SelectionListener {
        void onSelected(SmartPlayRule rule, int position);
    }
}

package com.pixelfox.agenda;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CalendarMonthAdapter extends RecyclerView.Adapter<CalendarMonthAdapter.MonthViewHolder> {

    private final Context context;
    private final Calendar baseCalendar;
    private final int MAX_VALUE = 1000;
    private final OnDaySelectedListener listener;
    private Calendar selectedDate;
    private final SharedViewModel sharedViewModel;

    private final RecyclerView.RecycledViewPool sharedPool = new RecyclerView.RecycledViewPool();
    private final Map<Integer, MonthBinding> activeBindings = new HashMap<>();

    private static class MonthBinding {
        final CalendarAdapter adapter;
        final RecyclerView recyclerView;
        final CalendarEventSpanDecoration spanDecoration;

        MonthBinding(CalendarAdapter adapter, RecyclerView recyclerView, CalendarEventSpanDecoration spanDecoration) {
            this.adapter = adapter;
            this.recyclerView = recyclerView;
            this.spanDecoration = spanDecoration;
        }
    }

    public interface OnDaySelectedListener {
        void onDaySelected(Calendar date, int positionInMonth, boolean shouldOpen);
        void onNavigateToMonth(int direction);
    }

    public CalendarMonthAdapter(Context context, Calendar selectedDate, OnDaySelectedListener listener) {
        this.context = context;
        this.baseCalendar = Calendar.getInstance();
        this.baseCalendar.set(Calendar.DAY_OF_MONTH, 1);
        this.selectedDate = selectedDate;
        this.listener = listener;

        if (context instanceof FragmentActivity) {
            this.sharedViewModel = new ViewModelProvider((FragmentActivity) context).get(SharedViewModel.class);
        } else {
            this.sharedViewModel = null;
        }

        sharedPool.setMaxRecycledViews(0, 50);
    }

    public void setSelectedDate(Calendar selectedDate) {
        this.selectedDate = selectedDate;
        for (MonthBinding binding : activeBindings.values()) {
            binding.adapter.setSelectedDate(selectedDate);
        }
    }

    public void refreshMonthData() {
        for (Map.Entry<Integer, MonthBinding> entry : activeBindings.entrySet()) {
            int position = entry.getKey();
            MonthBinding binding = entry.getValue();
            Calendar monthCalendar = (Calendar) baseCalendar.clone();
            monthCalendar.add(Calendar.MONTH, position - MAX_VALUE / 2);

            List<CalendarDay> days = CalendarPrecalculator.generateDaysForMonth(
                    monthCalendar,
                    sharedViewModel != null ? sharedViewModel.getCachedTasks().getValue() : null
            );
            binding.adapter.updateDays(days, selectedDate);
            binding.spanDecoration.setDays(days);
            binding.recyclerView.invalidateItemDecorations();
        }
    }

    @NonNull
    @Override
    public MonthViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_calendar_month, parent, false);
        return new MonthViewHolder(view, sharedPool);
    }

    @Override
    public void onBindViewHolder(@NonNull MonthViewHolder holder, int position) {
        Calendar monthCalendar = (Calendar) baseCalendar.clone();
        monthCalendar.add(Calendar.MONTH, position - MAX_VALUE / 2);

        List<CalendarDay> days = null;
        if (sharedViewModel != null) {
            days = sharedViewModel.getMonthFromCache(position);
        }

        if (days == null) {
            days = CalendarPrecalculator.generateDaysForMonth(
                    monthCalendar,
                    sharedViewModel != null ? sharedViewModel.getCachedTasks().getValue() : null
            );
        }

        final CalendarAdapter[] adapterRef = new CalendarAdapter[1];
        CalendarAdapter adapter = new CalendarAdapter(context, days, selectedDate, (clickedPos, clickDate) -> {
            if (clickDate != null) {
                CalendarDay dayObj = adapterRef[0] != null ? adapterRef[0].getDay(clickedPos) : null;
                if (dayObj != null && !dayObj.isCurrentMonth()) {
                    if (listener != null) {
                        listener.onDaySelected(clickDate, clickedPos, false);
                        listener.onNavigateToMonth(clickDate.before(monthCalendar) ? -1 : 1);
                    }
                    return;
                }

                boolean isAlreadySelected = selectedDate != null &&
                        clickDate.get(Calendar.YEAR) == selectedDate.get(Calendar.YEAR) &&
                        clickDate.get(Calendar.MONTH) == selectedDate.get(Calendar.MONTH) &&
                        clickDate.get(Calendar.DAY_OF_MONTH) == selectedDate.get(Calendar.DAY_OF_MONTH);

                setSelectedDate(clickDate);

                if (listener != null) {
                    listener.onDaySelected(clickDate, clickedPos, isAlreadySelected);
                }
            }
        });
        adapterRef[0] = adapter;

        holder.boundPosition = position;
        holder.spanDecoration.setDays(days);
        holder.rvMonth.setAdapter(adapter);
        holder.rvMonth.invalidateItemDecorations();
        activeBindings.put(position, new MonthBinding(adapter, holder.rvMonth, holder.spanDecoration));
    }

    @Override
    public void onViewRecycled(@NonNull MonthViewHolder holder) {
        super.onViewRecycled(holder);
        int pos = holder.boundPosition;
        if (pos != RecyclerView.NO_POSITION) {
            MonthBinding current = activeBindings.get(pos);
            if (current != null && current.adapter == holder.rvMonth.getAdapter()) {
                activeBindings.remove(pos);
            }
            holder.boundPosition = RecyclerView.NO_POSITION;
        }
    }

    @Override
    public int getItemCount() {
        return MAX_VALUE;
    }

    public int getCenterPosition() {
        return MAX_VALUE / 2;
    }

    static class MonthViewHolder extends RecyclerView.ViewHolder {
        RecyclerView rvMonth;
        CalendarEventSpanDecoration spanDecoration;
        int boundPosition = RecyclerView.NO_POSITION;

        MonthViewHolder(@NonNull View itemView, RecyclerView.RecycledViewPool pool) {
            super(itemView);
            rvMonth = itemView.findViewById(R.id.rvCalendarMonth);
            rvMonth.setLayoutManager(new GridLayoutManager(itemView.getContext(), 7));
            rvMonth.setRecycledViewPool(pool);
            rvMonth.setHasFixedSize(true);
            rvMonth.setItemAnimator(null);

            spanDecoration = new CalendarEventSpanDecoration(itemView.getContext());
            rvMonth.addItemDecoration(spanDecoration);
        }
    }
}

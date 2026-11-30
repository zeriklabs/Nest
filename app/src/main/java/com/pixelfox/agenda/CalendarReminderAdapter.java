package com.pixelfox.agenda;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class CalendarReminderAdapter extends RecyclerView.Adapter<CalendarReminderAdapter.ViewHolder> {

    public interface OnReminderClickListener {
        void onReminderClick(Reminder reminder);
    }

    private final List<Reminder> reminderList;
    private final OnReminderClickListener listener;

    public CalendarReminderAdapter(List<Reminder> reminderList, OnReminderClickListener listener) {
        this.reminderList = reminderList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_calendar_reminder, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Reminder reminder = reminderList.get(position);

        holder.tvTitle.setText(reminder.getTitle());
        
        String dateTimeText;
        if (reminder.getEndDate() != null && !reminder.getEndDate().equals(reminder.getDate())) {
            dateTimeText = String.format("%s - %s", reminder.getDate(), reminder.getEndDate());
        } else {
            dateTimeText = String.format("%s - %s", reminder.getDate(), reminder.getTime());
        }
        holder.tvDateTime.setText(dateTimeText);

        holder.tvDescription.setText(reminder.getDescription());

        // Reset background for all items to transparent
        holder.itemView.setBackgroundColor(Color.TRANSPARENT);

        if (reminder.isUrgent()) {
            holder.tvStatus.setText(R.string.urgent);
            holder.tvStatus.setBackgroundColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.urgent_reminder_background));
            holder.ivUrgentIcon.setVisibility(View.VISIBLE);
        } else {
            holder.ivUrgentIcon.setVisibility(View.GONE);
            if (reminder.isDone()) {
                holder.tvStatus.setText(R.string.status_completed);
                holder.tvStatus.setBackgroundColor(Color.parseColor("#4CAF50")); // Verde
            } else {
                holder.tvStatus.setText(R.string.status_pending);
                holder.tvStatus.setBackgroundColor(Color.parseColor("#F44336")); // Rojo
            }
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onReminderClick(reminder);
            }
        });
    }

    @Override
    public int getItemCount() {
        return reminderList != null ? reminderList.size() : 0;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle;
        TextView tvStatus;
        TextView tvDateTime;
        TextView tvDescription;
        ImageView ivUrgentIcon;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvCalendarTitle);
            tvStatus = itemView.findViewById(R.id.tvCalendarStatus);
            tvDateTime = itemView.findViewById(R.id.tvCalendarDateTime);
            tvDescription = itemView.findViewById(R.id.tvCalendarDescription);
            ivUrgentIcon = itemView.findViewById(R.id.ivUrgentIcon);
        }
    }
}

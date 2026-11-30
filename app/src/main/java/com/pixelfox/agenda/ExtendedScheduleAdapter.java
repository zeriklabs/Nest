package com.pixelfox.agenda;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class ExtendedScheduleAdapter extends RecyclerView.Adapter<ExtendedScheduleAdapter.ViewHolder> {

    private List<ClassOccurrence> occurrences;
    private final OnOccurrenceClickListener listener;

    public interface OnOccurrenceClickListener {
        void onOccurrenceClick(ClassOccurrence occurrence);
    }

    public static class ClassOccurrence {
        public ClassItem subject;
        public ClassItem.ScheduleSession session;
        public String date;
        public String dateLabel;
        public boolean showHeader;

        public ClassOccurrence(ClassItem subject, ClassItem.ScheduleSession session, String date, String dateLabel, boolean showHeader) {
            this.subject = subject;
            this.session = session;
            this.date = date;
            this.dateLabel = dateLabel;
            this.showHeader = showHeader;
        }
    }

    public ExtendedScheduleAdapter(List<ClassOccurrence> occurrences, OnOccurrenceClickListener listener) {
        this.occurrences = new ArrayList<>(occurrences);
        this.listener = listener;
    }

    public void updateData(List<ClassOccurrence> newOccurrences) {
        this.occurrences = new ArrayList<>(newOccurrences);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_schedule_extended, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ClassOccurrence occurrence = occurrences.get(position);
        ClassItem item = occurrence.subject;
        ClassItem.ScheduleSession session = occurrence.session;

        if (occurrence.showHeader) {
            holder.tvDateHeader.setVisibility(View.VISIBLE);
            holder.tvDateHeader.setText(occurrence.dateLabel);
        } else {
            holder.tvDateHeader.setVisibility(View.GONE);
        }

        String startTime = session.getStartTimeForDate(occurrence.date);
        String endTime = session.getEndTimeForDate(occurrence.date);

        holder.tvClassName.setText(item.getSubject());
        holder.tvClassDetails.setText(startTime + " - " + endTime + " | " + session.getClassroom());
        
        if (item.getColor() != null) {
            try {
                holder.vColorIndicator.setBackgroundColor(Color.parseColor(item.getColor()));
            } catch (Exception e) {
                holder.vColorIndicator.setBackgroundColor(Color.GRAY);
            }
        } else {
            holder.vColorIndicator.setBackgroundColor(Color.GRAY);
        }

        boolean isDiscarded = session.isDiscarded(occurrence.date);
        String sessionStartTime = session.getStartTime();
        boolean isShifted = sessionStartTime != null && !sessionStartTime.equals(startTime);

        if (isDiscarded) {
            holder.tvStatus.setVisibility(View.VISIBLE);
            holder.tvStatus.setText("Descartada");
            holder.tvStatus.setTextColor(Color.parseColor("#D32F2F"));
            holder.tvStatus.setBackgroundResource(R.drawable.rounded_date_bg);
            holder.itemView.setAlpha(0.6f);
        } else if (isShifted) {
            holder.tvStatus.setVisibility(View.VISIBLE);
            holder.tvStatus.setText("Reprogramada");
            holder.tvStatus.setTextColor(Color.parseColor("#2E7D32"));
            holder.tvStatus.setBackgroundResource(R.drawable.rounded_date_bg);
            holder.itemView.setAlpha(1.0f);
        } else {
            holder.tvStatus.setVisibility(View.GONE);
            holder.itemView.setAlpha(1.0f);
        }

        View clickTarget = holder.cardClassItem != null ? holder.cardClassItem : holder.itemView;
        clickTarget.setOnClickListener(v -> {
            if (listener != null) listener.onOccurrenceClick(occurrence);
        });
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onOccurrenceClick(occurrence);
        });
    }

    @Override
    public int getItemCount() {
        return occurrences.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvDateHeader, tvClassName, tvClassDetails, tvStatus;
        View vColorIndicator;
        View cardClassItem;

        ViewHolder(View itemView) {
            super(itemView);
            tvDateHeader = itemView.findViewById(R.id.tvDateHeader);
            tvClassName = itemView.findViewById(R.id.tvClassName);
            tvClassDetails = itemView.findViewById(R.id.tvClassDetails);
            tvStatus = itemView.findViewById(R.id.tvStatus);
            vColorIndicator = itemView.findViewById(R.id.vColorIndicator);
            cardClassItem = itemView.findViewById(R.id.cardClassItem);
        }
    }
}

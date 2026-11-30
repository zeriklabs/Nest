package com.pixelfox.agenda;

import android.content.res.ColorStateList;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.pixelfox.agenda.utils.DateUtils;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.pixelfox.agenda.utils.LocaleHelper;

public class TodayTasksAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_TASK = 0;
    private static final int TYPE_EVENT = 1;

    private List<Reminder> taskList;
    private final OnTaskInteractionListener listener;
    private boolean showDate = false;

    public interface OnTaskInteractionListener {
        void onTaskClick(Reminder reminder);
        void onTaskCheck(Reminder reminder);
    }

    public void updateList(List<Reminder> newList) {
        this.taskList = newList;
        notifyDataSetChanged();
    }

    public TodayTasksAdapter(List<Reminder> taskList, OnTaskInteractionListener listener) {
        this.taskList = taskList;
        this.listener = listener;
    }

    public TodayTasksAdapter(List<Reminder> taskList, boolean showDate, OnTaskInteractionListener listener) {
        this.taskList = taskList;
        this.showDate = showDate;
        this.listener = listener;
    }

    @Override
    public int getItemViewType(int position) {
        Reminder task = taskList.get(position);
        if (Reminder.CATEGORY_EVENT.equals(task.getCategory())) {
            return TYPE_EVENT;
        }
        return TYPE_TASK;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_EVENT) {
            View view = inflater.inflate(R.layout.item_event_timeline, parent, false);
            return new EventViewHolder(view);
        }
        View view = inflater.inflate(R.layout.list_item_task, parent, false);
        return new TaskViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Reminder task = taskList.get(position);
        if (holder instanceof EventViewHolder) {
            ((EventViewHolder) holder).bind(task, showDate, listener);
        } else {
            ((TaskViewHolder) holder).bind(task, showDate, listener);
        }
    }

    @Override
    public int getItemCount() {
        return taskList.size();
    }

    private static String formatFullDateTime(Context context, String dateStr, String timeStr) {
        try {
            Locale appLocale = LocaleHelper.getAppLocale(context);
            SimpleDateFormat sdfStandard = new SimpleDateFormat("dd/MM/yyyy", appLocale);
            SimpleDateFormat sdfAlt = new SimpleDateFormat("yyyy-MM-dd", appLocale);
            Date targetDate;
            try {
                targetDate = sdfStandard.parse(dateStr);
            } catch (ParseException e) {
                targetDate = sdfAlt.parse(dateStr);
            }

            if (targetDate == null) return (timeStr != null ? timeStr : "");

            Calendar todayCal = Calendar.getInstance();
            todayCal.set(Calendar.HOUR_OF_DAY, 0);
            todayCal.set(Calendar.MINUTE, 0);
            todayCal.set(Calendar.SECOND, 0);
            todayCal.set(Calendar.MILLISECOND, 0);
            
            Calendar targetCal = Calendar.getInstance();
            targetCal.setTime(targetDate);
            targetCal.set(Calendar.HOUR_OF_DAY, 0);
            targetCal.set(Calendar.MINUTE, 0);
            targetCal.set(Calendar.SECOND, 0);
            targetCal.set(Calendar.MILLISECOND, 0);

            long diff = targetCal.getTimeInMillis() - todayCal.getTimeInMillis();
            long days = diff / (24 * 60 * 60 * 1000);

            String datePrefix;
            if (days == 0) {
                datePrefix = context.getString(R.string.today_label);
            } else if (days == 1) {
                datePrefix = context.getString(R.string.tomorrow_label);
            } else if (days == 2) {
                datePrefix = context.getString(R.string.day_after_tomorrow);
            } else {
                SimpleDateFormat displayFormat = new SimpleDateFormat(context.getString(R.string.date_format_extended_header), appLocale);
                datePrefix = displayFormat.format(targetDate);
                datePrefix = datePrefix.substring(0, 1).toUpperCase() + datePrefix.substring(1);
            }

            if (timeStr != null && !timeStr.isEmpty()) {
                return context.getString(R.string.date_at_time_format, datePrefix, timeStr);
            } else {
                return datePrefix;
            }
        } catch (Exception e) {
            return (timeStr != null ? timeStr : "");
        }
    }

    public static class TaskViewHolder extends RecyclerView.ViewHolder {
        MaterialCardView taskCard;
        CheckBox cbTask;
        ImageView ivEventIcon;
        TextView tvTaskName;
        TextView tvTaskDateTime;
        View taskAccentBar;

        public TaskViewHolder(@NonNull View itemView) {
            super(itemView);
            taskCard = itemView.findViewById(R.id.taskCard);
            cbTask = itemView.findViewById(R.id.cbTask);
            ivEventIcon = itemView.findViewById(R.id.ivEventIcon);
            tvTaskName = itemView.findViewById(R.id.tvTaskName);
            tvTaskDateTime = itemView.findViewById(R.id.tvTaskDateTime);
            taskAccentBar = itemView.findViewById(R.id.taskAccentBar);
        }

        public void bind(final Reminder task, final boolean shouldShowDate, final OnTaskInteractionListener listener) {
            tvTaskName.setText(task.getTitle());

            // Estilo normal para Tareas, Notas, etc.
            cbTask.setVisibility(View.VISIBLE);
            ivEventIcon.setVisibility(View.GONE);

            TypedValue typedValue = new TypedValue();
            itemView.getContext().getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurface, typedValue, true);
            taskCard.setCardBackgroundColor(typedValue.data);

            itemView.getContext().getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurface, typedValue, true);
            tvTaskName.setTextColor(typedValue.data);

            itemView.getContext().getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant, typedValue, true);
            tvTaskDateTime.setTextColor(typedValue.data);
            tvTaskDateTime.setAlpha(1.0f);
            
            taskCard.setRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16, itemView.getResources().getDisplayMetrics()));
            taskCard.setCardElevation(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, itemView.getResources().getDisplayMetrics()));

            // Diseño Moderno para Urgentes (Solo borde, sin franja)
            if (task.isUrgent() && !task.isDone()) {
                int errorColor = MaterialColors.getColor(itemView, com.google.android.material.R.attr.colorError);
                taskCard.setStrokeColor(ColorStateList.valueOf(errorColor));
                taskCard.setStrokeWidth((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2, itemView.getResources().getDisplayMetrics()));
                if (taskAccentBar != null) taskAccentBar.setVisibility(View.GONE);
            } else {
                itemView.getContext().getTheme().resolveAttribute(com.google.android.material.R.attr.colorOutlineVariant, typedValue, true);
                taskCard.setStrokeColor(ColorStateList.valueOf(typedValue.data));
                taskCard.setStrokeWidth((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, itemView.getResources().getDisplayMetrics()));
                if (taskAccentBar != null) taskAccentBar.setVisibility(View.GONE);
            }

            String timeStr = task.getTime() != null ? task.getTime() : "";
            if (shouldShowDate && task.getDate() != null) {
                tvTaskDateTime.setText(TodayTasksAdapter.formatFullDateTime(itemView.getContext(), task.getDate(), timeStr));
            } else {
                tvTaskDateTime.setText(timeStr);
            }

            cbTask.setOnCheckedChangeListener(null);
            cbTask.setChecked(task.isDone());

            if (task.isDone()) {
                tvTaskName.setPaintFlags(tvTaskName.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                taskCard.setAlpha(0.6f);
            } else {
                tvTaskName.setPaintFlags(tvTaskName.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                taskCard.setAlpha(1.0f);
            }

            itemView.setOnClickListener(v -> listener.onTaskClick(task));
            cbTask.setOnClickListener(v -> listener.onTaskCheck(task));
        }
    }

    public static class EventViewHolder extends RecyclerView.ViewHolder {
        View lineTop, lineBottom, timelineDot, accentBar;
        MaterialCardView cardEvent;
        TextView tvTitle, tvTime, tvLocation;
        ImageView ivIcon;

        public EventViewHolder(@NonNull View itemView) {
            super(itemView);
            lineTop = itemView.findViewById(R.id.timelineLineTop);
            lineBottom = itemView.findViewById(R.id.timelineLineBottom);
            timelineDot = itemView.findViewById(R.id.timelineDot);
            cardEvent = itemView.findViewById(R.id.cardEventTimeline);
            accentBar = itemView.findViewById(R.id.eventAccentBar);
            tvTitle = itemView.findViewById(R.id.tvEventTitle);
            tvTime = itemView.findViewById(R.id.tvEventTime);
            tvLocation = itemView.findViewById(R.id.tvEventLocation);
            ivIcon = itemView.findViewById(R.id.ivEventIcon);
        }

        public void bind(final Reminder event, final boolean shouldShowDate, final OnTaskInteractionListener listener) {
            tvTitle.setText(event.getTitle());
            
            String date = event.getDate() != null ? event.getDate() : "";
            boolean isMultiDay = event.getEndDate() != null && !event.getEndDate().isEmpty() && !event.getEndDate().equals(event.getDate());
            boolean isPast = DateUtils.isEventPast(event);
            
            int colorAttr;
            if (event.isDone() || isPast) {
                colorAttr = com.google.android.material.R.attr.colorOutline; // Gris para completados o pasados
            } else {
                colorAttr = isMultiDay ? com.google.android.material.R.attr.colorPrimary : com.google.android.material.R.attr.colorTertiary;
            }
            
            int colorValue = MaterialColors.getColor(itemView, colorAttr);

            accentBar.setBackgroundColor(colorValue);
            cardEvent.setStrokeColor(ColorStateList.valueOf(colorValue));
            cardEvent.setStrokeWidth(isMultiDay ? 4 : 2);
            ivIcon.setColorFilter(colorValue);
            
            if (event.getLocation() != null && !event.getLocation().isEmpty()) {
                tvLocation.setVisibility(View.VISIBLE);
                tvLocation.setText(event.getLocation());
                tvLocation.setTextColor(colorValue);
                androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(tvLocation, ColorStateList.valueOf(colorValue));
            } else {
                tvLocation.setVisibility(View.GONE);
            }

            if (event.isDone() || isPast) {
                tvTitle.setPaintFlags(tvTitle.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                cardEvent.setAlpha(0.6f);
            } else {
                tvTitle.setPaintFlags(tvTitle.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                cardEvent.setAlpha(1.0f);
            }

            String timeStr;
            if (event.isAllDay()) {
                timeStr = itemView.getContext().getString(R.string.all_day_label);
            } else if (event.getStartTime() != null && !event.getStartTime().isEmpty()) {
                timeStr = (event.getEndTime() != null && !event.getEndTime().isEmpty())
                        ? (event.getStartTime() + " - " + event.getEndTime())
                        : event.getStartTime();
            } else {
                timeStr = event.getTime() != null ? event.getTime() : "";
            }

            if (isMultiDay) {
                String dateRange = date + " - " + event.getEndDate();
                tvTime.setText(timeStr.isEmpty() ? dateRange : String.format("%s · %s", dateRange, timeStr));
            } else {
                if (shouldShowDate) {
                    tvTime.setText(TodayTasksAdapter.formatFullDateTime(itemView.getContext(), date, timeStr));
                } else {
                    tvTime.setText(timeStr);
                }
            }

            // En la vista de "Hoy" y otros, ocultamos la línea de tiempo y el punto para uniformidad
            lineTop.setVisibility(View.GONE);
            lineBottom.setVisibility(View.GONE);
            timelineDot.setVisibility(View.GONE);

            // Ajustar alineación para que coincida con las tareas normales
            ConstraintLayout.LayoutParams params = (ConstraintLayout.LayoutParams) cardEvent.getLayoutParams();
            params.setMarginStart((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4, itemView.getResources().getDisplayMetrics()));
            cardEvent.setLayoutParams(params);

            itemView.setOnClickListener(v -> listener.onTaskClick(event));
        }
    }
}

package com.pixelfox.agenda;

import android.content.res.ColorStateList;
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

import java.util.List;

public class TaskAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public static final int TYPE_TASK = 0;
    public static final int TYPE_EVENT_TIMELINE = 1;
    public static final int TYPE_HEADER = 2;

    public interface OnItemClickListener {
        void onItemClick(Reminder reminder);
    }

    public interface OnTaskCompletedListener {
        void onTaskCompleted(Reminder reminder);
    }

    private final List<Object> items; // Cambiado a Object para soportar headers
    private final OnItemClickListener listener;
    private final OnTaskCompletedListener completedListener;
    private boolean isBriefingMode = false;

    public TaskAdapter(List<Object> items, OnItemClickListener listener, OnTaskCompletedListener completedListener) {
        this.items = items;
        this.listener = listener;
        this.completedListener = completedListener;
    }

    public void setBriefingMode(boolean briefingMode) {
        this.isBriefingMode = briefingMode;
    }

    @Override
    public int getItemViewType(int position) {
        Object item = items.get(position);
        if (item instanceof String) {
            return TYPE_HEADER;
        }
        Reminder task = (Reminder) item;
        // Unificamos: Cualquier evento usa siempre el diseño de línea del tiempo/moderno
        if (Reminder.CATEGORY_EVENT.equals(task.getCategory())) {
            return TYPE_EVENT_TIMELINE;
        }
        return TYPE_TASK;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            View view = inflater.inflate(R.layout.item_timeline_header, parent, false);
            return new HeaderViewHolder(view);
        } else if (viewType == TYPE_EVENT_TIMELINE) {
            View view = inflater.inflate(R.layout.item_event_timeline, parent, false);
            return new EventTimelineViewHolder(view);
        }
        View view = inflater.inflate(R.layout.list_item_task, parent, false);
        return new TaskViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = items.get(position);
        if (holder instanceof HeaderViewHolder) {
            ((HeaderViewHolder) holder).bind((String) item);
        } else if (holder instanceof EventTimelineViewHolder) {
            // Líneas de conexión solo si estamos en modo Briefing (Cronológico en Eventos)
            boolean hasAbove = isBriefingMode && position > 0 && getItemViewType(position - 1) == TYPE_EVENT_TIMELINE;
            boolean hasBelow = isBriefingMode && position < items.size() - 1 && getItemViewType(position + 1) == TYPE_EVENT_TIMELINE;
            ((EventTimelineViewHolder) holder).bind((Reminder) item, hasAbove, hasBelow, isBriefingMode, listener);
        } else if (holder instanceof TaskViewHolder) {
            ((TaskViewHolder) holder).bind((Reminder) item, listener, completedListener);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        TextView tvHeader;
        public HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            tvHeader = itemView.findViewById(R.id.tvTimelineHeader);
        }
        public void bind(String title) {
            tvHeader.setText(title);
        }
    }

    static class TaskViewHolder extends RecyclerView.ViewHolder {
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

        public void bind(final Reminder task, final OnItemClickListener listener, final OnTaskCompletedListener completedListener) {
            tvTaskName.setText(task.getTitle());

            String date = task.getDate() != null ? task.getDate() : "";
            String repetitionInfo = (task.getRepetition() != null && !Reminder.REPEAT_NEVER.equals(task.getRepetition()) && !task.getRepetition().isEmpty())
                                    ? " (" + StorageHelper.getLocalizedRepetition(itemView.getContext(), task.getRepetition()) + ")" : "";

            // Este ViewHolder ahora solo maneja Tareas, Notas, Proyectos, etc.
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

            tvTaskDateTime.setText(String.format("%s %s%s", date, task.getTime() != null ? task.getTime() : "", repetitionInfo));

            cbTask.setChecked(task.isDone());
            if (task.isDone()) {
                tvTaskName.setPaintFlags(tvTaskName.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                taskCard.setAlpha(0.6f);
            } else {
                tvTaskName.setPaintFlags(tvTaskName.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                taskCard.setAlpha(1.0f);
            }

            itemView.setOnClickListener(v -> listener.onItemClick(task));
            cbTask.setOnClickListener(v -> completedListener.onTaskCompleted(task));
        }
    }

    static class EventTimelineViewHolder extends RecyclerView.ViewHolder {
        View lineTop, lineBottom, timelineDot, accentBar;
        MaterialCardView cardEvent;
        TextView tvTitle, tvTime, tvLocation;
        ImageView ivIcon;

        public EventTimelineViewHolder(@NonNull View itemView) {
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

        public void bind(Reminder event, boolean hasAbove, boolean hasBelow, boolean showTimelineDot, OnItemClickListener listener) {
            tvTitle.setText(event.getTitle());
            
            String date = event.getDate() != null ? event.getDate() : "";
            boolean isMultiDay = event.getEndDate() != null && !event.getEndDate().isEmpty() && !event.getEndDate().equals(event.getDate());
            boolean isPast = DateUtils.isEventPast(event);
            
            // Colores base
            int colorAttr;
            if (event.isDone() || isPast) {
                colorAttr = com.google.android.material.R.attr.colorOutline; // Gris para completados o pasados
            } else {
                colorAttr = isMultiDay ? com.google.android.material.R.attr.colorPrimary : com.google.android.material.R.attr.colorTertiary;
            }
            
            int colorValue = MaterialColors.getColor(itemView, colorAttr);

            // Estilo neutro con acento de color
            accentBar.setBackgroundColor(colorValue);
            timelineDot.setBackgroundTintList(ColorStateList.valueOf(colorValue));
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
            
            // Texto del título y tiempo
            int onSurface = MaterialColors.getColor(itemView, com.google.android.material.R.attr.colorOnSurface);
            int onSurfaceVariant = MaterialColors.getColor(itemView, com.google.android.material.R.attr.colorOnSurfaceVariant);
            
            tvTitle.setTextColor(onSurface);
            tvTime.setTextColor(onSurfaceVariant);

            if (event.isDone() || isPast) {
                tvTitle.setPaintFlags(tvTitle.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                cardEvent.setAlpha(0.6f);
            } else {
                tvTitle.setPaintFlags(tvTitle.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                cardEvent.setAlpha(1.0f);
            }

            String dateLabel = isMultiDay ? (date + " - " + event.getEndDate()) : date;
            if (event.isAllDay()) {
                tvTime.setText(String.format("%s (%s)", dateLabel, itemView.getContext().getString(R.string.all_day_label)));
            } else {
                String start = event.getStartTime();
                String end = event.getEndTime();
                if (start != null && !start.isEmpty() && end != null && !end.isEmpty()) {
                    tvTime.setText(String.format("%s, %s - %s", dateLabel, start, end));
                } else if (start != null && !start.isEmpty()) {
                    tvTime.setText(String.format("%s, %s", dateLabel, start));
                } else if (event.getTime() != null && !event.getTime().isEmpty()) {
                    tvTime.setText(String.format("%s, %s", dateLabel, event.getTime()));
                } else {
                    tvTime.setText(dateLabel);
                }
            }

            // Lógica de conexión de la línea de tiempo
            lineTop.setVisibility(hasAbove ? View.VISIBLE : View.GONE);
            lineBottom.setVisibility(hasBelow ? View.VISIBLE : View.GONE);
            timelineDot.setVisibility(showTimelineDot ? View.VISIBLE : View.GONE);
            
            // Ajustar alineación si no hay línea del tiempo para que sea uniforme con las tareas
            ConstraintLayout.LayoutParams params = (ConstraintLayout.LayoutParams) cardEvent.getLayoutParams();
            if (showTimelineDot) {
                params.setMarginStart((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24, itemView.getResources().getDisplayMetrics()));
            } else {
                // Alineación con el checkbox de las tareas normales (aprox 4dp extra de margen)
                params.setMarginStart((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4, itemView.getResources().getDisplayMetrics()));
            }
            cardEvent.setLayoutParams(params);

            itemView.setOnClickListener(v -> listener.onItemClick(event));
        }
    }
}

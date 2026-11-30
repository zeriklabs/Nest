package com.pixelfox.agenda;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class CalendarAdapter extends RecyclerView.Adapter<CalendarAdapter.CalendarViewHolder> {

    private final Context context;
    private final List<CalendarDay> days;
    private final float density;
    private Calendar selectedDate;
    private final int todayYear;
    private final int todayDayOfYear;

    private final int primaryColor;
    private final int onPrimaryColor;
    private final int errorColor;
    private final int outlineColor;
    private final int defaultTextColor;
    private final int outOfMonthTextColor;
    private final int sundayColor;

    private final GradientDrawable todayBg;
    private final Drawable selectionBg;
    private final GradientDrawable dotUrgentBg;
    private final GradientDrawable dotPrimaryBg;
    private final GradientDrawable dotCompletedBg;

    public interface OnDayClickListener {
        void onDayClick(int position, Calendar date);
    }

    private final OnDayClickListener clickListener;

    public CalendarAdapter(Context context, List<CalendarDay> days, Calendar selectedDate, OnDayClickListener clickListener) {
        this.context = context;
        this.days = days != null ? new ArrayList<>(days) : new ArrayList<>();
        this.density = context.getResources().getDisplayMetrics().density;
        this.selectedDate = selectedDate;
        this.clickListener = clickListener;

        Calendar today = Calendar.getInstance();
        this.todayYear = today.get(Calendar.YEAR);
        this.todayDayOfYear = today.get(Calendar.DAY_OF_YEAR);

        this.primaryColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        this.onPrimaryColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
        this.errorColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorError, Color.parseColor("#D32F2F"));
        this.outlineColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutline, Color.GRAY);
        this.defaultTextColor = ContextCompat.getColor(context, R.color.calendar_day_text_color);
        this.outOfMonthTextColor = ColorUtils.setAlphaComponent(defaultTextColor, 95);
        this.sundayColor = errorColor;

        this.todayBg = new GradientDrawable();
        this.todayBg.setShape(GradientDrawable.OVAL);
        this.todayBg.setColor(primaryColor);

        GradientDrawable selectionShape = new GradientDrawable();
        selectionShape.setColor(ColorUtils.setAlphaComponent(primaryColor, 26));
        selectionShape.setStroke(Math.max(1, Math.round(1.5f * density)), primaryColor);
        selectionShape.setCornerRadius(10 * density);
        int inset = Math.round(1 * density);
        this.selectionBg = new InsetDrawable(selectionShape, inset, inset, inset, inset);

        this.dotUrgentBg = createDotDrawable(errorColor);
        this.dotPrimaryBg = createDotDrawable(primaryColor);
        this.dotCompletedBg = createDotDrawable(outlineColor);
    }

    private GradientDrawable createDotDrawable(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    public void setSelectedDate(Calendar date) {
        this.selectedDate = date;
        notifyDataSetChanged();
    }

    public void updateDays(List<CalendarDay> newDays, Calendar newSelectedDate) {
        this.days.clear();
        if (newDays != null) {
            this.days.addAll(newDays);
        }
        this.selectedDate = newSelectedDate;
        notifyDataSetChanged();
    }

    @Nullable
    public CalendarDay getDay(int position) {
        if (position < 0 || position >= days.size()) return null;
        return days.get(position);
    }

    private boolean isSameDay(Calendar cal1, Calendar cal2) {
        if (cal1 == null || cal2 == null) return false;
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
               cal1.get(Calendar.MONTH) == cal2.get(Calendar.MONTH) &&
               cal1.get(Calendar.DAY_OF_MONTH) == cal2.get(Calendar.DAY_OF_MONTH);
    }

    @NonNull
    @Override
    public CalendarViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_calendar_day, parent, false);
        return new CalendarViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CalendarViewHolder holder, int position) {
        CalendarDay calendarDay = days.get(position);
        holder.bind(calendarDay);
        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) clickListener.onDayClick(position, calendarDay.getDate());
        });
    }

    @Override
    public int getItemCount() {
        return days.size();
    }

    class CalendarViewHolder extends RecyclerView.ViewHolder {
        TextView dayTextView;
        TextView tvExtraCount;
        LinearLayout layoutTaskDots;
        View dotPrimary;
        View dotSecondary;

        CalendarViewHolder(@NonNull View itemView) {
            super(itemView);
            dayTextView = itemView.findViewById(R.id.tvDay);
            tvExtraCount = itemView.findViewById(R.id.tvExtraCount);
            layoutTaskDots = itemView.findViewById(R.id.layoutTaskDots);
            dotPrimary = itemView.findViewById(R.id.dotPrimary);
            dotSecondary = itemView.findViewById(R.id.dotSecondary);
        }

        void bind(CalendarDay calendarDay) {
            itemView.setBackgroundResource(R.drawable.calendar_day_background);
            itemView.setAlpha(1.0f);
            tvExtraCount.setVisibility(View.GONE);
            layoutTaskDots.setVisibility(View.GONE);
            dotPrimary.setVisibility(View.GONE);
            dotSecondary.setVisibility(View.GONE);

            if (calendarDay.getDate() == null) {
                dayTextView.setText("");
                dayTextView.setBackground(null);
                return;
            }

            dayTextView.setText(String.valueOf(calendarDay.getDate().get(Calendar.DAY_OF_MONTH)));

            // 1. Resaltado de Hoy
            boolean isToday = calendarDay.getDate().get(Calendar.YEAR) == todayYear
                    && calendarDay.getDate().get(Calendar.DAY_OF_YEAR) == todayDayOfYear;

            if (isToday && calendarDay.isCurrentMonth()) {
                dayTextView.setBackground(todayBg);
                dayTextView.setTextColor(onPrimaryColor);
            } else {
                dayTextView.setBackground(null);
                if (!calendarDay.isCurrentMonth()) {
                    dayTextView.setTextColor(outOfMonthTextColor);
                } else {
                    boolean isSunday = calendarDay.getDate().get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY;
                    dayTextView.setTextColor(isSunday ? sundayColor : defaultTextColor);
                }
            }

            // 2. Resaltado de Selección
            if (calendarDay.isCurrentMonth() && isSameDay(calendarDay.getDate(), selectedDate)) {
                itemView.setBackground(selectionBg);
            }

            // 3. Indicadores complementarios (las barras de eventos se dibujan con CalendarEventSpanDecoration)
            float indicatorAlpha = calendarDay.isCurrentMonth() ? 1.0f : 0.45f;
            int overflow = calendarDay.getOverflowEventsCount();
            boolean hasTaskIndicator = calendarDay.getNonEventCount() > 0;

            if (overflow > 0) {
                // Hay 3+ eventos en este día: mostramos "+N" limpio en la esquina superior derecha
                int badgeCount = overflow + (hasTaskIndicator ? calendarDay.getNonEventCount() : 0);
                tvExtraCount.setText(context.getString(R.string.extra_items_count, badgeCount));
                tvExtraCount.setAlpha(indicatorAlpha);
                tvExtraCount.setVisibility(View.VISIBLE);
                return;
            }

            if (hasTaskIndicator) {
                layoutTaskDots.setVisibility(View.VISIBLE);
                layoutTaskDots.setAlpha(indicatorAlpha);

                boolean hasEvent = calendarDay.hasEvent();
                int dotSizePx = Math.round((hasEvent ? 5f : 7f) * density);
                int dotGapPx = Math.round((hasEvent ? 2f : 3f) * density);

                FrameLayout.LayoutParams containerParams = (FrameLayout.LayoutParams) layoutTaskDots.getLayoutParams();
                if (hasEvent) {
                    // Con barras de eventos abajo, los puntos de tareas van discretos arriba a la derecha
                    containerParams.gravity = Gravity.TOP | Gravity.END;
                    containerParams.topMargin = Math.round(10f * density);
                    containerParams.setMarginEnd(Math.round(4f * density));
                    containerParams.bottomMargin = 0;
                } else {
                    // Sin eventos en el día, los puntos de tareas van centrados en el área inferior
                    containerParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                    containerParams.topMargin = 0;
                    containerParams.setMarginEnd(0);
                    containerParams.bottomMargin = Math.round(14f * density);
                }
                layoutTaskDots.setLayoutParams(containerParams);

                if (calendarDay.hasCompletedTasksOnly()) {
                    showDot(dotPrimary, dotCompletedBg, dotSizePx, 0);
                } else if (calendarDay.hasUrgentOrExamTask()) {
                    showDot(dotPrimary, dotUrgentBg, dotSizePx, 0);
                    if (calendarDay.getNonEventCount() > 1) {
                        showDot(dotSecondary, dotPrimaryBg, dotSizePx, dotGapPx);
                    }
                } else if (calendarDay.hasPendingTasks()) {
                    showDot(dotPrimary, dotPrimaryBg, dotSizePx, 0);
                    if (calendarDay.getNonEventCount() > 1) {
                        showDot(dotSecondary, dotPrimaryBg, dotSizePx, dotGapPx);
                    }
                }
            }
        }

        private void showDot(View dotView, Drawable background, int sizePx, int marginStartPx) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) dotView.getLayoutParams();
            lp.width = sizePx;
            lp.height = sizePx;
            lp.setMarginStart(marginStartPx);
            dotView.setLayoutParams(lp);
            dotView.setBackground(background);
            dotView.setVisibility(View.VISIBLE);
        }
    }
}

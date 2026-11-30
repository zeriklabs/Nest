package com.pixelfox.agenda;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.Arrays;
import java.util.List;

public class CalendarHeaderAdapter extends BaseAdapter {

    private final Context context;
    private final List<String> daysOfWeek;

    public CalendarHeaderAdapter(Context context) {
        this.context = context;
        this.daysOfWeek = Arrays.asList(context.getResources().getStringArray(R.array.days_of_week_short));
    }

    @Override
    public int getCount() {
        return daysOfWeek.size();
    }

    @Override
    public Object getItem(int position) {
        return daysOfWeek.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            LayoutInflater inflater = LayoutInflater.from(context);
            view = inflater.inflate(R.layout.item_calendar_day_header, parent, false);
        }

        TextView dayHeader = view.findViewById(R.id.tvDayHeader);
        dayHeader.setText(daysOfWeek.get(position));

        // Resaltar el domingo en el encabezado (índice 0 en el array short que empieza con Dom)
        if (position == 0) {
            int sundayColor = com.google.android.material.color.MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorError,
                    Color.parseColor("#E53935")
            );
            dayHeader.setTextColor(sundayColor);
        } else {
            // Restaurar color por defecto si es necesario (asumiendo colorOnSurface o similar)
            dayHeader.setTextColor(ContextCompat.getColor(context, R.color.calendar_day_text_color));
        }

        return view;
    }
}

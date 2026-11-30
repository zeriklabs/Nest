package com.pixelfox.agenda;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.core.graphics.drawable.DrawableCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CalendarSelectorAdapter extends BaseAdapter {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ITEM = 1;

    private final Context context;
    private final List<Object> items;
    private final long selectedId;

    public CalendarSelectorAdapter(Context context, List<CalendarSyncHelper.CalendarInfo> calendars, long selectedId) {
        this.context = context;
        this.selectedId = selectedId;
        this.items = groupCalendars(calendars);
    }

    private List<Object> groupCalendars(List<CalendarSyncHelper.CalendarInfo> calendars) {
        Map<String, List<CalendarSyncHelper.CalendarInfo>> grouped = new HashMap<>();
        for (CalendarSyncHelper.CalendarInfo cal : calendars) {
            String account = cal.accountName != null ? cal.accountName : "Local / Otros";
            if (!grouped.containsKey(account)) {
                grouped.put(account, new ArrayList<>());
            }
            List<CalendarSyncHelper.CalendarInfo> list = grouped.get(account);
            if (list != null) {
                list.add(cal);
            }
        }

        List<String> accounts = new ArrayList<>(grouped.keySet());
        Collections.sort(accounts);

        List<Object> result = new ArrayList<>();
        for (String account : accounts) {
            result.add(account); // Header
            List<CalendarSyncHelper.CalendarInfo> cals = grouped.get(account);
            if (cals != null) {
                result.addAll(cals); // Items
            }
        }
        return result;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position) instanceof String ? TYPE_HEADER : TYPE_ITEM;
    }

    @Override
    public boolean isEnabled(int position) {
        return getItemViewType(position) == TYPE_ITEM;
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public Object getItem(int position) {
        return items.get(position);
    }

    public CalendarSyncHelper.CalendarInfo getCalendarInfo(int position) {
        Object item = items.get(position);
        if (item instanceof CalendarSyncHelper.CalendarInfo) {
            return (CalendarSyncHelper.CalendarInfo) item;
        }
        return null;
    }

    @Override
    public long getItemId(int position) {
        Object item = items.get(position);
        if (item instanceof CalendarSyncHelper.CalendarInfo) {
            return ((CalendarSyncHelper.CalendarInfo) item).id;
        }
        return -1;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        int type = getItemViewType(position);
        
        if (type == TYPE_HEADER) {
            if (convertView == null) {
                convertView = LayoutInflater.from(context).inflate(R.layout.item_calendar_account_header, parent, false);
            }
            TextView tvAccount = convertView.findViewById(R.id.tv_account_name);
            tvAccount.setText((String) items.get(position));
        } else {
            if (convertView == null) {
                convertView = LayoutInflater.from(context).inflate(R.layout.item_calendar_selector, parent, false);
            }

            CalendarSyncHelper.CalendarInfo item = (CalendarSyncHelper.CalendarInfo) items.get(position);
            
            View viewColor = convertView.findViewById(R.id.view_calendar_color);
            TextView tvName = convertView.findViewById(R.id.tv_calendar_name);
            TextView tvAccount = convertView.findViewById(R.id.tv_calendar_account);
            RadioButton radioButton = convertView.findViewById(R.id.radio_selected);

            tvName.setText(item.name);
            tvAccount.setVisibility(View.GONE);
            
            Drawable background = viewColor.getBackground();
            if (background != null) {
                Drawable wrappedDrawable = DrawableCompat.wrap(background.mutate());
                DrawableCompat.setTint(wrappedDrawable, item.color);
            }
            
            radioButton.setChecked(item.id == selectedId);
        }

        return convertView;
    }
}

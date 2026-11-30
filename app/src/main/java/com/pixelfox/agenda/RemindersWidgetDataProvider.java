package com.pixelfox.agenda;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import com.pixelfox.agenda.utils.DateUtils;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class RemindersWidgetDataProvider implements RemoteViewsService.RemoteViewsFactory {

    private final Context mContext;
    private final List<WidgetListItem> mWidgetItems = new ArrayList<>();

    public static class WidgetListItem {
        boolean isHeader;
        String headerTitle;
        Reminder reminder;
        String dateTag;

        static WidgetListItem createHeader(String title) {
            WidgetListItem item = new WidgetListItem();
            item.isHeader = true;
            item.headerTitle = title;
            return item;
        }

        static WidgetListItem createReminder(Reminder reminder, String dateTag) {
            WidgetListItem item = new WidgetListItem();
            item.isHeader = false;
            item.reminder = reminder;
            item.dateTag = dateTag;
            return item;
        }
    }

    public RemindersWidgetDataProvider(Context context, Intent intent) {
        mContext = context;
    }

    @Override
    public void onCreate() {
    }

    @Override
    public void onDataSetChanged() {
        mWidgetItems.clear();
        List<Reminder> allReminders = StorageHelper.loadTasks(mContext);

        if (allReminders == null || allReminders.isEmpty()) {
            return;
        }

        Calendar todayCal = Calendar.getInstance();
        todayCal.set(Calendar.HOUR_OF_DAY, 0);
        todayCal.set(Calendar.MINUTE, 0);
        todayCal.set(Calendar.SECOND, 0);
        todayCal.set(Calendar.MILLISECOND, 0);

        Calendar tomorrowCal = (Calendar) todayCal.clone();
        tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);

        Date today = todayCal.getTime();
        Date now = new Date();

        // 1. Filtrar recordatorios activos (no completados y eventos no pasados)
        List<Reminder> activeReminders = allReminders.stream().filter(r -> {
            if (r.isDone()) return false;

            boolean isEvent = Reminder.CATEGORY_EVENT.equals(r.getCategory());
            if (!isEvent) return true;

            String dateToCheck = (r.getEndDate() != null && !r.getEndDate().isEmpty()) ? r.getEndDate() : r.getDate();
            boolean isPastResult = false;
            if (r.isAllDay()) {
                Date eventEndDate = DateUtils.parseFlexibleDate(dateToCheck);
                if (eventEndDate != null && eventEndDate.before(today)) isPastResult = true;
            } else {
                String time = (r.getEndTime() != null && !r.getEndTime().isEmpty()) ? r.getEndTime() : (r.getTime() != null ? r.getTime() : "23:59");
                Date fullEndDate = DateUtils.parseFullDateTime(dateToCheck, time);
                if (fullEndDate != null && fullEndDate.before(now)) isPastResult = true;
            }
            return !isPastResult;
        }).collect(Collectors.toList());

        // 2. Separar en Hoy y Más Adelante
        List<Reminder> todayList = new ArrayList<>();
        List<Reminder> laterList = new ArrayList<>();
        java.util.Set<String> completedOccurrences =
                com.pixelfox.agenda.utils.RecurringReminderHelper.buildCompletedOccurrenceKeys(allReminders);

        for (Reminder r : activeReminders) {
            Date rDate = DateUtils.parseFlexibleDate(r.getDate());
            boolean isTodayOccurrence = DateUtils.isReminderOnDay(r, todayCal)
                    && !com.pixelfox.agenda.utils.RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, todayCal);
            boolean isOverdueNonRecurring = !com.pixelfox.agenda.utils.RecurringReminderHelper.isRecurring(r)
                    && rDate != null && !rDate.after(today);
            if (isTodayOccurrence || isOverdueNonRecurring) {
                todayList.add(r);
            } else {
                laterList.add(r);
            }
        }

        // 3. Ordenar lista de Hoy (por hora)
        Collections.sort(todayList, (a, b) -> {
            String timeA = a.getTime() != null ? a.getTime() : "23:59";
            String timeB = b.getTime() != null ? b.getTime() : "23:59";
            return timeA.compareTo(timeB);
        });

        // 4. Ordenar lista de Más Adelante (por fecha y hora)
        Collections.sort(laterList, (a, b) -> {
            Date dateA = DateUtils.parseFlexibleDate(a.getDate());
            Date dateB = DateUtils.parseFlexibleDate(b.getDate());
            if (dateA != null && dateB != null && !dateA.equals(dateB)) {
                return dateA.compareTo(dateB);
            }
            String timeA = a.getTime() != null ? a.getTime() : "23:59";
            String timeB = b.getTime() != null ? b.getTime() : "23:59";
            return timeA.compareTo(timeB);
        });

        SimpleDateFormat dateFormat = new SimpleDateFormat("d MMM", Locale.getDefault());

        // 5. Construir lista final con encabezados
        if (!todayList.isEmpty()) {
            mWidgetItems.add(WidgetListItem.createHeader("HOY"));
            for (Reminder r : todayList) {
                String timeTag = (r.getTime() != null && !r.getTime().isEmpty()) ? "Hoy • " + r.getTime() : "Hoy";
                mWidgetItems.add(WidgetListItem.createReminder(r, timeTag));
            }
        }

        if (!laterList.isEmpty()) {
            mWidgetItems.add(WidgetListItem.createHeader("MÁS ADELANTE"));
            for (Reminder r : laterList) {
                String dateTag;
                if (DateUtils.isReminderOnDay(r, tomorrowCal)) {
                    dateTag = (r.getTime() != null && !r.getTime().isEmpty()) ? "Mañana • " + r.getTime() : "Mañana";
                } else {
                    Date d = DateUtils.parseFlexibleDate(r.getDate());
                    String formattedDate = (d != null) ? dateFormat.format(d) : r.getDate();
                    dateTag = (r.getTime() != null && !r.getTime().isEmpty()) ? formattedDate + " • " + r.getTime() : formattedDate;
                }
                mWidgetItems.add(WidgetListItem.createReminder(r, dateTag));
            }
        }
    }

    @Override
    public void onDestroy() {
        mWidgetItems.clear();
    }

    @Override
    public int getCount() {
        return mWidgetItems.size();
    }

    @Override
    public RemoteViews getViewAt(int position) {
        if (position >= mWidgetItems.size()) return null;

        WidgetListItem item = mWidgetItems.get(position);

        if (item.isHeader) {
            RemoteViews headerViews = new RemoteViews(mContext.getPackageName(), R.layout.widget_reminder_section_header);
            headerViews.setTextViewText(R.id.widget_section_title, item.headerTitle);
            return headerViews;
        }

        Reminder reminder = item.reminder;
        RemoteViews views = new RemoteViews(mContext.getPackageName(), R.layout.widget_reminder_item);

        views.setTextViewText(R.id.widget_reminder_title, reminder.getTitle());
        views.setTextViewText(R.id.widget_reminder_date_tag, item.dateTag != null ? item.dateTag : "");

        String cat = reminder.getCategory();
        if (cat == null || cat.isEmpty()) cat = "Recordatorio";
        String localizedCategory = StorageHelper.getLocalizedCategory(mContext, cat);
        views.setTextViewText(R.id.widget_reminder_category, localizedCategory);

        boolean isEvent = Reminder.CATEGORY_EVENT.equals(reminder.getCategory());
        if (isEvent) {
            views.setViewVisibility(R.id.widget_reminder_check_container, View.GONE);
        } else {
            views.setViewVisibility(R.id.widget_reminder_check_container, View.VISIBLE);
            views.setViewVisibility(R.id.widget_reminder_check, View.GONE);

            Intent fillInIntent = new Intent();
            fillInIntent.putExtra("reminder_id", reminder.getId());
            fillInIntent.putExtra("action", "complete");
            views.setOnClickFillInIntent(R.id.widget_reminder_check_container, fillInIntent);
        }

        Intent detailIntent = new Intent();
        detailIntent.putExtra("reminder_id", reminder.getId());
        detailIntent.putExtra("action", "open");
        views.setOnClickFillInIntent(R.id.widget_reminder_title, detailIntent);

        return views;
    }

    @Override
    public RemoteViews getLoadingView() {
        return null;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public boolean hasStableIds() {
        return false;
    }
}

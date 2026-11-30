package com.pixelfox.agenda;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.List;

public class WidgetDataProvider implements RemoteViewsService.RemoteViewsFactory {

    private Context mContext;
    private List<SessionEntry> mSessions = new ArrayList<>();

    private static class SessionEntry {
        ClassItem subject;
        ClassItem.ScheduleSession session;
        SessionEntry(ClassItem subject, ClassItem.ScheduleSession session) {
            this.subject = subject;
            this.session = session;
        }
    }

    public WidgetDataProvider(Context context, Intent intent) {
        mContext = context;
    }

    @Override
    public void onCreate() {
        // No-op
    }

    @Override
    public void onDataSetChanged() {
        final List<ClassItem> allSubjects = StorageHelper.loadClasses(mContext);
        List<SessionEntry> flattened = new ArrayList<>();
        if (allSubjects != null) {
            for (ClassItem s : allSubjects) {
                for (ClassItem.ScheduleSession sess : s.getSchedules()) {
                    flattened.add(new SessionEntry(s, sess));
                }
            }
        }
        
        synchronized (this) {
            mSessions = flattened;
        }
    }

    @Override
    public void onDestroy() {
        synchronized (this) {
            mSessions.clear();
        }
    }

    @Override
    public int getCount() {
        synchronized (this) {
            return mSessions.size();
        }
    }

    @Override
    public RemoteViews getViewAt(int position) {
        SessionEntry entry;
        synchronized (this) {
            if (position >= mSessions.size()) {
                return null;
            }
            entry = mSessions.get(position);
        }

        RemoteViews views = new RemoteViews(mContext.getPackageName(), R.layout.widget_schedule_item);

        views.setTextViewText(R.id.widget_schedule_subject, entry.subject.getSubject());
        
        String details = String.format("%s, %s - %s, %s",
                StorageHelper.getLocalizedDayName(mContext, entry.session.getDay()),
                entry.session.getStartTime(),
                entry.session.getEndTime(),
                entry.session.getClassroom());
        views.setTextViewText(R.id.widget_schedule_details, details);

        final Intent fillInIntent = new Intent();
        views.setOnClickFillInIntent(R.id.widget_item_layout, fillInIntent);

        return views;
    }

    @Override
    public RemoteViews getLoadingView() {
        return null;
    }

    @Override
    public int getViewTypeCount() {
        return 1;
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

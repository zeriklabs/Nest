package com.pixelfox.agenda;

import android.content.Intent;
import android.widget.RemoteViewsService;

public class RemindersWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new RemindersWidgetDataProvider(this.getApplicationContext(), intent);
    }
}

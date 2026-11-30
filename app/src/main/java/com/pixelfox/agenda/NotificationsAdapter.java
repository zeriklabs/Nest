package com.pixelfox.agenda;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

public class NotificationsAdapter extends RecyclerView.Adapter<NotificationsAdapter.ViewHolder> {

    private List<AppNotification> list;
    private final OnNotificationClickListener listener;

    public interface OnNotificationClickListener {
        void onNotificationClick(AppNotification notification);
    }

    public NotificationsAdapter(List<AppNotification> list, OnNotificationClickListener listener) {
        this.list = list != null ? list : new ArrayList<>();
        this.listener = listener;
    }

    public void updateList(List<AppNotification> newList) {
        this.list = newList != null ? newList : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_notification, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AppNotification notification = list.get(position);
        holder.tvTitle.setText(notification.getTitle());
        holder.tvMessage.setText(notification.getMessage());
        
        CharSequence timeAgo = DateUtils.getRelativeTimeSpanString(
                notification.getTimestamp(),
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS);
        holder.tvTime.setText(timeAgo);

        holder.viewUnread.setVisibility(notification.isRead() ? View.GONE : View.VISIBLE);

        applyNotificationTheme(holder, notification);

        holder.itemView.setOnClickListener(v -> listener.onNotificationClick(notification));
    }

    private void applyNotificationTheme(ViewHolder holder, AppNotification notification) {
        int iconRes = R.drawable.ic_bell;
        @ColorInt int iconColor;
        @ColorInt int bgColor;

        // Intentar obtener colores de Material 3 (Container y OnContainer)
        int m3BgAttr = com.google.android.material.R.attr.colorSecondaryContainer;
        int m3IconAttr = com.google.android.material.R.attr.colorOnSecondaryContainer;

        switch (notification.getType()) {
            case GROUP_POST:
                iconRes = R.drawable.ic_groups;
                iconColor = Color.parseColor("#3F51B5"); // Indigo
                bgColor = Color.parseColor("#E8EAF6");
                m3BgAttr = com.google.android.material.R.attr.colorPrimaryContainer;
                m3IconAttr = com.google.android.material.R.attr.colorOnPrimaryContainer;
                break;
            case BAN_STATUS:
                iconRes = R.drawable.ic_lock;
                iconColor = Color.parseColor("#F44336"); // Rojo
                bgColor = Color.parseColor("#FFEBEE");
                m3BgAttr = com.google.android.material.R.attr.colorErrorContainer;
                m3IconAttr = com.google.android.material.R.attr.colorOnErrorContainer;
                break;
            case APP_UPDATE:
                iconRes = R.drawable.ic_update;
                iconColor = Color.parseColor("#2196F3"); // Azul
                bgColor = Color.parseColor("#E3F2FD");
                m3BgAttr = com.google.android.material.R.attr.colorTertiaryContainer;
                m3IconAttr = com.google.android.material.R.attr.colorOnTertiaryContainer;
                break;
            case SYSTEM:
                iconRes = R.drawable.ic_check_circle;
                iconColor = Color.parseColor("#4CAF50"); // Verde
                bgColor = Color.parseColor("#E8F5E9");
                break;
            default:
                iconColor = Color.GRAY;
                bgColor = Color.parseColor("#F5F5F5");
                break;
        }

        // Si Material 3 está disponible y el atributo existe en el tema, sobrescribir
        iconColor = MaterialColors.getColor(holder.ivIcon, m3IconAttr, iconColor);
        bgColor = MaterialColors.getColor(holder.ivIcon, m3BgAttr, bgColor);

        holder.ivIcon.setImageResource(iconRes);
        holder.ivIcon.setImageTintList(ColorStateList.valueOf(iconColor));
        holder.ivIcon.setBackgroundTintList(ColorStateList.valueOf(bgColor));
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivIcon;
        TextView tvTitle, tvMessage, tvTime;
        View viewUnread;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivIcon = itemView.findViewById(R.id.ivNotificationIcon);
            tvTitle = itemView.findViewById(R.id.tvNotificationTitle);
            tvMessage = itemView.findViewById(R.id.tvNotificationMessage);
            tvTime = itemView.findViewById(R.id.tvNotificationTime);
            viewUnread = itemView.findViewById(R.id.viewUnreadIndicator);
        }
    }
}

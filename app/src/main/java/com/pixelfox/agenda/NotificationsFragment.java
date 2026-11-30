package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import java.io.InputStream;
import java.util.List;
import java.util.Scanner;

public class NotificationsFragment extends Fragment implements NotificationsAdapter.OnNotificationClickListener {

    private List<AppNotification> notificationList;
    private NotificationsAdapter adapter;
    private RecyclerView recyclerView;
    private LinearLayout llEmpty;
    private MaterialButton btnMarkAllRead;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_notifications, container, false);

        MaterialToolbar toolbar = view.findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> requireActivity().onBackPressed());

        recyclerView = view.findViewById(R.id.rvNotifications);
        llEmpty = view.findViewById(R.id.llEmptyNotifications);
        btnMarkAllRead = view.findViewById(R.id.btnMarkAllRead);

        btnMarkAllRead.setOnClickListener(v -> markAllAsRead());

        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));

        // Carga inmediata síncrona para aparecer junto con la pantalla
        loadNotifications();

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadNotifications();
    }

    private void loadNotifications() {
        notificationList = StorageHelper.loadNotifications(requireContext());
        if (notificationList.isEmpty()) {
            llEmpty.setVisibility(View.VISIBLE);
            recyclerView.setVisibility(View.GONE);
            btnMarkAllRead.setVisibility(View.GONE);
        } else {
            llEmpty.setVisibility(View.GONE);
            recyclerView.setVisibility(View.VISIBLE);
            
            boolean hasUnread = false;
            for (AppNotification n : notificationList) {
                if (!n.isRead()) {
                    hasUnread = true;
                    break;
                }
            }
            btnMarkAllRead.setVisibility(hasUnread ? View.VISIBLE : View.GONE);

            if (adapter == null) {
                adapter = new NotificationsAdapter(notificationList, this);
                recyclerView.setAdapter(adapter);
                setupSwipeToDelete();
            } else {
                adapter.updateList(notificationList);
            }
        }
    }

    private void setupSwipeToDelete() {
        ItemTouchHelper.SimpleCallback simpleCallback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getAdapterPosition();
                if (position < 0 || position >= notificationList.size()) return;

                AppNotification deletedNotification = notificationList.get(position);
                final int deletedPosition = position;

                // Registrar ID como eliminado por el usuario para evitar que vuelva a aparecer
                StorageHelper.addDismissedNotificationId(requireContext(), deletedNotification.getId());

                notificationList.remove(position);
                adapter.notifyItemRemoved(position);
                StorageHelper.saveNotifications(requireContext(), notificationList);

                // Si borramos una no leída, actualizamos el Home
                if (!deletedNotification.isRead()) {
                    checkUnreadAndNotifyHome();
                }

                Snackbar.make(recyclerView, R.string.notification_deleted, Snackbar.LENGTH_LONG)
                        .setAction("Deshacer", v -> {
                            StorageHelper.removeDismissedNotificationId(requireContext(), deletedNotification.getId());
                            notificationList.add(deletedPosition, deletedNotification);
                            adapter.notifyItemInserted(deletedPosition);
                            StorageHelper.saveNotifications(requireContext(), notificationList);
                            checkUnreadAndNotifyHome();
                        }).show();

                if (notificationList.isEmpty()) {
                    llEmpty.setVisibility(View.VISIBLE);
                    recyclerView.setVisibility(View.GONE);
                }
            }
        };

        new ItemTouchHelper(simpleCallback).attachToRecyclerView(recyclerView);
    }

    private void checkUnreadAndNotifyHome() {
        Intent intent = new Intent(StorageHelper.ACTION_NOTIFICATION_ADDED);
        intent.setPackage(requireContext().getPackageName());
        requireContext().sendBroadcast(intent);
    }

    private void markAllAsRead() {
        for (AppNotification n : notificationList) {
            n.setRead(true);
        }
        StorageHelper.saveNotifications(requireContext(), notificationList);
        adapter.notifyDataSetChanged();
        btnMarkAllRead.setVisibility(View.GONE);
        
        // Notificar al HomeFragment que ya no hay pendientes
        Intent intent = new Intent(StorageHelper.ACTION_NOTIFICATION_ADDED);
        intent.setPackage(requireContext().getPackageName());
        requireContext().sendBroadcast(intent);
    }

    @Override
    public void onNotificationClick(AppNotification notification) {
        notification.setRead(true);
        StorageHelper.saveNotifications(requireContext(), notificationList);
        adapter.notifyDataSetChanged();

        // Actualizar visibilidad del botón "Marcar todas como leídas"
        boolean hasUnread = false;
        for (AppNotification n : notificationList) {
            if (!n.isRead()) {
                hasUnread = true;
                break;
            }
        }
        btnMarkAllRead.setVisibility(hasUnread ? View.VISIBLE : View.GONE);

        // Notificar a HomeFragment para que actualice la campana inmediatamente
        checkUnreadAndNotifyHome();

        if ("open_whats_new".equals(notification.getExtraData())) {
            showWhatsNewDialog();
        } else if (notification.getType() == AppNotification.Type.GROUP_POST && notification.getExtraData() != null) {
            Intent intent = new Intent(requireContext(), GroupDetailsActivity.class);
            intent.putExtra("groupId", notification.getExtraData());
            startActivity(intent);
        } else if (notification.getType() == AppNotification.Type.BAN_STATUS) {
            requireActivity().onBackPressed();
        } else if (notification.getType() == AppNotification.Type.APP_UPDATE) {
            if (getActivity() instanceof MainMenu) {
                ((MainMenu) getActivity()).startInAppUpdateFlow();
            } else {
                openPlayStore();
            }
        }
    }

    private void showWhatsNewDialog() {
        Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_app_info);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        View layoutMainInfo = dialog.findViewById(R.id.layout_main_info);
        View layoutWhatsNew = dialog.findViewById(R.id.layout_whats_new_view);
        TextView tvNewsText = dialog.findViewById(R.id.tv_news_text);
        View btnCloseWhatsNew = dialog.findViewById(R.id.btn_close_whats_new);
        View btnBackInfo = dialog.findViewById(R.id.btn_back_info);

        if (layoutMainInfo != null) layoutMainInfo.setVisibility(View.GONE);
        if (layoutWhatsNew != null) layoutWhatsNew.setVisibility(View.VISIBLE);
        if (tvNewsText != null) tvNewsText.setText(readRawResource(R.raw.whats_new));

        if (btnCloseWhatsNew != null) btnCloseWhatsNew.setOnClickListener(v -> dialog.dismiss());
        if (btnBackInfo != null) btnBackInfo.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    private String readRawResource(int resId) {
        try (InputStream is = getResources().openRawResource(resId);
             Scanner scanner = new Scanner(is, "UTF-8").useDelimiter("\\A")) {
            return scanner.hasNext() ? scanner.next() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private void openPlayStore() {
        Context context = getContext();
        if (context == null) return;
        String packageName = context.getPackageName();
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + packageName));
            intent.setPackage("com.android.vending");
            startActivity(intent);
        } catch (Exception e) {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + packageName));
            startActivity(intent);
        }
    }
}

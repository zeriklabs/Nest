package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class GroupSettingsActivity extends AppCompatActivity implements GroupMembersAdapter.OnMemberInteractionListener {

    public static final String EXTRA_GROUP = "extra_group";
    private static final String TAG = "GroupSettings";

    private Group currentGroup;
    private FirebaseFirestore db;
    private String currentUserId;
    
    private TextInputEditText etGroupName;
    private TextView tvMemberCount, tvHeaderGroupName;
    private GroupMembersAdapter adapter;
    private List<GroupMembersAdapter.UserDetail> memberDetailsList;
    private List<String> currentAdminIds;
    private MaterialButton btnDeleteOrLeave;
    private boolean isAdmin;
    private FirebaseAnalytics mFirebaseAnalytics;
    private ListenerRegistration groupListener;

    private static final String PREFS_HIDDEN_USERS = "hidden_users_prefs";
    private static final String KEY_HIDDEN_LIST = "hidden_ids";
    private java.util.Set<String> hiddenUserIds;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_group_settings);

        // Cargar usuarios ocultos
        hiddenUserIds = new java.util.HashSet<>(getSharedPreferences(PREFS_HIDDEN_USERS, MODE_PRIVATE)
                .getStringSet(KEY_HIDDEN_LIST, new java.util.HashSet<>()));

        // Modernización: Lectura segura de Serializable según la versión de Android
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            currentGroup = getIntent().getSerializableExtra(EXTRA_GROUP, Group.class);
        } else {
            //noinspection deprecation
            currentGroup = (Group) getIntent().getSerializableExtra(EXTRA_GROUP);
        }

        if (currentGroup == null || currentGroup.getId() == null) {
            Toast.makeText(this, R.string.error_load_group, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        db = FirebaseFirestore.getInstance();
        currentUserId = Objects.requireNonNull(FirebaseAuth.getInstance().getCurrentUser()).getUid();
        isAdmin = currentGroup.isAdmin(currentUserId);

        mFirebaseAnalytics = FirebaseAnalytics.getInstance(this);
        Bundle bundle = new Bundle();
        bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, "Ajustes de Grupo");
        bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, "GroupSettingsActivity");
        mFirebaseAnalytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle);

        memberDetailsList = new ArrayList<>();
        currentAdminIds = new ArrayList<>(currentGroup.getAdminIds());

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvHeaderGroupName = findViewById(R.id.tvHeaderGroupName);
        tvHeaderGroupName.setText(currentGroup.getName());

        etGroupName = findViewById(R.id.etGroupName);
        etGroupName.setText(currentGroup.getName());
        etGroupName.setEnabled(isAdmin);

        tvMemberCount = findViewById(R.id.tvMemberCount);
        updateMemberCountUI();

        MaterialButton btnUpdateName = findViewById(R.id.btnUpdateName);
        btnUpdateName.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        btnUpdateName.setOnClickListener(v -> updateGroupName());

        TextView tvInviteCode = findViewById(R.id.tvInviteCode);
        tvInviteCode.setText(currentGroup.getInviteCode());
        
        MaterialButton btnCopy = findViewById(R.id.btnCopyCode);
        btnCopy.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText(getString(R.string.invitation_code), currentGroup.getInviteCode());
            if (clipboard != null) {
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this, R.string.msg_code_copied, Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btnManageHiddenUsers).setOnClickListener(v -> showHiddenUsersDialog());

        RecyclerView rvMembers = findViewById(R.id.rvMembers);
        rvMembers.setLayoutManager(new LinearLayoutManager(this));
        adapter = new GroupMembersAdapter(memberDetailsList, currentAdminIds, currentUserId, this);
        rvMembers.setAdapter(adapter);

        btnDeleteOrLeave = findViewById(R.id.btnDeleteGroup);
        setupActionButton();

        startGroupListener();
    }

    private void showHiddenUsersDialog() {
        if (hiddenUserIds.isEmpty()) {
            Toast.makeText(this, R.string.msg_no_hidden_users, Toast.LENGTH_SHORT).show();
            return;
        }

        final List<String> ids = new ArrayList<>(hiddenUserIds);
        final String[] names = new String[ids.size()];
        
        // Intentar obtener nombres de la lista de miembros cargados
        for (int i = 0; i < ids.size(); i++) {
            String uid = ids.get(i);
            String name = getString(R.string.default_username) + " (" + uid.substring(0, Math.min(uid.length(), 5)) + "...)";
            for (GroupMembersAdapter.UserDetail detail : memberDetailsList) {
                if (detail.getUid().equals(uid)) {
                    name = detail.getName();
                    break;
                }
            }
            names[i] = name;
        }

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.hidden_users_label)
                .setItems(names, (dialog, which) -> {
                    String userId = ids.get(which);
                    String userName = names[which];
                    confirmUnhideUser(userId, userName);
                })
                .setPositiveButton(R.string.btn_ok, null)
                .show();
    }

    private void confirmUnhideUser(String userId, String name) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.unhide_user_title)
                .setMessage(getString(R.string.unhide_user_msg, name))
                .setPositiveButton(R.string.yes_unhide, (dialog, which) -> {
                    hiddenUserIds.remove(userId);
                    getSharedPreferences(PREFS_HIDDEN_USERS, MODE_PRIVATE)
                            .edit()
                            .putStringSet(KEY_HIDDEN_LIST, hiddenUserIds)
                            .apply();
                    Toast.makeText(this, getString(R.string.msg_unhide_user_format, name), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void startGroupListener() {
        groupListener = db.collection("groups").document(currentGroup.getId())
                .addSnapshotListener((snapshot, e) -> {
                    if (e != null || snapshot == null || !snapshot.exists()) return;

                    Group updatedGroup = snapshot.toObject(Group.class);
                    if (updatedGroup != null) {
                        updatedGroup.setId(snapshot.getId());
                        boolean membersChanged = !updatedGroup.getMemberIds().equals(currentGroup.getMemberIds());
                        
                        currentGroup = updatedGroup;
                        isAdmin = currentGroup.isAdmin(currentUserId);
                        
                        currentAdminIds.clear();
                        currentAdminIds.addAll(currentGroup.getAdminIds());

                        updateMemberCountUI();
                        if (!etGroupName.isFocused()) {
                            etGroupName.setText(currentGroup.getName());
                            tvHeaderGroupName.setText(currentGroup.getName());
                        }
                        setupActionButton();

                        if (membersChanged || memberDetailsList.isEmpty()) {
                            loadMemberDetails();
                        } else {
                            adapter.notifyDataSetChanged();
                        }
                    }
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (groupListener != null) groupListener.remove();
    }

    private void updateMemberCountUI() {
        if (tvMemberCount != null && currentGroup != null) {
            tvMemberCount.setText(String.valueOf(currentGroup.getMemberIds().size()));
        }
    }

    private void setupActionButton() {
        if (isAdmin) {
            btnDeleteOrLeave.setText(R.string.btn_delete_group);
            btnDeleteOrLeave.setOnClickListener(v -> confirmDeleteGroup());
        } else {
            btnDeleteOrLeave.setText(R.string.btn_leave_group);
            btnDeleteOrLeave.setOnClickListener(v -> confirmLeaveGroup());
        }
    }

    private void loadMemberDetails() {
        List<String> uids = currentGroup.getMemberIds();
        memberDetailsList.clear();
        // Modernización: Usamos un contador para notificar al adapter solo cuando todos los miembros carguen
        final int[] loadedCount = {0};
        for (String uid : uids) {
            db.collection("users").document(uid).get().addOnSuccessListener(doc -> {
                loadedCount[0]++;
                if (doc.exists()) {
                    String name = doc.getString("username");
                    String photo = doc.getString("photoUrl");
                    memberDetailsList.add(new GroupMembersAdapter.UserDetail(uid, name != null ? name : getString(R.string.default_username), photo));
                }

                // Si es el último, notificamos. O notificamos uno a uno pero con notifyItemInserted (mejor rendimiento)
                if (loadedCount[0] == uids.size()) {
                    adapter.notifyDataSetChanged();
                }
            });
        }
    }

    private void updateGroupName() {
        String newName = Objects.requireNonNull(etGroupName.getText()).toString().trim();
        if (newName.isEmpty()) return;
        db.collection("groups").document(currentGroup.getId()).update("name", newName)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, R.string.msg_name_updated, Toast.LENGTH_SHORT).show();
                    tvHeaderGroupName.setText(newName);
                });
    }

    private void confirmDeleteGroup() {
        showConfirmationDialog(getString(R.string.delete_group_title), getString(R.string.delete_group_msg), getString(R.string.delete_label), this::deleteGroup);
    }

    private void deleteGroup() {
        db.collection("groups").document(currentGroup.getId()).delete()
                .addOnSuccessListener(aVoid -> finish());
    }

    private void confirmLeaveGroup() {
        showConfirmationDialog(getString(R.string.leave_group_title), getString(R.string.leave_group_msg), getString(R.string.btn_logout), this::leaveGroup);
    }

    private void leaveGroup() {
        String groupId = currentGroup.getId();
        String uid = currentUserId;

        if (isAdmin) {
            db.collection("groups").document(groupId)
                    .update("memberIds", FieldValue.arrayRemove(uid),
                            "adminIds", FieldValue.arrayRemove(uid))
                    .addOnSuccessListener(aVoid -> completeExit(groupId))
                    .addOnFailureListener(this::handleError);
        } else {
            db.collection("groups").document(groupId)
                    .update("memberIds", FieldValue.arrayRemove(uid))
                    .addOnSuccessListener(aVoid -> completeExit(groupId))
                    .addOnFailureListener(this::handleError);
        }
    }

    private void completeExit(String groupId) {
        db.collection("users").document(currentUserId)
                .update("groupList", FieldValue.arrayRemove(groupId))
                .addOnCompleteListener(task -> {
                    if (!isFinishing()) {
                        Toast.makeText(this, R.string.msg_left_group, Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
    }

    private void handleError(Exception e) {
        Log.e(TAG, "Error: ", e);
        Toast.makeText(this, R.string.error_permission, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onMakeAdmin(GroupMembersAdapter.UserDetail user) {
        if (!isAdmin) return;
        db.collection("groups").document(currentGroup.getId())
                .update("adminIds", FieldValue.arrayUnion(user.getUid()))
                .addOnSuccessListener(aVoid -> Toast.makeText(this, getString(R.string.msg_made_admin, user.getName()), Toast.LENGTH_SHORT).show());
    }

    @Override
    public void onRemoveAdmin(GroupMembersAdapter.UserDetail user) {
        if (!isAdmin) return;
        db.collection("groups").document(currentGroup.getId())
                .update("adminIds", FieldValue.arrayRemove(user.getUid()))
                .addOnSuccessListener(aVoid -> Toast.makeText(this, getString(R.string.msg_removed_admin, user.getName()), Toast.LENGTH_SHORT).show() );
    }

    @Override
    public void onRemoveMember(GroupMembersAdapter.UserDetail user) {
        if (!isAdmin) return;
        showConfirmationDialog(getString(R.string.remove_member_title), getString(R.string.remove_member_msg, user.getName()), getString(R.string.btn_expel), () -> {
            db.collection("groups").document(currentGroup.getId())
                    .update("memberIds", FieldValue.arrayRemove(user.getUid()),
                            "adminIds", FieldValue.arrayRemove(user.getUid()));
        });
    }

    private void showConfirmationDialog(String title, String message, String positiveText, Runnable onPositive) {
        final Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_confirmation);
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        
        ((TextView)dialog.findViewById(R.id.tv_dialog_title)).setText(title);
        ((TextView)dialog.findViewById(R.id.tv_dialog_message)).setText(message);
        MaterialButton btnPos = dialog.findViewById(R.id.btn_positive);
        btnPos.setText(positiveText);
        btnPos.setOnClickListener(v -> { onPositive.run(); dialog.dismiss(); });
        dialog.findViewById(R.id.btn_negative).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }
}

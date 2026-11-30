package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GroupDetailsActivity extends AppCompatActivity implements GroupPostsAdapter.OnPostInteractionListener {

    public static final String EXTRA_GROUP = "extra_group";
    private static final String TAG = "GroupDetails";
    private static final String PREFS_HIDDEN_USERS = "hidden_users_prefs";
    private static final String KEY_HIDDEN_LIST = "hidden_ids";

    private Group currentGroup;
    private FirebaseFirestore db;
    private GroupPostsAdapter adapter;
    private List<GroupPost> postList;
    private List<GroupPost> filteredPostList;
    private Map<String, GroupMembersAdapter.UserDetail> memberProfiles; 
    private Map<String, ListenerRegistration> profileListeners;
    private RecyclerView rvWall;
    private View llEmptyGroup;
    private MaterialToolbar toolbar;
    private ListenerRegistration groupListener;
    private ListenerRegistration postsListener;
    private ExtendedFloatingActionButton fabPost;
    private Set<String> hiddenUserIds;
    private FirebaseAnalytics mFirebaseAnalytics;
    private final Handler updateHandler = new Handler(Looper.getMainLooper());
    private final Runnable updateRunnable = this::filterPosts;
    private boolean isUpdatePending = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_group_details);

        db = FirebaseFirestore.getInstance();
        postList = new ArrayList<>();
        filteredPostList = new ArrayList<>();
        memberProfiles = new HashMap<>();
        profileListeners = new HashMap<>();

        hiddenUserIds = new HashSet<>(getSharedPreferences(PREFS_HIDDEN_USERS, MODE_PRIVATE)
                .getStringSet(KEY_HIDDEN_LIST, new HashSet<>()));

        mFirebaseAnalytics = FirebaseAnalytics.getInstance(this);

        toolbar = findViewById(R.id.toolbar);
        rvWall = findViewById(R.id.rvGroupWall);
        llEmptyGroup = findViewById(R.id.llEmptyGroup);
        rvWall.setLayoutManager(new LinearLayoutManager(this));
        fabPost = findViewById(R.id.fabPost);

        // Modernización: Lectura segura de Serializable
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            currentGroup = getIntent().getSerializableExtra(EXTRA_GROUP, Group.class);
        } else {
            //noinspection deprecation
            currentGroup = (Group) getIntent().getSerializableExtra(EXTRA_GROUP);
        }

        if (currentGroup != null) {
            setupUI();
        } else if (getIntent().hasExtra("groupId")) {
            String groupId = getIntent().getStringExtra("groupId");
            fetchGroupAndSetup(groupId);
        } else {
            finish();
        }
    }

    private void fetchGroupAndSetup(String groupId) {
        db.collection("groups").document(groupId).get().addOnSuccessListener(doc -> {
            if (doc.exists()) {
                currentGroup = doc.toObject(Group.class);
                if (currentGroup != null) {
                    currentGroup.setId(doc.getId());
                    setupUI();
                } else {
                    finish();
                }
            } else {
                finish();
            }
        }).addOnFailureListener(e -> finish());
    }

    private void setupUI() {
        toolbar.setTitle(currentGroup.getName());
        toolbar.setNavigationOnClickListener(v -> finish());
        
        toolbar.inflateMenu(R.menu.group_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_group_settings) {
                Intent intent = new Intent(this, GroupSettingsActivity.class);
                intent.putExtra(GroupSettingsActivity.EXTRA_GROUP, currentGroup);
                startActivity(intent);
                return true;
            }
            return false;
        });

        adapter = new GroupPostsAdapter(this, filteredPostList, currentGroup.getAdminIds(), memberProfiles, this);
        rvWall.setAdapter(adapter);

        fabPost.setOnClickListener(v -> showPublishDialog(null));

        rvWall.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 10 && fabPost.isExtended()) {
                    fabPost.shrink();
                } else if (dy < -10 && !fabPost.isExtended()) {
                    fabPost.extend();
                }
                
                if (dy > 0) {
                    fabPost.hide();
                } else {
                    fabPost.show();
                }
            }
        });

        FirebaseMessaging.getInstance().subscribeToTopic("group_" + currentGroup.getId());

        Bundle bundle = new Bundle();
        bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, "Detalle de Grupo");
        bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, "GroupDetailsActivity");
        bundle.putString(FirebaseAnalytics.Param.GROUP_ID, currentGroup.getId());
        bundle.putString(FirebaseAnalytics.Param.ITEM_NAME, currentGroup.getName());
        mFirebaseAnalytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle);
        mFirebaseAnalytics.logEvent("view_group", bundle);

        listenToGroupChanges();
        listenToWallPosts();
        updateLastViewed();
    }

    private void updateLastViewed() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null && currentGroup != null) {
            long now = System.currentTimeMillis();
            getSharedPreferences("AgendaPrefs", MODE_PRIVATE).edit()
                    .putLong("last_viewed_group_" + currentGroup.getId(), now).apply();
            
            Map<String, Object> update = new HashMap<>();
            update.put("timestamp", now);
            db.collection("users").document(user.getUid())
                    .collection("lastViewed").document(currentGroup.getId())
                    .set(update, SetOptions.merge());

            // Limpieza: Borrar el campo antiguo del documento de usuario si existe
            db.collection("users").document(user.getUid()).update("lastViewed." + currentGroup.getId(), FieldValue.delete())
                    .addOnFailureListener(e -> {
                        // Ignorar fallos si el campo no existe
                    });
        }
    }

    private void fetchMemberProfile(String uid) {
        if (uid == null || profileListeners.containsKey(uid)) return;

        ListenerRegistration listener = db.collection("users").document(uid)
                .addSnapshotListener((doc, e) -> {
                    if (doc != null && doc.exists()) {
                        String name = doc.getString("username");
                        String photo = doc.getString("photoUrl");
                        String identifier = doc.getString("userIdentifier");
                        
                        if (photo != null && (photo.startsWith("/") || photo.startsWith("file:"))) {
                            photo = null; 
                        }

                        memberProfiles.put(uid, new GroupMembersAdapter.UserDetail(uid, name != null ? name : getString(R.string.default_username), photo, identifier));
                        requestUpdate();
                    }
                });
        profileListeners.put(uid, listener);
    }

    private void listenToGroupChanges() {
        groupListener = db.collection("groups").document(currentGroup.getId())
                .addSnapshotListener((value, error) -> {
                    if (error != null) return;
                    if (value == null || !value.exists()) {
                        if (!isFinishing()) finish();
                        return;
                    }
                    Group updatedGroup = value.toObject(Group.class);
                    if (updatedGroup != null) {
                        currentGroup = updatedGroup;
                        currentGroup.setId(value.getId());
                        toolbar.setTitle(currentGroup.getName());
                        
                        for (String uid : currentGroup.getMemberIds()) {
                            fetchMemberProfile(uid);
                        }
                    }
                });
    }

    private void listenToWallPosts() {
        postsListener = db.collection("groups").document(currentGroup.getId())
                .collection("posts")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .addSnapshotListener((value, error) -> {
                    if (error != null || value == null) return;
                    postList.clear();
                    for (DocumentSnapshot doc : value.getDocuments()) {
                        GroupPost post = doc.toObject(GroupPost.class);
                        if (post != null) {
                            post.setId(doc.getId());
                            postList.add(post);
                            fetchMemberProfile(post.getAuthorId());
                        }
                    }
                    requestUpdate();
                    if (getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) {
                        updateLastViewed();
                    }
                });
    }

    private void requestUpdate() {
        if (!isUpdatePending) {
            isUpdatePending = true;
            updateHandler.postDelayed(updateRunnable, 300);
        }
    }

    private void filterPosts() {
        isUpdatePending = false;
        filteredPostList.clear();
        for (GroupPost p : postList) {
            if (!hiddenUserIds.contains(p.getAuthorId())) {
                filteredPostList.add(p);
            }
        }
        adapter.notifyDataSetChanged();

        if (llEmptyGroup != null && rvWall != null) {
            if (filteredPostList.isEmpty()) {
                llEmptyGroup.setVisibility(View.VISIBLE);
                rvWall.setVisibility(View.GONE);
            } else {
                llEmptyGroup.setVisibility(View.GONE);
                rvWall.setVisibility(View.VISIBLE);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        updateLastViewed();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        updateHandler.removeCallbacks(updateRunnable);
        if (groupListener != null) groupListener.remove();
        if (postsListener != null) postsListener.remove();
        for (ListenerRegistration listener : profileListeners.values()) {
            listener.remove();
        }
    }

    @Override
    public void onLikeClick(GroupPost post) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        
        List<String> likes = post.getReactions().get("like");
        boolean alreadyLiked = likes != null && likes.contains(user.getUid());
        
        db.collection("groups").document(currentGroup.getId())
                .collection("posts").document(post.getId())
                .update("reactions.like", alreadyLiked ? 
                        FieldValue.arrayRemove(user.getUid()) : FieldValue.arrayUnion(user.getUid()));
    }

    @Override
    public void onDeleteClick(GroupPost post) {
        final Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_confirmation);
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        MaterialButton btnPositive = dialog.findViewById(R.id.btn_positive);
        MaterialButton btnNegative = dialog.findViewById(R.id.btn_negative);

        btnPositive.setOnClickListener(v -> {
            db.collection("groups").document(currentGroup.getId())
                    .collection("posts").document(post.getId()).delete();
            dialog.dismiss();
        });
        btnNegative.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    @Override
    public void onEditClick(GroupPost post) { showPublishDialog(post); }

    @Override
    public void onNoteClick(GroupPost post) {
        if (post != null && post.getContent() != null) {
            Note note = new Note(post.getContent(), Color.WHITE);
            note.setTimestamp(post.getTimestamp());
            AddNoteBottomSheet sheet = AddNoteBottomSheet.newInstanceForGroupNote(note);
            sheet.show(getSupportFragmentManager(), "ViewNoteBottomSheet");
        }
    }

    @Override
    public void onReportClick(GroupPost post) {
        View view = getLayoutInflater().inflate(R.layout.dialog_report_post, null);
        TextInputEditText etReason = view.findViewById(R.id.etReportReason);
        MaterialButton btnCancel = view.findViewById(R.id.btnCancelReport);
        MaterialButton btnSubmit = view.findViewById(R.id.btnSubmitReport);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSubmit.setOnClickListener(v -> {
            String reason = etReason.getText() != null ? etReason.getText().toString().trim() : "";
            
            if (reason.isEmpty()) {
                etReason.setError(getString(R.string.explain_reason_error));
                return;
            }

            btnSubmit.setEnabled(false);
            btnCancel.setEnabled(false);

            Map<String, Object> report = new HashMap<>();
            report.put("postId", post.getId());
            report.put("reportedUserId", post.getAuthorId());
            report.put("reportedUserName", post.getAuthorName() != null ? post.getAuthorName() : getString(R.string.label_unknown));
            report.put("reporterId", FirebaseAuth.getInstance().getUid());
            report.put("content", post.getContent());
            report.put("reason", reason);
            report.put("groupId", currentGroup.getId());
            report.put("timestamp", FieldValue.serverTimestamp());

            db.collection("reports").add(report)
                .addOnSuccessListener(doc -> {
                    Toast.makeText(this, R.string.msg_report_sent, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .addOnFailureListener(e -> {
                    btnSubmit.setEnabled(true);
                    btnCancel.setEnabled(true);
                    Toast.makeText(this, getString(R.string.error_send_report_format, e.getMessage()), Toast.LENGTH_LONG).show();
                });
        });

        dialog.show();
    }

    @Override
    public void onHideUserClick(String userId) {
        hiddenUserIds.add(userId);
        getSharedPreferences(PREFS_HIDDEN_USERS, MODE_PRIVATE)
                .edit()
                .putStringSet(KEY_HIDDEN_LIST, hiddenUserIds)
                .apply();
        filterPosts();
        Toast.makeText(this, R.string.msg_user_hidden, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onVoteClick(GroupPost post, int index) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        
        String userId = user.getUid();
        Map<String, List<String>> votes = post.getPollVotes();
        String previousVoteIndex = null;
        
        if (votes != null) {
            for (Map.Entry<String, List<String>> entry : votes.entrySet()) {
                if (entry.getValue() != null && entry.getValue().contains(userId)) {
                    previousVoteIndex = entry.getKey();
                    break;
                }
            }
        }

        Map<String, Object> updates = new HashMap<>();
        if (previousVoteIndex != null) {
            if (previousVoteIndex.equals(String.valueOf(index))) {
                updates.put("pollVotes." + index, FieldValue.arrayRemove(userId));
            } else {
                updates.put("pollVotes." + previousVoteIndex, FieldValue.arrayRemove(userId));
                updates.put("pollVotes." + index, FieldValue.arrayUnion(userId));
            }
        } else {
            updates.put("pollVotes." + index, FieldValue.arrayUnion(userId));
        }
        db.collection("groups").document(currentGroup.getId()).collection("posts").document(post.getId()).update(updates);
    }

    @Override
    public void onAddToCalendarClick(GroupPost post) {
        Reminder tempReminder = new Reminder(
                post.getTitle(), 
                post.getTaskDate() != null ? post.getTaskDate() : "", 
                post.getTaskTime() != null ? post.getTaskTime() : "", 
                post.getContent(), 
                post.getTaskCategory() != null ? post.getTaskCategory() : getString(R.string.task_label), 
                post.getTaskRepeat() != null ? post.getTaskRepeat() : getString(R.string.never_label)
        );
        tempReminder.setLocation(post.getTaskLocation() != null ? post.getTaskLocation() : "");
        tempReminder.setUrgent(post.isUrgent());
        
        tempReminder.setRepetitionCount(post.getTaskRepeatCount());
        tempReminder.setRepetitionEndDate(post.getTaskRepeatEndDate());
        if (post.getTaskDaysOfWeek() != null) {
            tempReminder.setDaysOfWeek(new ArrayList<>(post.getTaskDaysOfWeek()));
        }
        
        if (post.getTaskAlerts() != null) {
            tempReminder.setAlerts(new ArrayList<>(post.getTaskAlerts()));
        }
        
        tempReminder.setStartTime(post.getTaskStartTime());
        tempReminder.setEndTime(post.getTaskEndTime());
        tempReminder.setAllDay(post.isTaskAllDay());
        
        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(tempReminder, null, true);
        bottomSheet.show(getSupportFragmentManager(), "ImportTaskBottomSheet");
    }

    private void showPublishDialog(GroupPost postToEdit) {
        PublishPostDialog dialog = PublishPostDialog.newInstance(postToEdit);
        dialog.setOnPostPublishedListener((title, content, type, date, time, category, options, expiry, location, repeat, repeatCount, repeatEndDate, daysOfWeek, alerts, urgent, startTime, endTime, allDay) -> {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user != null) {
                String name = getSharedPreferences("AgendaPrefs", MODE_PRIVATE).getString("username", user.getDisplayName());
                String photo = user.getPhotoUrl() != null ? user.getPhotoUrl().toString() : "";
                
                GroupPost p = postToEdit != null ? postToEdit : new GroupPost(name, user.getUid(), photo, content, type);
                p.setTitle(title);
                p.setContent(content);
                p.setType(type);

                if (type == GroupPost.Type.TASK) {
                    p.setTaskDate(date); p.setTaskTime(time); p.setTaskCategory(category);
                    p.setTaskLocation(location); p.setTaskRepeat(repeat); 
                    p.setTaskRepeatCount(repeatCount);
                    p.setTaskRepeatEndDate(repeatEndDate);
                    p.setTaskDaysOfWeek(daysOfWeek);
                    p.setTaskAlerts(alerts);
                    p.setUrgent(urgent);
                    
                    p.setTaskStartTime(startTime);
                    p.setTaskEndTime(endTime);
                    p.setTaskAllDay(allDay);
                } else if (type == GroupPost.Type.POLL) {
                    p.setPollOptions(options); p.setExpiryTimestamp(expiry);
                }

                StorageHelper.registerLocallySentPost(p.getId());
                
                Bundle logBundle = new Bundle();
                logBundle.putString(FirebaseAnalytics.Param.CONTENT_TYPE, type.name());
                logBundle.putString("group_id", currentGroup.getId());
                mFirebaseAnalytics.logEvent("publish_post", logBundle);

                Log.d(TAG, "Intentando guardar post en Firestore...");
                db.collection("groups").document(currentGroup.getId()).collection("posts").document(p.getId()).set(p)
                        .addOnSuccessListener(aVoid -> {
                            Log.d(TAG, "¡Post guardado con éxito en Firestore!");
                            // Solo enviamos notificación si es un post NUEVO, no una edición
                            if (postToEdit == null) {
                                Log.d(TAG, "Es un post nuevo, llamando a NotificationHelper.notifyNewPost...");
                                NotificationHelper.notifyNewPost(GroupDetailsActivity.this, 
                                        currentGroup.getId(), currentGroup.getName(), name, content);
                            } else {
                                Log.d(TAG, "Es una edición, no se envía notificación push.");
                            }
                        })
                        .addOnFailureListener(e -> Log.e(TAG, "ERROR al guardar en Firestore: " + e.getMessage()));
            }
        });
        dialog.show(getSupportFragmentManager(), "PublishPostDialog");
    }
}

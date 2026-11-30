package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetSequence;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import android.graphics.Color;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GroupsFragment extends Fragment implements GroupsAdapter.OnGroupClickListener, GroupPostsAdapter.OnPostInteractionListener {

    private static final String PREFS_NAME = "AgendaPrefs";
    private static final String USERNAME_KEY = "username";
    private static final String PROFILE_IMAGE_URI_KEY = "profile_image_uri";
    private static final String PHOTO_URL_KEY = "photoUrl";
    private static final String LAST_VIEWED_PREFIX = "last_viewed_group_";

    private FirebaseFirestore db;
    private FirebaseAuth mAuth;
    private GroupsAdapter adapter;
    private List<Group> groupList;
    private ListenerRegistration groupsListener;
    private ListenerRegistration bannedListener;
    private final Map<String, ListenerRegistration> unreadListeners = new HashMap<>();
    
    private FloatingActionButton fabCreate, fabJoin, fabAddGroupLandscape;
    private LinearLayout layoutCreate, layoutJoin;
    private View fabScrim;
    private View bannedState;
    private ShapeableImageView ivUserProfile;
    private ImageView ivStatus;
    private View viewStatusIndicator;
    private boolean isFabExpanded = false;
    private LinearLayout emptyState;
    private RecyclerView recyclerViewGroups;
    private View cardGroupDetailsPanel;
    private View emptyDetailState;
    private View contentGroupDetails;
    private MaterialToolbar toolbarDetail;
    private RecyclerView rvGroupWallLandscape;
    private View llEmptyGroupLandscape;
    private ExtendedFloatingActionButton fabPostLandscape;
    private Group selectedGroup;
    private GroupPostsAdapter landscapePostsAdapter;
    private final List<GroupPost> landscapePostList = new ArrayList<>();
    private final List<GroupPost> landscapeFilteredPostList = new ArrayList<>();
    private final Map<String, GroupMembersAdapter.UserDetail> landscapeMemberProfiles = new HashMap<>();
    private final Map<String, ListenerRegistration> landscapeProfileListeners = new HashMap<>();
    private ListenerRegistration landscapePostsListener;
    private SharedViewModel sharedViewModel;
    private int lastFabClickCount = -1;
    private boolean isTourShowing = false;
    private Runnable tourRunnable;
    private final Handler tourHandler = new Handler(Looper.getMainLooper());

    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_groups, container, false);

        recyclerViewGroups = view.findViewById(R.id.recyclerViewGrupos);
        emptyState = view.findViewById(R.id.empty_state_groups);
        ivUserProfile = view.findViewById(R.id.ivUsuario);
        ivStatus = view.findViewById(R.id.ivStatus);
        viewStatusIndicator = view.findViewById(R.id.viewStatusIndicator);

        fabCreate = view.findViewById(R.id.fab_create_group);
        fabJoin = view.findViewById(R.id.fab_join_group);
        fabAddGroupLandscape = view.findViewById(R.id.fabAddGroupLandscape);
        layoutCreate = view.findViewById(R.id.layout_create_group);
        layoutJoin = view.findViewById(R.id.layout_join_group);
        fabScrim = view.findViewById(R.id.fabScrim);
        bannedState = view.findViewById(R.id.banned_state_groups);

        boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        recyclerViewGroups.setLayoutManager(new LinearLayoutManager(requireContext()));

        View mainFab = requireActivity().findViewById(R.id.fab_new_task);
        if (mainFab instanceof FloatingActionButton) {
            FloatingActionButton fab = (FloatingActionButton) mainFab;
            if (isLandscape) {
                fab.setVisibility(View.GONE);
            } else {
                fab.show();
            }
        }
        if (fabAddGroupLandscape != null) {
            if (isLandscape) {
                fabAddGroupLandscape.show();
            } else {
                fabAddGroupLandscape.hide();
            }
            fabAddGroupLandscape.setOnClickListener(v -> {
                FirebaseUser user = mAuth.getCurrentUser();
                if (user != null) {
                    showLandscapeAddGroupMenu(v, user.getUid());
                }
            });
        }

        updateLandscapeFabVisibility();

        if (isLandscape && ivUserProfile != null) {
            ivUserProfile.setVisibility(View.GONE);
            if (viewStatusIndicator != null) viewStatusIndicator.setVisibility(View.GONE);
            ivStatus.setVisibility(View.VISIBLE);
            View tvTitulo = view.findViewById(R.id.tvTituloGrupos);
            if (tvTitulo != null) {
                ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) tvTitulo.getLayoutParams();
                params.leftMargin = 0;
                tvTitulo.setLayoutParams(params);
            }
        }

        cardGroupDetailsPanel = view.findViewById(R.id.cardGroupDetailsPanel);
        emptyDetailState = view.findViewById(R.id.emptyDetailState);
        contentGroupDetails = view.findViewById(R.id.contentGroupDetails);
        toolbarDetail = view.findViewById(R.id.toolbarDetail);
        rvGroupWallLandscape = view.findViewById(R.id.rvGroupWallLandscape);
        llEmptyGroupLandscape = view.findViewById(R.id.llEmptyGroupLandscape);
        fabPostLandscape = view.findViewById(R.id.fabPostLandscape);

        if (rvGroupWallLandscape != null) {
            rvGroupWallLandscape.setLayoutManager(new LinearLayoutManager(requireContext()));
        }
        if (fabPostLandscape != null) {
            fabPostLandscape.setOnClickListener(v -> {
                if (selectedGroup != null) {
                    showPublishDialog(null);
                }
            });
        }

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();
        groupList = new ArrayList<>();
        adapter = new GroupsAdapter(groupList, this);
        recyclerViewGroups.setAdapter(adapter);

        if (ivUserProfile != null) ivUserProfile.setOnClickListener(v -> showProfilePreview());
        if (viewStatusIndicator != null) viewStatusIndicator.setOnClickListener(v -> showProfilePreview());
        if (ivStatus != null) ivStatus.setOnClickListener(v -> showProfilePreview());

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        // Inicializar el contador con el valor actual para ignorar clics pasados
        Integer currentCount = sharedViewModel.getFabClickCount().getValue();
        if (currentCount != null) lastFabClickCount = currentCount;

        sharedViewModel.getFabClickCount().observe(getViewLifecycleOwner(), count -> {
            if (count != null && count > lastFabClickCount) {
                lastFabClickCount = count;
                if (isAdded() && NavHostFragment.findNavController(this).getCurrentDestination().getId() == R.id.nav_groups) {
                    toggleFab();
                }
            }
        });

        sharedViewModel.getMainTourFinished().observe(getViewLifecycleOwner(), finished -> {
            if (finished != null) {
                if (finished) {
                    checkAndShowTour();
                } else {
                    isTourShowing = false;
                }
            }
        });

        if (fabScrim != null) fabScrim.setOnClickListener(v -> collapseFab());

        if (fabCreate != null) {
            fabCreate.setOnClickListener(v -> {
                if (mAuth.getCurrentUser() != null) showCreateGroupDialog(mAuth.getCurrentUser().getUid());
                collapseFab();
            });
        }

        if (fabJoin != null) {
            fabJoin.setOnClickListener(v -> {
                if (mAuth.getCurrentUser() != null) showJoinGroupDialog(mAuth.getCurrentUser().getUid());
                collapseFab();
            });
        }

        // Carga inmediata de imagen de perfil para evitar parpadeos
        loadProfileImage();

        // Carga diferida de componentes pesados para suavizar la navegación
        view.post(() -> {
            if (!isAdded()) return;
            loadUserGroupsInRealTime();
            checkUserSet();
            checkBannedStatus();
            setupNetworkListener();
            checkAndShowTour();
            updateStatusIcon(isNetworkAvailable());
        });
    }

    private void setupNetworkListener() {
        connectivityManager = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                if (isAdded()) requireActivity().runOnUiThread(() -> updateStatusIcon(true));
            }
            @Override
            public void onLost(@NonNull Network network) {
                if (isAdded()) requireActivity().runOnUiThread(() -> updateStatusIcon(false));
            }
        };
        NetworkRequest networkRequest = new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
        if (connectivityManager != null) {
            connectivityManager.registerNetworkCallback(networkRequest, networkCallback);
        }
    }

    private boolean isNetworkAvailable() {
        if (connectivityManager == null) return false;
        Network activeNetwork = connectivityManager.getActiveNetwork();
        if (activeNetwork == null) return false;
        NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void updateStatusIcon(boolean online) {
        if (!isAdded()) return;

        if (ivStatus != null) {
            ivStatus.setImageResource(R.drawable.ic_sync);
            if (online) {
                ivStatus.setColorFilter(ContextCompat.getColor(requireContext(), android.R.color.holo_green_light));
                ivStatus.setAlpha(1.0f);
            } else {
                ivStatus.setColorFilter(ContextCompat.getColor(requireContext(), android.R.color.darker_gray));
                ivStatus.setAlpha(0.5f);
            }
        }

        if (viewStatusIndicator != null) {
            int color = online ? android.R.color.holo_green_light : android.R.color.darker_gray;
            viewStatusIndicator.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), color)));
        }
    }

    private void loadUserGroupsInRealTime() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;
        String userId = user.getUid();
        if (groupsListener != null) groupsListener.remove();
        groupsListener = db.collection("groups").whereArrayContains("memberIds", userId)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null) return;
                    groupList.clear();
                    for (DocumentSnapshot doc : snapshots) {
                        Group group = doc.toObject(Group.class);
                        if (group != null) {
                            group.setId(doc.getId());
                            groupList.add(group);
                            setupUnreadCounter(group);
                            // Suscribirse automáticamente a cada grupo en la lista
                            FirebaseMessaging.getInstance().subscribeToTopic("group_" + group.getId());
                        }
                    }
                    adapter.notifyDataSetChanged();
                    updateEmptyState();

                    if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE && cardGroupDetailsPanel != null) {
                        if (selectedGroup != null && !groupList.isEmpty()) {
                            boolean found = false;
                            for (Group g : groupList) {
                                if (g.getId().equals(selectedGroup.getId())) {
                                    found = true;
                                    showGroupDetailsInPanel(g);
                                    break;
                                }
                            }
                            if (!found) {
                                selectedGroup = null;
                                updateLandscapeFabVisibility();
                                if (emptyDetailState != null) emptyDetailState.setVisibility(View.VISIBLE);
                                if (contentGroupDetails != null) contentGroupDetails.setVisibility(View.GONE);
                            }
                        } else {
                            if (selectedGroup == null) {
                                if (emptyDetailState != null) emptyDetailState.setVisibility(View.VISIBLE);
                                if (contentGroupDetails != null) contentGroupDetails.setVisibility(View.GONE);
                            }
                        }
                    }
                });
    }

    private void setupUnreadCounter(Group group) {
        if (unreadListeners.containsKey(group.getId())) return;
        
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;
        String myUid = user.getUid();

        // Ahora leemos de la subcolección lastViewed para mayor aislamiento
        db.collection("users").document(myUid).collection("lastViewed").document(group.getId()).get().addOnSuccessListener(documentSnapshot -> {
            if (!isAdded()) return;

            long lastViewedCloudVal = 0;
            if (documentSnapshot.exists()) {
                Long val = documentSnapshot.getLong("timestamp");
                if (val != null) lastViewedCloudVal = val;
            }

            // Fallback al formato antiguo (campo en el documento de usuario) para migración
            if (lastViewedCloudVal == 0) {
                db.collection("users").document(myUid).get().addOnSuccessListener(userDoc -> {
                    if (!isAdded()) return;
                    long legacyVal = 0;
                    if (userDoc.exists()) {
                        Long val = userDoc.getLong("lastViewed." + group.getId());
                        if (val != null) legacyVal = val;
                    }
                    startUnreadListener(group, legacyVal, myUid);
                }).addOnFailureListener(e -> startUnreadListener(group, 0, myUid));
            } else {
                startUnreadListener(group, lastViewedCloudVal, myUid);
            }
        });
    }

    private void startUnreadListener(Group group, long lastViewedCloud, String myUid) {
        if (!isAdded()) return;

        // Comparar con el local para migración o respaldo
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long lastViewedLocal = prefs.getLong(LAST_VIEWED_PREFIX + group.getId(), 0);

        // Si ambos son 0 (app recién instalada), usamos el tiempo actual para no marcar todo lo viejo
        long finalLastViewed = Math.max(lastViewedCloud, lastViewedLocal);
        if (finalLastViewed == 0) {
            finalLastViewed = System.currentTimeMillis();
            prefs.edit().putLong(LAST_VIEWED_PREFIX + group.getId(), finalLastViewed).apply();
        }

        final long finalTimestamp = finalLastViewed;

        ListenerRegistration reg = db.collection("groups").document(group.getId()).collection("posts")
                .whereGreaterThan("timestamp", finalTimestamp)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null) return;
                    int count = 0;
                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        GroupPost post = doc.toObject(GroupPost.class);
                        if (post != null && !post.getAuthorId().equals(myUid)) count++;
                    }
                    adapter.setUnreadCount(group.getId(), count);
                });
        unreadListeners.put(group.getId(), reg);
    }

    private void checkBannedStatus() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        if (bannedListener != null) bannedListener.remove();
        bannedListener = db.collection("users").document(user.getUid()).addSnapshotListener((doc, e) -> {
            if (!isAdded() || e != null || doc == null || !doc.exists()) return;

            Boolean isBanned = doc.getBoolean("isBanned");
            View mainFab = requireActivity().findViewById(R.id.fab_new_task);
            boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;

            if (isBanned != null && isBanned) {
                bannedState.setVisibility(View.VISIBLE);
                recyclerViewGroups.setVisibility(View.GONE);
                emptyState.setVisibility(View.GONE);
                
                if (mainFab instanceof FloatingActionButton) ((FloatingActionButton) mainFab).hide();
                if (fabAddGroupLandscape != null) fabAddGroupLandscape.hide();
                if (fabPostLandscape != null) fabPostLandscape.hide();
            } else {
                bannedState.setVisibility(View.GONE);
                
                if (mainFab instanceof FloatingActionButton) {
                    if (isLandscape) {
                        ((FloatingActionButton) mainFab).setVisibility(View.GONE);
                    } else {
                        ((FloatingActionButton) mainFab).show();
                    }
                }
                updateLandscapeFabVisibility();
                
                updateEmptyState();
            }
        });
    }

    private void updateEmptyState() {
        if (emptyState == null || recyclerViewGroups == null || (bannedState != null && bannedState.getVisibility() == View.VISIBLE)) return;
        if (groupList.isEmpty()) {
            emptyState.setVisibility(View.VISIBLE);
            recyclerViewGroups.setVisibility(View.GONE);
        } else {
            emptyState.setVisibility(View.GONE);
            recyclerViewGroups.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        // Reset FAB state in case it was expanded
        if (isFabExpanded) {
            collapseFab();
        }

        View mainFab = requireActivity().findViewById(R.id.fab_new_task);
        if (mainFab != null) {
            mainFab.setRotation(0f);
        }

        if (tourRunnable != null) tourHandler.removeCallbacks(tourRunnable);
        if (isTourShowing && sharedViewModel != null) {
            sharedViewModel.setIsAnyTourActive(false);
        }
        if (groupsListener != null) groupsListener.remove();
        if (bannedListener != null) bannedListener.remove();
        for (ListenerRegistration reg : unreadListeners.values()) reg.remove();
        if (connectivityManager != null && networkCallback != null) connectivityManager.unregisterNetworkCallback(networkCallback);
    }

    private void createNewGroup(String groupName, String adminId) {
        Group newGroup = new Group(groupName, adminId);
        db.collection("groups").document(newGroup.getId()).set(newGroup).addOnSuccessListener(aVoid -> {
            FirebaseMessaging.getInstance().subscribeToTopic("group_" + newGroup.getId());
        });
    }

    private void joinGroupWithCode(String inviteCode, String userId) {
        db.collection("groups").whereEqualTo("inviteCode", inviteCode).get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (!queryDocumentSnapshots.isEmpty()) {
                        DocumentSnapshot groupDoc = queryDocumentSnapshots.getDocuments().get(0);
                        String groupId = groupDoc.getId();
                        db.collection("groups").document(groupId).update("memberIds", FieldValue.arrayUnion(userId))
                                .addOnSuccessListener(aVoid -> {
                                    FirebaseMessaging.getInstance().subscribeToTopic("group_" + groupId);
                                });
                    }
                });
    }

    private void loadProfileImage() {
        if (!isAdded() || ivUserProfile == null) return;
        FirebaseUser user = mAuth.getCurrentUser();
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String localImagePath = prefs.getString(PROFILE_IMAGE_URI_KEY, null);
        String photoUrl = prefs.getString(PHOTO_URL_KEY, null);
        
        Object imageSource = R.drawable.ic_person;
        if (localImagePath != null && new File(localImagePath).exists()) {
            imageSource = new File(localImagePath);
        } else if (photoUrl != null && !photoUrl.isEmpty()) {
            imageSource = photoUrl;
        } else if (user != null && user.getPhotoUrl() != null) {
            imageSource = user.getPhotoUrl();
        }

        Glide.with(this)
                .load(imageSource)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .override(256, 256)
                .centerCrop()
                .placeholder(ivUserProfile.getDrawable()) // Usar lo que ya tenga como placeholder
                .dontAnimate() // Evitar crossfade para eliminar el parpadeo
                .into(ivUserProfile);
    }

    private void showProfilePreview() {
        if (!isAdded()) return;
        
        ProfilePreviewDialogFragment dialog = new ProfilePreviewDialogFragment();
        dialog.show(getParentFragmentManager(), "ProfilePreviewDialog");
    }

    private void showLandscapeAddGroupMenu(View anchor, String userId) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(Menu.NONE, 1, Menu.NONE, R.string.create_group_button);
        popup.getMenu().add(Menu.NONE, 2, Menu.NONE, R.string.join_with_code);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                showCreateGroupDialog(userId);
                return true;
            } else if (item.getItemId() == 2) {
                showJoinGroupDialog(userId);
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void updateLandscapeFabVisibility() {
        boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (!isLandscape) return;

        if (bannedState != null && bannedState.getVisibility() == View.VISIBLE) {
            if (fabAddGroupLandscape != null) fabAddGroupLandscape.hide();
            if (fabPostLandscape != null) fabPostLandscape.hide();
            return;
        }

        if (fabAddGroupLandscape != null) {
            fabAddGroupLandscape.show();
        }
        if (fabPostLandscape != null) {
            if (selectedGroup != null) {
                fabPostLandscape.show();
            } else {
                fabPostLandscape.hide();
            }
        }
    }

    private void toggleFab() {
        if (isFabExpanded) collapseFab();
        else expandFab();
    }

    private void expandFab() {
        isFabExpanded = true;
        fabScrim.setVisibility(View.VISIBLE);
        fabScrim.animate().alpha(1f).setDuration(250).start();

        if (fabAddGroupLandscape != null && fabAddGroupLandscape.getVisibility() == View.VISIBLE) {
            fabAddGroupLandscape.animate().rotation(45f).setDuration(300).setInterpolator(new OvershootInterpolator()).start();
        } else {
            View mainFab = requireActivity().findViewById(R.id.fab_new_task);
            if (mainFab != null) {
                mainFab.animate().rotation(45f).setDuration(300).setInterpolator(new OvershootInterpolator()).start();
            }
        }

        layoutCreate.setVisibility(View.VISIBLE);
        layoutJoin.setVisibility(View.VISIBLE);
        layoutCreate.setAlpha(0f); layoutCreate.setTranslationY(100f);
        layoutJoin.setAlpha(0f); layoutJoin.setTranslationY(100f);
        layoutCreate.animate().translationY(0f).alpha(1f).setDuration(250).setInterpolator(new OvershootInterpolator()).start();
        layoutJoin.animate().translationY(0f).alpha(1f).setDuration(250).setStartDelay(50).setInterpolator(new OvershootInterpolator()).start();
    }

    private void collapseFab() {
        isFabExpanded = false;
        fabScrim.animate().alpha(0f).setDuration(200).withEndAction(() -> fabScrim.setVisibility(View.GONE)).start();

        if (fabAddGroupLandscape != null && fabAddGroupLandscape.getVisibility() == View.VISIBLE) {
            fabAddGroupLandscape.animate().rotation(0f).setDuration(300).setInterpolator(new OvershootInterpolator()).start();
        } else {
            View mainFab = requireActivity().findViewById(R.id.fab_new_task);
            if (mainFab != null) {
                mainFab.animate().rotation(0f).setDuration(300).setInterpolator(new OvershootInterpolator()).start();
            }
        }

        layoutJoin.animate().translationY(100f).alpha(0f).setDuration(200).start();
        layoutCreate.animate().translationY(100f).alpha(0f).setDuration(200).withEndAction(() -> {
            if (!isFabExpanded) {
                layoutCreate.setVisibility(View.GONE);
                layoutJoin.setVisibility(View.GONE);
            }
        }).start();
    }

    private void showCreateGroupDialog(String userId) {
        CreateGroupDialog dialog = new CreateGroupDialog();
        dialog.setOnGroupCreatedListener(groupName -> createNewGroup(groupName, userId));
        dialog.show(getParentFragmentManager(), "CreateGroupDialog");
    }

    private void showJoinGroupDialog(String userId) {
        JoinGroupDialog dialog = new JoinGroupDialog();
        dialog.setOnGroupJoinListener(inviteCode -> joinGroupWithCode(inviteCode, userId));
        dialog.show(getParentFragmentManager(), "JoinGroupDialog");
    }

    @Override
    public void onGroupClick(Group group) {
        if (isFabExpanded) {
            collapseFab();
            return;
        }

        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE && cardGroupDetailsPanel != null) {
            showGroupDetailsInPanel(group);
        } else {
            long now = System.currentTimeMillis();
            
            SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().putLong(LAST_VIEWED_PREFIX + group.getId(), now).apply();
            
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null) {
                Map<String, Object> update = new HashMap<>();
                update.put("timestamp", now);
                db.collection("users").document(user.getUid())
                        .collection("lastViewed").document(group.getId())
                        .set(update, SetOptions.merge());
                
                db.collection("users").document(user.getUid()).update("lastViewed." + group.getId(), FieldValue.delete())
                        .addOnFailureListener(e -> {});
            }

            adapter.setUnreadCount(group.getId(), 0);
            Intent intent = new Intent(requireContext(), GroupDetailsActivity.class);
            intent.putExtra(GroupDetailsActivity.EXTRA_GROUP, group);
            startActivity(intent);
        }
    }

    private void checkUserSet() {
        if (!isAdded()) return;
        SharedPreferences sharedPreferences = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String username = sharedPreferences.getString(USERNAME_KEY, null);
        if (username == null) showEnterNameDialog();
    }

    private void showEnterNameDialog() {
        if (!isAdded()) return;
        final Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_enter_name);
        dialog.setCancelable(false);
        EditText etName = dialog.findViewById(R.id.editTextName);
        Button btnContinue = dialog.findViewById(R.id.btn_dialog_continue);
        btnContinue.setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            if (!name.isEmpty()) {
                SharedPreferences.Editor editor = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
                editor.putString(USERNAME_KEY, name); editor.apply(); 
                
                FirebaseUser user = mAuth.getCurrentUser();
                if (user != null) {
                    StorageHelper.updateUserProfileInCloud(name, user.getEmail(), null);
                }
                
                dialog.dismiss();
            }
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void checkAndShowTour() {
        if (!isAdded() || isTourShowing) return;
        
        // Bloquear si ya hay un tour activo de otra pestaña
        if (sharedViewModel != null && Boolean.TRUE.equals(sharedViewModel.getIsAnyTourActive().getValue())) {
            return;
        }

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        
        // No mostrar el tour si no se ha puesto el nombre (para evitar conflicto de overlays)
        String username = prefs.getString(USERNAME_KEY, null);
        if (username == null) return;

        if (prefs.getBoolean("tour_shown", false) && !prefs.getBoolean("tour_groups_shown", false)) {
            isTourShowing = true;
            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(true);
            showGroupsTour();
        }
    }

    private void showGroupsTour() {
        if (!isAdded() || getView() == null) {
            isTourShowing = false;
            if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
            return;
        }

        tourRunnable = () -> {
            if (!isAdded()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }
            View view = getView();
            if (view == null) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            // Verificar si hay un baneo activo, en cuyo caso no mostramos el tour de grupos
            if (bannedState != null && bannedState.getVisibility() == View.VISIBLE) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            View fab = requireActivity().findViewById(R.id.fab_new_task);
            View title = view.findViewById(R.id.tvTituloGrupos);
            View profile = view.findViewById(R.id.ivUsuario);

            List<TapTarget> targets = new ArrayList<>();

            if (title != null && title.getVisibility() == View.VISIBLE) {
                targets.add(TapTarget.forView(title, getString(R.string.tour_groups_welcome_title), getString(R.string.tour_groups_welcome_desc))
                        .outerCircleColor(R.color.md_theme_light_primary)
                        .targetCircleColor(android.R.color.white)
                        .titleTextColor(android.R.color.white)
                        .descriptionTextColor(android.R.color.white)
                        .titleTextSize(20)
                        .descriptionTextSize(16)
                        .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                        .drawShadow(false)
                        .cancelable(false)
                        .tintTarget(true)
                        .transparentTarget(true)
                        .targetRadius(35)
                        .outerCircleAlpha(0.96f));
            }

            if (fab != null && fab.getVisibility() == View.VISIBLE) {
                targets.add(TapTarget.forView(fab, getString(R.string.tour_groups_new_title), getString(R.string.tour_groups_new_desc))
                        .outerCircleColor(R.color.md_theme_light_secondary)
                        .targetCircleColor(android.R.color.white)
                        .titleTextColor(android.R.color.white)
                        .descriptionTextColor(android.R.color.white)
                        .titleTextSize(20)
                        .descriptionTextSize(16)
                        .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                        .drawShadow(false)
                        .cancelable(false)
                        .tintTarget(true)
                        .transparentTarget(true)
                        .outerCircleAlpha(0.96f));
            }

            if (profile != null && profile.getVisibility() == View.VISIBLE) {
                targets.add(TapTarget.forView(profile, getString(R.string.tour_groups_status_title), getString(R.string.tour_groups_status_desc))
                        .outerCircleColor(R.color.md_theme_light_tertiary)
                        .targetCircleColor(android.R.color.white)
                        .titleTextColor(android.R.color.white)
                        .descriptionTextColor(android.R.color.white)
                        .titleTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                        .drawShadow(false)
                        .cancelable(false)
                        .tintTarget(true)
                        .transparentTarget(true)
                        .outerCircleAlpha(0.96f));
            }

            if (targets.isEmpty()) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                return;
            }

            try {
                new TapTargetSequence(requireActivity())
                        .targets(targets)
                        .listener(new TapTargetSequence.Listener() {
                            @Override
                            public void onSequenceFinish() {
                                if (isAdded()) {
                                    requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                            .edit().putBoolean("tour_groups_shown", true).apply();
                                    StorageHelper.updateTourStatusInCloud(StorageHelper.TOUR_GROUPS_SHOWN_KEY, true);
                                }
                                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
                                isTourShowing = false;
                            }
                            @Override public void onSequenceStep(TapTarget lastTarget, boolean targetClicked) {}
                            @Override public void onSequenceCanceled(TapTarget lastTarget) {
                                onSequenceFinish();
                            }
                        }).start();
            } catch (Exception e) {
                isTourShowing = false;
                if (sharedViewModel != null) sharedViewModel.setIsAnyTourActive(false);
            }
        };
        tourHandler.postDelayed(tourRunnable, 1200);
    }

    private void showGroupDetailsInPanel(Group group) {
        if (contentGroupDetails == null || emptyDetailState == null) return;
        selectedGroup = group;
        updateLandscapeFabVisibility();
        emptyDetailState.setVisibility(View.GONE);
        contentGroupDetails.setVisibility(View.VISIBLE);

        long now = System.currentTimeMillis();
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putLong(LAST_VIEWED_PREFIX + group.getId(), now).apply();
        
        FirebaseUser user = mAuth.getCurrentUser();
        if (user != null) {
            Map<String, Object> update = new HashMap<>();
            update.put("timestamp", now);
            db.collection("users").document(user.getUid())
                    .collection("lastViewed").document(group.getId())
                    .set(update, SetOptions.merge());
            db.collection("users").document(user.getUid()).update("lastViewed." + group.getId(), FieldValue.delete())
                    .addOnFailureListener(e -> {});
        }
        adapter.setUnreadCount(group.getId(), 0);

        if (toolbarDetail != null) {
            toolbarDetail.setTitle(group.getName());
            toolbarDetail.getMenu().clear();
            toolbarDetail.inflateMenu(R.menu.group_menu);
            toolbarDetail.setOnMenuItemClickListener(item -> {
                int itemId = item.getItemId();
                if (itemId == R.id.action_group_settings) {
                    Intent intent = new Intent(requireContext(), GroupSettingsActivity.class);
                    intent.putExtra(GroupSettingsActivity.EXTRA_GROUP, group);
                    startActivity(intent);
                    return true;
                }
                return false;
            });
        }

        landscapePostsAdapter = new GroupPostsAdapter(requireContext(), landscapeFilteredPostList, group.getAdminIds(), landscapeMemberProfiles, this);
        if (rvGroupWallLandscape != null) {
            rvGroupWallLandscape.setAdapter(landscapePostsAdapter);
        }

        if (landscapePostsListener != null) {
            landscapePostsListener.remove();
        }
        landscapePostsListener = db.collection("groups").document(group.getId()).collection("posts")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .addSnapshotListener((value, error) -> {
                    if (error != null || !isAdded()) return;
                    landscapePostList.clear();
                    if (value != null) {
                        for (DocumentSnapshot doc : value.getDocuments()) {
                            GroupPost post = doc.toObject(GroupPost.class);
                            if (post != null) {
                                post.setId(doc.getId());
                                landscapePostList.add(post);
                            }
                        }
                    }
                    filterLandscapePosts();
                });
    }

    private void filterLandscapePosts() {
        landscapeFilteredPostList.clear();
        landscapeFilteredPostList.addAll(landscapePostList);
        if (landscapePostsAdapter != null) {
            landscapePostsAdapter.notifyDataSetChanged();
        }
        if (llEmptyGroupLandscape != null) {
            llEmptyGroupLandscape.setVisibility(landscapeFilteredPostList.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void showPublishDialog(GroupPost postToEdit) {
        if (selectedGroup == null) return;
        PublishPostDialog dialog = PublishPostDialog.newInstance(postToEdit);
        dialog.setOnPostPublishedListener((title, content, type, date, time, category, options, expiry, location, repeat, repeatCount, repeatEndDate, daysOfWeek, alerts, urgent, startTime, endTime, allDay) -> {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null) {
                String name = requireContext().getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE).getString("username", user.getDisplayName());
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

                db.collection("groups").document(selectedGroup.getId()).collection("posts").document(p.getId()).set(p)
                        .addOnSuccessListener(aVoid -> {
                            if (postToEdit == null) {
                                NotificationHelper.notifyNewPost(requireContext(), 
                                        selectedGroup.getId(), selectedGroup.getName(), name, content);
                            }
                        })
                        .addOnFailureListener(e -> {});
            }
        });
        dialog.show(getParentFragmentManager(), "PublishPostDialogLandscape");
    }

    @Override
    public void onLikeClick(GroupPost post) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null || selectedGroup == null) return;
        List<String> likes = post.getReactions().get("like");
        boolean alreadyLiked = likes != null && likes.contains(user.getUid());
        db.collection("groups").document(selectedGroup.getId())
                .collection("posts").document(post.getId())
                .update("reactions.like", alreadyLiked ? 
                        FieldValue.arrayRemove(user.getUid()) : FieldValue.arrayUnion(user.getUid()));
    }

    @Override
    public void onDeleteClick(GroupPost post) {
        if (selectedGroup == null) return;
        final Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_confirmation);
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        MaterialButton btnPositive = dialog.findViewById(R.id.btn_positive);
        MaterialButton btnNegative = dialog.findViewById(R.id.btn_negative);

        btnPositive.setOnClickListener(v -> {
            db.collection("groups").document(selectedGroup.getId())
                    .collection("posts").document(post.getId()).delete();
            dialog.dismiss();
        });
        btnNegative.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    @Override
    public void onEditClick(GroupPost post) {
        showPublishDialog(post);
    }

    @Override
    public void onNoteClick(GroupPost post) {
        if (post != null && post.getContent() != null) {
            Note note = new Note(post.getContent(), Color.WHITE);
            note.setTimestamp(post.getTimestamp());
            AddNoteBottomSheet sheet = AddNoteBottomSheet.newInstanceForGroupNote(note);
            sheet.show(getParentFragmentManager(), "ViewNoteBottomSheet");
        }
    }

    @Override
    public void onReportClick(GroupPost post) {
        if (selectedGroup == null) return;
        View view = getLayoutInflater().inflate(R.layout.dialog_report_post, null);
        TextInputEditText etReason = view.findViewById(R.id.etReportReason);
        MaterialButton btnCancel = view.findViewById(R.id.btnCancelReport);
        MaterialButton btnSubmit = view.findViewById(R.id.btnSubmitReport);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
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
            report.put("reporterId", mAuth.getUid());
            report.put("content", post.getContent());
            report.put("reason", reason);
            report.put("groupId", selectedGroup.getId());
            report.put("timestamp", FieldValue.serverTimestamp());

            db.collection("reports").add(report)
                .addOnSuccessListener(doc -> {
                    Toast.makeText(requireContext(), R.string.msg_report_sent, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .addOnFailureListener(e -> {
                    btnSubmit.setEnabled(true);
                    btnCancel.setEnabled(true);
                    Toast.makeText(requireContext(), getString(R.string.error_send_report_format, e.getMessage()), Toast.LENGTH_LONG).show();
                });
        });

        dialog.show();
    }

    @Override
    public void onHideUserClick(String userId) {
        Set<String> hiddenUserIds = new HashSet<>(requireContext().getSharedPreferences("hidden_users_prefs", Context.MODE_PRIVATE)
                .getStringSet("hidden_ids", new HashSet<>()));
        hiddenUserIds.add(userId);
        requireContext().getSharedPreferences("hidden_users_prefs", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("hidden_ids", hiddenUserIds)
                .apply();
        filterLandscapePosts();
        Toast.makeText(requireContext(), R.string.msg_user_hidden, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onVoteClick(GroupPost post, int index) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null || selectedGroup == null) return;
        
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
        db.collection("groups").document(selectedGroup.getId()).collection("posts").document(post.getId()).update(updates);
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

        AddReminderBottomSheet bottomSheet = AddReminderBottomSheet.newInstance(tempReminder, null);
        bottomSheet.show(getParentFragmentManager(), "AddReminderBottomSheetFromGroup");
    }
}

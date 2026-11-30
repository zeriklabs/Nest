package com.pixelfox.agenda;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.pixelfox.agenda.utils.AvatarHelper;
import com.google.android.material.imageview.ShapeableImageView;

import java.util.List;

public class GroupMembersAdapter extends RecyclerView.Adapter<GroupMembersAdapter.MemberViewHolder> {

    public interface OnMemberInteractionListener {
        void onMakeAdmin(UserDetail user);
        void onRemoveAdmin(UserDetail user);
        void onRemoveMember(UserDetail user);
    }

    private final List<UserDetail> memberList;
    private final List<String> adminIds;
    private final String currentUserId;
    private final boolean isCurrentUserAdmin;
    private final OnMemberInteractionListener listener;

    private String getSafeName(Context context, String name) {
        if (name == null || name.trim().isEmpty()) return context.getString(R.string.default_username);
        if (name.length() > 20 && !name.contains(" ")) return context.getString(R.string.default_username);
        return name;
    }

    public GroupMembersAdapter(List<UserDetail> memberList, List<String> adminIds, String currentUserId, OnMemberInteractionListener listener) {
        this.memberList = memberList;
        this.adminIds = adminIds;
        this.currentUserId = currentUserId;
        this.isCurrentUserAdmin = adminIds.contains(currentUserId);
        this.listener = listener;
    }

    @NonNull
    @Override
    public MemberViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_group_member, parent, false);
        return new MemberViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MemberViewHolder holder, int position) {
        UserDetail user = memberList.get(position);
        Context context = holder.itemView.getContext();
        
        String safeName = getSafeName(context, user.getName());
        holder.tvName.setText(safeName);
        
        String identifier = user.getUserIdentifier();
        if (identifier != null && identifier.length() > 20 && !identifier.contains(" ")) {
            holder.tvId.setText("");
        } else {
            holder.tvId.setText(identifier != null ? identifier : "");
        }

        boolean isAdmin = adminIds.contains(user.getUid());
        holder.tvRole.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        holder.tvRole.setText("Administrador");

        if (user.getPhotoUrl() != null && !user.getPhotoUrl().isEmpty()) {
            Glide.with(context)
                    .load(user.getPhotoUrl())
                    .override(256, 256)
                    .centerCrop()
                    .dontAnimate()
                    .placeholder(AvatarHelper.getInitialAvatar(context, safeName))
                    .error(AvatarHelper.getInitialAvatar(context, safeName))
                    .into(holder.ivPhoto);
        } else {
            holder.ivPhoto.setImageDrawable(AvatarHelper.getInitialAvatar(context, safeName));
        }

        if (isCurrentUserAdmin && !user.getUid().equals(currentUserId)) {
            holder.btnOptions.setVisibility(View.VISIBLE);
            holder.btnOptions.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(v.getContext(), v);
                if (!isAdmin) {
                    popup.getMenu().add("Hacer administrador");
                } else {
                    popup.getMenu().add("Quitar administrador");
                }
                popup.getMenu().add("Eliminar del grupo");
                
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getTitle().equals("Hacer administrador")) {
                        listener.onMakeAdmin(user);
                    } else if (item.getTitle().equals("Quitar administrador")) {
                        listener.onRemoveAdmin(user);
                    } else if (item.getTitle().equals("Eliminar del grupo")) {
                        listener.onRemoveMember(user);
                    }
                    return true;
                });
                popup.show();
            });
        } else {
            holder.btnOptions.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return memberList.size();
    }

    static class MemberViewHolder extends RecyclerView.ViewHolder {
        ShapeableImageView ivPhoto;
        TextView tvName, tvRole, tvId;
        ImageButton btnOptions;

        public MemberViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPhoto = itemView.findViewById(R.id.ivMemberPhoto);
            tvName = itemView.findViewById(R.id.tvMemberName);
            tvRole = itemView.findViewById(R.id.tvMemberRole);
            tvId = itemView.findViewById(R.id.tvMemberId);
            btnOptions = itemView.findViewById(R.id.btnMemberOptions);
        }
    }

    public static class UserDetail {
        private String uid;
        private String name;
        private String photoUrl;
        private String userIdentifier;

        public UserDetail(String uid, String name, String photoUrl) {
            this(uid, name, photoUrl, null);
        }

        public UserDetail(String uid, String name, String photoUrl, String userIdentifier) {
            this.uid = uid;
            this.name = name;
            this.photoUrl = photoUrl;
            this.userIdentifier = userIdentifier;
        }

        public String getUid() { return uid; }
        public String getName() { return name; }
        public String getPhotoUrl() { return photoUrl; }
        public String getUserIdentifier() { return userIdentifier; }
    }
}

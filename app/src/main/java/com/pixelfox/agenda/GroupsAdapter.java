package com.pixelfox.agenda;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GroupsAdapter extends RecyclerView.Adapter<GroupsAdapter.GroupViewHolder> {

    private final List<Group> groupList;
    private final OnGroupClickListener listener;
    private final Map<String, Integer> unreadCounts = new HashMap<>();

    public interface OnGroupClickListener {
        void onGroupClick(Group group);
    }

    public GroupsAdapter(List<Group> groupList, OnGroupClickListener listener) {
        this.groupList = groupList;
        this.listener = listener;
    }

    public void setUnreadCount(String groupId, int count) {
        unreadCounts.put(groupId, count);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public GroupViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_group, parent, false);
        return new GroupViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull GroupViewHolder holder, int position) {
        Group group = groupList.get(position);
        holder.tvGroupName.setText(group.getName());
        holder.tvInviteCode.setText(group.getInviteCode());
        int memberCount = group.getMemberIds() != null ? group.getMemberIds().size() : 0;
        holder.tvMemberCount.setText(memberCount + (memberCount == 1 ? " miembro" : " miembros"));

        Integer count = unreadCounts.get(group.getId());
        if (count != null && count > 0) {
            holder.tvBadge.setVisibility(View.VISIBLE);
            holder.tvBadge.setText(String.valueOf(count));
        } else {
            holder.tvBadge.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onGroupClick(group);
            }
        });
    }

    @Override
    public int getItemCount() {
        return groupList.size();
    }

    static class GroupViewHolder extends RecyclerView.ViewHolder {
        TextView tvGroupName, tvInviteCode, tvMemberCount, tvBadge;

        public GroupViewHolder(@NonNull View itemView) {
            super(itemView);
            tvGroupName = itemView.findViewById(R.id.tvGroupName);
            tvInviteCode = itemView.findViewById(R.id.tvInviteCode);
            tvMemberCount = itemView.findViewById(R.id.tvMemberCount);
            tvBadge = itemView.findViewById(R.id.tvNewPostsBadge);
        }
    }
}

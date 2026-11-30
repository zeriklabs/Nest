package com.pixelfox.agenda;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.TypedValue;
import android.text.format.DateUtils;
import android.text.util.Linkify;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.pixelfox.agenda.utils.AvatarHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.chip.Chip;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.auth.FirebaseAuth;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class GroupPostsAdapter extends RecyclerView.Adapter<GroupPostsAdapter.PostViewHolder> {

    private final List<GroupPost> postList;
    private final OnPostInteractionListener listener;
    private final String currentUserId;
    private final List<String> groupAdminIds;
    private final Map<String, GroupMembersAdapter.UserDetail> memberProfiles;
    private final FirebaseAnalytics mFirebaseAnalytics;

    public interface OnPostInteractionListener {
        void onLikeClick(GroupPost post);
        void onDeleteClick(GroupPost post);
        void onEditClick(GroupPost post);
        void onVoteClick(GroupPost post, int optionIndex);
        void onAddToCalendarClick(GroupPost post);
        void onReportClick(GroupPost post);
        void onHideUserClick(String userId);
        void onNoteClick(GroupPost post);
    }

    private final Context context;

    private String getSafeName(String name) {
        if (name == null || name.trim().isEmpty()) return context.getString(R.string.default_username);
        if (name.length() > 20 && !name.contains(" ")) return context.getString(R.string.default_username);
        return name;
    }

    public GroupPostsAdapter(Context context, List<GroupPost> postList, List<String> groupAdminIds, Map<String, GroupMembersAdapter.UserDetail> memberProfiles, OnPostInteractionListener listener) {
        this.context = context;
        this.postList = postList;
        this.groupAdminIds = groupAdminIds;
        this.memberProfiles = memberProfiles;
        this.listener = listener;
        this.currentUserId = FirebaseAuth.getInstance().getCurrentUser() != null ? 
                FirebaseAuth.getInstance().getCurrentUser().getUid() : "";
        this.mFirebaseAnalytics = FirebaseAnalytics.getInstance(context);
    }

    private void logInteraction(String eventName, GroupPost post) {
        Bundle bundle = new Bundle();
        bundle.putString(FirebaseAnalytics.Param.ITEM_ID, post.getId());
        bundle.putString(FirebaseAnalytics.Param.ITEM_NAME, post.getTitle() != null ? post.getTitle() : "Untitled");
        bundle.putString(FirebaseAnalytics.Param.CONTENT_TYPE, post.getType().name());
        mFirebaseAnalytics.logEvent(eventName, bundle);
    }

    @NonNull
    @Override
    public PostViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_group_post, parent, false);
        return new PostViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PostViewHolder holder, int position) {
        GroupPost post = postList.get(position);
        
        GroupMembersAdapter.UserDetail authorProfile = memberProfiles.get(post.getAuthorId());
        String authorName = getSafeName((authorProfile != null) ? authorProfile.getName() : post.getAuthorName());
        String photoUrl = (authorProfile != null) ? authorProfile.getPhotoUrl() : post.getAuthorPhotoUrl();

        holder.tvAuthor.setText(authorName);
        holder.tvContent.setText(post.getContent());
        
        // Habilitar enlaces en el contenido del post
        Linkify.addLinks(holder.tvContent, Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES | Linkify.PHONE_NUMBERS);
        // Modernización: Uso de ContextCompat para obtener colores
        holder.tvContent.setLinkTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.holo_blue_dark));

        if (photoUrl != null && !photoUrl.isEmpty()) {
            Glide.with(holder.itemView.getContext())
                    .load(photoUrl)
                    .override(256, 256)
                    .centerCrop()
                    .dontAnimate()
                    .placeholder(AvatarHelper.getInitialAvatar(context, authorName))
                    .error(AvatarHelper.getInitialAvatar(context, authorName))
                    .into(holder.ivAuthorPhoto);
        } else {
            holder.ivAuthorPhoto.setImageDrawable(AvatarHelper.getInitialAvatar(context, authorName));
        }
        
        CharSequence timeAgo = DateUtils.getRelativeTimeSpanString(
                post.getTimestamp(), 
                System.currentTimeMillis(), 
                DateUtils.MINUTE_IN_MILLIS);
        holder.tvTime.setText(timeAgo);

        if (post.getTitle() != null && !post.getTitle().isEmpty()) {
            holder.tvTitle.setVisibility(View.VISIBLE);
            holder.tvTitle.setText(post.getTitle());
            Linkify.addLinks(holder.tvTitle, Linkify.WEB_URLS);
        } else {
            holder.tvTitle.setVisibility(View.GONE);
        }

        if (post.getType() == GroupPost.Type.POLL) {
            holder.chipType.setVisibility(View.GONE);
            holder.layoutPoll.setVisibility(View.VISIBLE);
            holder.tvPostAnnouncement.setVisibility(View.GONE);
            holder.cardTaskDetails.setVisibility(View.GONE);
            holder.cardNoteDetails.setVisibility(View.GONE);
            setupPollView(holder, post);
        } else if (post.getType() == GroupPost.Type.TASK) {
            String category = post.getTaskCategory();
            boolean isEvent = "Evento".equals(category);
            
            // Ocultar chip inferior para evitar redundancia
            holder.chipType.setVisibility(View.GONE);
            
            holder.layoutPoll.setVisibility(View.GONE);
            holder.tvPollStatus.setVisibility(View.GONE);
            
            // Nueva visualización de tarea
            holder.tvPostAnnouncement.setVisibility(View.VISIBLE);
            holder.tvPostAnnouncement.setText(context.getString(R.string.task_announcement));
            holder.cardTaskDetails.setVisibility(View.VISIBLE);
            holder.cardNoteDetails.setVisibility(View.GONE);
            holder.tvTaskName.setText(post.getTitle());
            holder.tvTaskDate.setText(post.getTaskDate());

            if (isEvent) {
                // Estilo Modern Brief para eventos en grupos
                boolean isMultiDay = post.getTaskEndDate() != null && !post.getTaskEndDate().isEmpty() && !post.getTaskEndDate().equals(post.getTaskDate());
                
                // Los eventos en grupos siempre se muestran activos (sin tachar ni atenuar) para el historial del muro
                int colorAttr = isMultiDay ? com.google.android.material.R.attr.colorPrimary : com.google.android.material.R.attr.colorTertiary;
                
                int colorValue = MaterialColors.getColor(context, colorAttr, Color.GREEN);
                int onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
                int onSurfaceVariant = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);

                holder.cardTaskDetails.setCardBackgroundColor(MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurface, Color.WHITE));
                holder.cardTaskDetails.setStrokeColor(ColorStateList.valueOf(colorValue));
                holder.cardTaskDetails.setStrokeWidth(isMultiDay ? 4 : 2);
                
                // Siempre activo
                holder.cardTaskDetails.setAlpha(1.0f);
                holder.tvTaskName.setPaintFlags(holder.tvTaskName.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));

                if (holder.eventAccentBar != null) {
                    holder.eventAccentBar.setVisibility(View.VISIBLE);
                    holder.eventAccentBar.setBackgroundColor(colorValue);
                }

                holder.tvTaskName.setTextColor(onSurface);
                holder.tvTaskDate.setTextColor(onSurfaceVariant);
                holder.tvTaskTime.setTextColor(onSurfaceVariant);
                holder.tvTaskLocation.setTextColor(colorValue);
                holder.tvTaskNotes.setTextColor(onSurfaceVariant);
                
                holder.tvTaskDate.setAlpha(1.0f);
                holder.tvTaskTime.setAlpha(1.0f);
                
                // Iconos con el color del evento
                holder.btnExportTask.setColorFilter(colorValue);
                if (holder.ivIconDate != null) holder.ivIconDate.setColorFilter(colorValue);
                if (holder.ivIconTime != null) holder.ivIconTime.setColorFilter(colorValue);
                if (holder.ivIconLocation != null) holder.ivIconLocation.setColorFilter(colorValue);
                
                if (post.isTaskAllDay()) {
                    holder.tvTaskTime.setText(R.string.all_day_label);
                } else {
                    holder.tvTaskTime.setText(String.format("%s - %s", post.getTaskStartTime(), post.getTaskEndTime()));
                }
            } else {
                // Estilo normal y urgente para tareas en grupos
                TypedValue typedValue = new TypedValue();
                context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurface, typedValue, true);
                holder.cardTaskDetails.setCardBackgroundColor(typedValue.data);
                
                if (post.isUrgent()) {
                    int errorColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorError, Color.RED);
                    holder.cardTaskDetails.setStrokeColor(ColorStateList.valueOf(errorColor));
                    holder.cardTaskDetails.setStrokeWidth(2);
                    // Solo borde rojo para urgentes, sin franja
                    if (holder.eventAccentBar != null) holder.eventAccentBar.setVisibility(View.GONE);
                } else {
                    context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOutlineVariant, typedValue, true);
                    holder.cardTaskDetails.setStrokeColor(ColorStateList.valueOf(typedValue.data));
                    holder.cardTaskDetails.setStrokeWidth(1);
                    if (holder.eventAccentBar != null) holder.eventAccentBar.setVisibility(View.GONE);
                }

                context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurface, typedValue, true);
                holder.tvTaskName.setTextColor(typedValue.data);
                
                context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant, typedValue, true);
                int subColor = typedValue.data;
                holder.tvTaskDate.setTextColor(subColor);
                holder.tvTaskTime.setTextColor(subColor);
                holder.tvTaskLocation.setTextColor(subColor);
                holder.tvTaskNotes.setTextColor(subColor);
                
                holder.btnExportTask.setColorFilter(null);
                if (holder.ivIconDate != null) holder.ivIconDate.setColorFilter(null);
                if (holder.ivIconTime != null) holder.ivIconTime.setColorFilter(null);
                if (holder.ivIconLocation != null) holder.ivIconLocation.setColorFilter(null);

                holder.tvTaskTime.setText(post.getTaskTime());
            }

            if (post.getTaskLocation() != null && !post.getTaskLocation().isEmpty()) {
                holder.layoutTaskLocation.setVisibility(View.VISIBLE);
                holder.tvTaskLocation.setText(post.getTaskLocation());
            } else {
                holder.layoutTaskLocation.setVisibility(View.GONE);
            }

            if (post.getContent() != null && !post.getContent().isEmpty()) {
                holder.tvTaskNotes.setVisibility(View.VISIBLE);
                holder.tvTaskNotes.setText(post.getContent());
                Linkify.addLinks(holder.tvTaskNotes, Linkify.ALL);
            } else {
                holder.tvTaskNotes.setVisibility(View.GONE);
            }

            holder.btnExportTask.setOnClickListener(v -> {
                logInteraction("add_to_calendar_click", post);
                if (listener != null) listener.onAddToCalendarClick(post);
            });

            // Ocultar título y contenido estándar para evitar duplicación
            holder.tvTitle.setVisibility(View.GONE);
            holder.tvContent.setVisibility(View.GONE);

        } else {
            holder.layoutPoll.setVisibility(View.GONE);
            holder.tvPollStatus.setVisibility(View.GONE);
            holder.tvPostAnnouncement.setVisibility(View.GONE);
            holder.cardTaskDetails.setVisibility(View.GONE);
            if (post.getType() == GroupPost.Type.NOTE) {
                holder.chipType.setVisibility(View.GONE);
                holder.tvPostAnnouncement.setVisibility(View.VISIBLE);
                holder.tvPostAnnouncement.setText(context.getString(R.string.note_announcement));
                holder.cardNoteDetails.setVisibility(View.VISIBLE);
                holder.tvNoteContent.setText(post.getContent());
                Linkify.addLinks(holder.tvNoteContent, Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES);
                holder.tvNoteContent.setLinksClickable(false);
                holder.tvContent.setVisibility(View.GONE);

                View.OnClickListener noteClickListener = v -> {
                    logInteraction("open_group_note_click", post);
                    if (listener != null) listener.onNoteClick(post);
                };
                holder.cardNoteDetails.setOnClickListener(noteClickListener);
                holder.tvNoteContent.setOnClickListener(noteClickListener);
            } else {
                holder.chipType.setVisibility(View.GONE);
                holder.tvPostAnnouncement.setVisibility(View.GONE);
                holder.cardNoteDetails.setVisibility(View.GONE);
                holder.tvContent.setVisibility(View.VISIBLE);
            }
        }

        Map<String, List<String>> reactions = post.getReactions();
        List<String> likes = reactions.get("like");
        int count = (likes != null) ? likes.size() : 0;
        holder.tvLikeCount.setText(String.valueOf(count));

        boolean isLiked = likes != null && likes.contains(currentUserId);
        holder.ivLike.setImageResource(R.drawable.ic_favorite);
        holder.ivLike.setColorFilter(isLiked ? Color.RED : MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutline, Color.GRAY));

        holder.layoutReactions.setVisibility(View.VISIBLE);
        holder.layoutReactions.setOnClickListener(v -> {
            logInteraction("like_post_click", post);
            holder.ivLike.animate().scaleX(1.3f).scaleY(1.3f).setDuration(120).withEndAction(() -> {
                holder.ivLike.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
            }).start();
            if (listener != null) listener.onLikeClick(post);
        });

        boolean isAuthor = post.getAuthorId().equals(currentUserId);
        boolean isAdmin = groupAdminIds != null && groupAdminIds.contains(currentUserId);
        
        // El botón de opciones debe estar siempre visible para permitir reportar/ocultar
        holder.btnOptions.setVisibility(View.VISIBLE);
        holder.btnOptions.setOnClickListener(v -> showPostMenu(v, post, isAuthor, isAdmin));
    }

    private void setupPollView(PostViewHolder holder, GroupPost post) {
        holder.layoutPoll.removeAllViews();
        List<String> options = post.getPollOptions();
        Map<String, List<String>> votes = post.getPollVotes();
        
        int totalVotes = 0;
        if (votes != null) {
            for (List<String> userList : votes.values()) if (userList != null) totalVotes += userList.size();
        }

        long now = System.currentTimeMillis();
        boolean isExpired = post.getExpiryTimestamp() > 0 && now > post.getExpiryTimestamp();
        
        holder.tvPollStatus.setVisibility(View.VISIBLE);
        if (isExpired) {
            holder.tvPollStatus.setText("Encuesta finalizada");
            holder.tvPollStatus.setTextColor(Color.RED);
        } else if (post.getExpiryTimestamp() > 0) {
            holder.tvPollStatus.setText("Expira en: " + getRemainingTime(post.getExpiryTimestamp() - now));
            holder.tvPollStatus.setTextColor(Color.GRAY);
        } else {
            holder.tvPollStatus.setText(R.string.no_limit_poll);
            holder.tvPollStatus.setTextColor(Color.GRAY);
        }

        for (int i = 0; i < options.size(); i++) {
            View pollOptionView = LayoutInflater.from(holder.itemView.getContext()).inflate(R.layout.layout_poll_option, holder.layoutPoll, false);
            TextView tvName = pollOptionView.findViewById(R.id.tvOptionName);
            TextView tvPercent = pollOptionView.findViewById(R.id.tvOptionPercent);
            ProgressBar progress = pollOptionView.findViewById(R.id.progressOption);
            MaterialButton btnVote = pollOptionView.findViewById(R.id.btnVoteOption);

            List<String> optionVotes = votes != null ? votes.get(String.valueOf(i)) : null;
            int count = (optionVotes != null) ? optionVotes.size() : 0;
            int percent = (totalVotes > 0) ? (count * 100 / totalVotes) : 0;

            tvName.setText(options.get(i));
            tvPercent.setText(percent + "% (" + count + ")");
            progress.setProgress(percent);

            boolean userVotedThis = optionVotes != null && optionVotes.contains(currentUserId);
            btnVote.setIconResource(userVotedThis ? R.drawable.ic_check : R.drawable.ic_add);
            btnVote.setEnabled(!isExpired);

            final int index = i;
            btnVote.setOnClickListener(v -> { 
                logInteraction("vote_poll_click", post);
                if (listener != null) listener.onVoteClick(post, index); 
            });
            holder.layoutPoll.addView(pollOptionView);
        }
    }

    private String getRemainingTime(long millis) {
        long days = TimeUnit.MILLISECONDS.toDays(millis);
        long hours = TimeUnit.MILLISECONDS.toHours(millis) % 24;
        long mins = TimeUnit.MILLISECONDS.toMinutes(millis) % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hours > 0) sb.append(hours).append("h ");
        sb.append(mins).append("m");
        return sb.toString();
    }

    private void showPostMenu(View v, GroupPost post, boolean isAuthor, boolean isAdmin) {
        PopupMenu popup = new PopupMenu(v.getContext(), v);
        if (isAuthor) popup.getMenu().add(context.getString(R.string.btn_edit));
        if (isAuthor || isAdmin) popup.getMenu().add(context.getString(R.string.delete_label));
        if (!isAuthor) {
            popup.getMenu().add(context.getString(R.string.report_post_menu));
            popup.getMenu().add(context.getString(R.string.hide_all_from_user));
        }
        popup.setOnMenuItemClickListener(item -> {
            CharSequence titleSeq = item.getTitle();
            if (titleSeq == null) return false;
            String title = titleSeq.toString();
            if (title.equals(context.getString(R.string.delete_label))) listener.onDeleteClick(post);
            else if (title.equals(context.getString(R.string.btn_edit))) listener.onEditClick(post);
            else if (title.equals(context.getString(R.string.report_post_menu))) listener.onReportClick(post);
            else if (title.equals(context.getString(R.string.hide_all_from_user))) listener.onHideUserClick(post.getAuthorId());
            return true;
        });
        popup.show();
    }

    @Override
    public int getItemCount() { return postList.size(); }

    static class PostViewHolder extends RecyclerView.ViewHolder {
        TextView tvAuthor, tvTime, tvTitle, tvContent, tvLikeCount, tvPollStatus;
        TextView tvTaskName, tvTaskDate, tvTaskTime, tvTaskLocation, tvTaskNotes;
        TextView tvNoteContent, tvPostAnnouncement;
        ShapeableImageView ivAuthorPhoto;
        ImageView ivLike, ivIconDate, ivIconTime, ivIconLocation;
        View eventAccentBar;
        ImageButton btnOptions, btnExportTask;
        Chip chipType;
        LinearLayout layoutReactions, layoutPoll, layoutTaskLocation;
        MaterialCardView cardTaskDetails, cardNoteDetails;

        public PostViewHolder(@NonNull View itemView) {
            super(itemView);
            tvAuthor = itemView.findViewById(R.id.tvPostAuthor);
            tvTime = itemView.findViewById(R.id.tvPostTime);
            tvTitle = itemView.findViewById(R.id.tvPostTitle);
            tvContent = itemView.findViewById(R.id.tvPostContent);
            ivAuthorPhoto = itemView.findViewById(R.id.ivPostAuthor);
            btnOptions = itemView.findViewById(R.id.btnPostOptions);
            chipType = itemView.findViewById(R.id.chipType);
            tvLikeCount = itemView.findViewById(R.id.tvLikeCount);
            ivLike = itemView.findViewById(R.id.ivLike);
            layoutReactions = itemView.findViewById(R.id.layoutReactions);
            layoutPoll = itemView.findViewById(R.id.layoutPollContainer);
            tvPollStatus = itemView.findViewById(R.id.tvPollStatus);
            
            tvPostAnnouncement = itemView.findViewById(R.id.tvPostAnnouncement);
            cardTaskDetails = itemView.findViewById(R.id.cardTaskDetails);
            eventAccentBar = itemView.findViewById(R.id.eventAccentBar);
            tvTaskName = itemView.findViewById(R.id.tvTaskName);
            tvTaskDate = itemView.findViewById(R.id.tvTaskDate);
            tvTaskTime = itemView.findViewById(R.id.tvTaskTime);
            tvTaskLocation = itemView.findViewById(R.id.tvTaskLocation);
            tvTaskNotes = itemView.findViewById(R.id.tvTaskNotes);
            btnExportTask = itemView.findViewById(R.id.btnExportTask);
            layoutTaskLocation = itemView.findViewById(R.id.layoutTaskLocation);
            
            ivIconDate = itemView.findViewById(R.id.ivIconDate);
            ivIconTime = itemView.findViewById(R.id.ivIconTime);
            ivIconLocation = itemView.findViewById(R.id.ivIconLocation);

            cardNoteDetails = itemView.findViewById(R.id.cardNoteDetails);
            tvNoteContent = itemView.findViewById(R.id.tvNoteContent);
        }
    }
}

package com.pixelfox.agenda;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class ClassPreviewAdapter extends RecyclerView.Adapter<ClassPreviewAdapter.ViewHolder> {

    public static class PreviewInfo {
        public ClassItem subject;
        public ClassItem.ScheduleSession session;
        public String date;

        public PreviewInfo(ClassItem subject, ClassItem.ScheduleSession session, String date) {
            this.subject = subject;
            this.session = session;
            this.date = date;
        }
    }

    private List<PreviewInfo> classList;

    public ClassPreviewAdapter(List<PreviewInfo> classList) {
        this.classList = classList;
    }

    public void updateList(List<PreviewInfo> newList) {
        this.classList = newList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_class_preview, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        PreviewInfo info = classList.get(position);
        ClassItem item = info.subject;
        ClassItem.ScheduleSession session = info.session;
        
        String startTime = session.getStartTimeForDate(info.date);
        String endTime = session.getEndTimeForDate(info.date);
        
        holder.tvClassName.setText(item.getSubject());
        holder.tvClassTime.setText(startTime + " - " + endTime);
        holder.tvClassroom.setText(session.getClassroom());

        if (item.getColor() != null && !item.getColor().isEmpty()) {
            try {
                holder.vColorIndicator.setBackgroundColor(Color.parseColor(item.getColor()));
            } catch (Exception e) {
                holder.vColorIndicator.setBackgroundColor(Color.GRAY);
            }
        } else {
            holder.vColorIndicator.setBackgroundColor(Color.GRAY);
        }
    }

    @Override
    public int getItemCount() {
        return classList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvClassName, tvClassTime, tvClassroom;
        View vColorIndicator;

        ViewHolder(View itemView) {
            super(itemView);
            tvClassName = itemView.findViewById(R.id.tvClassName);
            tvClassTime = itemView.findViewById(R.id.tvClassTime);
            tvClassroom = itemView.findViewById(R.id.tvClassroom);
            vColorIndicator = itemView.findViewById(R.id.vColorIndicator);
        }
    }
}

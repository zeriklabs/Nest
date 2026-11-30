package com.pixelfox.agenda;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class ClassScheduleAdapter extends RecyclerView.Adapter<ClassScheduleAdapter.ClassViewHolder> {

    public interface OnClassClickListener {
        void onClassClick(ClassItem.SessionInfo info);
        void onClassLongClick(ClassItem.SessionInfo info);
    }

    private final List<ClassItem.SessionInfo> sessionList;
    private final OnClassClickListener listener;

    public ClassScheduleAdapter(List<ClassItem.SessionInfo> sessionList, OnClassClickListener listener) {
        this.sessionList = sessionList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ClassViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_clase_horario, parent, false);
        return new ClassViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ClassViewHolder holder, int position) {
        ClassItem.SessionInfo info = sessionList.get(position);
        ClassItem subject = info.subject;
        ClassItem.ScheduleSession session = info.session;

        holder.tvMateria.setText(getSubjectInitials(subject.getSubject()));
        holder.tvGrupo.setText(subject.getGroupName());
        holder.tvHorario.setText(String.format("%s - %s", session.getStartTime(), session.getEndTime()));
        holder.tvDia.setText(StorageHelper.getLocalizedDayAbbreviation(holder.itemView.getContext(), session.getDay()));
        holder.tvAula.setText(session.getClassroom());

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onClassClick(info);
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onClassLongClick(info);
                return true;
            }
            return false;
        });
    }


    private String getSubjectInitials(String subject) {
        if (subject == null || subject.isEmpty()) {
            return "";
        }
        StringBuilder initials = new StringBuilder();
        for (String s : subject.split(" ")) {
            if (!s.isEmpty() && !s.equalsIgnoreCase("y") && !s.equalsIgnoreCase("de")) {
                initials.append(s.charAt(0));
            }
        }
        return initials.toString().toUpperCase();
    }

    @Override
    public int getItemCount() {
        return sessionList.size();
    }

    static class ClassViewHolder extends RecyclerView.ViewHolder {
        TextView tvMateria, tvGrupo, tvHorario, tvDia, tvAula;

        public ClassViewHolder(@NonNull View itemView) {
            super(itemView);
            tvMateria = itemView.findViewById(R.id.tvMateria);
            tvGrupo = itemView.findViewById(R.id.tvGrupo);
            tvHorario = itemView.findViewById(R.id.tvHorario);
            tvDia = itemView.findViewById(R.id.tvDia);
            tvAula = itemView.findViewById(R.id.tvAula);
        }
    }
}

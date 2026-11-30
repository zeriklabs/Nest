package com.pixelfox.agenda;

import android.app.Dialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

import com.google.android.material.button.MaterialButton;

public class ClassDetailDialog extends DialogFragment {

    private static final String ARG_CLASS_ITEM = "class_item";
    private static final String ARG_SESSION = "session";
    private OnScheduleEditedListener onScheduleEditedListener;

    public interface OnScheduleEditedListener {
        void onScheduleEdited(ClassItem editedClass);
        void onClassDeleted(ClassItem classItem);
    }

    public void setOnScheduleEditedListener(OnScheduleEditedListener listener) {
        this.onScheduleEditedListener = listener;
    }

    public static ClassDetailDialog newInstance(ClassItem classItem, ClassItem.ScheduleSession session) {
        ClassDetailDialog fragment = new ClassDetailDialog();
        Bundle args = new Bundle();
        args.putSerializable(ARG_CLASS_ITEM, classItem);
        args.putSerializable(ARG_SESSION, session);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_class_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        TextView tvSubjectTitle = view.findViewById(R.id.tv_subject_title);
        TextView tvGroupValue = view.findViewById(R.id.tv_group_value);
        TextView tvTeacherValue = view.findViewById(R.id.tv_teacher_value);
        View llTeacherDetail = view.findViewById(R.id.ll_teacher_detail);
        TextView tvClassroomValue = view.findViewById(R.id.tv_classroom_value);
        TextView tvDayValue = view.findViewById(R.id.tv_day_value);
        TextView tvTimeValue = view.findViewById(R.id.tv_time_value);
        MaterialButton btnClose = view.findViewById(R.id.btn_close);
        MaterialButton btnEdit = view.findViewById(R.id.btn_edit);
        MaterialButton btnDelete = view.findViewById(R.id.btn_delete);

        if (getArguments() != null) {
            ClassItem classItem = (ClassItem) getArguments().getSerializable(ARG_CLASS_ITEM);
            ClassItem.ScheduleSession session = (ClassItem.ScheduleSession) getArguments().getSerializable(ARG_SESSION);
            
            if (classItem != null) {
                tvSubjectTitle.setText(classItem.getSubject());
                tvGroupValue.setText(TextUtils.isEmpty(classItem.getGroupName()) ? "N/A" : classItem.getGroupName());
                
                if (!TextUtils.isEmpty(classItem.getTeacher())) {
                    tvTeacherValue.setText(classItem.getTeacher());
                    llTeacherDetail.setVisibility(View.VISIBLE);
                } else {
                    llTeacherDetail.setVisibility(View.GONE);
                }

                if (session != null) {
                    tvDayValue.setText(StorageHelper.getLocalizedDayName(requireContext(), session.getDay()));
                    String time = session.getStartTime() + " - " + session.getEndTime();
                    tvTimeValue.setText(time);
                    tvClassroomValue.setText(TextUtils.isEmpty(session.getClassroom()) ? "N/A" : session.getClassroom());
                } else {
                    tvDayValue.setText("-");
                    tvTimeValue.setText("-");
                    tvClassroomValue.setText("N/A");
                }

                btnEdit.setOnClickListener(v -> {
                    EditScheduleDialog editDialog = EditScheduleDialog.newInstance(classItem, session);
                    editDialog.setOnScheduleEditedListener(editedClass -> {
                        if (onScheduleEditedListener != null) {
                            onScheduleEditedListener.onScheduleEdited(editedClass);
                        }
                        dismiss();
                    });
                    editDialog.show(getParentFragmentManager(), "EditScheduleDialog");
                });

                btnDelete.setOnClickListener(v -> {
                    showDeleteConfirmation(classItem);
                });
            }
        }

        btnClose.setOnClickListener(v -> dismiss());
    }

    private void showDeleteConfirmation(ClassItem classItem) {
        final Dialog confirmDialog = new Dialog(requireContext());
        confirmDialog.setContentView(R.layout.dialog_confirmation);

        if (confirmDialog.getWindow() != null) {
            confirmDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        TextView tvTitle = confirmDialog.findViewById(R.id.tv_dialog_title);
        TextView tvMessage = confirmDialog.findViewById(R.id.tv_dialog_message);
        MaterialButton btnPositive = confirmDialog.findViewById(R.id.btn_positive);
        MaterialButton btnNegative = confirmDialog.findViewById(R.id.btn_negative);

        tvTitle.setText("Eliminar clase");
        tvMessage.setText("¿Estás seguro de que quieres eliminar esta clase del horario?");
        btnPositive.setText(R.string.delete_label);
        btnNegative.setText(R.string.cancel);

        btnPositive.setOnClickListener(v1 -> {
            if (onScheduleEditedListener != null) {
                onScheduleEditedListener.onClassDeleted(classItem);
            }
            confirmDialog.dismiss();
            dismiss();
        });

        btnNegative.setOnClickListener(v1 -> confirmDialog.dismiss());

        confirmDialog.show();
        if (confirmDialog.getWindow() != null) {
            confirmDialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null) {
            getDialog().getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}

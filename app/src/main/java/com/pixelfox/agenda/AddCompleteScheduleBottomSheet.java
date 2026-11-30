package com.pixelfox.agenda;

import android.app.Dialog;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.List;

public class AddCompleteScheduleBottomSheet extends BottomSheetDialogFragment {

    private OnCompleteScheduleAddedListener listener;
    private final List<ClassItem> tempClassList = new ArrayList<>();
    private TextView tvClassesCount;

    public interface OnCompleteScheduleAddedListener {
        void onCompleteScheduleAdded(List<ClassItem> classes);
    }

    public void setOnCompleteScheduleAddedListener(OnCompleteScheduleAddedListener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(dialogInterface -> {
            BottomSheetDialog d = (BottomSheetDialog) dialogInterface;
            FrameLayout bottomSheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                
                if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                    behavior.setSkipCollapsed(true);
                    ViewGroup.LayoutParams layoutParams = bottomSheet.getLayoutParams();
                    if (layoutParams != null) {
                        layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    }
                    bottomSheet.setLayoutParams(layoutParams);
                } else {
                    behavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
                }
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_add_complete_schedule, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvClassesCount = view.findViewById(R.id.tvClassesCount);

        view.findViewById(R.id.btnCloseSchedule).setOnClickListener(v -> dismiss());

        view.findViewById(R.id.btnAddClass).setOnClickListener(v -> {
            showAddClassDialog();
        });

        view.findViewById(R.id.btnSaveSchedule).setOnClickListener(v -> {
            if (listener != null && !tempClassList.isEmpty()) {
                listener.onCompleteScheduleAdded(new ArrayList<>(tempClassList));
            }
            dismiss();
        });
    }

    private void showAddClassDialog() {
        // Combinamos las clases ya guardadas con las temporales para validar traslapes
        List<ClassItem> allExisting = StorageHelper.loadClasses(requireContext());
        if (allExisting == null) allExisting = new ArrayList<>();
        allExisting.addAll(tempClassList);

        AddScheduleDialog dialog = new AddScheduleDialog(allExisting);
        dialog.setOnScheduleAddedListener(classItems -> {
            tempClassList.addAll(classItems);
            updateClassesLabel();
        });
        dialog.show(getChildFragmentManager(), "AddScheduleDialogInner");
    }

    private void updateClassesLabel() {
        if (tempClassList.isEmpty()) {
            tvClassesCount.setText(R.string.no_subjects_added_yet);
        } else {
            tvClassesCount.setText(getString(R.string.ready_to_save_tasks_format, tempClassList.size()));
        }
    }
}

package com.pixelfox.agenda;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class TipsActivity extends AppCompatActivity {

    private ViewPager2 viewPager;
    private MaterialButton btnPrev, btnNext;
    private LinearLayout layoutDots;
    private List<Tip> tips;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tips);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        viewPager = findViewById(R.id.viewPagerTips);
        btnPrev = findViewById(R.id.btnPrev);
        btnNext = findViewById(R.id.btnNext);
        layoutDots = findViewById(R.id.layoutDots);

        loadTips();
        setupViewPager();
        setupNavigation();
    }

    private void loadTips() {
        tips = new ArrayList<>();
        tips.add(new Tip(R.string.tip_widgets_title, R.string.tip_widgets_desc, R.layout.visual_tip_widgets));
        tips.add(new Tip(R.string.tip_home_schedule_title, R.string.tip_home_schedule_desc, R.layout.visual_tip_home_schedule));
        tips.add(new Tip(R.string.tip_class_reminder_title, R.string.tip_class_reminder_desc, R.layout.visual_tip_class_reminder));
        tips.add(new Tip(R.string.tip_group_export_title, R.string.tip_group_export_desc, R.layout.visual_tip_group_post));
        tips.add(new Tip(R.string.tip_import_export_title, R.string.tip_import_export_desc, R.layout.visual_tip_import_export));
    }

    private void setupViewPager() {
        TipsAdapter adapter = new TipsAdapter(tips);
        viewPager.setAdapter(adapter);
        
        setupDots(tips.size());
        setCurrentDot(0);

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                setCurrentDot(position);
                updateNavigationButtons(position);
            }
        });
    }

    private void setupNavigation() {
        btnPrev.setOnClickListener(v -> {
            int current = viewPager.getCurrentItem();
            if (current > 0) viewPager.setCurrentItem(current - 1);
        });

        btnNext.setOnClickListener(v -> {
            int current = viewPager.getCurrentItem();
            if (current < tips.size() - 1) {
                viewPager.setCurrentItem(current + 1);
            } else {
                finish();
            }
        });
    }

    private void updateNavigationButtons(int position) {
        btnPrev.setVisibility(position == 0 ? View.INVISIBLE : View.VISIBLE);
        if (position == tips.size() - 1) {
            btnNext.setText(R.string.btn_ok);
        } else {
            btnNext.setText(R.string.btn_continue);
        }
    }

    private void setupDots(int count) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(24, 24);
        params.setMargins(8, 0, 8, 0);

        int color = getPrimaryColor();

        for (int i = 0; i < count; i++) {
            ImageView dot = new ImageView(this);
            dot.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.circle_shape));
            dot.setImageTintList(ColorStateList.valueOf(color));
            dot.setAlpha(0.3f);
            layoutDots.addView(dot, params);
        }
    }

    private int getPrimaryColor() {
        TypedValue typedValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorPrimary, typedValue, true);
        return typedValue.data;
    }

    private void setCurrentDot(int index) {
        int childCount = layoutDots.getChildCount();
        for (int i = 0; i < childCount; i++) {
            ImageView imageView = (ImageView) layoutDots.getChildAt(i);
            if (i == index) {
                imageView.setAlpha(1.0f);
                imageView.setScaleX(1.2f);
                imageView.setScaleY(1.2f);
            } else {
                imageView.setAlpha(0.3f);
                imageView.setScaleX(1.0f);
                imageView.setScaleY(1.0f);
            }
        }
    }

    private static class Tip {
        final int titleRes;
        final int descRes;
        final int visualLayoutRes;

        Tip(int titleRes, int descRes, int visualLayoutRes) {
            this.titleRes = titleRes;
            this.descRes = descRes;
            this.visualLayoutRes = visualLayoutRes;
        }
    }

    private static class TipsAdapter extends RecyclerView.Adapter<TipsAdapter.ViewHolder> {
        private final List<Tip> tips;

        TipsAdapter(List<Tip> tips) {
            this.tips = tips;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tip, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Tip tip = tips.get(position);
            holder.tvTitle.setText(tip.titleRes);
            holder.tvDesc.setText(tip.descRes);
            
            holder.flVisual.removeAllViews();
            LayoutInflater.from(holder.itemView.getContext()).inflate(tip.visualLayoutRes, holder.flVisual, true);
        }

        @Override
        public int getItemCount() {
            return tips.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView tvTitle, tvDesc;
            final FrameLayout flVisual;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvTipTitle);
                tvDesc = itemView.findViewById(R.id.tvTipDesc);
                flVisual = itemView.findViewById(R.id.flVisualContainer);
            }
        }
    }
}
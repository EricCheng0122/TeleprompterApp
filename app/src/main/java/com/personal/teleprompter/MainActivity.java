package com.personal.teleprompter;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.personal.teleprompter.data.TeleprompterDatabase;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private TeleprompterDatabase db;
    private DateAdapter adapter;
    private TextView tvEmpty;

    private final ActivityResultLauncher<String[]> openFileLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    importJson(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = new TeleprompterDatabase(this);
        tvEmpty = findViewById(R.id.tv_empty);

        RecyclerView recyclerView = findViewById(R.id.recycler_dates);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new DateAdapter();
        recyclerView.setAdapter(adapter);

        findViewById(R.id.btn_search_entry).setOnClickListener(v -> {
            startActivity(new Intent(MainActivity.this, SearchActivity.class));
        });

        ExtendedFloatingActionButton fabImport = findViewById(R.id.fab_import);
        fabImport.setOnClickListener(v -> {
            openFileLauncher.launch(new String[]{"application/json", "text/plain", "*/*"});
        });

        loadData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadData();
    }

    private void loadData() {
        List<TeleprompterDatabase.DateInfo> dates = db.getAllDates();
        adapter.setDates(dates);
        tvEmpty.setVisibility(dates.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void importJson(Uri uri) {
        try {
            StringBuilder sb = new StringBuilder();
            try (InputStream is = getContentResolver().openInputStream(uri);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append("\n");
                }
            }

            int count = db.importFromJson(sb.toString());
            Toast.makeText(this, "导入成功：" + count + " 个脚本", Toast.LENGTH_SHORT).show();
            loadData();
        } catch (Exception e) {
            Toast.makeText(this, "导入失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ===== 日期列表适配器 =====
    private class DateAdapter extends RecyclerView.Adapter<DateAdapter.DateVH> {
        private List<TeleprompterDatabase.DateInfo> dates = new java.util.ArrayList<>();

        void setDates(List<TeleprompterDatabase.DateInfo> list) {
            dates = list;
            notifyDataSetChanged();
        }

        @Override
        public DateVH onCreateViewHolder(ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_date, parent, false);
            return new DateVH(view);
        }

        @Override
        public void onBindViewHolder(DateVH holder, int position) {
            TeleprompterDatabase.DateInfo info = dates.get(position);
            holder.tvDate.setText(info.date);
            holder.tvSummary.setText(info.scriptCount + " 个脚本 · " + info.totalLines + " 行台词");

            boolean allShot = info.scriptCount > 0 && info.shotCount >= info.scriptCount;
            holder.tvShotProgress.setText(allShot
                    ? "全部拍完"
                    : "已拍 " + info.shotCount + "/" + info.scriptCount);
            holder.tvShotProgress.setTextColor(allShot ? 0xFF2E7D32 : 0xFF2563EB);
            holder.tvShotProgress.setBackgroundResource(
                    allShot ? R.drawable.badge_success_bg : R.drawable.badge_primary_bg);
            if (info.actors != null && !info.actors.isEmpty()) {
                holder.tvActors.setText("演员：" + info.actors);
                holder.tvActors.setVisibility(View.VISIBLE);
            } else {
                holder.tvActors.setVisibility(View.GONE);
            }

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, ScriptListActivity.class);
                intent.putExtra("date", info.date);
                startActivity(intent);
            });

            holder.btnDelete.setOnClickListener(v -> {
                new MaterialAlertDialogBuilder(MainActivity.this)
                        .setTitle("删除确认")
                        .setMessage("确定删除 " + info.date + " 的所有题词吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            db.deleteByDate(info.date);
                            loadData();
                            Toast.makeText(MainActivity.this, "已删除 " + info.date + " 的题词", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        }

        @Override
        public int getItemCount() {
            return dates.size();
        }

        class DateVH extends RecyclerView.ViewHolder {
            TextView tvDate, tvSummary, tvActors, tvShotProgress;
            LinearLayout btnDelete;

            DateVH(View itemView) {
                super(itemView);
                tvDate = itemView.findViewById(R.id.tv_date);
                tvSummary = itemView.findViewById(R.id.tv_summary);
                tvActors = itemView.findViewById(R.id.tv_actors);
                btnDelete = itemView.findViewById(R.id.btn_delete);
                tvShotProgress = itemView.findViewById(R.id.tv_shot_progress);
            }
        }
    }
}

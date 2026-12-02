package com.personal.teleprompter;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.personal.teleprompter.data.TeleprompterDatabase;

public class EditActivity extends AppCompatActivity {

    private TeleprompterDatabase db;
    private EditText etTitle, etContent;
    private TextView tvCount;
    private long scriptId;
    private String date;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        db = new TeleprompterDatabase(this);
        etTitle = findViewById(R.id.et_title);
        etContent = findViewById(R.id.et_content);
        tvCount = findViewById(R.id.tv_count);

        scriptId = getIntent().getLongExtra("id", -1);
        date = getIntent().getStringExtra("date");
        String name = getIntent().getStringExtra("name");
        String lines = getIntent().getStringExtra("lines");

        if (name != null) etTitle.setText(name);
        if (lines != null) etContent.setText(lines);

        // 字数统计
        etContent.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String text = s.toString();
                int chars = text.length();
                int lines = text.isEmpty() ? 0 : text.split("\n").length;
                tvCount.setText(chars + " 字 / " + lines + " 行");
            }
        });
        // 初始统计
        String initText = etContent.getText().toString();
        int chars = initText.length();
        int initLines = initText.isEmpty() ? 0 : initText.split("\n").length;
        tvCount.setText(chars + " 字 / " + initLines + " 行");

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_save).setOnClickListener(v -> saveScript());
        findViewById(R.id.btn_save_bottom).setOnClickListener(v -> saveScript());
    }

    private void saveScript() {
        String title = etTitle.getText().toString().trim();
        String content = etContent.getText().toString().trim();

        if (TextUtils.isEmpty(title)) {
            Toast.makeText(this, "请输入脚本名称", Toast.LENGTH_SHORT).show();
            return;
        }
        if (TextUtils.isEmpty(content)) {
            Toast.makeText(this, "请输入题词内容", Toast.LENGTH_SHORT).show();
            return;
        }

        if (scriptId > 0) {
            db.updateScript(scriptId, title, content);
        } else if (date != null) {
            db.insertScript(date, title, content);
        }
        Toast.makeText(this, "保存成功", Toast.LENGTH_SHORT).show();
        finish();
    }
}

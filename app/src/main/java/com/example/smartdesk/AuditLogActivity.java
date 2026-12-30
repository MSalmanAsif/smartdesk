package com.example.smartdesk;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

public class AuditLogActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audit_log);

        DeskDbHelper db = new DeskDbHelper(this);
        List<String> logs = db.getRecentAuditLogs();

        ListView lv = findViewById(R.id.lvAuditLogs);
        lv.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, logs));

        findViewById(R.id.btnBackAudit).setOnClickListener(v -> finish());
    }
}
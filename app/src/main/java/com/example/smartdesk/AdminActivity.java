package com.example.smartdesk;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AdminActivity extends AppCompatActivity {

    private DeskDbHelper db;
    private final List<Visitor> visitors = new ArrayList<>();
    private VisitorAdapter adapter;
    private TextView tvStats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        db = new DeskDbHelper(this);
        tvStats = findViewById(R.id.tvStats);
        SharedPreferences prefs = getSharedPreferences(KioskActivity.PREFS, MODE_PRIVATE);

        EditText etKnowledge = findViewById(R.id.etKnowledge);
        etKnowledge.setText(prefs.getString(KioskActivity.KEY_KNOWLEDGE, "Office hours 9am to 5pm."));

        findViewById(R.id.btnSaveKnowledge).setOnClickListener(v -> {
            prefs.edit().putString(KioskActivity.KEY_KNOWLEDGE, etKnowledge.getText().toString()).apply();
            Toast.makeText(this, "Extra Notes Saved", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnStaffDir).setOnClickListener(v ->
                startActivity(new Intent(this, StaffDirectoryActivity.class)));

        findViewById(R.id.btnAuditLogs).setOnClickListener(v ->
                startActivity(new Intent(this, AuditLogActivity.class)));

        RecyclerView rv = findViewById(R.id.rvVisitors);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new VisitorAdapter();
        rv.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadVisitors();
    }

    private void loadVisitors() {
        visitors.clear();
        visitors.addAll(db.getAllVisitors());
        adapter.notifyDataSetChanged();

        int today = db.getTotalVisitorsToday();
        int waiting = db.countVisitorsByStatus("WAITING");
        int approved = db.countVisitorsByStatus("APPROVED");
        tvStats.setText("Today: " + today + "  |  Waiting: " + waiting + "  |  Approved: " + approved);
    }

    private class VisitorAdapter extends RecyclerView.Adapter<VisitorAdapter.VH> {
        private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_visitor, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Visitor item = visitors.get(position);
            h.tvName.setText(item.name);
            h.tvMeta.setText("Host: " + item.host + " • " + item.purpose
                    + " • " + item.status + " (" + fmt.format(new Date(item.timestamp)) + ")");
            h.btnApprove.setOnClickListener(v -> {
                db.updateStatus(item.id, "APPROVED");
                loadVisitors();
            });
            h.btnCheckout.setOnClickListener(v -> {
                db.updateStatus(item.id, "CHECKED OUT");
                loadVisitors();
            });
        }

        @Override
        public int getItemCount() { return visitors.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvMeta;
            Button btnApprove, btnCheckout;
            VH(@NonNull View v) {
                super(v);
                tvName = v.findViewById(R.id.tvVisitorName);
                tvMeta = v.findViewById(R.id.tvVisitorMeta);
                btnApprove = v.findViewById(R.id.btnApprove);
                btnCheckout = v.findViewById(R.id.btnCheckout);
            }
        }
    }
}
package com.example.smartdesk;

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

import java.util.ArrayList;
import java.util.List;

public class StaffDirectoryActivity extends AppCompatActivity {

    private DeskDbHelper db;
    private final List<StaffMember> staff = new ArrayList<>();
    private StaffAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_staff_directory);

        db = new DeskDbHelper(this);

        EditText etName = findViewById(R.id.etStaffName);
        EditText etDept = findViewById(R.id.etStaffDept);
        EditText etRoom = findViewById(R.id.etStaffRoom);

        findViewById(R.id.btnAddStaff).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String dept = etDept.getText().toString().trim();
            String room = etRoom.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "Enter staff name", Toast.LENGTH_SHORT).show();
                return;
            }
            db.upsertStaff(name, dept.isEmpty() ? "General" : dept,
                    room.isEmpty() ? "TBD" : room, "AVAILABLE", "");
            etName.setText("");
            etDept.setText("");
            etRoom.setText("");
            loadStaff();
            Toast.makeText(this, "Saved to live AI directory", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnBackStaff).setOnClickListener(v -> finish());

        RecyclerView rv = findViewById(R.id.rvStaff);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new StaffAdapter();
        rv.setAdapter(adapter);

        loadStaff();
    }

    private void loadStaff() {
        staff.clear();
        staff.addAll(db.getAllStaff());
        adapter.notifyDataSetChanged();
    }

    private class StaffAdapter extends RecyclerView.Adapter<StaffAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_staff, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            StaffMember s = staff.get(pos);
            h.tvName.setText(s.name);
            h.tvMeta.setText(s.department + " • " + s.room + " • " + s.status);
            h.btnAvail.setOnClickListener(v -> setStatus(s.id, "AVAILABLE"));
            h.btnBusy.setOnClickListener(v -> setStatus(s.id, "BUSY"));
            h.btnAway.setOnClickListener(v -> setStatus(s.id, "AWAY"));
        }

        private void setStatus(long id, String status) {
            db.updateStaffStatus(id, status);
            loadStaff();
        }

        @Override
        public int getItemCount() { return staff.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvMeta;
            Button btnAvail, btnBusy, btnAway;
            VH(@NonNull View v) {
                super(v);
                tvName = v.findViewById(R.id.tvStaffName);
                tvMeta = v.findViewById(R.id.tvStaffMeta);
                btnAvail = v.findViewById(R.id.btnAvail);
                btnBusy = v.findViewById(R.id.btnBusy);
                btnAway = v.findViewById(R.id.btnAway);
            }
        }
    }
}
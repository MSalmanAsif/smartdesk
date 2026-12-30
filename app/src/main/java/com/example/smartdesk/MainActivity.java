package com.example.smartdesk;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private static final String ADMIN_PIN = "1234";

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        String[] perms = {
                android.Manifest.permission.RECORD_AUDIO,
                android.Manifest.permission.READ_PHONE_STATE,
                android.Manifest.permission.ANSWER_PHONE_CALLS,
                android.Manifest.permission.READ_CALL_LOG
        };
        androidx.core.app.ActivityCompat.requestPermissions(this, perms, 500);

        findViewById(R.id.btnOpenKiosk).setOnClickListener(v ->
                startActivity(new Intent(this, KioskActivity.class)));

        findViewById(R.id.btnOpenAdmin).setOnClickListener(v -> showPinDialog());
    }

    private void showPinDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("Enter PIN (default: 1234)");

        new AlertDialog.Builder(this)
                .setTitle("Admin Access")
                .setView(input)
                .setPositiveButton("UNLOCK", (d, w) -> {
                    if (ADMIN_PIN.equals(input.getText().toString().trim())) {
                        startActivity(new Intent(this, AdminActivity.class));
                    } else {
                        Toast.makeText(this, "Invalid PIN", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }
}
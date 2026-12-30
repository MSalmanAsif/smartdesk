package com.example.smartdesk;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class DeskDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "smartdesk_fyp.db";
    private static final int DB_VERSION = 2;

    public DeskDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE staff_directory ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT UNIQUE, "
                + "department TEXT, "
                + "room TEXT, "
                + "status TEXT, "
                + "phone TEXT)");

        db.execSQL("CREATE TABLE visitors ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "pass_code TEXT UNIQUE, "
                + "name TEXT, "
                + "host TEXT, "
                + "purpose TEXT, "
                + "urgency TEXT, "
                + "status TEXT, "
                + "check_in_time INTEGER, "
                + "check_out_time INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE conversation_logs ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "session_id TEXT, "
                + "role TEXT, "
                + "message TEXT, "
                + "intent TEXT, "
                + "timestamp INTEGER)");

        // Seed realistic default directory
        seedStaff(db, "Sir Ahmed", "Software Engineering", "Room 204", "AVAILABLE", "0300-0000001");
        seedStaff(db, "Sir Salman", "Mobile Dev Lab", "Lab 3", "AVAILABLE", "0300-0000002");
        seedStaff(db, "HOD Office", "Administration", "Block A - 101", "BUSY", "0300-0000003");
    }

    private void seedStaff(SQLiteDatabase db, String name, String dept, String room, String status, String phone) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("department", dept);
        cv.put("room", room);
        cv.put("status", status);
        cv.put("phone", phone);
        db.insert("staff_directory", null, cv);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS staff_directory");
        db.execSQL("DROP TABLE IF EXISTS visitors");
        db.execSQL("DROP TABLE IF EXISTS conversation_logs");
        onCreate(db);
    }

    // --- STAFF DIRECTORY ---
    public void upsertStaff(String name, String dept, String room, String status, String phone) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("department", dept);
        cv.put("room", room);
        cv.put("status", status);
        cv.put("phone", phone);
        getWritableDatabase().insertWithOnConflict("staff_directory", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<StaffMember> getAllStaff() {
        List<StaffMember> list = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, name, department, room, status, phone FROM staff_directory ORDER BY name ASC", null);
        if (c.moveToFirst()) {
            do {
                list.add(new StaffMember(c.getLong(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getString(4), c.getString(5)));
            } while (c.moveToNext());
        }
        c.close();
        return list;
    }

    public void updateStaffStatus(long id, String status) {
        ContentValues cv = new ContentValues();
        cv.put("status", status);
        getWritableDatabase().update("staff_directory", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public List<String> getRecentAuditLogs() {
        List<String> logs = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT session_id, role, intent, message, timestamp FROM conversation_logs "
                        + "ORDER BY timestamp DESC LIMIT 100", null);
        if (c.moveToFirst()) {
            do {
                logs.add("[" + c.getString(0) + "] " + c.getString(1).toUpperCase(Locale.US)
                        + " (" + c.getString(2) + ")\n" + c.getString(3));
            } while (c.moveToNext());
        }
        c.close();
        return logs;
    }

    public int countVisitorsByStatus(String status) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM visitors WHERE status=?", new String[]{status});
        int count = 0;
        if (c.moveToFirst()) count = c.getInt(0);
        c.close();
        return count;
    }

    public String buildLiveDirectoryContext() {
        StringBuilder sb = new StringBuilder();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT name, department, room, status FROM staff_directory", null);
        if (c.moveToFirst()) {
            do {
                sb.append("- ").append(c.getString(0))
                        .append(" (").append(c.getString(1)).append(") | ")
                        .append(c.getString(2))
                        .append(" | Status: ").append(c.getString(3)).append("\n");
            } while (c.moveToNext());
        }
        c.close();
        return sb.length() == 0 ? "No staff records available." : sb.toString();
    }

    // --- VISITOR QUEUE ---
    public String addVisitor(String name, String host, String purpose, String urgency) {
        String passCode = String.format(Locale.US, "SD-%04d", new Random().nextInt(9000) + 1000);
        ContentValues cv = new ContentValues();
        cv.put("pass_code", passCode);
        cv.put("name", name);
        cv.put("host", host);
        cv.put("purpose", purpose);
        cv.put("urgency", urgency == null || urgency.isEmpty() ? "NORMAL" : urgency.toUpperCase(Locale.US));
        cv.put("status", "WAITING");
        cv.put("check_in_time", System.currentTimeMillis());
        cv.put("check_out_time", 0L);
        getWritableDatabase().insert("visitors", null, cv);
        return passCode;
    }

    public void updateStatus(long id, String status) {
        ContentValues cv = new ContentValues();
        cv.put("status", status);
        if ("CHECKED OUT".equals(status)) {
            cv.put("check_out_time", System.currentTimeMillis());
        }
        getWritableDatabase().update("visitors", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public String findVisitorStatus(String nameOrCode) {
        String like = "%" + nameOrCode.trim() + "%";
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT pass_code, name, host, status FROM visitors "
                        + "WHERE pass_code LIKE ? OR name LIKE ? ORDER BY check_in_time DESC LIMIT 1",
                new String[]{like, like});
        String result = null;
        if (c.moveToFirst()) {
            result = "Pass " + c.getString(0) + " for " + c.getString(1)
                    + " to meet " + c.getString(2) + " is currently " + c.getString(3) + ".";
        }
        c.close();
        return result;
    }

    public List<Visitor> getAllVisitors() {
        List<Visitor> list = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, name, host, purpose, status, check_in_time FROM visitors ORDER BY check_in_time DESC",
                null);
        if (c.moveToFirst()) {
            do {
                list.add(new Visitor(c.getLong(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getString(4), c.getLong(5)));
            } while (c.moveToNext());
        }
        c.close();
        return list;
    }

    // --- CONVERSATION AUDIT LOG ---
    public void logTurn(String sessionId, String role, String message, String intent) {
        ContentValues cv = new ContentValues();
        cv.put("session_id", sessionId);
        cv.put("role", role);
        cv.put("message", message);
        cv.put("intent", intent);
        cv.put("timestamp", System.currentTimeMillis());
        getWritableDatabase().insert("conversation_logs", null, cv);
    }

    public int getTotalVisitorsToday() {
        long startOfDay = System.currentTimeMillis() - (24L * 60 * 60 * 1000);
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM visitors WHERE check_in_time >= ?",
                new String[]{String.valueOf(startOfDay)});
        int count = 0;
        if (c.moveToFirst()) count = c.getInt(0);
        c.close();
        return count;
    }
}
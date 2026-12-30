package com.example.smartdesk;

public class StaffMember {
    public final long id;
    public final String name;
    public final String department;
    public final String room;
    public final String status; // AVAILABLE, BUSY, AWAY
    public final String phone;

    public StaffMember(long id, String name, String department, String room, String status, String phone) {
        this.id = id;
        this.name = name;
        this.department = department;
        this.room = room;
        this.status = status;
        this.phone = phone;
    }
}
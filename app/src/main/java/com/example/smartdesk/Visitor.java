package com.example.smartdesk;

public class Visitor {
    public final long id;
    public final String name;
    public final String host;
    public final String purpose;
    public final String status;
    public final long timestamp;

    public Visitor(long id, String name, String host, String purpose, String status, long timestamp) {
        this.id = id;
        this.name = name;
        this.host = host;
        this.purpose = purpose;
        this.status = status;
        this.timestamp = timestamp;
    }
}
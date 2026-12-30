package com.example.smartdesk;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WaAiListenerService extends NotificationListenerService {

    private static final String WA_PKG = "com.whatsapp";
    private static final String WA_BUS_PKG = "com.whatsapp.w4b";
    private static final String DESK_NUMBER = "03448053063";

    private DeskDbHelper db;
    // Per-sender multi-turn memory so WA chats stay coherent
    private final Map<String, List<JSONObject>> chatHistories = new HashMap<>();

    @Override
    public void onCreate() {
        super.onCreate();
        db = new DeskDbHelper(this);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;

        String pkg = sbn.getPackageName();
        if (!WA_PKG.equals(pkg) && !WA_BUS_PKG.equals(pkg)) return;

        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;

        // Detect incoming WhatsApp Voice/Video Call
        if (Notification.CATEGORY_CALL.equals(notification.category)) {
            handleWaCall(notification);
            return;
        }

        // Find the built-in "Reply" action on the WhatsApp notification
        Notification.Action replyAction = findReplyAction(notification);
        if (replyAction == null) return;

        Bundle extras = notification.extras;
        CharSequence senderCs = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textCs = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (senderCs == null || textCs == null) return;

        String sender = senderCs.toString().trim();
        String incomingMsg = textCs.toString().trim();
        if (incomingMsg.isEmpty() || sender.equalsIgnoreCase("WhatsApp")) return;

        String sessionId = "WA-" + sender.replaceAll("\\s+", "_");
        db.logTurn(sessionId, "user", incomingMsg, "WA_INPUT");

        List<JSONObject> history = chatHistories.get(sender);
        if (history == null) {
            history = new ArrayList<>();
            chatHistories.put(sender, history);
        }

        SharedPreferences prefs = getSharedPreferences(KioskActivity.PREFS, MODE_PRIVATE);
        String extraNotes = prefs.getString(KioskActivity.KEY_KNOWLEDGE, "Office hours 9am to 5pm.")
                + "\nDesk Phone & WhatsApp: " + DESK_NUMBER;
        String fullContext = db.buildLiveDirectoryContext()
                + "\nACTIVE QUEUE: Waiting=" + db.countVisitorsByStatus("WAITING")
                + ", Approved=" + db.countVisitorsByStatus("APPROVED");

        final List<JSONObject> finalHistory = history;
        GeminiClient.ask(fullContext, extraNotes, finalHistory, incomingMsg, new GeminiClient.Callback() {
            @Override
            public void onResult(GeminiClient.AiResponse res) {
                String reply = res.reply;
                if ("LOG_VISITOR".equals(res.intent) && !res.name.isEmpty()) {
                    String pass = db.addVisitor(res.name, res.host, res.purpose, res.urgency);
                    reply = res.reply + " Your visitor pass code is " + pass + ".";
                    finalHistory.clear();
                } else if ("CHECK_STATUS".equals(res.intent)) {
                    String q = !res.lookupQuery.isEmpty() ? res.lookupQuery : res.name;
                    String found = db.findVisitorStatus(q);
                    if (found != null) reply = found;
                } else {
                    try {
                        finalHistory.add(new JSONObject().put("role", "user").put("content", incomingMsg));
                        finalHistory.add(new JSONObject().put("role", "assistant").put("content", reply));
                        while (finalHistory.size() > 6) finalHistory.remove(0);
                    } catch (Exception ignored) {}
                }

                db.logTurn(sessionId, "assistant", reply, res.intent);
                sendRemoteReply(replyAction, reply);
            }

            @Override
            public void onError(String error) {
                Log.e("WaAiListener", "Groq error: " + error);
            }
        });
    }

    private void handleWaCall(Notification notification) {
        if (notification.actions == null) return;
        for (Notification.Action action : notification.actions) {
            if (action.title == null) continue;
            String title = action.title.toString().toLowerCase();
            if (title.contains("answer") || title.contains("accept")) {
                try {
                    // Auto-answer the WhatsApp call
                    action.actionIntent.send();

                    // Extract caller name
                    CharSequence callerCs = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
                    String caller = callerCs != null ? callerCs.toString() : "WhatsApp Caller";

                    // Launch custom SmartDesk call UI in AI mode
                    Intent callUi = new Intent(this, IncomingCallActivity.class);
                    callUi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    callUi.putExtra("CALLER_NUMBER", caller + " (WA)");
                    startActivity(callUi);
                } catch (PendingIntent.CanceledException e) {
                    Log.e("WaAiListener", "WA call answer failed: " + e.getMessage());
                }
                break;
            }
        }
    }

    private Notification.Action findReplyAction(Notification notification) {
        if (notification.actions == null) return null;
        for (Notification.Action action : notification.actions) {
            if (action.getRemoteInputs() != null && action.getRemoteInputs().length > 0) {
                return action;
            }
        }
        return null;
    }

    private void sendRemoteReply(Notification.Action action, String replyText) {
        try {
            RemoteInput[] remoteInputs = action.getRemoteInputs();
            Bundle bundle = new Bundle();
            for (RemoteInput ri : remoteInputs) {
                bundle.putCharSequence(ri.getResultKey(), replyText);
            }
            Intent fillInIntent = new Intent();
            fillInIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            RemoteInput.addResultsToIntent(remoteInputs, fillInIntent, bundle);
            action.actionIntent.send(this, 0, fillInIntent);
        } catch (PendingIntent.CanceledException e) {
            Log.e("WaAiListener", "Reply failed: " + e.getMessage());
        }
    }
}
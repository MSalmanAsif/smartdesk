package com.example.smartdesk;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class KioskActivity extends AppCompatActivity {

    public static final String PREFS = "desk_prefs";
    public static final String KEY_KNOWLEDGE = "ai_knowledge";

    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private DeskDbHelper db;
    private TextView tvStatus, tvTranscript;

    private final String sessionId = UUID.randomUUID().toString().substring(0, 8);
    private final List<JSONObject> conversationHistory = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_kiosk);

        boolean fromCall = getIntent().getBooleanExtra("FROM_CALL", false);
        if (fromCall) {
            new android.os.Handler(android.os.Looper.getMainLooper())
                    .postDelayed(this::startListening, 3500);
        }

        db = new DeskDbHelper(this);
        tvStatus = findViewById(R.id.tvStatus);
        tvTranscript = findViewById(R.id.tvTranscript);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 101);
        }

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US);
                speak("Welcome to SmartDesk. How may I assist you today?");
            }
        });

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { tvStatus.setText("Status: Listening..."); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() { tvStatus.setText("Status: Thinking..."); }
            @Override public void onError(int error) { tvStatus.setText("Status: Tap Speak again"); }
            @Override public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    handleUserSpeech(matches.get(0));
                }
            }
            @Override public void onPartialResults(Bundle partialResults) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });

        findViewById(R.id.btnSpeak).setOnClickListener(v -> startListening());
        findViewById(R.id.btnBackMain).setOnClickListener(v -> finish());
    }

    private void startListening() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        recognizer.startListening(intent);
    }

    private void handleUserSpeech(String userText) {
        tvTranscript.setText("Visitor: " + userText + "\n\nAI: ...");
        db.logTurn(sessionId, "user", userText, "INPUT");

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String extraNotes = prefs.getString(KEY_KNOWLEDGE, "Office hours 9am to 5pm.");
        String liveDirectory = db.buildLiveDirectoryContext();

        GeminiClient.ask(liveDirectory, extraNotes, conversationHistory, userText, new GeminiClient.Callback() {
            @Override
            public void onResult(GeminiClient.AiResponse res) {
                runOnUiThread(() -> {
                    tvStatus.setText("Status: Ready | Intent: " + res.intent);
                    String finalSpokenReply = res.reply;
                    String actionTag = "";

                    if ("LOG_VISITOR".equals(res.intent) && !res.name.isEmpty()) {
                        String passCode = db.addVisitor(res.name, res.host, res.purpose, res.urgency);
                        finalSpokenReply = res.reply + " Your pass code is " + passCode + ".";
                        actionTag = "\n\n[LOGGED • PASS: " + passCode + " • URGENCY: " + res.urgency + "]";
                        conversationHistory.clear(); // Reset session for next visitor
                        Toast.makeText(KioskActivity.this, "Pass Issued: " + passCode, Toast.LENGTH_LONG).show();
                    } else if ("CHECK_STATUS".equals(res.intent)) {
                        String query = !res.lookupQuery.isEmpty() ? res.lookupQuery : res.name;
                        String found = db.findVisitorStatus(query);
                        finalSpokenReply = found != null ? found : "I could not find a visitor record for " + query + ".";
                        actionTag = "\n\n[STATUS LOOKUP: " + query + "]";
                    } else {
                        rememberTurn(userText, res.reply);
                    }

                    db.logTurn(sessionId, "assistant", finalSpokenReply, res.intent);
                    tvTranscript.setText("Visitor: " + userText + "\n\nAI: " + finalSpokenReply + actionTag);
                    speak(finalSpokenReply);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    tvStatus.setText("Status: Error");
                    tvTranscript.setText("API Error: " + error);
                });
            }
        });
    }

    private void rememberTurn(String userText, String assistantReply) {
        try {
            conversationHistory.add(new JSONObject().put("role", "user").put("content", userText));
            conversationHistory.add(new JSONObject().put("role", "assistant").put("content", assistantReply));
            // Keep last 6 messages (3 turns) to save tokens
            while (conversationHistory.size() > 6) {
                conversationHistory.remove(0);
            }
        } catch (Exception ignored) {}
    }

    private void speak(String msg) {
        if (tts != null) tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "smartdesk");
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
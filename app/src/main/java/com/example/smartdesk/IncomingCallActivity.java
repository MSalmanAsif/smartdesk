package com.example.smartdesk;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.telecom.TelecomManager;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class IncomingCallActivity extends AppCompatActivity {

    private TextView tvCallerNumber, tvCallState, tvCallTranscript;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private DeskDbHelper db;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String sessionId = "CALL-" + UUID.randomUUID().toString().substring(0, 6);
    private final List<JSONObject> history = new ArrayList<>();
    private boolean isCallActive = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Show over lock screen and wake display
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        setContentView(R.layout.activity_incoming_call);

        db = new DeskDbHelper(this);
        tvCallerNumber = findViewById(R.id.tvCallerNumber);
        tvCallState = findViewById(R.id.tvCallState);
        tvCallTranscript = findViewById(R.id.tvCallTranscript);

        String number = getIntent().getStringExtra("CALLER_NUMBER");
        tvCallerNumber.setText(number != null && !number.isEmpty() ? number : "Incoming Caller");

        setupTtsAndSpeech();

        findViewById(R.id.btnManualAnswer).setOnClickListener(v -> answerAndStartAi());
        findViewById(R.id.btnEndCall).setOnClickListener(v -> endCallAndFinish());

        // Auto-answer after 1.5s
        handler.postDelayed(this::answerAndStartAi, 1500);
    }

    private void answerAndStartAi() {
        String callerLabel = tvCallerNumber.getText().toString();
        boolean isWaCall = callerLabel.contains("(WA)");

        if (!isWaCall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ANSWER_PHONE_CALLS)
                        == PackageManager.PERMISSION_GRANTED) {
            TelecomManager tm = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
            if (tm != null) {
                try { tm.acceptRingingCall(); } catch (Exception ignored) {}
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ANSWER_PHONE_CALLS)
                        == PackageManager.PERMISSION_GRANTED) {
            TelecomManager tm = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
            if (tm != null) {
                try { tm.acceptRingingCall(); } catch (Exception ignored) {}
            }
        }

        // Force speakerphone ON
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.setMode(AudioManager.MODE_IN_CALL);
            am.setSpeakerphoneOn(true);
            am.setStreamVolume(AudioManager.STREAM_VOICE_CALL,
                    am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0);
        }

        tvCallState.setText("CONNECTED • AI ACTIVE");
        speakAndThenListen("Hello, you have reached SmartDesk AI Reception. Who would you like to speak with, or how can I help you?");
    }

    private void setupTtsAndSpeech() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {}
                    @Override public void onDone(String id) {
                        if (isCallActive) {
                            handler.post(() -> startListening());
                        }
                    }
                    @Override public void onError(String id) {
                        if (isCallActive) handler.post(() -> startListening());
                    }
                });
            }
        });

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle p) { tvCallState.setText("LISTENING TO CALLER..."); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rms) {}
            @Override public void onBufferReceived(byte[] b) {}
            @Override public void onEndOfSpeech() { tvCallState.setText("PROCESSING..."); }
            @Override public void onError(int error) {
                if (isCallActive) {
                    handler.postDelayed(() -> startListening(), 1200);
                }
            }
            @Override public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    processCallerSpeech(matches.get(0));
                } else if (isCallActive) {
                    startListening();
                }
            }
            @Override public void onPartialResults(Bundle p) {}
            @Override public void onEvent(int e, Bundle p) {}
        });
    }

    private void startListening() {
        if (!isCallActive || recognizer == null) return;
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
            recognizer.startListening(intent);
        } catch (Exception ignored) {}
    }

    private void processCallerSpeech(String callerText) {
        appendTranscript("Caller: " + callerText);
        db.logTurn(sessionId, "caller", callerText, "CALL_INPUT");

        SharedPreferences prefs = getSharedPreferences(KioskActivity.PREFS, MODE_PRIVATE);
        String extraNotes = prefs.getString(KioskActivity.KEY_KNOWLEDGE, "Office hours 9am to 5pm.");
        String fullContext = db.buildLiveDirectoryContext() + "\nACTIVE QUEUE SUMMARY:\n"
                + "Waiting: " + db.countVisitorsByStatus("WAITING")
                + ", Approved: " + db.countVisitorsByStatus("APPROVED");

        GeminiClient.ask(fullContext, extraNotes, history, callerText, new GeminiClient.Callback() {
            @Override
            public void onResult(GeminiClient.AiResponse res) {
                runOnUiThread(() -> {
                    String reply = res.reply;
                    if ("LOG_VISITOR".equals(res.intent) && !res.name.isEmpty()) {
                        String pass = db.addVisitor(res.name, res.host, res.purpose, res.urgency);
                        reply = res.reply + " Your visitor pass code is " + pass + ".";
                    } else if ("CHECK_STATUS".equals(res.intent)) {
                        String q = !res.lookupQuery.isEmpty() ? res.lookupQuery : res.name;
                        String found = db.findVisitorStatus(q);
                        if (found != null) reply = found;
                    }
                    try {
                        history.add(new JSONObject().put("role", "user").put("content", callerText));
                        history.add(new JSONObject().put("role", "assistant").put("content", reply));
                        while (history.size() > 8) history.remove(0);
                    } catch (Exception ignored) {}

                    db.logTurn(sessionId, "assistant", reply, res.intent);
                    appendTranscript("AI: " + reply + " [" + res.intent + "]");
                    speakAndThenListen(reply);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    appendTranscript("Error: " + error);
                    speakAndThenListen("Sorry, I missed that. Could you please repeat?");
                });
            }
        });
    }

    private void speakAndThenListen(String text) {
        if (tts != null && isCallActive) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "call_reply");
        }
    }

    private void appendTranscript(String line) {
        String current = tvCallTranscript.getText().toString();
        if (current.equals("Waiting for call connection...")) current = "";
        tvCallTranscript.setText((current.isEmpty() ? "" : current + "\n\n") + line);
    }

    private void endCallAndFinish() {
        isCallActive = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ANSWER_PHONE_CALLS)
                        == PackageManager.PERMISSION_GRANTED) {
            TelecomManager tm = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
            if (tm != null) {
                try { tm.endCall(); } catch (Exception ignored) {}
            }
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        isCallActive = false;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
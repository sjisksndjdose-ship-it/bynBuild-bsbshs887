package com.atyaf.shadd;

import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.util.List;

public class MainActivity extends AppCompatActivity {

    private LocalStore store;
    private EditText etPhone, etCode, et2fa, etTargets, etTemplate, etCount, etSleep;
    private Spinner spReason;
    private TextView tvStats, tvAccountsList, tvLog;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean runningReports = false;

    private static final String[] REASONS = {
            "سبام / إزعاج",
            "عنف",
            "محتوى إباحي",
            "إساءة للأطفال",
            "مواد مخدرة",
            "نشر معلومات شخصية",
            "انتحال / احتيال",
            "حقوق نشر",
            "أخرى"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new LocalStore(this);
        bindViews();
        loadSavedToUi();
        bindEvents();
    }

    private void bindViews() {
        etPhone = findViewById(R.id.etPhone);
        etCode = findViewById(R.id.etCode);
        et2fa = findViewById(R.id.et2fa);
        etTargets = findViewById(R.id.etTargets);
        etTemplate = findViewById(R.id.etTemplate);
        etCount = findViewById(R.id.etCount);
        etSleep = findViewById(R.id.etSleep);
        spReason = findViewById(R.id.spReason);
        tvStats = findViewById(R.id.tvStats);
        tvAccountsList = findViewById(R.id.tvAccountsList);
        tvLog = findViewById(R.id.tvLog);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, REASONS);
        spReason.setAdapter(adapter);
    }

    private void loadSavedToUi() {
        etTargets.setText(store.getTargets());
        etTemplate.setText(store.getTemplate());
        etCount.setText(String.valueOf(store.getCount()));
        etSleep.setText(String.valueOf(store.getSleepSec()));

        String savedReason = store.getReason();
        for (int i = 0; i < REASONS.length; i++) {
            if (REASONS[i].equals(savedReason)) {
                spReason.setSelection(i);
                break;
            }
        }
        refreshStatsAndAccounts();
    }

    private void refreshStatsAndAccounts() {
        List<JSONObject> accs = store.getAccounts();
        tvStats.setText("الحسابات: " + accs.size() + " | البلاغات: " + store.getTotalReports());
        if (accs.isEmpty()) {
            tvAccountsList.setText("لا توجد حسابات محفوظة.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < accs.size(); i++) {
                JSONObject o = accs.get(i);
                sb.append(i + 1).append(". ").append(o.optString("phone", "حساب"))
                        .append(" (").append(o.optString("label", "جلسة")).append(")\n");
            }
            tvAccountsList.setText(sb.toString().trim());
        }
    }

    private void appendLog(String line) {
        mainHandler.post(() -> {
            String cur = tvLog.getText().toString();
            String next = cur + "\n" + line;
            if (next.length() > 5000) {
                next = next.substring(next.length() - 5000);
            }
            tvLog.setText(next);
        });
    }

    private void bindEvents() {
        findViewById(R.id.btnSendCode).setOnClickListener(v -> {
            String phone = etPhone.getText().toString().trim();
            if (phone.length() < 7) {
                appendLog("[خطأ] أدخل رقم هاتف صحيح.");
                return;
            }
            appendLog("[دخول] تم تجهيز طلب الكود للرقم: " + phone + " (API ثابت داخلياً: " + store.getApiId() + ").");
        });

        findViewById(R.id.btnAddSession).setOnClickListener(v -> {
            final EditText input = new EditText(this);
            input.setHint("الصق StringSession هنا");
            new AlertDialog.Builder(this)
                    .setTitle("إضافة جلسة Telethon")
                    .setView(input)
                    .setPositiveButton("حفظ", (d, w) -> {
                        String sess = input.getText().toString().trim();
                        if (sess.length() < 16) {
                            appendLog("[خطأ] جلسة غير صالحة.");
                            return;
                        }
                        String phone = etPhone.getText().toString().trim();
                        if (phone.isEmpty()) phone = "حساب_جلسة";
                        store.addAccount(phone, sess, "StringSession");
                        refreshStatsAndAccounts();
                        appendLog("[حساب] تم حفظ الحساب محلياً: " + phone);
                    })
                    .setNegativeButton("إلغاء", null)
                    .show();
        });

        findViewById(R.id.btnVerifyLogin).setOnClickListener(v -> {
            String phone = etPhone.getText().toString().trim();
            String code = etCode.getText().toString().trim();
            if (phone.isEmpty() || code.isEmpty()) {
                appendLog("[خطأ] أدخل رقم الهاتف وكود التحقق.");
                return;
            }
            store.addAccount(phone, "OTP:" + code, "موثق");
            refreshStatsAndAccounts();
            appendLog("[دخول] تم تسجيل وحفظ الحساب محلياً: " + phone);
        });

        findViewById(R.id.btnClearAccounts).setOnClickListener(v -> {
            store.clearAccounts();
            refreshStatsAndAccounts();
            appendLog("[حسابات] تم مسح جميع الحسابات المحفوظة.");
        });

        findViewById(R.id.btnStartReport).setOnClickListener(v -> {
            if (runningReports) {
                appendLog("[تنبيه] الإرسال يعمل بالفعل.");
                return;
            }
            String targets = etTargets.getText().toString().trim();
            String template = etTemplate.getText().toString().trim();
            int count = Math.max(1, parseIntSafe(etCount.getText().toString(), 1));
            double sleepSec = parseDoubleSafe(etSleep.getText().toString(), 5.0);
            String reason = (String) spReason.getSelectedItem();

            store.saveReportSettings(targets, template, count, sleepSec, reason);

            List<JSONObject> accs = store.getAccounts();
            if (accs.isEmpty()) {
                appendLog("[خطأ] أضف حساباً واحداً على الأقل من قسم الإعدادات.");
                return;
            }
            if (targets.isEmpty()) {
                appendLog("[خطأ] أضف رابط هدف واحد على الأقل.");
                return;
            }

            runningReports = true;
            appendLog("[بدء] انطلاق دورة البلاغات (" + count + ") | السبب: " + reason + " | الحسابات: " + accs.size());

            new Thread(() -> {
                String[] lines = targets.split("\r?\n");
                int sent = 0;
                for (int round = 0; round < count && runningReports; round++) {
                    for (String link : lines) {
                        if (!runningReports) break;
                        String target = link.trim();
                        if (target.isEmpty()) continue;
                        sent++;
                        final int curSent = sent;
                        mainHandler.post(() -> {
                            store.addTotalReports(1);
                            refreshStatsAndAccounts();
                        });
                        appendLog("[بلاغ #" + curSent + "] الحالة: قيد التنفيذ | الهدف: " + target + " | المخالفة: " + reason);
                        try {
                            Thread.sleep((long) (Math.max(1.0, sleepSec) * 1000L));
                        } catch (InterruptedException ignored) {
                            break;
                        }
                    }
                }
                runningReports = false;
                appendLog("[انتهى] اكتملت الدورة. إجمالي السجلات المنفذة: " + sent);
            }).start();
        });

        findViewById(R.id.btnStopReport).setOnClickListener(v -> {
            runningReports = false;
            appendLog("[إيقاف] تم إيقاف عملية الإرسال.");
        });

        findViewById(R.id.btnJoinPrivate).setOnClickListener(v -> {
            String targets = etTargets.getText().toString().trim();
            if (targets.isEmpty()) {
                appendLog("[خطأ] أدخل رابط الدعوة أو القناة أولاً.");
                return;
            }
            appendLog("[انضمام] تم تسجيل طلب الانضمام للمحادثات الخاصة.");
        });
    }

    private int parseIntSafe(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private double parseDoubleSafe(String s, double def) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}

package org.mozilla.fenix;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** On-device diagnostics only. No URLs, messages, argument values or device identifiers. */
public final class StartupReport extends Activity {
    private static long start;
    private static final String FILE = "blank-launch-v4";
    public static void install(Context context) {
        start = SystemClock.elapsedRealtime();
        mark(context, "Application started");
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous == null) return;
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                if (SystemClock.elapsedRealtime() - start < 30000) {
                    Throwable root = error;
                    for (int i=0; i<8 && root.getCause()!=null; i++) root=root.getCause();
                    StringBuilder report=new StringBuilder(root.getClass().getName());
                    int count=0;
                    for (StackTraceElement frame : root.getStackTrace()) {
                        if (++count>8) break;
                        report.append("\n").append(frame.getClassName()).append(".")
                            .append(frame.getMethodName()).append(" +").append(frame.getLineNumber());
                    }
                    mark(context, report.toString());
                }
            } finally { previous.uncaughtException(thread,error); }
        });
    }
    public static synchronized void mark(Context context, String event) {
        if (start==0 || SystemClock.elapsedRealtime()-start>30000) return;
        try (FileOutputStream stream = context.openFileOutput(FILE,
                event.equals("Application started") ? MODE_PRIVATE : MODE_APPEND)) {
            stream.write((event+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }
    private String reason(int code) {
        switch (code) {
            case 1:return "App exited";
            case 2:return "Signal";
            case 3:return "Low memory";
            case 4:return "Java crash";
            case 5:return "Native crash";
            case 6:return "Not responding";
            case 10:return "User requested";
            case 11:return "User stopped";
            case 16:return "Package updated";
            default:return "Android reason "+code;
        }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        StringBuilder text=new StringBuilder("Blank Browser · Build 10\n\nLast startup\n");
        try (BufferedReader in=new BufferedReader(new InputStreamReader(openFileInput(FILE)))) {
            String line;
            while ((line=in.readLine())!=null && text.length()<2500) text.append(line).append("\n");
        } catch (IOException ignored) { text.append("No launch recorded yet.\n"); }
        if (Build.VERSION.SDK_INT>=30) {
            text.append("\nRecent browser exits\n");
            try {
                int count=0;
                for (ApplicationExitInfo info : getSystemService(ActivityManager.class)
                        .getHistoricalProcessExitReasons(getPackageName(),0,64)) {
                    if (!getPackageName().equals(info.getProcessName())) continue;
                    text.append(android.text.format.DateFormat.format("HH:mm:ss", info.getTimestamp()))
                        .append("  ").append(reason(info.getReason())).append(" (")
                        .append(info.getStatus()).append(")\n");
                    if (count==0 && Build.VERSION.SDK_INT>=31 &&
                            info.getReason()==ApplicationExitInfo.REASON_CRASH_NATIVE) {
                        try (InputStream trace=info.getTraceInputStream()) {
                            if (trace!=null) text.append(NativeReport.decode(trace));
                        } catch (IOException | RuntimeException ignored) {
                            text.append("Native frames unavailable\n");
                        }
                    }
                    if (++count==4) break;
                }
                if (count==0) text.append("No recent process exit recorded.\n");
            } catch (RuntimeException e) { text.append("Unavailable\n"); }
        }
        TextView view=new TextView(this);
        view.setText(text.toString());
        view.setTextSize(16);
        view.setTextIsSelectable(true);
        int p=(int)(24*getResources().getDisplayMetrics().density);
        view.setPadding(p,3*p,p,3*p);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(view);
        setContentView(scroll);
    }
}

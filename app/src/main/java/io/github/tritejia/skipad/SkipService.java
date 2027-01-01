package io.github.tritejia.skipad;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;

public final class SkipService extends AccessibilityService implements SharedPreferences.OnSharedPreferenceChangeListener {
    static volatile boolean connected;
    private final HandlerThread thread=new HandlerThread("SkipAd");
    private Handler worker;
    private Store store;
    private final Engine.Guard guard=new Engine.Guard(BuildConfig.DEBUG);
    private final Map<String,List<Engine.Rule>> index=new HashMap<>();
    private String current="", pending="";
    private long entered, nextScan, coolUntil, backUntil;
    private boolean acted, scheduled;
    // One delayed check covers windows whose first event arrived before layout.
    private final Runnable retry=()->{
        if (!scheduled && !acted && current.equals(pending) && !current.isEmpty()) scanTaskRun();
    };
    private final Runnable scanTask=() -> {
        scheduled=false;
        scanTaskRun();
    };
    private void scanTaskRun() {
        try { scan(); } catch (IllegalStateException | SecurityException ignored) { reset(); }
    }

    @Override protected void onServiceConnected() {
        if (worker==null) {
            store=new Store(this);
            thread.start();
            worker=new Handler(thread.getLooper());
            store.prefs.registerOnSharedPreferenceChangeListener(this);
        }
        worker.post(this::loadRules);
        connected=true;
    }
    private void loadRules() {
        index.clear();
        for (Engine.Pack p : new Engine.Pack[]{store.custom(),store.online()})
            for (Engine.Rule r:p.rules) index.computeIfAbsent(r.pkg,k->new ArrayList<>()).add(r);
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String key) {
        if (key!=null && key.startsWith("count_")) return;
        worker.post(()->{ guard.clear(); backUntil=0; loadRules(); });
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (worker==null || event.getPackageName()==null) return;
        String pkg=event.getPackageName().toString();
        boolean state=event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        worker.post(()->{
            if (Engine.protectedApp(pkg) || !active()) {
                if (state) reset();
                return;
            }
            if (!state && !current.isEmpty() && !current.equals(pkg)) return;
            if (state && !pkg.equals(current)) {
                worker.removeCallbacks(scanTask);
                scheduled=false;
            }
            pending=pkg;
            if (!scheduled) {
                scheduled=true;
                worker.postAtTime(scanTask, pkg.equals(current) ? Math.max(nextScan,SystemClock.uptimeMillis()) : SystemClock.uptimeMillis());
            }
        });
    }
    private boolean active() {
        return connected && store.on("guided") && store.on("enabled")
            && getSystemService(PowerManager.class).isInteractive()
            && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private void reset() {
        current="";
        backUntil=0;
        guard.clear();
        worker.removeCallbacks(scanTask);
        worker.removeCallbacks(retry);
        scheduled=false;
    }
    private boolean allowed(String pkg) {
        return Engine.allowed(pkg,store.list("white"),store.list("black"),store.on("only"));
    }
    private void scan() {
        if (!active()) { reset(); return; }
        long now=SystemClock.uptimeMillis();
        boolean changed=!current.equals(pending);
        if (changed) {
            boolean jump=store.on("guard") && allowed(current) && allowed(pending)
                && guard.consume(current,pending,now,store.list("white"));
            // A destination event may precede its active window. Keep the original deadline.
            backUntil=jump ? Math.min(guard.until,now+500) : 0;
            worker.removeCallbacks(retry);
            guard.clear();
            current=pending;
            entered=now;
            acted=false;
            coolUntil=0;
        }
        boolean back=backUntil!=0 && now<=backUntil;
        boolean early=now-entered<6500;
        boolean splash=early && !acted && store.on("splash");
        boolean popup=store.on("popup");
        boolean watch=early && store.on("guard");
        nextScan=now+(early ? 220 : 950);
        if (!back && (!allowed(current) || now<coolUntil || !(splash || popup || watch))) return;
        if (changed && !back) worker.postDelayed(retry,440);
        if (changed && back) worker.postDelayed(retry,140);
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if (root==null) return;
        try {
            if (!current.contentEquals(root.getPackageName()==null ? "" : root.getPackageName())) return;
            if (back) {
                backUntil=0;
                worker.removeCallbacks(retry);
                if (active() && store.on("guard") && allowed(current) && performGlobalAction(GLOBAL_ACTION_BACK))
                    store.increment("guard");
                return;
            }
            Rect bounds=new Rect();
            root.getBoundsInScreen(bounds);
            if (bounds.isEmpty()) return;
            Scan pass=new Scan(bounds,splash,popup,watch);
            pass.visit(root,0);
        } finally { root.recycle(); }
    }
    private static String text(CharSequence value) {
        return value==null || value.length()>100 ? "" : value.toString().trim();
    }
    private final class Scan {
        final Rect bounds;
        final boolean priority=Engine.priority(current);
        final boolean splash,popup,watch;
        final List<Engine.Rule> rules=index.getOrDefault(current,Collections.emptyList());
        int remaining=160;
        final long end=SystemClock.uptimeMillis()+145;
        Scan(Rect b,boolean s,boolean p,boolean w) { bounds=b; splash=s; popup=p; watch=w; }

        boolean visit(AccessibilityNodeInfo node,int depth) {
            if (--remaining<0 || SystemClock.uptimeMillis()>end) return true;
            if (node.isPassword() || node.isEditable() || !current.equals(text(node.getPackageName()))) return false;
            if (node.isVisibleToUser() && node.isEnabled()) {
                String label=text(node.getText()), desc=text(node.getContentDescription());
                if (watch && (Engine.shake(label) || Engine.shake(desc))) guard.arm(current,SystemClock.uptimeMillis());
                Rect rect=new Rect();
                node.getBoundsInScreen(rect);
                boolean corner=rect.centerX()>bounds.left+bounds.width()*0.60 &&
                    (rect.centerY()<bounds.top+bounds.height()*0.24 || rect.centerY()>bounds.top+bounds.height()*0.76);
                Engine.Node candidate=new Engine.Node(label,desc,node.getViewIdResourceName(),corner);
                String kind=Engine.match(current,candidate,splash,popup,rules);
                if (kind==null && priority && splash && !corner && small(rect)
                        && (label.contains("跳过") || desc.contains("跳过")) && pairedTitle(node,candidate))
                    kind=Engine.SPLASH;
                if (kind!=null && small(rect) && click(node,kind)) {
                    if (kind.equals(Engine.SPLASH)) acted=true;
                    coolUntil=SystemClock.uptimeMillis()+1500;
                    store.increment(kind);
                    return true;
                }
            }
            if (depth>=20) return false;
            int total=node.getChildCount(), count=Math.min(total,remaining);
            for(int i=0;i<count;i++) {
                if (remaining<=0 || SystemClock.uptimeMillis()>end) return true;
                // Overlay controls are commonly after the feed in drawing order.
                AccessibilityNodeInfo child=node.getChild(priority && splash ? total-1-i : i);
                if(child==null) { remaining--; continue; }
                try { if (visit(child,depth+1)) return true; }
                finally { child.recycle(); }
            }
            return false;
        }
        boolean pairedTitle(AccessibilityNodeInfo node,Engine.Node candidate) {
            AccessibilityNodeInfo parent=node.getParent();
            if (parent==null || !parent.isClickable() || parent.getChildCount()!=2) return false;
            Rect region=new Rect();
            parent.getBoundsInScreen(region);
            if (!small(region) || region.width()>bounds.width()*0.4 || region.height()>bounds.height()*0.14)
                return false;
            for (int i=0;i<2;i++) {
                AccessibilityNodeInfo child=parent.getChild(i);
                if (child==null || child.equals(node) || !child.isVisibleToUser() || child.isEditable() ||
                        child.isPassword() || !current.equals(text(child.getPackageName()))) continue;
                if (Engine.paired(current,candidate,child.getViewIdResourceName(),text(child.getText()))) return true;
            }
            return false;
        }
        boolean small(Rect r) {
            // A dialog root can be only a few buttons high.
            int screenHeight=getResources().getDisplayMetrics().heightPixels;
            return !r.isEmpty() && bounds.contains(r) && r.width()<=bounds.width()*0.65
                && r.height()<=Math.min(screenHeight*0.24,Math.max(bounds.height()*0.24,
                    72*getResources().getDisplayMetrics().density));
        }
        boolean click(AccessibilityNodeInfo node,String kind) {
            AccessibilityNodeInfo target=node.isClickable() ? node : node.getParent();
            if (target==null) return false;
            try {
                Rect r=new Rect();
                target.getBoundsInScreen(r);
                if (!small(r) || !target.isClickable() || !target.isVisibleToUser() || !target.isEnabled()
                        || target.isPassword() || target.isEditable() || !current.equals(text(target.getPackageName()))) return false;
                if (!active() || !allowed(current) || !store.on(kind)) return false;
                return target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            } finally { if (target!=node) target.recycle(); }
        }
    }
    @Override public void onInterrupt() { if (worker!=null) worker.post(this::reset); }
    @Override public void onDestroy() {
        connected=false;
        if (store!=null) store.prefs.unregisterOnSharedPreferenceChangeListener(this);
        if (worker!=null) thread.quit();
        super.onDestroy();
    }
}

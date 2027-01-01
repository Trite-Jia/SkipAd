package io.github.tritejia.skipad;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import java.util.*;
import java.util.regex.Pattern;

final class Engine {
    static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    static final String SPLASH = "splash", POPUP = "popup";
    private static final Pattern SKIP = Pattern.compile(
        "(?:(?:[0-9]|10)[sS秒]?)?(?:跳过(?:广告)?|skip(?:ad)?)(?:(?:[0-9]|10)[sS秒]?)?", Pattern.CASE_INSENSITIVE);
    private static final Set<String> CLOSE = new HashSet<>(Arrays.asList("广告关闭","关闭广告","关闭此广告","关闭该广告","closead"));
    private static final Set<String> SHOPS = new HashSet<>(Arrays.asList("com.taobao.taobao","com.tmall.wireless",
        "com.jingdong.app.mall","com.xunmeng.pinduoduo","com.suning.mobile.ebuy","com.achievo.vipshop"));
    static boolean validPackage(String pkg) {
        return pkg != null && pkg.length() <= 180 && pkg.matches("[a-zA-Z][\\w]*(\\.[a-zA-Z][\\w]*)+");
    }
    static boolean protectedApp(String pkg) {
        return pkg.equals("android") || pkg.startsWith("io.github.tritejia.skipad")
            || pkg.startsWith("com.android.") || pkg.startsWith("com.google.android.")
            || pkg.contains("permissioncontroller") || pkg.contains("packageinstaller")
            || pkg.contains("inputmethod") || pkg.contains("launcher") || pkg.contains("securitycenter")
            || pkg.equals("com.tencent.mm") || pkg.equals("com.eg.android.AlipayGphone");
    }
    static boolean allowed(String pkg, Set<String> white, Set<String> black, boolean only) {
        return !protectedApp(pkg) && !white.contains(pkg) && (!only || black.contains(pkg));
    }
    static final class Rule {
        String pkg, kind, field, value;
        Rule(String pkg, String kind, String field, String value) {
            this.pkg=pkg; this.kind=kind; this.field=field; this.value=value;
        }
        void validate(boolean online) {
            if (!validPackage(pkg) || protectedApp(pkg) || !(SPLASH.equals(kind) || POPUP.equals(kind))
                    || value == null || value.trim().isEmpty() || value.length()>100)
                throw new IllegalArgumentException("请检查包名、规则类型和内容");
            if ("id".equals(field)) {
                if (!value.matches("[a-zA-Z_][a-zA-Z0-9_]*")) throw new IllegalArgumentException("请填写 ID 末段，例如 btn_skip");
                if (online && !(SPLASH.equals(kind) ? value.matches("[a-z0-9_]*skip[a-z0-9_]*")
                        : value.matches("[a-z0-9_]*(ad_close|close_ad)[a-z0-9_]*")))
                    throw new IllegalArgumentException("不支持的在线 ID");
            } else if (!"text".equals(field) || online) throw new IllegalArgumentException("规则字段无效");
        }
        boolean matches(String label, String desc, String id) {
            return "id".equals(field) ? (pkg+":id/"+value).equals(id) : value.equals(label) || value.equals(desc);
        }
    }
    static final class Pack {
        int version = 0;
        List<Rule> rules = new ArrayList<>();
        static Pack parse(String body, boolean online) {
            Pack p = JSON.fromJson(body, Pack.class);
            if (p==null || p.rules==null || p.rules.size()>500 ||
                (online && (p.version<1 || p.rules.isEmpty()))) throw new IllegalArgumentException("规则文件无效");
            for (Rule r:p.rules) Objects.requireNonNull(r).validate(online);
            return p;
        }
    }
    record Node(String label, String desc, String id, boolean corner) {}
    static String match(String pkg, Node n, boolean splash, boolean popup, List<Rule> rules) {
        for (Rule rule:rules) {
            if (rule.pkg.equals(pkg) && (rule.kind.equals(SPLASH) ? splash : popup)
                    && rule.matches(n.label,n.desc,n.id)) return rule.kind;
        }
        for (String s : new String[]{n.label,n.desc}) {
            if (s.isEmpty() || s.length()>24) continue;
            String v=s.replace(" ","").replace("(","").replace(")","")
                    .replace("（","").replace("）","").replace("|","").trim();
            if (popup && CLOSE.contains(v.toLowerCase(Locale.ROOT))) return POPUP;
            if (splash && SKIP.matcher(v).matches() &&
                    (n.corner || v.contains("广告") || v.equalsIgnoreCase("skipad") || v.matches(".*[0-9].*"))) return SPLASH;
        }
        return null;
    }
    static boolean shake(String s) {
        return s.length() <= 64 && (s.contains("摇一摇") || s.contains("扭一扭") || s.contains("晃动手机"))
                && (s.contains("立即") || s.contains("详情") || s.contains("查看") || s.contains("跳转") || s.contains("打开"));
    }
    static final class Guard {
        String source;
        long until;
        void arm(String pkg, long now) {
            if (!SHOPS.contains(pkg)) {
                source=pkg;
                until=now+1800;
            }
        }
        void clear() { source=null; }
        boolean consume(String previous,String next,long now,Set<String> white) {
            boolean result=previous.equals(source) && now<=until && SHOPS.contains(next)
                    && !white.contains(next) && !white.contains(previous);
            clear();
            return result;
        }
    }
}

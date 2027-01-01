package io.github.tritejia.skipad;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import java.util.*;
import java.util.regex.Pattern;

final class Engine {
    static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    static final String SPLASH = "splash", POPUP = "popup";
    static final String TIEBA="com.baidu.tieba", BILI="tv.danmaku.bili";
    static boolean priority(String pkg) { return TIEBA.equals(pkg) || BILI.equals(pkg); }
    private static final Pattern COUNT=Pattern.compile("(?:[0-9]|10)[sS秒]?");
    private static final Pattern TIEBA_CLOSE=Pattern.compile(
        "(?:(?:[0-9]|10)[sS秒][·•|]?关闭广告|关闭广告[·•|]?(?:[0-9]|10)[sS秒])");
    private static final Pattern SPACE=Pattern.compile("[\\s\\p{Z}\\u200B]+");
    static String compact(String s) { return SPACE.matcher(s).replaceAll(""); }
    static boolean paired(String pkg, Node title, String siblingId, String siblingText) {
        if (!priority(pkg) || !("跳过".equals(compact(title.label)) || "跳过".equals(compact(title.desc))))
            return false;
        if (BILI.equals(pkg) && (!(BILI+":id/countdown_title").equals(title.id)
                || !(BILI+":id/countdown").equals(siblingId))) return false;
        return COUNT.matcher(compact(siblingText)).matches();
    }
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
            String v=compact(s).replace("(","").replace(")","")
                    .replace("（","").replace("）","").replace("|","").trim();
            if (TIEBA.equals(pkg) && TIEBA_CLOSE.matcher(v).matches()) {
                if (n.corner && splash) return SPLASH;
                if (popup) return POPUP;
            }
            if (priority(pkg)) v=v.replace("·","").replace("•","");
            if (popup && CLOSE.contains(v.toLowerCase(Locale.ROOT))) return POPUP;
            if (splash && SKIP.matcher(v).matches() &&
                    (n.corner || v.contains("广告") || v.equalsIgnoreCase("skipad") || v.matches(".*[0-9].*"))) return SPLASH;
        }
        return null;
    }
    static boolean shake(String s) {
        if (s.isEmpty() || s.length()>48) return false;
        String prompt=compact(s);
        return (prompt.startsWith("摇一摇") || prompt.startsWith("扭一扭") ||
                prompt.startsWith("晃动手机") || prompt.startsWith("摇动手机") || prompt.startsWith("转动手机"))
                && (prompt.contains("详情") || prompt.contains("查看") || prompt.contains("跳转")
                || prompt.contains("打开") || prompt.contains("前往") || prompt.contains("了解更多"));
    }
    static final class Guard {
        private final boolean fixture;
        Guard() { this(false); }
        Guard(boolean fixture) { this.fixture=fixture; }
        private boolean shop(String pkg) {
            return SHOPS.contains(pkg) || (fixture && "local.skip.shop".equals(pkg));
        }
        String source;
        long until;
        void arm(String pkg, long now) {
            if (!shop(pkg)) {
                source=pkg;
                until=now+1800;
            }
        }
        void clear() { source=null; }
        boolean consume(String previous,String next,long now,Set<String> white) {
            boolean result=previous.equals(source) && now<=until && shop(next)
                    && !white.contains(next) && !white.contains(previous);
            clear();
            return result;
        }
    }
}

package io.github.tritejia.skipad;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static android.view.ViewGroup.LayoutParams.*;

public final class MainActivity extends Activity {
    private Store store;
    private int tab, step, bg, card, ink, sub, accent, tint;
    private final int deep=0xff075c50, mint=0xffc6f9a2;
    private LinearLayout page;
    private ScrollView scroll;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean busy;
    private static final String[] TABS={"首页","应用","规则","设置"};
    private static final int[] ICON={R.drawable.home,R.drawable.apps,R.drawable.rules,R.drawable.settings};
    private static final String[][] APPS={
        {"哔哩哔哩","tv.danmaku.bili"},{"知乎","com.zhihu.android"},{"小红书","com.xingin.xhs"},
        {"百度贴吧","com.baidu.tieba"},{"百度网盘","com.baidu.netdisk"},{"百度地图","com.baidu.BaiduMap"},
        {"美团","com.sankuai.meituan"},{"高德地图","com.autonavi.minimap"},
        {"微博","com.sina.weibo"},{"抖音","com.ss.android.ugc.aweme"},{"网易云音乐","com.netease.cloudmusic"},
        {"淘宝","com.taobao.taobao"},{"京东","com.jingdong.app.mall"},{"拼多多","com.xunmeng.pinduoduo"}};
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store=new Store(this);
        boolean dark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=dark?0xff101916:0xfff4f6f5;
        card=dark?0xff1c2925:Color.WHITE;
        ink=dark?0xffeffaf5:0xff142d28;
        sub=dark?0xffb0c6bd:0xff556d66;
        accent=dark?0xff88e5c4:0xff076d5c;
        tint=dark?0xff25433a:0xffdcf2e9;
        if (saved!=null) { tab=saved.getInt("tab"); step=saved.getInt("step"); }
        if (Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT>=30 && !dark) getWindow().getInsetsController().setSystemBarsAppearance(
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("tab",tab); state.putInt("step",step);
        super.onSaveInstanceState(state);
    }
    @Override protected void onResume() { super.onResume(); render(); }
    @Override protected void onDestroy() { io.shutdownNow(); super.onDestroy(); }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int color,int radius) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius)); return g;
    }
    private LinearLayout box(boolean horizontal,int padding) {
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if (horizontal) b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(padding),dp(padding),dp(padding),dp(padding)); return b;
    }
    private void add(LinearLayout parent, View v,int top) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        params.topMargin=dp(top); parent.addView(v,params);
    }
    private void flex(LinearLayout parent, View v) {
        parent.addView(v,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
    }
    private TextView label(String value,int size,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color);
        v.setLineSpacing(dp(2),1); v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private TextView button(String value,boolean strong,Runnable action) {
        TextView v=label(value,15,strong?Color.WHITE:accent,true);
        v.setMinHeight(dp(50)); v.setPadding(dp(12),dp(10),dp(12),dp(10)); v.setGravity(Gravity.CENTER);
        v.setBackground(shape(strong?deep:tint,16)); v.setOnClickListener(x->action.run());
        v.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host,info); info.setClassName(Button.class.getName());
            }
        });
        return v;
    }
    private LinearLayout panel() {
        LinearLayout p=box(false,6);
        p.setBackground(shape(card,22)); add(page,p,12); return p;
    }
    private void heading(String title) { add(page,label(title,14,sub,true),24); }
    private void note(String text) { add(page,label(text,14,sub,false),12); }
    private LinearLayout row(LinearLayout parent,String title,String detail) {
        LinearLayout line=box(true,13),names=box(false,0);
        add(names,label(title,16,ink,true),0);
        if (!detail.isEmpty()) add(names,label(detail,13,sub,false),5);
        flex(line,names); add(parent,line,0); return line;
    }
    private void link(LinearLayout parent,String title,String detail,Runnable action) {
        LinearLayout line=row(parent,title,detail);
        line.addView(label("  › ",23,accent,false));
        line.setMinimumHeight(dp(54));
        line.setOnClickListener(v->action.run());
    }
    private void toggle(LinearLayout parent,String title,String detail,String key) {
        LinearLayout line=row(parent,title,detail);
        Switch sw=new Switch(this);
        sw.setContentDescription(title); sw.setChecked(store.on(key));
        sw.setMinHeight(dp(48));
        sw.setOnCheckedChangeListener((v,value)->{
            store.prefs.edit().putBoolean(key,value).apply();
            if (key.equals("enabled") || key.equals("only")) render();
        });
        line.addView(sw); line.setOnClickListener(v->sw.toggle());
    }
    private void render() {
        LinearLayout root=box(false,0); root.setBackgroundColor(bg);
        if(Build.VERSION.SDK_INT>=30) root.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom); return w;
        });
        scroll=new ScrollView(this);
        page=box(false,20); scroll.addView(page);
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        if(!store.on("guided")) guide();
        else {
            LinearLayout header=box(true,0);
            flex(header,label(tab==0?"轻跳":TABS[tab],29,ink,true));
            if(tab==0) header.addView(label("SKIP AD",13,accent,true));
            add(page,header,4);
            switch(tab) {
                case 0 -> home();
                case 1 -> apps();
                case 2 -> rules();
                default -> settings();
            }
            LinearLayout nav=box(true,6); nav.setBackgroundColor(card);
            for (int i=0;i<TABS.length;i++) {
                int index=i, color=i==tab?accent:sub;
                LinearLayout item=box(false,7); item.setGravity(Gravity.CENTER);
                ImageView icon=new ImageView(this);
                icon.setImageResource(ICON[i]); icon.setColorFilter(color);
                item.addView(icon,dp(22),dp(22));
                TextView name=label(TABS[i],12,color,i==tab); name.setGravity(Gravity.CENTER);
                name.setPadding(0,dp(4),0,0); item.addView(name);
                if (tab==i) item.setBackground(shape(tint,18));
                item.setSelected(i==tab); item.setOnClickListener(v->{ tab=index; render(); }); flex(nav,item);
            }
            add(root,nav,0);
        }
        setContentView(root);
        root.requestApplyInsets();
    }
    private void guide() {
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.logo);
        page.addView(logo,dp(68),dp(68));
        heading("轻跳    /    "+(step+1)+"  ·  3");
        add(page,label(new String[]{"少一点广告打扰","选择自动操作","开启无障碍服务"}[step],29,ink,true),14);
        if (step==0) {
            note("轻跳通过无障碍服务读取前台应用的控件文字、描述和位置，识别广告并代你点击。无需 Root。");
            LinearLayout p=panel();
            row(p,"仅在本机识别","不截图，不保存界面内容，不上传应用列表。只有手动检查更新时才访问 GitHub。");
            row(p,"你决定在哪些应用生效","可添加白名单或只处理黑名单。遇到误点时，可随时在首页暂停。");
            row(p,"识别有局限","部分广告没有可点击的控件，自动识别也可能点错。");
        } else if(step==1) {
            features();
            note("防跳转默认关闭。应用名单可稍后配置。");
        } else {
            note("在系统设置中找到「已下载的应用」或「已安装的服务」，选择「轻跳」，阅读系统提示后由你开启，再返回这里。");
            row(panel(),SkipService.connected?"服务已连接":"等待你授权","系统可能限制侧载应用的无障碍设置。请先确认安装来源可信。");
            add(page,button("打开无障碍设置",true,this::access),20);
        }
        add(page,button(step==2?(SkipService.connected?"完成配置":"稍后开启，进入首页"):"继续",step!=2,()->{
            if(step<2) step++;
            else { store.prefs.edit().putBoolean("guided",true).apply(); step=0; tab=0; }
            render();
        }),20);
        if (step>0) add(page,button("上一步",false,()->{ step--; render(); }),10);
    }
    private void access() {
        try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        catch(ActivityNotFoundException e) { toast("请在系统设置中搜索无障碍"); }
    }
    private void home() {
        boolean connected=SkipService.connected, running=connected && store.on("enabled");
        LinearLayout hero=box(false,22); hero.setBackground(shape(deep,26)); add(page,hero,20);
        add(hero,label("●  "+(connected?"无障碍服务已连接":"无障碍服务未连接"),13,mint,true),0);
        add(hero,label(!connected?"等待开启":running?"自动跳过中":"已暂停",29,Color.WHITE,true),13);
        add(hero,label(!connected?"授权后即可在本机识别广告":store.on("only")?"仅处理黑名单中的应用":"白名单和受保护应用除外",14,0xffd9eee6,false),8);
        TextView action=button(!connected?"去开启服务":running?"暂停自动操作":"恢复自动操作",false,()->{
            if(!connected) access();
            else { store.prefs.edit().putBoolean("enabled",!running).apply(); render(); }
        });
        action.setBackground(shape(mint,16)); action.setTextColor(0xff123e32); add(hero,action,20);
        LinearLayout stats=box(true,16); stats.setBackground(shape(card,22)); add(page,stats,14);
        String[] keys={"splash","popup","guard"}, names={"跳过开屏","关闭弹窗","尝试返回"};
        for (int i=0;i<3;i++) {
            LinearLayout col=box(false,2); col.setGravity(Gravity.CENTER);
            col.addView(label(""+store.count(keys[i]),25,ink,true));
            TextView caption=label(names[i],13,sub,false); caption.setPadding(0,dp(6),0,0);
            col.addView(caption); flex(stats,col);
        }
        heading("自动操作"); features();
        note("统计记录系统接受的操作次数，实际效果以屏幕显示为准。");
    }
    private void features() {
        LinearLayout p=panel();
        toggle(p,"跳过开屏广告","进入应用后，寻找跳过按钮","splash");
        toggle(p,"关闭广告弹窗","只处理明确的广告关闭控件和指定规则","popup");
        toggle(p,"摇一摇防跳转","识别摇动广告后，跳至常见购物应用时尝试返回。可能误退主动跳转，无法禁用传感器。","guard");
    }
    private void apps() {
        toggle(panel(),"仅处理黑名单","关闭时处理所有未豁免的应用","only");
        note("白名单永不处理，黑名单用于指定处理范围。系统敏感界面、微信和支付宝始终豁免。");
        add(page,button("＋  添加应用包名",true,()->editList(null)),16);
        heading("点击应用修改名单");
        LinearLayout p=panel();
        Set<String> white=store.list("white"), black=store.list("black");
        Map<String,String> names=new LinkedHashMap<>();
        for(String[] app:APPS) names.put(app[1],app[0]);
        for(String pkg:white) names.putIfAbsent(pkg,pkg);
        for(String pkg:black) names.putIfAbsent(pkg,pkg);
        names.forEach((pkg,name)->link(p,name,white.contains(pkg)?"白名单 · 不处理":black.contains(pkg)?"黑名单 · 处理":
            store.on("only")?"默认 · 不处理":"默认 · 处理",()->editList(pkg)));
    }
    private EditText input(LinearLayout form,String hint) {
        EditText field=new EditText(this);
        field.setHint(hint); field.setTextSize(15); field.setSingleLine(true);
        field.setMinHeight(dp(50)); add(form,field,6); return field;
    }
    private Spinner options(LinearLayout form,String... choices) {
        Spinner spinner=new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices));
        spinner.setMinimumHeight(dp(48)); add(form,spinner,6); return spinner;
    }
    private void editList(String pkg) {
        if(pkg==null) {
            LinearLayout form=box(false,16);
            EditText field=input(form,"例如 com.example.app");
            new AlertDialog.Builder(this).setTitle("添加应用").setView(form)
                .setPositiveButton("选择名单",(d,i)->{
                    String value=field.getText().toString().trim();
                    if(!Engine.validPackage(value) || Engine.protectedApp(value)) toast("包名无效或属于受保护应用");
                    else editList(value);
                }).setNegativeButton("取消",null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle(pkg).setItems(new String[]{"白名单 · 永不处理","黑名单 · 指定处理","恢复默认"},
            (d,i)->{ store.assign(pkg,new String[]{"white","black",""}[i]); render(); }).show();
    }
    private void rules() {
        Engine.Pack pack=store.online();
        heading("GitHub 订阅");
        LinearLayout p=panel();
        link(p,"检查规则更新","当前版本 v"+pack.version+"  ·  "+pack.rules.size()+" 条应用规则",()->update(true));
        link(p,"查看应用规则","通用识别始终受首页开关控制",()->{
            List<String> lines=new ArrayList<>();
            for(Engine.Rule r:pack.rules) lines.add(r.pkg+"\n"+type(r)+"  ·  "+r.value);
            new AlertDialog.Builder(this).setTitle("应用规则").setItems(lines.toArray(new String[0]),null)
                    .setPositiveButton("完成",null).show();
        });
        if (pack!=store.bundled) link(p,"恢复内置版本","保留自定义规则",()->{
            store.prefs.edit().remove("online").apply(); render();
        });
        Engine.Pack mine=store.custom();
        heading("自定义规则  ·  "+mine.rules.size());
        add(page,button("＋  新建规则",true,()->editRule(mine,-1)),12);
        note("精确匹配按钮文字、无障碍描述或资源 ID。请避免使用“确定”等常见文字，以免误点。");
        if(!mine.rules.isEmpty()) {
            LinearLayout custom=panel();
            for(int i=0;i<mine.rules.size();i++) {
                int index=i;
                Engine.Rule rule=mine.rules.get(i);
                link(custom,rule.value,rule.pkg+"  ·  "+type(rule),()->editRule(mine,index));
            }
        }
    }
    private String type(Engine.Rule rule) {
        return (rule.kind.equals("splash")?"开屏":"弹窗")+(rule.field.equals("id")?" ID":" 文字");
    }
    private void editRule(Engine.Pack mine,int index) {
        LinearLayout form=box(false,18);
        ScrollView container=new ScrollView(this); container.addView(form);
        EditText pkg=input(form,"应用包名，如 com.zhihu.android");
        Spinner kind=options(form,"开屏广告","广告弹窗"),field=options(form,"按钮文字或描述","资源 ID 末段");
        EditText value=input(form,"例如 跳过广告 或 btn_skip");
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(index<0?"新建规则":"编辑规则")
                .setView(container).setPositiveButton("保存",null).setNegativeButton("取消",null);
        if (index>=0) {
            Engine.Rule r=mine.rules.get(index);
            pkg.setText(r.pkg); value.setText(r.value);
            kind.setSelection(r.kind.equals("splash")?0:1); field.setSelection(r.field.equals("text")?0:1);
            builder.setNeutralButton("删除",(d,i)->{ mine.rules.remove(index); store.save(mine); render(); });
        }
        AlertDialog dialog=builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            Engine.Rule rule=new Engine.Rule(pkg.getText().toString().trim(),kind.getSelectedItemPosition()==0?"splash":"popup",
                field.getSelectedItemPosition()==0?"text":"id",value.getText().toString().trim());
            try { rule.validate(false); } catch(IllegalArgumentException e) { toast(e.getMessage()); return; }
            if(index<0 && mine.rules.size()>=500) { toast("最多 500 条"); return; }
            if(index<0) mine.rules.add(rule); else mine.rules.set(index,rule);
            store.save(mine); dialog.dismiss(); render();
        });
    }
    private void settings() {
        heading("服务与权限");
        LinearLayout p=panel();
        link(p,"系统无障碍设置",SkipService.connected?"已连接":"未连接",this::access);
        link(p,"重新查看引导","引导期间暂停自动操作",()->{
            step=0; store.prefs.edit().putBoolean("guided",false).apply(); render();
        });
        link(p,"清空统计","保留名单和规则",()->confirm("清空统计？","清空后无法恢复。","清空",()->{
            store.prefs.edit().remove("count_splash").remove("count_popup").remove("count_guard").apply(); toast("统计已清空");
        }));
        heading("关于轻跳");
        LinearLayout about=panel();
        link(about,"检查应用更新","当前版本 "+versionName(),()->update(false));
        link(about,"源代码与使用说明","Trite-Jia / SkipAd",()->browse(Updates.REPO));
        note("屏幕内容仅在本机临时处理。名单、规则、统计存放在本机。仅手动更新时连接 GitHub，请求会向其暴露网络地址，不附带界面内容或设置。");
    }
    private android.content.pm.PackageInfo info() {
        try { return getPackageManager().getPackageInfo(getPackageName(),0); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
    private String versionName() { return info().versionName; }
    private void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    private void browse(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch(ActivityNotFoundException e) { toast("未找到浏览器"); }
    }
    private void confirm(String title,String detail,String ok,Runnable action) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(detail).setNegativeButton("取消",null)
            .setPositiveButton(ok,(d,i)->action.run()).show();
    }
    private void update(boolean rules) {
        if (busy) { toast("正在检查，请稍候"); return; }
        busy=true;
        toast("正在连接 GitHub…");
        io.execute(()->{
            try {
                Engine.Pack pack=rules?Updates.rules():null;
                int version=rules?pack.version:Updates.version();
                runOnUiThread(()->{
                    busy=false;
                    if(isDestroyed() || isFinishing()) return;
                    if(version<=(rules?store.online().version:info().versionCode)) { toast("已是最新版本"); return; }
                    if (rules) confirm("更新到规则 v"+version+"？","包含 "+pack.rules.size()+" 条应用规则，将替换当前订阅。自定义规则不变。","应用",()->{
                        store.prefs.edit().putString("online",Engine.JSON.toJson(pack)).apply(); render();
                    });
                    else confirm("发现新版本","由浏览器下载 GitHub 上的 APK，请使用系统安装程序确认升级。","下载",()->browse(Updates.APK));
                });
            } catch(Exception e) {
                runOnUiThread(()->{ busy=false; if(!isDestroyed()) toast("无法获取有效更新，请检查 GitHub 连接。已保留当前版本。"); });
            }
        });
    }
}

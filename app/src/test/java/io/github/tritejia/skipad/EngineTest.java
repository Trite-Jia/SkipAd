package io.github.tritejia.skipad;

import java.util.*;
import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class EngineTest {
    private static final String PKG="com.zhihu.android";
    private String generic(String text,boolean corner) {
        return Engine.match(PKG,new Engine.Node(text,"",null,corner),true,true,Collections.emptyList());
    }
    @Test public void splashLabels() {
        for (String v:new String[]{"跳过 5s","3 秒跳过","跳过（4）","跳过广告","Skip Ad 3"})
            assertEquals(v,"splash",generic(v,false));
        assertNull(generic("跳过",false));
        assertEquals("splash",generic("跳过",true));
    }
    @Test public void preserveOrdinaryControls() {
        for (String v:new String[]{"下一步","关闭","取消","跳过片头","跳过验证","点击广告","广告","确认","广告设置","跳过 30s"})
            assertNull(generic(v,true));
    }
    @Test public void popupAndSwitch() {
        assertEquals("popup",generic("关闭此广告",false));
        assertNull(Engine.match(PKG,new Engine.Node("关闭广告","",null,false),true,false,Collections.emptyList()));
        assertNull(Engine.match(PKG,new Engine.Node("跳过广告","",null,true),false,true,Collections.emptyList()));
    }
    @Test public void localRulesRoundTrip() {
        Engine.Pack p=new Engine.Pack();
        p.rules.add(new Engine.Rule(PKG,"popup","text","关闭推广"));
        Engine.Pack saved=Engine.Pack.parse(Engine.JSON.toJson(p),false);
        Engine.Node n=new Engine.Node("","关闭推广",null,false);
        assertEquals("popup",Engine.match(PKG,n,false,true,saved.rules));
        assertNull(Engine.match("tv.danmaku.bili",n,true,true,saved.rules));
        assertThrows(RuntimeException.class,()->Engine.Pack.parse(Engine.JSON.toJson(p),true));
    }
    @Test public void shippedFile() throws Exception {
        String raw=Files.readString(Path.of("src/main/assets/rules.json"));
        Engine.Pack p=Engine.Pack.parse(raw,true);
        for(String pkg:new String[]{PKG,"tv.danmaku.bili"}) {
            Engine.Node n=new Engine.Node("","",pkg+":id/"+(pkg.equals(PKG)?"btn_skip":"splash_skip"),false);
            assertEquals("splash",Engine.match(pkg,n,true,true,p.rules));
            assertNull(Engine.match(pkg,n,false,true,p.rules));
        }
        assertThrows(RuntimeException.class,()->Engine.Pack.parse(raw.replace("btn_skip","pay"),true));
        assertThrows(RuntimeException.class,()->Engine.Pack.parse(raw.replace(PKG,"com.android.settings"),true));
    }
    @Test public void brokenUpdates() {
        for(String v:new String[]{"null","{}","{","[]","{\"version\":1,\"rules\":[null]}","{\"version\":2,\"rules\":[]}"})
            assertThrows(RuntimeException.class,()->Engine.Pack.parse(v,true));
    }
    @Test public void listPriority() {
        Set<String> yes=Collections.singleton(PKG),no=Collections.emptySet();
        assertFalse(Engine.allowed(PKG,yes,yes,true));
        assertTrue(Engine.allowed(PKG,no,yes,true));
        assertFalse(Engine.allowed(PKG,no,no,true));
        assertTrue(Engine.allowed(PKG,no,no,false));
        assertFalse(Engine.allowed("com.android.settings",no,no,false));
    }
    @Test public void jumpOnce() {
        assertFalse(Engine.shake("微信摇一摇"));
        assertTrue(Engine.shake("摇一摇查看详情"));
        Engine.Guard g=new Engine.Guard();
        String shop="com.taobao.taobao";
        Set<String> none=Collections.emptySet();
        g.arm(PKG,100);
        assertTrue(g.consume(PKG,shop,200,none));
        assertFalse(g.consume(PKG,shop,205,none));
        g.arm(PKG,300);
        assertFalse(g.consume(PKG,shop,2200,none));
        g.arm(PKG,2300);
        assertFalse(g.consume(PKG,shop,2400,Collections.singleton(shop)));
        g.arm(PKG,2500);
        assertFalse(g.consume(PKG,"org.example.reader",2600,none));
    }
}

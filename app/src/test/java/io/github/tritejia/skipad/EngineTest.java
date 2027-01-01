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
        Engine.Node n=new Engine.Node("","",PKG+":id/btn_skip",false);
        assertEquals("splash",Engine.match(PKG,n,true,true,p.rules));
        assertNull(Engine.match(PKG,n,false,true,p.rules));
        Engine.Node close=new Engine.Node("","",Engine.BILI+":id/close_ad",false);
        assertEquals("popup",Engine.match(Engine.BILI,close,true,true,p.rules));
        assertNull(Engine.match(Engine.BILI,close,true,false,p.rules));
        assertThrows(RuntimeException.class,()->Engine.Pack.parse(raw.replace("btn_skip","pay"),true));
        assertThrows(RuntimeException.class,()->Engine.Pack.parse(raw.replace(PKG,"com.android.settings"),true));
    }
    @Test public void tiebaCountdownAndSpacing() {
        for (String label:new String[]{"5s · 关闭广告","3 秒 • 关闭广告","关闭广告 | 4s"}) {
            Engine.Node n=new Engine.Node(label,"",null,true);
            assertEquals("splash",Engine.match(Engine.TIEBA,n,true,true,List.of()));
            assertNull(Engine.match(Engine.TIEBA,n,false,false,List.of()));
            assertNull(Engine.match(PKG,n,true,true,List.of()));
        }
        assertEquals("popup",Engine.match(Engine.TIEBA,new Engine.Node("","2s · 关闭广告",null,false),
            false,true,List.of()));
        assertNull(Engine.match(Engine.TIEBA,new Engine.Node("开启广告设置","",null,true),true,true,List.of()));
    }
    @Test public void splitCountdown() {
        String prefix=Engine.BILI+":id/";
        Engine.Node title=new Engine.Node("跳过","",prefix+"countdown_title",false);
        assertTrue(Engine.paired(Engine.BILI,title,prefix+"countdown","4"));
        assertTrue(Engine.paired(Engine.TIEBA,new Engine.Node("跳过","",null,false),null,"3s"));
        assertFalse(Engine.paired(Engine.BILI,title,prefix+"duration","3s"));
        assertFalse(Engine.paired(Engine.BILI,title,prefix+"countdown","45"));
        assertFalse(Engine.paired(Engine.BILI,new Engine.Node("跳过片头","",title.id(),false),prefix+"countdown","3"));
        assertFalse(Engine.paired(PKG,title,prefix+"countdown","4"));
    }
    @Test public void guardNeedsAnExplicitPromptAndApprovedTarget() {
        assertTrue(Engine.shake("扭一扭 了解更多"));
        assertFalse(Engine.shake("打开摇一摇设置"));
        assertFalse(Engine.shake("关闭摇一摇查看详情"));
        Engine.Guard g=new Engine.Guard();
        g.arm(Engine.BILI,100);
        assertFalse(g.consume(Engine.BILI,"local.skip.shop",150,Set.of()));
        g.arm(Engine.TIEBA,200);
        assertTrue(g.consume(Engine.TIEBA,"com.jingdong.app.mall",300,Set.of()));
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

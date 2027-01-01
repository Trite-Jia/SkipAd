package io.github.tritejia.skipad;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Store {
    final SharedPreferences prefs;
    final Engine.Pack bundled;
    Store(Context context) {
        prefs=context.getSharedPreferences("skip", Context.MODE_PRIVATE);
        try (InputStream stream=context.getAssets().open("rules.json")) {
            bundled=Engine.Pack.parse(read(stream),true);
        } catch (IOException e) { throw new IllegalStateException(e); }
    }
    static String read(InputStream stream) throws IOException {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buffer=new byte[4096];
        int count;
        while ((count=stream.read(buffer))!=-1) {
            if (data.size()+count>131072) throw new IOException("文件过大");
            data.write(buffer,0,count);
        }
        return data.toString(StandardCharsets.UTF_8.name());
    }
    boolean on(String key) {
        return prefs.getBoolean(key, !key.equals("guard") && !key.equals("only") && !key.equals("guided"));
    }
    Set<String> list(String key) { return prefs.getStringSet(key,Collections.emptySet()); }
    void assign(String pkg,String list) {
        Set<String> white=new HashSet<>(list("white")),black=new HashSet<>(list("black"));
        white.remove(pkg); black.remove(pkg);
        if ("white".equals(list)) white.add(pkg);
        if ("black".equals(list)) black.add(pkg);
        prefs.edit().putStringSet("white",white).putStringSet("black",black).apply();
    }
    Engine.Pack online() {
        String s=prefs.getString("online",null);
        if (s!=null) try {
            Engine.Pack p=Engine.Pack.parse(s,true);
            if(p.version>bundled.version) return p;
        } catch (RuntimeException ignored) { }
        return bundled;
    }
    Engine.Pack custom() {
        String s=prefs.getString("custom",null);
        return s==null ? new Engine.Pack() : Engine.Pack.parse(s,false);
    }
    void save(Engine.Pack p) {
        prefs.edit().putString("custom",Engine.JSON.toJson(p)).apply();
    }
    int count(String key) { return prefs.getInt("count_"+key,0); }
    void increment(String key) { prefs.edit().putInt("count_"+key,count(key)+1).apply(); }
}

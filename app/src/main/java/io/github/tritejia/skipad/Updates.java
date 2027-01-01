package io.github.tritejia.skipad;

import com.google.gson.JsonObject;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;

final class Updates {
    static final String REPO="https://github.com/Trite-Jia/SkipAd";
    static final String RAW="https://raw.githubusercontent.com/Trite-Jia/SkipAd/main/";
    static final String APK=RAW+"downloads/SkipAd.apk";
    static String fetch(String path) throws IOException {
        HttpsURLConnection connection=(HttpsURLConnection)new URL(RAW+path).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(12000);
        connection.setRequestProperty("User-Agent","SkipAd-Android");
        try {
            int code=connection.getResponseCode();
            if(code!=200) throw new IOException("GitHub HTTP "+code);
            try(InputStream stream=connection.getInputStream()) { return Store.read(stream); }
        } finally { connection.disconnect(); }
    }
    static Engine.Pack rules() throws IOException {
        return Engine.Pack.parse(fetch("app/src/main/assets/rules.json"),true);
    }
    static int version() throws IOException {
        JsonObject manifest=Engine.JSON.fromJson(fetch("downloads/latest.json"),JsonObject.class);
        int version=manifest.get("versionCode").getAsInt();
        if (version<1) throw new IOException("版本无效");
        return version;
    }
}

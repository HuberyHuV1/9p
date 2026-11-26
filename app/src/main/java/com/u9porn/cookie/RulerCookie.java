package com.u9porn.cookie;

import com.franmontiel.persistentcookiejar.PersistentCookieJar;
import com.franmontiel.persistentcookiejar.cache.CookieCache;
import com.franmontiel.persistentcookiejar.persistence.CookiePersistor;

import java.util.List;

import okhttp3.Cookie;
import okhttp3.HttpUrl;

public class RulerCookie extends PersistentCookieJar {

    public RulerCookie(CookieCache cache, CookiePersistor persistor) {
        super(cache, persistor);
    }

    @Override
    public synchronized List<Cookie> loadForRequest(HttpUrl url) {
        // 播放页现在要求登录会话，不能再去掉 USERNAME 等登录 cookie。
        return super.loadForRequest(url);
    }
}

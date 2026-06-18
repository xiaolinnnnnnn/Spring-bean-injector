package com.xiaolin.beanInjector.i18n;

import com.xiaolin.beanInjector.settings.PluginSettings;

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * 插件 i18n 工具 — 仅翻译静态 UI 文本。
 * 专有名词（@Autowired / @Qualifier / Bean 名 / 二级菜单项 等）不翻译。
 */
public final class I18n {

    private static final String BUNDLE = "messages/spring_bean_injector";

    /** 缓存当前 bundle 和对应的语言，避免每次 get 都重新加载 */
    private static volatile String cachedLang;
    private static volatile ResourceBundle cachedBundle;

    private I18n() {}

    /** 语言切换后调用，清理缓存让下次 get() 重新加载 */
    public static void clearCache() {
        cachedLang = null;
        cachedBundle = null;
    }

    public static String get(String key) {
        ResourceBundle bundle = resolveBundle();
        try {
            return bundle.getString(key);
        } catch (MissingResourceException e) {
            return key; // fallback: return key itself
        }
    }

    public static String get(String key, String defaultValue) {
        String v = get(key);
        return key.equals(v) ? defaultValue : v;
    }

    private static ResourceBundle resolveBundle() {
        String lang = resolveLang();
        if (lang.equals(cachedLang) && cachedBundle != null) {
            return cachedBundle;
        }
        synchronized (I18n.class) {
            if (lang.equals(cachedLang) && cachedBundle != null) {
                return cachedBundle;
            }
            // explicit ClassLoader to avoid thread-context issues in plugins
            cachedBundle = ResourceBundle.getBundle(BUNDLE, resolveLocale(),
                I18n.class.getClassLoader());
            cachedLang = lang;
            return cachedBundle;
        }
    }

    private static String resolveLang() {
        try {
            return PluginSettings.getInstance().getLanguage();
        } catch (Exception ignored) {
            return "en";
        }
    }

    private static Locale resolveLocale() {
        return "zh".equals(resolveLang()) ? Locale.SIMPLIFIED_CHINESE : Locale.ENGLISH;
    }
}

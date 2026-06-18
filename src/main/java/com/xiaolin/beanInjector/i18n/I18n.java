package com.xiaolin.beanInjector.i18n;

import com.xiaolin.beanInjector.settings.PluginSettings;

import java.util.Locale;
import java.util.ResourceBundle;

/**
 * 插件 i18n 工具 — 仅翻译静态 UI 文本。
 * @Autowired / @Qualifier / Bean 名称 / 二级菜单项 等专有名词不翻译。
 */
public final class I18n {

    private static final String BUNDLE = "messages/spring_bean_injector";

    private I18n() {}

    public static String get(String key) {
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE, resolveLocale());
        if (bundle.containsKey(key)) return bundle.getString(key);
        return key; // fallback: return key itself
    }

    public static String get(String key, String defaultValue) {
        String v = get(key);
        return key.equals(v) ? defaultValue : v;
    }

    private static Locale resolveLocale() {
        try {
            PluginSettings settings = PluginSettings.getInstance();
            if ("zh".equals(settings.getLanguage())) return Locale.SIMPLIFIED_CHINESE;
        } catch (Exception ignored) {}
        return Locale.ENGLISH;
    }
}

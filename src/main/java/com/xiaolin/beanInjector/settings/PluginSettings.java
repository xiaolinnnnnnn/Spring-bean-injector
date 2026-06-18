package com.xiaolin.beanInjector.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.xmlb.XmlSerializerUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 插件全局设置 — 语言 / Bean 类型过滤 / 注入方式过滤，通过 PersistentStateComponent 持久化。
 */
@State(name = "SpringBeanInjectorSettings", storages = @Storage("spring-bean-injector.xml"))
public class PluginSettings implements PersistentStateComponent<PluginSettings.State> {

    public static class State {
        /** Default English */
        public String language = "en";

        // --- Bean 类型过滤 ---
        public boolean componentEnabled   = true;
        public boolean controllerEnabled  = true;
        public boolean serviceEnabled     = true;
        public boolean repositoryEnabled  = true;
        public boolean mapperEnabled      = true;
        public boolean beanEnabled        = true;   // @Bean 第三方 Bean
        public boolean configurationEnabled = true;

        // --- 注入方式过滤 ---
        public boolean fieldAutowiredEnabled  = true;
        public boolean fieldResourceEnabled   = true;
        public boolean constructorLombokEnabled   = true;
        public boolean constructorExplicitEnabled = true;
    }

    private State state = new State();

    public static PluginSettings getInstance() {
        return ApplicationManager.getApplication().getService(PluginSettings.class);
    }

    @Nullable @Override
    public State getState() { return state; }

    @Override
    public void loadState(@NotNull State s) { XmlSerializerUtil.copyBean(s, state); }

    // ---- language ----
    public String getLanguage() { return state.language; }
    public void setLanguage(String lang) { state.language = lang; }

    // ---- bean type accessors ----
    public boolean isBeanTypeEnabled(String beanType) {
        if (beanType == null) return true;
        switch (beanType) {
            case "Component":     return state.componentEnabled;
            case "Controller":    return state.controllerEnabled;
            case "RestController":return state.controllerEnabled;
            case "Service":       return state.serviceEnabled;
            case "Repository":    return state.repositoryEnabled;
            case "Mapper":        return state.mapperEnabled;
            case "@Bean":         return state.beanEnabled;
            case "Configuration": return state.configurationEnabled;
            default: return true;
        }
    }

    public boolean isComponentEnabled()     { return state.componentEnabled; }
    public boolean isControllerEnabled()    { return state.controllerEnabled; }
    public boolean isServiceEnabled()       { return state.serviceEnabled; }
    public boolean isRepositoryEnabled()    { return state.repositoryEnabled; }
    public boolean isMapperEnabled()        { return state.mapperEnabled; }
    public boolean isBeanEnabled()          { return state.beanEnabled; }
    public boolean isConfigurationEnabled() { return state.configurationEnabled; }

    public void setComponentEnabled(boolean v)     { state.componentEnabled = v; }
    public void setControllerEnabled(boolean v)    { state.controllerEnabled = v; }
    public void setServiceEnabled(boolean v)       { state.serviceEnabled = v; }
    public void setRepositoryEnabled(boolean v)    { state.repositoryEnabled = v; }
    public void setMapperEnabled(boolean v)        { state.mapperEnabled = v; }
    public void setBeanEnabled(boolean v)          { state.beanEnabled = v; }
    public void setConfigurationEnabled(boolean v) { state.configurationEnabled = v; }

    // ---- injection type accessors ----
    public boolean isFieldAutowiredEnabled()       { return state.fieldAutowiredEnabled; }
    public boolean isFieldResourceEnabled()        { return state.fieldResourceEnabled; }
    public boolean isConstructorLombokEnabled()    { return state.constructorLombokEnabled; }
    public boolean isConstructorExplicitEnabled()  { return state.constructorExplicitEnabled; }

    public void setFieldAutowiredEnabled(boolean v)      { state.fieldAutowiredEnabled = v; }
    public void setFieldResourceEnabled(boolean v)       { state.fieldResourceEnabled = v; }
    public void setConstructorLombokEnabled(boolean v)   { state.constructorLombokEnabled = v; }
    public void setConstructorExplicitEnabled(boolean v) { state.constructorExplicitEnabled = v; }

    /** 检查是否所有注入方式都被禁用 */
    public boolean noInjectionEnabled() {
        return !state.fieldAutowiredEnabled && !state.fieldResourceEnabled
            && !state.constructorLombokEnabled && !state.constructorExplicitEnabled;
    }

    /** 检查是否所有 Bean 类型都被禁用 */
    public boolean noBeanTypeEnabled() {
        return !state.componentEnabled && !state.controllerEnabled && !state.serviceEnabled
            && !state.repositoryEnabled && !state.mapperEnabled && !state.beanEnabled
            && !state.configurationEnabled;
    }

    /** Bean 类型对应的显示 key（用于 i18n） */
    public static Set<String> allBeanTypeKeys() {
        Set<String> keys = new LinkedHashSet<>();
        keys.add("Component");
        keys.add("Controller");
        keys.add("Service");
        keys.add("Repository");
        keys.add("Mapper");
        keys.add("@Bean");
        keys.add("Configuration");
        return keys;
    }
}

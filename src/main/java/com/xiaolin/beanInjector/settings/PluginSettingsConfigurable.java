package com.xiaolin.beanInjector.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.options.SearchableConfigurable;
import com.intellij.openapi.ui.Messages;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.messages.Topic;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;

/** Settings page — always English, searchable via Ctrl+Shift+A. */
public class PluginSettingsConfigurable implements SearchableConfigurable {

    @NotNull @NonNls
    @Override
    public String getId() { return "com.xiaolin.beanInjector.settings"; }

    private JComboBox<String> languageCombo;
    private JBCheckBox componentBox, controllerBox, serviceBox, repositoryBox, mapperBox, beanBox, configBox;
    private JBCheckBox fieldAutowiredBox, fieldResourceBox, ctorLombokBox, ctorExplicitBox;

    @Override
    public String getDisplayName() { return "Spring Bean Injector"; }

    @Override
    public @Nullable JComponent createComponent() {
        PluginSettings s = PluginSettings.getInstance();

        // Language
        languageCombo = new JComboBox<>(new String[]{ "English", "Chinese" });
        languageCombo.setSelectedItem("zh".equals(s.getLanguage()) ? "Chinese" : "English");

        // Bean type filter
        componentBox = new JBCheckBox("Component", s.isComponentEnabled());
        controllerBox = new JBCheckBox("Controller", s.isControllerEnabled());
        serviceBox    = new JBCheckBox("Service", s.isServiceEnabled());
        repositoryBox = new JBCheckBox("Repository", s.isRepositoryEnabled());
        mapperBox     = new JBCheckBox("Mapper", s.isMapperEnabled());
        beanBox       = new JBCheckBox("Third-party Bean", s.isBeanEnabled());
        configBox     = new JBCheckBox("Configuration", s.isConfigurationEnabled());

        JPanel beanPanel = new JPanel(new GridLayout(0, 2, 15, 3));
        beanPanel.add(componentBox);  beanPanel.add(controllerBox);
        beanPanel.add(serviceBox);    beanPanel.add(repositoryBox);
        beanPanel.add(mapperBox);     beanPanel.add(beanBox);
        beanPanel.add(configBox);

        // Injection method filter
        fieldAutowiredBox = new JBCheckBox("Field Injection (Autowired)", s.isFieldAutowiredEnabled());
        fieldResourceBox  = new JBCheckBox("Field Injection (Resource)", s.isFieldResourceEnabled());
        ctorLombokBox     = new JBCheckBox("Constructor Injection (Lombok)", s.isConstructorLombokEnabled());
        ctorExplicitBox   = new JBCheckBox("Constructor Injection (generate)", s.isConstructorExplicitEnabled());

        JPanel methodPanel = new JPanel(new GridLayout(0, 2, 15, 3));
        methodPanel.add(fieldAutowiredBox); methodPanel.add(fieldResourceBox);
        methodPanel.add(ctorLombokBox);     methodPanel.add(ctorExplicitBox);

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0;
        panel.add(new JBLabel("Language:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1; gbc.insets = new Insets(0, 5, 0, 0);
        panel.add(languageCombo, gbc);

        // reset insets for remaining rows
        gbc.insets = new Insets(8, 0, 0, 0);

        gbc.gridx = 0; gbc.gridy = 1; gbc.gridwidth = 2; gbc.weightx = 1;
        panel.add(new JBLabel("Bean Type Filter"), gbc);
        gbc.gridy = 2;
        panel.add(new JBLabel("<html><small>Uncheck types to hide from search results</small></html>"), gbc);
        gbc.gridy = 3;
        panel.add(beanPanel, gbc);

        gbc.gridy = 4; gbc.insets = new Insets(12, 0, 0, 0);
        panel.add(new JBLabel("Injection Method Filter"), gbc);
        gbc.gridy = 5; gbc.insets = new Insets(2, 0, 0, 0);
        panel.add(new JBLabel("<html><small>Uncheck methods to hide from the popup menu</small></html>"), gbc);
        gbc.gridy = 6;
        panel.add(methodPanel, gbc);

        // push everything to top
        gbc.gridy = 7; gbc.weighty = 1; gbc.fill = GridBagConstraints.BOTH;
        panel.add(new JPanel(), gbc);

        panel.setBorder(JBUI.Borders.empty(0));
        return panel;
    }

    @Override
    public boolean isModified() {
        PluginSettings s = PluginSettings.getInstance();
        return langChanged(s) || beanChanged(s) || methodChanged(s);
    }

    private boolean langChanged(PluginSettings s) {
        String sel = (String) languageCombo.getSelectedItem();
        return !s.getLanguage().equals("Chinese".equals(sel) ? "zh" : "en");
    }

    private boolean beanChanged(PluginSettings s) {
        return componentBox.isSelected() != s.isComponentEnabled()
            || controllerBox.isSelected() != s.isControllerEnabled()
            || serviceBox.isSelected() != s.isServiceEnabled()
            || repositoryBox.isSelected() != s.isRepositoryEnabled()
            || mapperBox.isSelected() != s.isMapperEnabled()
            || beanBox.isSelected() != s.isBeanEnabled()
            || configBox.isSelected() != s.isConfigurationEnabled();
    }

    private boolean methodChanged(PluginSettings s) {
        return fieldAutowiredBox.isSelected() != s.isFieldAutowiredEnabled()
            || fieldResourceBox.isSelected() != s.isFieldResourceEnabled()
            || ctorLombokBox.isSelected() != s.isConstructorLombokEnabled()
            || ctorExplicitBox.isSelected() != s.isConstructorExplicitEnabled();
    }

    @Override
    public void apply() {
        PluginSettings s = PluginSettings.getInstance();

        String sel = (String) languageCombo.getSelectedItem();
        s.setLanguage("Chinese".equals(sel) ? "zh" : "en");

        s.setComponentEnabled(componentBox.isSelected());
        s.setControllerEnabled(controllerBox.isSelected());
        s.setServiceEnabled(serviceBox.isSelected());
        s.setRepositoryEnabled(repositoryBox.isSelected());
        s.setMapperEnabled(mapperBox.isSelected());
        s.setBeanEnabled(beanBox.isSelected());
        s.setConfigurationEnabled(configBox.isSelected());

        s.setFieldAutowiredEnabled(fieldAutowiredBox.isSelected());
        s.setFieldResourceEnabled(fieldResourceBox.isSelected());
        s.setConstructorLombokEnabled(ctorLombokBox.isSelected());
        s.setConstructorExplicitEnabled(ctorExplicitBox.isSelected());

        // safety net: reset to defaults if everything is disabled
        if (s.noBeanTypeEnabled() || s.noInjectionEnabled()) {
            Messages.showWarningDialog("All options disabled. Resetting to defaults.", "Spring Bean Injector");
            applyDefaults(s);
        }

        // notify UI to refresh (language/bean type change)
        ApplicationManager.getApplication().getMessageBus()
            .syncPublisher(SETTINGS_CHANGED_TOPIC).run();
    }

    private void applyDefaults(PluginSettings s) {
        componentBox.setSelected(true);   s.setComponentEnabled(true);
        controllerBox.setSelected(true);  s.setControllerEnabled(true);
        serviceBox.setSelected(true);     s.setServiceEnabled(true);
        repositoryBox.setSelected(true);  s.setRepositoryEnabled(true);
        mapperBox.setSelected(true);      s.setMapperEnabled(true);
        beanBox.setSelected(true);        s.setBeanEnabled(true);
        configBox.setSelected(true);      s.setConfigurationEnabled(true);
        fieldAutowiredBox.setSelected(true);    s.setFieldAutowiredEnabled(true);
        fieldResourceBox.setSelected(true);    s.setFieldResourceEnabled(true);
        ctorLombokBox.setSelected(true);       s.setConstructorLombokEnabled(true);
        ctorExplicitBox.setSelected(true);     s.setConstructorExplicitEnabled(true);
    }

    public static final Topic<Runnable> SETTINGS_CHANGED_TOPIC =
        Topic.create("SpringBeanInjectorSettingsChanged", Runnable.class);

    @Override
    public void reset() {
        PluginSettings s = PluginSettings.getInstance();
        languageCombo.setSelectedItem("zh".equals(s.getLanguage()) ? "Chinese" : "English");
        componentBox.setSelected(s.isComponentEnabled());
        controllerBox.setSelected(s.isControllerEnabled());
        serviceBox.setSelected(s.isServiceEnabled());
        repositoryBox.setSelected(s.isRepositoryEnabled());
        mapperBox.setSelected(s.isMapperEnabled());
        beanBox.setSelected(s.isBeanEnabled());
        configBox.setSelected(s.isConfigurationEnabled());
        fieldAutowiredBox.setSelected(s.isFieldAutowiredEnabled());
        fieldResourceBox.setSelected(s.isFieldResourceEnabled());
        ctorLombokBox.setSelected(s.isConstructorLombokEnabled());
        ctorExplicitBox.setSelected(s.isConstructorExplicitEnabled());
    }
}

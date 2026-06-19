package com.xiaolin.beanInjector.ui;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.ui.JBColor;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.FormBuilder;
import com.xiaolin.beanInjector.i18n.I18n;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.service.SpringBeanScanner;
import com.xiaolin.beanInjector.settings.PluginSettings;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Bean 选择对话框 — 分类分组展示，简洁条目信息。
 */
public class BeanSelectionDialog extends DialogWrapper {

    private DefaultListModel<ListItem> listModel;
    private JBList<ListItem> beanList;
    private JTextField searchField;
    private List<BeanInfo> allBeans;
    private List<BeanInfo> selectedBeans;
    private final Project project;
    private volatile boolean dataLoaded = false;
    private JLabel statusLabel;
    private final AtomicBoolean listenerRegistered = new AtomicBoolean(false);

    private static final com.intellij.openapi.util.Key<CachedBeanData> CACHE_KEY =
        com.intellij.openapi.util.Key.create("SpringBeanInjector.cache");

    /** 分类顺序及显示名称：类别的 beanType → 界面显示名 */
    private static final Map<String, String> CATEGORY_LABELS = new LinkedHashMap<>();
    static {
        CATEGORY_LABELS.put("Component",      "Component");
        CATEGORY_LABELS.put("Controller",     "Controller");
        CATEGORY_LABELS.put("Service",        "Service");
        CATEGORY_LABELS.put("Repository",     "Repository");
        CATEGORY_LABELS.put("Mapper",         "Mapper");
        CATEGORY_LABELS.put("@Bean",          "Third-party Bean");
        CATEGORY_LABELS.put("Configuration",  "Configuration");
    }

    /** 折叠状态：记录当前折叠的分类名 */
    private final Set<String> collapsedCategories = new HashSet<>();
    /** 按分类 key 存储 bean 列表（用于折叠展开时精确增删） */
    private Map<String, List<BeanInfo>> beansByCategory = new LinkedHashMap<>();

    // ---- list item wrapper ----

    private static class ListItem {
        final String text;        // 显示文本
        final String catKey;     // 分类 raw key（用于折叠状态匹配）
        final BeanInfo bean;
        final boolean collapsed;

        ListItem(String text, String catKey, boolean collapsed) {
            this.text = text; this.catKey = catKey; this.bean = null; this.collapsed = collapsed;
        }
        ListItem(BeanInfo bean, String catKey) {
            this.bean = bean; this.catKey = catKey; this.text = null; this.collapsed = false;
        }
        boolean isCategory() { return bean == null; }
    }

    // ---- cache ----

    private static class CachedBeanData {
        private volatile List<BeanInfo> beans;
        private volatile long lastScanTime;
        private final Object lock = new Object();

        public List<BeanInfo> getBeans() { return beans; }
        public void setBeans(List<BeanInfo> newBeans) {
            synchronized (lock) { this.beans = newBeans; this.lastScanTime = System.currentTimeMillis(); }
        }
        public boolean hasCache() { return beans != null && !beans.isEmpty(); }
    }

    private CachedBeanData getCache() {
        CachedBeanData data = project.getUserData(CACHE_KEY);
        if (data == null) { data = new CachedBeanData(); project.putUserData(CACHE_KEY, data); }
        return data;
    }

    // ---- constructor ----

    public BeanSelectionDialog(Project project) {
        super(project, true);
        this.project = project;
        setTitle(I18n.get("dialog.title"));
        init();
    }

    // ---- UI ----

    @Override
    protected JComponent createCenterPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setPreferredSize(new Dimension(800, 500));
        listModel = new DefaultListModel<>();

        JPanel topPanel = new JPanel(new BorderLayout(5, 0));
        searchField = createSearchField();
        topPanel.add(searchField, BorderLayout.CENTER);
        statusLabel = new JLabel(I18n.get("dialog.loading"), SwingConstants.LEFT);
        statusLabel.setForeground(Color.GRAY);
        topPanel.add(statusLabel, BorderLayout.EAST);

        beanList = new JBList<>(listModel);
        beanList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        beanList.setCellRenderer(new BeanCellRenderer());
        beanList.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ENTER) doOKAction();
            }
        });
        beanList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int idx = beanList.locationToIndex(e.getPoint());
                if (idx >= 0 && idx < listModel.size()) {
                    ListItem item = listModel.get(idx);
                    if (item.isCategory()) {
                        boolean wasCollapsed = collapsedCategories.contains(item.catKey);
                        if (wasCollapsed) {
                            collapsedCategories.remove(item.catKey);
                            // 展开：在分类标题后插入子项
                            List<BeanInfo> beans = beansByCategory.get(item.catKey);
                            if (beans != null) {
                                int insertPos = idx + 1;
                                for (int i = 0; i < beans.size(); i++) {
                                    listModel.add(insertPos + i, new ListItem(beans.get(i), item.catKey));
                                }
                            }
                            // 更新标题箭头
                            listModel.set(idx, new ListItem(arrow(false) + " " + CATEGORY_LABELS.getOrDefault(item.catKey, item.catKey), item.catKey, false));
                        } else {
                            collapsedCategories.add(item.catKey);
                            // 折叠：移除分类标题后的子项（直到下一分类标题或列表末尾）
                            int removePos = idx + 1;
                            while (removePos < listModel.size()) {
                                ListItem next = listModel.get(removePos);
                                if (next.isCategory()) break;
                                listModel.remove(removePos);
                            }
                            // 更新标题箭头
                            listModel.set(idx, new ListItem(arrow(true) + " " + CATEGORY_LABELS.getOrDefault(item.catKey, item.catKey), item.catKey, true));
                        }
                        beanList.setSelectedIndex(idx);
                    }
                }
            }
        });

        FormBuilder formBuilder = FormBuilder.createFormBuilder();
        formBuilder.addLabeledComponent(I18n.get("dialog.search"), topPanel, 0, false);
        formBuilder.addComponentFillVertically(new JBScrollPane(beanList), 0);
        mainPanel.add(formBuilder.getPanel(), BorderLayout.CENTER);

        SwingUtilities.invokeLater(this::loadBeansWithCache);
        registerFileChangeListener();
        return mainPanel;
    }

    // ---- loading ----

    private void loadBeansWithCache() {
        if (getCache().hasCache()) {
            allBeans = getCache().getBeans();
            dataLoaded = true;
            displayBeanList(allBeans);
            updateStatus(allBeans.size() + " " + I18n.get("dialog.cached"));
            searchField.setText("");
        } else {
            updateStatus(I18n.get("dialog.scanning"));
        }
        scanBeansInBackground();
    }

    private void refreshBeansInBackground() {
        updateStatus(I18n.get("status.checking"));
        scanBeansInBackground();
    }

    private void scanBeansInBackground() {
        new Task.Backgroundable(project, "Scanning Spring Beans", true) {
            private List<BeanInfo> newBeans;
            private boolean hasChanges;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                ApplicationManager.getApplication().runReadAction(() -> {
                    newBeans = SpringBeanScanner.scanAllBeans(project);
                    hasChanges = checkForChanges(newBeans);
                    if (hasChanges) getCache().setBeans(newBeans);
                });
            }

            @Override
            public void onSuccess() {
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (newBeans != null) {
                        getCache().setBeans(newBeans);
                        allBeans = newBeans;
                        dataLoaded = true;
                        if (hasChanges && !searchField.getText().isEmpty()) {
                            updateAndFilterBeanList(allBeans);
                        } else {
                            displayBeanList(allBeans);
                        }
                        updateStatus(allBeans.size() + " " + I18n.get("dialog.cached"));
                        if (listModel.getSize() > 0) beanList.setSelectedIndex(0);
                    } else {
                        updateStatus(I18n.get("dialog.noBeans"));
                    }
                });
            }

            @Override
            public void onThrowable(@NotNull Throwable e) {
                ApplicationManager.getApplication().invokeLater(() -> updateStatus(I18n.get("dialog.error") + " " + e.getMessage()));
            }
        }.queue();
    }

    private boolean checkForChanges(List<BeanInfo> newBeans) {
        List<BeanInfo> oldBeans = getCache().getBeans();
        if (oldBeans == null || oldBeans.isEmpty()) return true;
        if (newBeans.size() != oldBeans.size()) return true;
        for (int i = 0; i < newBeans.size(); i++) {
            if (!newBeans.get(i).getQualifiedName().equals(oldBeans.get(i).getQualifiedName())) return true;
        }
        return false;
    }

    // ---- display ----

    private void displayBeanList(List<BeanInfo> beans) {
        listModel.clear();
        PluginSettings settings = PluginSettings.getInstance();
        List<BeanInfo> allowed = beans.stream()
            .filter(b -> settings.isBeanTypeEnabled(b.getBeanType()))
            .collect(Collectors.toList());
        beansByCategory = groupByCategory(allowed);
        for (String key : CATEGORY_LABELS.keySet()) {
            List<BeanInfo> list = beansByCategory.get(key);
            if (list != null && !list.isEmpty()) {
                boolean collapsed = collapsedCategories.contains(key);
                listModel.addElement(new ListItem(arrow(collapsed) + " " + CATEGORY_LABELS.get(key), key, collapsed));
                if (!collapsed) {
                    for (BeanInfo b : list) listModel.addElement(new ListItem(b, key));
                }
            }
        }
    }

    private void updateAndFilterBeanList(List<BeanInfo> beans) {
        String text = searchField.getText().toLowerCase().trim();
        listModel.clear();
        if (text.isEmpty()) { displayBeanList(beans); return; }

        collapsedCategories.clear();

        PluginSettings settings = PluginSettings.getInstance();
        List<BeanInfo> filtered = beans.stream()
            .filter(b -> settings.isBeanTypeEnabled(b.getBeanType()))
            .filter(b -> b.getSimpleName().toLowerCase().contains(text)
                      || b.getQualifiedName().toLowerCase().contains(text)
                      || b.getBeanType().toLowerCase().contains(text)
                      || b.getInjectionTypeSimpleName().toLowerCase().contains(text))
            .collect(Collectors.toList());

        Map<String, List<BeanInfo>> grouped = groupByCategory(filtered);
        for (String key : CATEGORY_LABELS.keySet()) {
            List<BeanInfo> list = grouped.remove(key);
            if (list != null && !list.isEmpty()) {
                String label = CATEGORY_LABELS.get(key) + " (" + list.size() + ")";
                listModel.addElement(new ListItem("▾  " + label, key, false));
                for (BeanInfo b : list) listModel.addElement(new ListItem(b, key));
            }
        }
        for (Map.Entry<String, List<BeanInfo>> e : grouped.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            listModel.addElement(new ListItem("▾  " + e.getKey() + " (" + e.getValue().size() + ")", e.getKey(), false));
            for (BeanInfo b : e.getValue()) listModel.addElement(new ListItem(b, e.getKey()));
        }
        if (listModel.getSize() > 1) beanList.setSelectedIndex(1);
    }

    private static String arrow(boolean collapsed) { return collapsed ? "▸" : "▾"; }
    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private Map<String, List<BeanInfo>> groupByCategory(List<BeanInfo> beans) {
        Map<String, List<BeanInfo>> map = new LinkedHashMap<>();
        for (BeanInfo b : beans) {
            String cat = b.getBeanType();
            // 合并 RestController 到 Controller 类别显示
            if ("RestController".equals(cat)) cat = "Controller";
            map.computeIfAbsent(cat, k -> new ArrayList<>()).add(b);
        }
        return map;
    }

    // ---- renderer ----

    private static final Font CATEGORY_FONT =
        UIManager.getFont("Label.font").deriveFont(Font.BOLD, 14f);
    private static final Font ITEM_FONT =
        UIManager.getFont("Label.font").deriveFont(Font.PLAIN, 13f);

    /** 主题适配的辅助文字颜色 */
    private static final Color SUBTLE_COLOR = new JBColor(
        new Color(0x25, 0x25, 0x25),    // light theme
        new Color(0xC4, 0xC4, 0xC4));   // dark theme

    private static String subtleHex() {
        Color c = SUBTLE_COLOR;
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    private static class BeanCellRenderer extends JLabel implements ListCellRenderer<ListItem> {
        @Override
        public Component getListCellRendererComponent(JList<? extends ListItem> list, ListItem item,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            if (item.isCategory()) {
                String t = item.text;
                // 箭头统一使用 ▶ / ▼（兼容性更好）
                String label;
                int space = t.indexOf(' ');
                if (space > 0) {
                    label = t.substring(space + 1);
                    setText("  " + label + " " + t.substring(0, space));
                } else {
                    setText("  " + t);
                }
                setFont(CATEGORY_FONT);
                setForeground(list.getForeground());
                setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
                setEnabled(true);
            } else {
                BeanInfo b = item.bean;
                StringBuilder left = new StringBuilder();
                left.append(b.getInjectionTypeSimpleName());
                if (b.requiresQualifier()) {
                    left.append(" [@Qualifier(\"").append(b.getQualifierValue()).append("\")]");
                }
                if (b.getCustomBeanName() != null && !b.getCustomBeanName().isEmpty()
                    && !b.getCustomBeanName().equals(b.getFieldName())) {
                    left.append(" (@Bean(\"").append(b.getCustomBeanName()).append("\"))");
                }
                String right = b.getQualifiedName();
                // 使用计算宽度确保右列始终紧贴列表右侧
                int w = list.getWidth();
                if (w <= 0 && list.getParent() instanceof JViewport) {
                    w = ((JViewport) list.getParent()).getWidth();
                }
                int tableW = Math.max(w - 20, 500);
                String html = "<html><table width=\"" + tableW
                    + "\" cellpadding=\"0\" cellspacing=\"0\" style=\"white-space:nowrap\">"
                    + "<tr><td align=\"left\">"
                    + "&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;" + escapeHtml(left.toString()) + "</td>"
                    + "<td align=\"right\"><span style=\"color:" + subtleHex() + "\">"
                    + escapeHtml(right) + "</span></td>"
                    + "</tr></table></html>";
                setText(html);

                StringBuilder tip = new StringBuilder();
                tip.append(b.getQualifiedName());
                if (!b.getSimpleName().equals(b.getInjectionTypeSimpleName())) {
                    tip.append("\nInjection type: ").append(b.getInjectionTypeQualifiedName());
                }
                tip.append("\nType: ").append(b.getBeanType());
                tip.append("\nField name: ").append(b.getFieldName());
                if (b.requiresQualifier()) tip.append("\nQualifier: ").append(b.getQualifierValue());
                setToolTipText(tip.toString());

                setFont(ITEM_FONT);
                Color fg = isSelected ? list.getSelectionForeground() : SUBTLE_COLOR;
                setForeground(fg);
                setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
                setEnabled(true);
            }
            setOpaque(isSelected);
            return this;
        }
    }

    // ---- VFS listener ----

    private void registerFileChangeListener() {
        if (!listenerRegistered.compareAndSet(false, true)) return;
        project.getMessageBus().connect(getDisposable()).subscribe(
            VirtualFileManager.VFS_CHANGES,
            new BulkFileListener() {
                @Override
                public void after(@NotNull List<? extends VFileEvent> events) { handleFileChanges(events); }
            }
        );
    }

    private void handleFileChanges(@NotNull List<? extends VFileEvent> events) {
        boolean relevant = false;
        for (VFileEvent e : events) {
            String p = e.getPath();
            if (p.endsWith(".java") && !p.contains("/build/") && !p.contains("/target/") && !p.contains(".class")) {
                relevant = true; break;
            }
        }
        if (relevant && isVisible() && dataLoaded) refreshBeansInBackground();
    }

    private void updateStatus(String text) {
        if (statusLabel != null) SwingUtilities.invokeLater(() -> statusLabel.setText(text));
    }

    // ---- search ----

    private JTextField createSearchField() {
        JTextField tf = new JTextField();
        tf.putClientProperty("JTextField.placeholderText", I18n.get("dialog.search"));
        tf.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_DOWN && listModel.getSize() > 0) {
                    beanList.setSelectedIndex(0); beanList.requestFocusInWindow();
                }
            }
        });
        tf.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { filterBeans(); }
            @Override public void removeUpdate(DocumentEvent e) { filterBeans(); }
            @Override public void changedUpdate(DocumentEvent e) { filterBeans(); }
        });
        return tf;
    }

    private void filterBeans() {
        if (!dataLoaded || allBeans == null) return;
        updateAndFilterBeanList(allBeans);
    }

    // ---- selection ----

    public List<BeanInfo> getSelectedBeans() { return selectedBeans; }

    @Override
    protected void doOKAction() {
        if (!dataLoaded && allBeans == null) {
            JOptionPane.showMessageDialog(getContentPane(), I18n.get("dialog.waitLoading"), I18n.get("dialog.loading"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        List<ListItem> selectedItems = beanList.getSelectedValuesList();
        List<BeanInfo> beans = new ArrayList<>();
        for (ListItem item : selectedItems) {
            if (!item.isCategory()) beans.add(item.bean);
        }
        if (!beans.isEmpty()) {
            this.selectedBeans = beans;
            super.doOKAction();
        } else {
            JOptionPane.showMessageDialog(getContentPane(), I18n.get("dialog.noSelection"), I18n.get("dialog.noSelection"), JOptionPane.WARNING_MESSAGE);
        }
    }
}

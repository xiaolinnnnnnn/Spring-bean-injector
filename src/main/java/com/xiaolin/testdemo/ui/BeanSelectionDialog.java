package com.xiaolin.testdemo.ui;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.FormBuilder;
import com.xiaolin.testdemo.model.BeanInfo;
import com.xiaolin.testdemo.service.SpringBeanScanner;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Bean 选择对话框（优化版本 - 带缓存和智能刷新）
 * 
 * 特性：
 * 1. 应用级缓存 - 首次加载后缓存 Bean 列表，避免重复扫描
 * 2. VFS 监听器 - 监听文件变化自动检测 Bean 增删改
 * 3. 智能刷新 - 仅在检测到变化时更新 UI
 * 4. 后台异步更新 - 不阻塞 UI 线程
 * 5. 实时搜索过滤 - 快速响应搜索输入
 * 
 * 使用 IntelliJ 官方的消息总线和 BulkFileListener 实现文件变化监听
 */
public class BeanSelectionDialog extends DialogWrapper {
    
    private DefaultListModel<BeanInfo> listModel;
    private JBList<BeanInfo> beanList;
    private JTextField searchField;
    private List<BeanInfo> allBeans;
    private BeanInfo selectedBean;
    private final Project project;
    private volatile boolean dataLoaded = false;
    private JLabel statusLabel;
    
    /**
     * 应用级缓存 - 存储最后一次扫描的 Bean 列表
     * 使用静态变量在同一个 IDE 实例的所有对话框之间共享
     */
    private static CachedBeanData cachedData = new CachedBeanData();
    
    /**
     * 标记当前对话框是否已经注册了文件变化监听器
     */
    private final AtomicBoolean listenerRegistered = new AtomicBoolean(false);
    
    /**
     * 标记缓存是否需要刷新
     */
    private volatile boolean cacheDirty = false;
    
    /**
     * 缓存数据类 - 持有 Bean 列表和时间戳
     */
    private static class CachedBeanData {
        private volatile List<BeanInfo> beans;
        private volatile long lastScanTime;
        private final Object lock = new Object();
        
        public List<BeanInfo> getBeans() {
            return beans;
        }
        
        public void setBeans(List<BeanInfo> newBeans) {
            synchronized (lock) {
                this.beans = newBeans;
                this.lastScanTime = System.currentTimeMillis();
            }
        }
        
        public boolean hasCache() {
            return beans != null && !beans.isEmpty();
        }
        
        public long getLastScanTime() {
            return lastScanTime;
        }
    }

    public BeanSelectionDialog(Project project) {
        super(project, true);
        this.project = project;
        setTitle("Select Bean to Inject");
        init();
    }
    
    @Override
    protected JComponent createCenterPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setPreferredSize(new Dimension(650, 450));
        
        // 先创建空的列表模型和 UI（保证对话框立即显示）
        listModel = new DefaultListModel<>();
        
        // 创建顶部面板（搜索框 + 状态栏）
        JPanel topPanel = new JPanel(new BorderLayout(5, 0));
        
        // 创建搜索框
        searchField = createSearchField();
        topPanel.add(searchField, BorderLayout.CENTER);
        
        // 状态标签
        statusLabel = new JLabel("Loading beans...", SwingConstants.LEFT);
        statusLabel.setForeground(Color.GRAY);
        topPanel.add(statusLabel, BorderLayout.EAST);
        
        // 创建 Bean 列表（绑定到空模型）
        beanList = new JBList<>(listModel);
        beanList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        // 使用 FormBuilder 构建表单布局
        FormBuilder formBuilder = FormBuilder.createFormBuilder();
        formBuilder.addLabeledComponent("Search:", topPanel, 0, false);
        formBuilder.addComponentFillVertically(new JBScrollPane(beanList), 0);
        
        mainPanel.add(formBuilder.getPanel(), BorderLayout.CENTER);
        
        // UI 显示后立即启动后台加载（优先使用缓存）
        SwingUtilities.invokeLater(this::loadBeansWithCache);
        
        // 注册文件变化监听器
        registerFileChangeListener();
        
        return mainPanel;
    }
    
    /**
     * 加载 Bean 列表（优先使用缓存，同时检查是否需要刷新）
     */
    private void loadBeansWithCache() {
        // 首先检查是否有缓存数据
        if (cachedData.hasCache()) {
            // 立即显示缓存数据
            allBeans = cachedData.getBeans();
            dataLoaded = true;
            displayBeanList(allBeans);
            updateStatus("Showing cached beans (" + allBeans.size() + " beans)");
            
            // 清空搜索框，确保显示完整列表
            searchField.setText("");
        } else {
            // 没有缓存时，显示加载中状态
            updateStatus("Scanning beans...");
        }
        
        // 无论是否有缓存，都在后台异步重新扫描（检测变化）
        scanBeansInBackground();
    }
    
    /**
     * 在后台刷新 Bean 列表（当检测到文件变化时）
     */
    private void refreshBeansInBackground() {
        updateStatus("Checking for changes...");
        scanBeansInBackground();
    }
    
    /**
     * 在后台异步扫描 Bean
     */
    private void scanBeansInBackground() {
        new Task.Backgroundable(project, "Scanning Spring Beans", true) {
            private List<BeanInfo> newBeans;
            private boolean hasChanges = false;
            
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                
                // 扫描所有 Bean
                newBeans = SpringBeanScanner.scanAllBeans(project);
                
                // 检查是否有变化
                hasChanges = checkForChanges(newBeans);
                
                // 如果有变化，更新缓存
                if (hasChanges) {
                    cachedData.setBeans(newBeans);
                    cacheDirty = false;
                }
            }
            
            @Override
            public void onSuccess() {
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (newBeans != null) {
                        // 检查是否有变化（相对于旧缓存）
                        boolean hasChanges = checkForChanges(newBeans);
                        
                        // 更新缓存
                        cachedData.setBeans(newBeans);
                        cacheDirty = false;
                        
                        // 更新当前显示的列表
                        allBeans = newBeans;
                        dataLoaded = true;
                        
                        // 关键修复：无论是首次加载还是更新，都要显示 Bean 列表
                        // 如果有变化，重新应用搜索过滤；如果没有变化或首次加载，直接显示所有 beans
                        if (hasChanges && !searchField.getText().isEmpty()) {
                            // 有变化且搜索框不为空，应用过滤
                            updateAndFilterBeanList(allBeans);
                            updateStatus("Updated: " + allBeans.size() + " beans");
                        } else {
                            // 无变化或搜索框为空，直接显示所有 beans
                            displayBeanList(allBeans);
                            String message = hasChanges ? 
                                "Updated: " + allBeans.size() + " beans" : 
                                allBeans.size() + " beans found";
                            updateStatus(message);
                        }
                        
                        if (listModel.getSize() > 0) {
                            beanList.setSelectedIndex(0);
                        }
                    } else {
                        updateStatus("No beans found");
                    }
                });
            }
            
            @Override
            public void onThrowable(@NotNull Throwable e) {
                ApplicationManager.getApplication().invokeLater(() -> {
                    updateStatus("Error: " + e.getMessage());
                });
            }
        }.queue();
    }
    
    /**
     * 检查新旧 Bean 列表是否有变化
     * @param newBeans 新扫描的 Bean 列表
     * @return 如果有变化返回 true
     */
    private boolean checkForChanges(List<BeanInfo> newBeans) {
        List<BeanInfo> oldBeans = cachedData.getBeans();
        
        // 如果之前没有缓存，肯定有变化
        if (oldBeans == null || oldBeans.isEmpty()) {
            return true;
        }
        
        // 如果数量不同，肯定有变化
        if (newBeans.size() != oldBeans.size()) {
            return true;
        }
        
        // 检查每个 Bean 的签名是否相同
        for (int i = 0; i < newBeans.size(); i++) {
            BeanInfo newBean = newBeans.get(i);
            BeanInfo oldBean = oldBeans.get(i);
            
            // 比较全限定名（最可靠的方式）
            if (!newBean.getQualifiedName().equals(oldBean.getQualifiedName())) {
                return true;
            }
        }
        
        // 没有变化
        return false;
    }
    
    /**
     * 更新 Bean 列表显示（直接显示，不进行过滤）
     * @param beans 要显示的 Bean 列表
     */
    private void displayBeanList(List<BeanInfo> beans) {
        listModel.clear();
        for (BeanInfo bean : beans) {
            listModel.addElement(bean);
        }
        
        // 选中第一个
        if (listModel.getSize() > 0) {
            beanList.setSelectedIndex(0);
        }
    }
    
    /**
     * 更新 Bean 列表显示并应用当前搜索过滤
     * @param beans 要显示的 Bean 列表
     */
    private void updateAndFilterBeanList(List<BeanInfo> beans) {
        String searchText = searchField.getText().toLowerCase().trim();
        
        listModel.clear();
        
        if (searchText.isEmpty()) {
            // 显示所有 beans
            for (BeanInfo bean : beans) {
                listModel.addElement(bean);
            }
        } else {
            // 过滤 beans
            List<BeanInfo> filtered = beans.stream()
                .filter(b -> b.getSimpleName().toLowerCase().contains(searchText) ||
                       b.getQualifiedName().toLowerCase().contains(searchText) ||
                       b.getBeanType().toLowerCase().contains(searchText))
                .collect(Collectors.toList());
            
            for (BeanInfo bean : filtered) {
                listModel.addElement(bean);
            }
        }
        
        // 设置选中第一个
        if (listModel.getSize() > 0) {
            beanList.setSelectedIndex(0);
        }
    }
    
    /**
     * 注册文件变化监听器（使用 IntelliJ 消息总线）
     * 监听 Java 文件的变化来检测 Bean 的增删改
     */
    private void registerFileChangeListener() {
        if (!listenerRegistered.compareAndSet(false, true)) {
            return; // 已经注册过了
        }
        
        // 连接到项目消息总线并订阅文件变化事件
        project.getMessageBus().connect(getDisposable()).subscribe(
            VirtualFileManager.VFS_CHANGES,
            new BulkFileListener() {
                @Override
                public void after(@NotNull List<? extends VFileEvent> events) {
                    handleFileChanges(events);
                }
            }
        );
    }
    
    /**
     * 处理文件变化事件
     * @param events 文件变化事件列表
     */
    private void handleFileChanges(@NotNull List<? extends VFileEvent> events) {
        // 检查是否有相关的 Java 文件发生变化
        boolean hasRelevantChanges = false;
        
        for (VFileEvent event : events) {
            String path = event.getPath();
            
            // 只关心 Java 文件的变化
            if (path.endsWith(".java")) {
                // 跳过临时文件和编译输出目录
                if (!path.contains("/build/") && 
                    !path.contains("/target/") && 
                    !path.contains(".class")) {
                    hasRelevantChanges = true;
                    break;
                }
            }
        }
        
        // 如果有相关变化，标记缓存为 dirty，下次打开对话框时会刷新
        if (hasRelevantChanges) {
            cacheDirty = true;
            
            // 如果对话框正在显示且数据已加载，立即刷新
            if (isVisible() && dataLoaded) {
                refreshBeansInBackground();
            }
        }
    }

    /**
     * 更新状态文本
     */
    private void updateStatus(String text) {
        if (statusLabel != null) {
            SwingUtilities.invokeLater(() -> statusLabel.setText(text));
        }
    }

    private JTextField createSearchField() {
        JTextField textField = new JTextField();
        textField.putClientProperty("JTextField.placeholderText", "Type to search...");
        
        // 添加键盘事件支持（快速导航）
        textField.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_DOWN && listModel.getSize() > 0) {
                    beanList.setSelectedIndex(0);
                    beanList.requestFocusInWindow();
                }
            }
        });
        
        textField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filterBeans();
            }
            
            @Override
            public void removeUpdate(DocumentEvent e) {
                filterBeans();
            }
            
            @Override
            public void changedUpdate(DocumentEvent e) {
                filterBeans();
            }
        });
        
        return textField;
    }
    
    private JBList<BeanInfo> createBeanList() {
        beanList = new JBList<>(listModel);
        beanList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        // 添加键盘事件支持（Enter 确认）
        beanList.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ENTER) {
                    doOKAction();
                }
            }
        });
        
        return beanList;
    }
    
    private void filterBeans() {
        // 数据还没加载或 allBeans 为空时，不处理过滤
        if (!dataLoaded || allBeans == null) {
            return;
        }
        
        String searchText = searchField.getText().toLowerCase().trim();
        
        // 清空当前列表
        listModel.clear();
        
        if (searchText.isEmpty()) {
            // 显示所有 beans
            for (BeanInfo bean : allBeans) {
                listModel.addElement(bean);
            }
        } else {
            // 过滤 beans
            List<BeanInfo> filtered = allBeans.stream()
                .filter(bean -> bean.getSimpleName().toLowerCase().contains(searchText) ||
                       bean.getQualifiedName().toLowerCase().contains(searchText) ||
                       bean.getBeanType().toLowerCase().contains(searchText))
                .collect(Collectors.toList());
            
            for (BeanInfo bean : filtered) {
                listModel.addElement(bean);
            }
        }
        
        // 设置选中第一个
        if (listModel.getSize() > 0) {
            beanList.setSelectedIndex(0);
        }
    }
    
    @Override
    protected void dispose() {
        // 对话框关闭时清理资源
        super.dispose();
    }
    
    public BeanInfo getSelectedBean() {
        return selectedBean;
    }
    
    @Override
    protected void doOKAction() {
        // 数据还没加载完成时，不允许确认
        if (!dataLoaded && allBeans == null) {
            JOptionPane.showMessageDialog(
                this.getContentPane(),
                "Please wait while beans are loading...",
                "Loading",
                JOptionPane.WARNING_MESSAGE
            );
            return;
        }
        
        BeanInfo selected = beanList.getSelectedValue();
        if (selected != null) {
            this.selectedBean = selected;
            super.doOKAction();
        } else {
            JOptionPane.showMessageDialog(
                this.getContentPane(),
                "Please select a bean from the list",
                "No Selection",
                JOptionPane.WARNING_MESSAGE
            );
        }
    }
}

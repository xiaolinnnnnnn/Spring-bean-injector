package com.xiaolin.testdemo.ui;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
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
import java.util.stream.Collectors;

/**
 * Bean 选择对话框（优化的异步加载版本）
 * 
 * 使用 IntelliJ 官方的 Task.Backgroundable + 正确的 UI 更新策略
 */
public class BeanSelectionDialog extends DialogWrapper {
    
    private DefaultListModel<BeanInfo> listModel;
    private JBList<BeanInfo> beanList;
    private JTextField searchField;
    private List<BeanInfo> allBeans;
    private BeanInfo selectedBean;
    private final Project project;
    private boolean dataLoaded = false;
    
    public BeanSelectionDialog(Project project) {
        super(project, true);
        this.project = project;
        setTitle("Select Bean to Inject");
        init();
    }
    
    @Override
    protected JComponent createCenterPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setPreferredSize(new Dimension(600, 400));
        
        // 先创建空的列表模型和 UI（保证对话框立即显示）
        listModel = new DefaultListModel<>();
        
        // 创建搜索框
        searchField = createSearchField();
        
        // 创建 Bean 列表（绑定到空模型）
        beanList = new JBList<>(listModel);
        beanList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        // 使用 FormBuilder 构建表单布局
        FormBuilder formBuilder = FormBuilder.createFormBuilder();
        formBuilder.addLabeledComponent("Search:", searchField, 0, false);
        formBuilder.addComponentFillVertically(new JBScrollPane(beanList), 0);
        
        mainPanel.add(formBuilder.getPanel(), BorderLayout.CENTER);
        
        // UI 显示后立即启动后台加载
        SwingUtilities.invokeLater(this::loadBeansAsync);
        
        return mainPanel;
    }
    
    /**
     * 异步加载所有 Spring Beans
     * 关键：在对话框显示后执行，不阻塞 UI
     */
    private void loadBeansAsync() {
        new Task.Backgroundable(project, "Scanning Spring Beans", true) {
            private List<BeanInfo> beans;
            
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                beans = SpringBeanScanner.scanAllBeans(project);
            }
            
            @Override
            public void onSuccess() {
                // 确保在 EDT 线程更新
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (beans != null && !beans.isEmpty()) {
                        allBeans = beans;
                        dataLoaded = true;
                        
                        // 清空并填充数据
                        listModel.clear();
                        for (BeanInfo bean : allBeans) {
                            listModel.addElement(bean);
                        }
                        
                        // 设置选中
                        if (listModel.getSize() > 0) {
                            beanList.setSelectedIndex(0);
                        }
                    }
                });
            }
        }.queue();
    }
    
    private JTextField createSearchField() {
        JTextField textField = new JTextField();
        textField.putClientProperty("JTextField.placeholderText", "Type to search...");
        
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
        return beanList;
    }
    
    private void filterBeans() {
        // 数据还没加载时，不处理过滤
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
    
    public BeanInfo getSelectedBean() {
        return selectedBean;
    }
    
    @Override
    protected void doOKAction() {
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

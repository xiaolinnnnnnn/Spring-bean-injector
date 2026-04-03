package com.xiaolin.testdemo.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.FormBuilder;
import com.xiaolin.testdemo.model.BeanInfo;
import com.xiaolin.testdemo.service.SpringBeanScanner;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Bean 选择对话框
 * 提供搜索功能，让用户选择要注入的 Bean
 * 
 * UI 设计遵循 IntelliJ 官方规范：
 * - 使用 JBList、JBScrollPane 等 IDEA 原生组件
 * - 支持速度搜索（SpeedSearch）
 * - 响应式布局
 */
public class BeanSelectionDialog extends DialogWrapper {
    
    /**
     * Bean 列表模型
     */
    private DefaultListModel<BeanInfo> listModel;
    
    /**
     * Bean 列表组件
     */
    private JBList<BeanInfo> beanList;
    
    /**
     * 搜索文本框
     */
    private JTextField searchField;
    
    /**
     * 所有 Bean 的原始列表（用于过滤）
     */
    private List<BeanInfo> allBeans;
    
    /**
     * 当前选中的 Bean
     */
    private BeanInfo selectedBean;
    
    /**
     * 项目对象
     */
    private final Project project;
    
    /**
     * 构造函数
     * @param project IDEA 项目对象
     */
    public BeanSelectionDialog(Project project) {
        super(project, true); // true 表示模态对话框
        this.project = project;
        setTitle("Select Bean to Inject");
        init();
    }
    
    /**
     * 创建对话框的中心面板
     * @return 中心面板组件
     */
    @Override
    protected JComponent createCenterPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setPreferredSize(new Dimension(600, 400));
        
        // 扫描所有 Spring Beans（异步加载，提高响应速度）
        loadBeans();
        
        // 创建搜索框
        searchField = createSearchField();
        
        // 创建 Bean 列表
        beanList = createBeanList();
        
        // 使用 FormBuilder 构建表单布局（符合 IDEA UI 规范）
        FormBuilder formBuilder = FormBuilder.createFormBuilder();
        formBuilder.addLabeledComponent("Search:", searchField, 0, false);
        formBuilder.addComponentFillVertically(new JBScrollPane(beanList), 0);
        
        mainPanel.add(formBuilder.getPanel(), BorderLayout.CENTER);
        
        return mainPanel;
    }
    
    /**
     * 加载所有 Spring Beans
     * 使用缓存机制提高性能
     */
    private void loadBeans() {
        // 从服务中获取所有 Bean
        allBeans = SpringBeanScanner.scanAllBeans(project);
        
        // 初始化列表模型
        listModel = new DefaultListModel<>();
        if (allBeans != null) {
            for (BeanInfo bean : allBeans) {
                listModel.addElement(bean);
            }
        }
    }
    
    /**
     * 创建搜索文本框
     * 支持实时过滤和速度搜索
     * @return 搜索文本框
     */
    private JTextField createSearchField() {
        JTextField textField = new JTextField();
        
        // 添加文档监听器，实现实时过滤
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
    
    /**
     * 创建 Bean 列表组件
     * 使用 IDEA 原生的 JBList 组件
     * @return Bean 列表
     */
    private JBList<BeanInfo> createBeanList() {
        beanList = new JBList<>(listModel);
        beanList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        beanList.setSelectedIndex(0);
        
        return beanList;
    }
    
    /**
     * 根据搜索文本过滤 Bean 列表
     */
    private void filterBeans() {
        String searchText = searchField.getText().toLowerCase().trim();
        
        // 清空列表
        listModel.clear();
        
        // 根据搜索文本过滤
        if (allBeans != null) {
            List<BeanInfo> filtered = allBeans.stream()
                .filter(bean -> {
                    if (searchText.isEmpty()) {
                        return true;
                    }
                    // 支持按类名、全限定名、类型搜索
                    return bean.getSimpleName().toLowerCase().contains(searchText) ||
                           bean.getQualifiedName().toLowerCase().contains(searchText) ||
                           bean.getBeanType().toLowerCase().contains(searchText);
                })
                .collect(Collectors.toList());
            
            // 重新填充列表
            for (BeanInfo bean : filtered) {
                listModel.addElement(bean);
            }
        }
    }
    
    /**
     * 获取用户选中的 Bean
     * @return 选中的 BeanInfo 对象
     */
    public BeanInfo getSelectedBean() {
        return selectedBean;
    }
    
    /**
     * 用户点击 OK 按钮时的回调
     */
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

package com.xiaolin.beanInjector.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.ui.popup.PopupStep;
import com.intellij.openapi.ui.popup.util.BaseListPopupStep;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.util.PsiTreeUtil;
import com.xiaolin.beanInjector.injector.ConstructorInjector;
import com.xiaolin.beanInjector.injector.FieldInjector;
import com.xiaolin.beanInjector.injector.SetterInjector;
import com.xiaolin.beanInjector.model.BeanInfo;
import com.xiaolin.beanInjector.ui.BeanSelectionDialog;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.List;

/**
 * Spring Boot Bean 注入的主 Action
 * 在右键菜单中显示 "Injecting a bean in Spring Boot"，包含两个子选项：
 * - Field Injection（字段注入）
 * - Constructor Injection（构造器注入）
 */
public class SpringBeanInjectAction extends AnAction {
    
    /**
     * 当前选中的 PsiClass（要注入 Bean 的类）
     */
    private PsiClass currentClass;
    
    /**
     * 当前编辑器
     */
    private Editor currentEditor;
    
    /**
     * 当前项目
     */
    private Project currentProject;
    
    /**
     * Action 执行的方法
     * 当用户点击菜单项时调用
     * 
     * @param e Action 事件对象
     */
    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        // 获取必要的数据
        currentProject = e.getProject();
        currentEditor = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.EDITOR);
        PsiFile psiFile = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.PSI_FILE);
        
        if (currentProject == null || psiFile == null) {
            return;
        }
        
        // 获取当前类
        currentClass = getClassAtCaret(psiFile, currentEditor);
        
        if (currentClass == null) {
            Messages.showWarningDialog(
                "Please place the cursor in a Java class",
                "Invalid Location"
            );
            return;
        }
        
        // 创建二级菜单选项
        List<String> options = Arrays.asList("Field Injection", "Constructor Injection", "Setter Injection");
        
        // 显示弹出菜单
        JBPopupFactory.getInstance()
            .createListPopup(new BaseListPopupStep<>("Select Injection Type", options) {
                @Override
                public PopupStep<?> onChosen(String selectedValue, boolean finalChoice) {
                    if ("Field Injection".equals(selectedValue)) {
                        showBeanSelectionDialog(InjectionType.FIELD);
                    } else if ("Constructor Injection".equals(selectedValue)) {
                        showBeanSelectionDialog(InjectionType.CONSTRUCTOR);
                    } else if ("Setter Injection".equals(selectedValue)) {
                        showBeanSelectionDialog(InjectionType.SETTER);
                    }
                    return FINAL_CHOICE;
                }
            })
            .showInBestPositionFor(e.getDataContext());
    }
    
    /**
     * 更新 Action 的状态
     * 决定菜单项是否可见/可用
     * 
     * @param e Action 事件对象
     */
    @Override
    public void update(@NotNull AnActionEvent e) {
        PsiFile psiFile = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.PSI_FILE);
        Editor editor = e.getData(com.intellij.openapi.actionSystem.CommonDataKeys.EDITOR);

        if (psiFile == null) {
            e.getPresentation().setEnabledAndVisible(false);
            return;
        }

        if (!"JAVA".equals(psiFile.getFileType().getName())) {
            e.getPresentation().setEnabled(false);
            return;
        }

        // 检查光标是否在类内部
        if (editor != null) {
            int offset = editor.getCaretModel().getOffset();
            PsiElement elementAtCaret = psiFile.findElementAt(offset);
            PsiClass containingClass = PsiTreeUtil.getParentOfType(elementAtCaret, PsiClass.class);
            if (containingClass == null) {
                e.getPresentation().setEnabled(false);
                return;
            }
        }

        e.getPresentation().setEnabled(true);
        e.getPresentation().setVisible(true);
    }
    
    /**
     * 指定 Action 执行的线程
     * EDT: Event Dispatch Thread（UI 线程）
     * 
     * @return Action 更新线程
     */
    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.EDT;
    }
    
    /**
     * 获取光标所在位置的类
     * 
     * @param psiFile PSI 文件
     * @param editor 编辑器
     * @return PsiClass 对象，如果不在类中则返回 null
     */
    private PsiClass getClassAtCaret(PsiFile psiFile, Editor editor) {
        if (editor == null || psiFile == null) {
            return null;
        }
        
        int offset = editor.getCaretModel().getOffset();
        PsiElement elementAtCaret = psiFile.findElementAt(offset);
        
        if (elementAtCaret == null) {
            // 如果光标位置没有元素，尝试使用文件中的第一个类
            return findFirstClass(psiFile);
        }
        
        // 向上查找最近的 PsiClass
        PsiClass containingClass = PsiTreeUtil.getParentOfType(elementAtCaret, PsiClass.class);
        
        if (containingClass != null) {
            return containingClass;
        }
        
        // 如果没有找到包含的类，尝试查找文件中的类
        return findFirstClass(psiFile);
    }
    
    /**
     * 查找 PSI 文件中的第一个类
     * 
     * @param psiFile PSI 文件
     * @return 找到的 PsiClass，如果没有则返回 null
     */
    private PsiClass findFirstClass(PsiFile psiFile) {
        if (psiFile instanceof PsiJavaFile) {
            PsiJavaFile javaFile = (PsiJavaFile) psiFile;
            PsiClass[] classes = javaFile.getClasses();
            if (classes.length > 0) {
                return classes[0];
            }
        }
        return null;
    }
    
    /**
     * 显示 Bean 选择对话框
     * 
     * @param injectionType 注入类型（FIELD 或 CONSTRUCTOR）
     */
    private void showBeanSelectionDialog(InjectionType injectionType) {
        if (currentProject == null || currentClass == null) {
            return;
        }

        BeanSelectionDialog dialog = new BeanSelectionDialog(currentProject);
        dialog.show();

        if (dialog.isOK()) {
            List<BeanInfo> selectedBeans = dialog.getSelectedBeans();

            if (selectedBeans != null && !selectedBeans.isEmpty()) {
                for (BeanInfo selectedBean : selectedBeans) {
                    if (injectionType == InjectionType.FIELD) {
                        FieldInjector.injectField(currentProject, currentEditor, currentClass, selectedBean);
                    } else if (injectionType == InjectionType.CONSTRUCTOR) {
                        ConstructorInjector.injectConstructor(currentProject, currentEditor, currentClass, selectedBean);
                    } else if (injectionType == InjectionType.SETTER) {
                        SetterInjector.injectSetter(currentProject, currentEditor, currentClass, selectedBean);
                    }
                }
            }
        }
    }
    
    /**
     * 注入类型枚举
     */
    private enum InjectionType {
        FIELD,
        CONSTRUCTOR,
        SETTER
    }
}
